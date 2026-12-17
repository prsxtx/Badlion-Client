[CmdletBinding(SupportsShouldProcess = $true, ConfirmImpact = 'Medium')]
param([switch]$CheckOnly, [switch]$SourcesOnly)

$ErrorActionPreference = 'Stop'
$workspace = (Resolve-Path -LiteralPath (Split-Path -Parent $PSScriptRoot)).Path.TrimEnd('\')
$workspacePrefix = $workspace + '\'
$comparison = [StringComparison]::OrdinalIgnoreCase

# The user chose a source/cache checkout. Keep its verified releases and evidence
# in the separately checked archive rather than rebuilding the old output layout.
$sourceLayout = Join-Path $workspace 'oneclient-unified/.cache/maintenance/sources-only-layout.json'
if ($SourcesOnly -or (Test-Path -LiteralPath $sourceLayout)) {
    $python = Join-Path $env:LOCALAPPDATA 'Programs/Python/Python312/python.exe'
    if (-not (Test-Path -LiteralPath $python)) { throw 'Python 3.12 is needed to review source/cache cleanup targets.' }
    & $python (Join-Path $PSScriptRoot 'plan-sources-only-cleanup.py')
    if ($LASTEXITCODE -ne 0) { throw 'Source/cache cleanup planning failed.' }
    & (Join-Path $PSScriptRoot 'cleanup-sources-only.ps1') -CheckOnly:$CheckOnly
    return
}

function Get-SafeItem([string]$Path) {
    $absolute = [IO.Path]::GetFullPath($Path)
    if (-not $absolute.StartsWith($workspacePrefix, $comparison)) {
        throw "Path is outside the workspace: $absolute"
    }
    $item = Get-Item -LiteralPath $absolute -Force
    if (-not $item.FullName.Equals($absolute, $comparison)) {
        throw "Resolved path differs: $absolute"
    }
    $ancestor = $item
    while ($ancestor) {
        if (($ancestor.Attributes -band [IO.FileAttributes]::ReparsePoint) -ne 0) {
            throw "Filesystem link in path: $($ancestor.FullName)"
        }
        if ($ancestor.FullName.Equals($workspace, $comparison)) { return $item }
        if ($ancestor -is [IO.DirectoryInfo]) { $ancestor = $ancestor.Parent }
        else { $ancestor = $ancestor.Directory }
    }
    throw "Path does not reach the workspace: $absolute"
}

function Get-WorkspaceJson([string]$RelativePath) {
    $item = Get-SafeItem (Join-Path $workspace $RelativePath)
    Get-Content -LiteralPath $item.FullName -Raw | ConvertFrom-Json
}

function Assert-WorkspaceIdle {
    $installedApps = (Join-Path $env:ProgramFiles 'WindowsApps') + '\'
    $active = @(Get-CimInstance Win32_Process | Where-Object {
        # The desktop app passes the workspace to its tool host even when no build is running.
        $isToolHost = $_.ExecutablePath -and $_.ExecutablePath.StartsWith($installedApps, $comparison) -and
            $_.ExecutablePath -match '\\OpenAI\.Codex_[^\\]+\\app\\resources\\cua_node\\bin\\node\.exe$' -and
            $_.CommandLine -match '[\\/](kernel|trusted-worker)\.js(?:"|\s|$)'
        if ($isToolHost) { return $false }
        $_.Name -match '^(javaw?|cargo|rustc|gradle|node|pythonw?|badlion_launcher)(\.exe)?$' -and
        (($_.ExecutablePath -and $_.ExecutablePath.StartsWith($workspacePrefix, $comparison)) -or
         ($_.CommandLine -and $_.CommandLine.IndexOf($workspace, $comparison) -ge 0))
    })
    if ($active.Count -gt 0) {
        $processes = ($active | ForEach-Object { "$($_.Name) ($($_.ProcessId))" }) -join ', '
        throw "Workspace build, test or release in use: $processes"
    }
}

Assert-WorkspaceIdle
$latest = Get-WorkspaceJson 'docs/titans-port/artifacts-latest.json'
$currentVersion = [version]$latest.buildVersion
$versions = @(Get-WorkspaceJson 'oneclient-unified/config/versions.json')
$receipts = Get-SafeItem (Join-Path $workspace 'docs/titans-port')
$rollbackVersions = foreach ($receipt in Get-ChildItem -LiteralPath $receipts.FullName -File -Filter 'client-*-release.json') {
    if ($receipt.Name -notmatch '^client-(\d+\.\d+\.\d+)-release\.json$') { continue }
    $version = [version]$Matches[1]
    if ($version -ge $currentVersion) { continue }
    $data = Get-WorkspaceJson "docs/titans-port/$($receipt.Name)"
    if ($data.signatureVerified -eq $true -and @($data.versions).Count -eq $versions.Count) { $version }
}
$rollbackVersion = $rollbackVersions | Sort-Object -Descending | Select-Object -First 1
$currentReceipt = Get-WorkspaceJson "docs/titans-port/client-$currentVersion-release.json"
if ($currentReceipt.rollbackVersion) {
    # A release may deliberately pin an older stable rollback when its immediate
    # predecessor has a known regression. Keep that explicit verified fallback.
    $pinnedRollback = [version]$currentReceipt.rollbackVersion
    if ($pinnedRollback -notin $rollbackVersions) { throw 'Pinned rollback release is not verified.' }
    $rollbackVersion = $pinnedRollback
}
if (-not $rollbackVersion) { throw 'No verified rollback release found.' }

$dist = Get-SafeItem (Join-Path $workspace 'oneclient-unified/dist')
$retained = @{}
foreach ($version in @($currentVersion, $rollbackVersion)) {
    $receipt = Get-WorkspaceJson "docs/titans-port/client-$version-release.json"
    if ($receipt.signatureVerified -ne $true) { throw "Release is not verified: $version" }
    foreach ($target in $versions) {
        $record = @($receipt.versions | Where-Object minecraft -eq $target.minecraft)
        if ($record.Count -ne 1 -or $record[0].sha256 -notmatch '^[a-f0-9]{64}$') {
            throw "Invalid release hash for Minecraft $($target.minecraft) in release $version"
        }
        $artifactVersion = $version
        if ($record[0].artifactVersion) {
            if ($record[0].artifactVersion -notmatch '^\d+\.\d+\.\d+$' -or [version]$record[0].artifactVersion -gt $version) {
                throw "Invalid artifact version for Minecraft $($target.minecraft) in release $version"
            }
            $artifactVersion = [version]$record[0].artifactVersion
        }
        $name = "Badlion-Client-$($target.minecraft)-$($target.loader)-$artifactVersion.jar"
        $item = Get-SafeItem (Join-Path $dist.FullName $name)
        if ($retained.ContainsKey($item.FullName) -and $retained[$item.FullName] -ne $record[0].sha256) {
            throw "Conflicting release checksums: $name"
        }
        $retained[$item.FullName] = $record[0].sha256
    }
}

$candidates = [Collections.Generic.List[object]]::new()
function Add-CleanupTarget([string]$Path, [string]$Category) {
    if (-not (Test-Path -LiteralPath $Path)) { return }
    $item = Get-SafeItem $Path
    if ($retained.ContainsKey($item.FullName)) { throw "Protected release selected: $Path" }
    if ($item.PSIsContainer) {
        $links = @(Get-ChildItem -LiteralPath $item.FullName -Force -Recurse -Attributes ReparsePoint)
        if ($links.Count -gt 0) { throw "Filesystem link in cleanup target: $Path" }
        $bytes = (Get-ChildItem -LiteralPath $item.FullName -File -Force -Recurse | Measure-Object Length -Sum).Sum
    } else { $bytes = $item.Length }
    $candidates.Add([pscustomobject]@{path=$item.FullName; directory=$item.PSIsContainer; category=$Category; bytes=[long]$bytes})
}

Write-Host "Checking generated files. Keeping client releases $currentVersion and $rollbackVersion."
foreach ($relative in @('target/debug', 'target/release/deps', 'target/release/build', 'target/release/.fingerprint', 'target/release/incremental', 'target/release/examples')) {
    Add-CleanupTarget (Join-Path $workspace $relative) 'Rust build cache'
}

$releaseJars = @{}
foreach ($target in $versions) {
    $releaseJars["Badlion-Client-$($target.minecraft)-$($target.loader)"] = $true
}
foreach ($item in Get-ChildItem -LiteralPath $dist.FullName -File -Filter '*.jar') {
    if ($item.Name -match '^(Badlion-Client-.+)-(\d+\.\d+\.\d+)\.jar$' -and
        $releaseJars.ContainsKey($Matches[1]) -and [version]$Matches[2] -lt $rollbackVersion) {
        # The reference probe still uses this client on its compiler classpath.
        if ($item.Name -eq 'Badlion-Client-1.8.9-ornithe-0.1.14.jar' -or $retained.ContainsKey($item.FullName)) { continue }
        Add-CleanupTarget $item.FullName 'Superseded client build'
    }
}

$runtimeDependencies = [Collections.Generic.HashSet[string]]::new([StringComparer]::OrdinalIgnoreCase)
foreach ($target in $versions) {
    $launch = Get-WorkspaceJson "oneclient-unified/build/runtime-tests/$($target.minecraft)/launch.json"
    $classpathIndex = [Array]::IndexOf([object[]]$launch.args, '-cp')
    if ($classpathIndex -ge 0) {
        foreach ($dependency in $launch.args[$classpathIndex + 1].Split([IO.Path]::PathSeparator)) {
            [void]$runtimeDependencies.Add([IO.Path]::GetFullPath($dependency))
        }
    }
}

# Old local preview clients are full release copies. Keep their sources, probes,
# reports and the separate pinned KeepSprint reference; remove only these JARs.
$build = Get-SafeItem (Join-Path $workspace 'oneclient-unified/build')
# Disposable renderer isolation copies are never signed release artifacts.
# Keep their probe sources, logs, screenshots and comparison receipts.
$visualDiagnostics = Join-Path $build.FullName 'admin-visuals'
if (Test-Path -LiteralPath $visualDiagnostics) {
    $directory = Get-SafeItem $visualDiagnostics
    foreach ($item in Get-ChildItem -LiteralPath $directory.FullName -File -Filter 'diagnostic-*.jar') {
        if ($item.Name -notmatch '^diagnostic-(?:no-visual-mixins|hud|renderer|empty|render|trace)\.jar$') { continue }
        if ($runtimeDependencies.Contains($item.FullName)) { continue }
        Add-CleanupTarget $item.FullName 'Disposable renderer isolation binaries'
    }
}
$inspection = Join-Path $build.FullName 'inspection'
if (Test-Path -LiteralPath $inspection) {
    $directory = Get-SafeItem $inspection
    foreach ($item in Get-ChildItem -LiteralPath $directory.FullName -File -Filter '*.class') {
        if ($item.Name -notmatch '^(?:(?:VisualDiagnosticPatch|VisualTracePatch)(?:\$[^.]+)?|diagnostic-(?:input|output)|trace-(?:in|out))\.class$') { continue }
        if ($runtimeDependencies.Contains($item.FullName)) { continue }
        Add-CleanupTarget $item.FullName 'Disposable renderer isolation binaries'
    }
}
foreach ($preview in Get-ChildItem -LiteralPath $build.FullName -Directory) {
    if ($preview.Name -notmatch '^(?:local-combat|hosted-combat|multiplayer-no-hit-delay)-(\d+\.\d+\.\d+)$') { continue }
    $previewVersion = [version]$Matches[1]
    if ($previewVersion -ge $rollbackVersion) { continue }
    foreach ($item in Get-ChildItem -LiteralPath $preview.FullName -File -Filter '*-local.jar') {
        if ($item.Name -notmatch '^(Badlion-Client-.+)-(\d+\.\d+\.\d+)-local\.jar$') { continue }
        if (-not $releaseJars.ContainsKey($Matches[1]) -or [version]$Matches[2] -ne $previewVersion) { continue }
        if ($runtimeDependencies.Contains($item.FullName)) { continue }
        Add-CleanupTarget $item.FullName 'Superseded local preview clients'
    }
}

foreach ($target in $versions) {
    $instance = Get-SafeItem (Join-Path $workspace "oneclient-unified/build/runtime-tests/$($target.minecraft)")
    $runsPath = Join-Path $instance.FullName 'runs'
    if (-not (Test-Path -LiteralPath $runsPath)) { continue }
    $runs = Get-SafeItem $runsPath
    $reference = Get-WorkspaceJson "oneclient-unified/build/logs/cosmetic-qa-$($target.minecraft)-0.1.14.json"
    $referenceRun = Get-SafeItem $reference.runDirectory
    if (-not $referenceRun.Parent.FullName.Equals($runs.FullName, $comparison)) {
        throw "Unexpected test fixture: $($referenceRun.FullName)"
    }
    foreach ($run in Get-ChildItem -LiteralPath $runs.FullName -Directory -Force) {
        # Benchmarks also append names such as admin-tools-dev, steady-control
        # and f5-final. These are isolated runs with the same disposable layout.
        if ($run.Name -notmatch '^(?:[a-f0-9]{12}|bac-legacy|brand-nametag|branding-visual|cosmetic-accounts-\d+\.\d+\.\d+|full-bundle|loader-visibility|tab-performance-\d+\.\d+\.\d+(?:-[a-z0-9]+)*)-\d{13}$') { continue }
        foreach ($name in @('mods', '.fabric', 'natives', 'native-runtime')) {
            if ($run.FullName.Equals($referenceRun.FullName, $comparison) -and $name -eq 'mods') { continue }
            $candidatePath = [IO.Path]::GetFullPath((Join-Path $run.FullName $name))
            $candidatePrefix = $candidatePath.TrimEnd('\') + '\'
            $requiredByRuntime = $false
            foreach ($dependency in $runtimeDependencies) {
                if ($dependency.Equals($candidatePath, $comparison) -or $dependency.StartsWith($candidatePrefix, $comparison)) {
                    $requiredByRuntime = $true
                    break
                }
            }
            if ($requiredByRuntime) { continue }
            Add-CleanupTarget $candidatePath 'Test binaries and caches'
        }
        if ($run.FullName.Equals($referenceRun.FullName, $comparison)) {
            foreach ($name in @('badlion-client.jar', 'oneclient-unified-test.jar', 'cosmetic-probe.jar')) {
                Add-CleanupTarget (Join-Path $run.FullName "mods/$name") 'Test binaries and caches'
            }
        }
    }
}

function Assert-RetainedReleases {
    foreach ($path in $retained.Keys) {
        if ((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash -ne $retained[$path]) {
            throw "Release verification failed: $path"
        }
    }
}

Assert-RetainedReleases
$candidates | Group-Object category | ForEach-Object {
    Write-Host ('{0}: {1} targets, {2:N2} GB' -f $_.Name, $_.Count, (($_.Group | Measure-Object bytes -Sum).Sum / 1e9))
}
if ($CheckOnly -or $WhatIfPreference -or $candidates.Count -eq 0) { return }

Assert-WorkspaceIdle
if (-not $PSCmdlet.ShouldProcess($workspace, "Remove $($candidates.Count) verified generated targets")) { return }
$logDirectory = Get-SafeItem (Join-Path $workspace 'oneclient-unified/build/logs')
$resultPath = Join-Path $logDirectory.FullName ('workspace-cleanup-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-result.json')
$drive = (Get-Item -LiteralPath $workspace).PSDrive.Name
$before = (Get-PSDrive -Name $drive).Free
$deleted = [Collections.Generic.List[object]]::new()
$errors = [Collections.Generic.List[object]]::new()
foreach ($group in $candidates | Group-Object category) {
    Write-Host "Removing $($group.Name) ($($group.Count) targets)"
    foreach ($entry in $group.Group) {
        try {
            $item = Get-SafeItem $entry.path
            if ($item.PSIsContainer -ne $entry.directory) { throw "Cleanup target type changed: $($entry.path)" }
            if ($entry.directory) { Remove-Item -LiteralPath $item.FullName -Recurse -Force }
            else { Remove-Item -LiteralPath $item.FullName -Force }
            $deleted.Add($entry)
        } catch {
            $errors.Add([pscustomobject]@{path=$entry.path; error=$_.Exception.Message})
        }
    }
}
$after = (Get-PSDrive -Name $drive).Free
Assert-RetainedReleases
$result = [pscustomobject]@{
    workspace = $workspace
    retainedClientVersions = @("$currentVersion", "$rollbackVersion")
    retainedClientHashesVerified = $true
    deletedTargets = $deleted.Count
    deletedLogicalBytes = ($deleted | Measure-Object bytes -Sum).Sum
    diskFreeIncreaseBytes = $after - $before
    errors = $errors.ToArray()
    deleted = $deleted.ToArray()
}
$result | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath $resultPath -Encoding utf8
Write-Host ('Freed {0:N2} GB. Report: {1}' -f (($after - $before) / 1e9), $resultPath)
if ($errors.Count -gt 0) { throw "Cleanup could not remove $($errors.Count) targets. See $resultPath" }
