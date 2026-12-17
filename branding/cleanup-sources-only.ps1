[CmdletBinding()]
param([switch]$CheckOnly, [string]$Plan)
$ErrorActionPreference = 'Stop'
$workspace = [IO.Path]::GetFullPath((Split-Path -Parent $PSScriptRoot)).TrimEnd('\')
$prefix = $workspace + '\'
$state = Join-Path $workspace 'oneclient-unified/.cache/maintenance'
$comparison = [StringComparison]::OrdinalIgnoreCase
$checkedSourceDirectories = [Collections.Generic.HashSet[string]]::new([StringComparer]::OrdinalIgnoreCase)
[void]$checkedSourceDirectories.Add($workspace)
$checkedDestinationDirectories = [Collections.Generic.HashSet[string]]::new([StringComparer]::OrdinalIgnoreCase)
if (-not $Plan) { $Plan = (Get-Content -LiteralPath (Join-Path $state 'pending-plan.txt') -Raw).Trim() }
$planPath = [IO.Path]::GetFullPath($Plan)
if (-not $planPath.StartsWith($state.TrimEnd('\') + '\', $comparison)) { throw 'Unexpected plan path.' }
$data = Get-Content -LiteralPath $planPath -Raw | ConvertFrom-Json
if ($data.workspace -ne $workspace) { throw 'The plan belongs to another workspace.' }
$archive = [IO.Path]::GetFullPath($data.archive).TrimEnd('\')
if (-not $archive.StartsWith('D:\OneLauncher-Aufbewahrung\', $comparison)) { throw 'Unexpected archive location.' }

function Safe-Source([string]$Relative, [switch]$AllowMissing) {
    $absolute = [IO.Path]::GetFullPath((Join-Path $workspace $Relative))
    if (-not $absolute.StartsWith($prefix, $comparison)) { throw "Path outside workspace: $absolute" }
    try { $attributes = [IO.File]::GetAttributes($absolute) }
    catch { if ($AllowMissing) { return $absolute }; throw "Missing cleanup input: $absolute" }
    if (($attributes -band [IO.FileAttributes]::ReparsePoint) -ne 0) { throw "Filesystem link in cleanup path: $absolute" }
    $ancestor = [IO.Path]::GetDirectoryName($absolute)
    while ($ancestor -and -not $checkedSourceDirectories.Contains($ancestor)) {
        if (-not ($ancestor.Equals($workspace, $comparison) -or $ancestor.StartsWith($prefix, $comparison))) { throw 'Ancestor escaped workspace.' }
        if (([IO.File]::GetAttributes($ancestor) -band [IO.FileAttributes]::ReparsePoint) -ne 0) { throw "Filesystem link in cleanup path: $ancestor" }
        [void]$checkedSourceDirectories.Add($ancestor)
        $ancestor = [IO.Path]::GetDirectoryName($ancestor)
    }
    if (-not $ancestor) { throw "Path does not reach workspace: $absolute" }
    return $absolute
}
function Hash([string]$Path) { (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash.ToLowerInvariant() }
function Assert-Destination([string]$Path) {
    $probe = [IO.Path]::GetDirectoryName([IO.Path]::GetFullPath($Path))
    while ($probe -and -not $checkedDestinationDirectories.Contains($probe)) {
        if ([IO.Directory]::Exists($probe) -and (([IO.File]::GetAttributes($probe) -band [IO.FileAttributes]::ReparsePoint) -ne 0)) { throw "Filesystem link in destination: $probe" }
        [void]$checkedDestinationDirectories.Add($probe)
        $probe = [IO.Path]::GetDirectoryName($probe)
    }
}
function Assert-Idle {
    $apps = (Join-Path $env:ProgramFiles 'WindowsApps') + '\'
    $active = @(Get-CimInstance Win32_Process | Where-Object {
        $hostProcess = $_.ExecutablePath -and $_.ExecutablePath.StartsWith($apps, $comparison) -and
            $_.ExecutablePath -match '\\OpenAI\.Codex_[^\\]+\\app\\resources\\cua_node\\bin\\node\.exe$'
        -not $hostProcess -and $_.Name -match '^(javaw?|cargo|rustc|node|pythonw?|badlion_launcher)(\.exe)?$' -and
            (($_.ExecutablePath -and $_.ExecutablePath.StartsWith($prefix, $comparison)) -or
             ($_.CommandLine -and $_.CommandLine.IndexOf($workspace, $comparison) -ge 0))
    })
    if ($active.Count) { throw ('Workspace still in use: ' + (($active | ForEach-Object {"$($_.Name) ($($_.ProcessId))"}) -join ', ')) }
}
function Write-Json([string]$Path, $Value) {
    [void][IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($Path))
    $Value | ConvertTo-Json -Depth 14 | Set-Content -LiteralPath $Path -Encoding utf8
}

if ($CheckOnly) { foreach ($entry in $data.actions) {
    $path = Safe-Source $entry.path
    if ($entry.tree -and -not (Get-Item -LiteralPath $path).PSIsContainer) { throw "Target type changed: $path" }
    if ($entry.action -eq 'archive') {
        $dest = [IO.Path]::GetFullPath($entry.destination)
        if (-not $dest.StartsWith($archive + '\', $comparison)) { throw "Archive path escaped: $dest" }
        Assert-Destination $dest
    } elseif ($entry.action -eq 'cache') {
        $dest = [IO.Path]::GetFullPath($entry.destination)
        $cachePrefix = [IO.Path]::GetFullPath((Join-Path $workspace 'oneclient-unified/.cache/runtime-test-inputs')) + '\'
        if (-not $dest.StartsWith($cachePrefix, $comparison)) { throw "Cache path escaped: $dest" }
        Assert-Destination $dest
    } elseif ($entry.action -ne 'delete') { throw 'Unknown cleanup action.' }
} }
$summary = [ordered]@{plan=$planPath;archive=$archive;actions=$data.counts;bytes=$data.totals;
    sourceFilesProtected=$data.sourceGuards.Count;buildSourcesProtected=$data.keptBuildSources.Count;
    retainedClientVersions=@($data.currentVersion,$data.rollbackVersion);runtimeClasspathFiles=$data.runtimeClasspath.Count}
$summary | ConvertTo-Json -Depth 5
if ($CheckOnly) { return }
Assert-Idle
$freeC = (Get-PSDrive C).Free
$freeD = (Get-PSDrive D).Free
if ($freeD -lt ([long]$data.totals.archive + 1GB)) { throw 'Insufficient space for the retained archive.' }
$progressPath = Join-Path $state 'sources-only-progress.json'
$archiveReceipt = $null
if (@($data.actions | Where-Object archiveStorage -eq 'zip').Count) {
    $python = Join-Path $env:LOCALAPPDATA 'Programs/Python/Python312/python.exe'
    & $python (Join-Path $PSScriptRoot 'archive-source-cleanup-evidence.py') --plan $planPath
    if ($LASTEXITCODE -ne 0) { throw 'Evidence archive verification failed; no source files removed.' }
    $archiveReceipt = Get-Content -LiteralPath (Join-Path $state 'evidence-archive.json') -Raw | ConvertFrom-Json
    if (-not $archiveReceipt.passed -or $archiveReceipt.planSha256 -ne (Hash $planPath)) { throw 'Wrong archive verification receipt.' }
}
$copies = @($data.actions | Where-Object { $_.action -eq 'cache' -or ($_.action -eq 'archive' -and $_.archiveStorage -ne 'zip') })
$completed = 0
foreach ($entry in $copies) {
    $source = Safe-Source $entry.path
    $dest = [IO.Path]::GetFullPath($entry.destination)
    $expectedPrefix = if ($entry.action -eq 'cache') { [IO.Path]::GetFullPath((Join-Path $workspace 'oneclient-unified/.cache/runtime-test-inputs')) + '\' } else { $archive + '\' }
    if (-not $dest.StartsWith($expectedPrefix, $comparison)) { throw 'Copy destination escaped its reviewed root.' }
    Assert-Destination $dest
    [void][IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($dest))
    if (-not (Test-Path -LiteralPath $dest)) {
        [IO.File]::Copy($source, $dest, $false)
    } elseif ((Hash $source) -ne $entry.sha256) { throw "Input changed since review: $source" }
    if ((Hash $dest) -ne $entry.sha256) { throw "Preserved file verification failed: $dest" }
    $completed++
    if ($completed % 1000 -eq 0) {
        Write-Json $progressPath @{phase='preserving';completed=$completed;total=$copies.Count}
        Write-Host "Verified preserved files: $completed/$($copies.Count)"
    }
}
# Every copied release has just passed the same SHA-256 comparison as other archive files;
# already archived releases are rechecked with the final retained-release verification.
Write-Json (Join-Path $archive 'preservation-manifest.json') @{workspace=$workspace;plan=$planPath;files=$copies;releases=$data.releases;evidenceArchive=$archiveReceipt}
Write-Host 'Archive and runtime dependencies verified. Checking original sources before removing generated output.'
foreach ($entry in @($data.sourceGuards) + @($data.keptBuildSources)) {
    if ((Hash (Safe-Source $entry.path)) -ne $entry.sha256) { throw "Source changed since review: $($entry.path)" }
}
Assert-Idle
$deleted = 0
$errors = [Collections.Generic.List[object]]::new()
foreach ($entry in $data.actions) {
    try {
        $path = Safe-Source $entry.path
        if ($entry.tree) {
            if (@(Get-ChildItem -LiteralPath $path -Force -Recurse -Attributes ReparsePoint).Count) { throw 'Link appeared in target.' }
            Remove-Item -LiteralPath $path -Recurse -Force
        } else { Remove-Item -LiteralPath $path -Force }
        $deleted++
    } catch { $errors.Add(@{path=$entry.path;error=$_.Exception.Message}) }
    if ($deleted % 2000 -eq 0) {
        Write-Json $progressPath @{phase='removing-generated-output';completed=$deleted;total=$data.actions.Count;errors=$errors.Count}
        Write-Host "Removed reviewed outputs: $deleted/$($data.actions.Count)"
    }
}

# Keep the small native launch descriptions usable with their cached native dependencies.
foreach ($fixture in $data.fixtures) {
    $file = Safe-Source $fixture.metadata
    $meta = Get-Content -LiteralPath $file -Raw | ConvertFrom-Json
    $meta.runDirectory = $fixture.cache
    Write-Json $file $meta
}
foreach ($version in Get-Content -LiteralPath (Join-Path $workspace 'oneclient-unified/config/versions.json') -Raw | ConvertFrom-Json) {
    $file = Join-Path $workspace "oneclient-unified/build/runtime-tests/$($version.minecraft)/launch.json"
    $launch = Get-Content -LiteralPath $file -Raw | ConvertFrom-Json
    $instance = [IO.Path]::GetDirectoryName($file)
    $cache = Join-Path $workspace "oneclient-unified/.cache/runtime-test-inputs/$($version.minecraft)"
    $launch.args = @($launch.args | ForEach-Object { $_.Replace((Join-Path $instance 'natives'),(Join-Path $cache 'natives')).Replace((Join-Path $instance 'native-runtime'),(Join-Path $cache 'native-runtime')) })
    Write-Json $file $launch
}
$artifactPointer = Join-Path $workspace 'docs/titans-port/artifacts-latest.json'
$latest = Get-Content -LiteralPath $artifactPointer -Raw | ConvertFrom-Json
foreach ($version in $latest.versions) {
    $retained = @($data.releases | Where-Object { $_.version -eq $data.currentVersion -and $_.minecraft -eq $version.minecraft })
    if ($retained.Count -ne 1) { throw 'Ambiguous retained client path.' }
    $version.artifact = $retained[0].archive
}
Write-Json $artifactPointer $latest
$allowedChanges = @('docs/titans-port/artifacts-latest.json') + @($data.fixtures | ForEach-Object metadata)
foreach ($entry in @($data.sourceGuards) + @($data.keptBuildSources)) {
    if ($entry.path -in $allowedChanges -or $entry.path -match '^oneclient-unified/build/runtime-tests/[^/]+/launch.json$') { continue }
    if ((Hash (Safe-Source $entry.path)) -ne $entry.sha256) { throw "Source verification failed after cleanup: $($entry.path)" }
}
foreach ($path in $data.runtimeClasspath) { if (-not (Test-Path -LiteralPath $path -PathType Leaf)) { throw "Runtime dependency disappeared: $path" } }
foreach ($release in $data.releases) { if ((Hash $release.archive) -ne $release.sha256) { throw 'Retained release changed.' } }
$result = [ordered]@{layout='sources-and-cache';workspace=$workspace;archive=$archive;plan=$planPath;
    deletedTargets=$deleted;diskFreeIncreaseBytes=(Get-PSDrive C).Free-$freeC;archiveDiskUsageIncreaseBytes=$freeD-(Get-PSDrive D).Free;
    sourceFilesVerified=$data.sourceGuards.Count;buildSourceFilesRetained=$data.keptBuildSources.Count;
    runtimeDependenciesVerified=$data.runtimeClasspath.Count;retainedClientVersions=@($data.currentVersion,$data.rollbackVersion);
    retainedReleaseHashesVerified=$true;releases=$data.releases;evidenceArchive=$archiveReceipt;errors=$errors.ToArray();completedAt=[DateTimeOffset]::Now.ToString('o')}
Write-Json (Join-Path $state 'sources-only-result.json') $result
Write-Json (Join-Path $state 'sources-only-layout.json') $result
Write-Json $progressPath @{phase='complete';deleted=$deleted;errors=$errors.Count}
$result | ConvertTo-Json -Depth 5
if ($errors.Count) { throw 'Some generated files could not be removed; see the result.' }
