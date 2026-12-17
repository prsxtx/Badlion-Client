param([int]$ThrottleLimit = 5)

$ErrorActionPreference = 'Stop'
$targetRoot = Join-Path (Split-Path -Parent $PSScriptRoot) 'oneclient-mod-sources'
$bundleRoot = Join-Path $PSScriptRoot 'metadata/launcher-bundles'
$selection = @(Get-Content -Raw -LiteralPath (Join-Path $bundleRoot 'polyfrost-selection.json') | ConvertFrom-Json)
New-Item -ItemType Directory -Path (Join-Path $targetRoot 'sources') -Force | Out-Null
New-Item -ItemType Directory -Path (Join-Path $targetRoot 'metadata/clone-logs') -Force | Out-Null
foreach ($name in @('catalog.json', 'bundle-results.json', 'all-bundle-mods.json', 'modrinth-projects.json', 'polyfrost-selection.json')) {
    Copy-Item -LiteralPath (Join-Path $bundleRoot $name) -Destination (Join-Path $targetRoot "metadata/$name")
}

$results = @($selection | ForEach-Object -ThrottleLimit $ThrottleLimit -Parallel {
    $repo = $_
    $targetRoot = $using:targetRoot
    $dest = Join-Path $targetRoot "sources/$($repo.name)"
    $log = Join-Path $targetRoot "metadata/clone-logs/$($repo.name).log"
    $env:GIT_TERMINAL_PROMPT = '0'
    $env:GCM_INTERACTIVE = 'Never'
    $env:GIT_LFS_SKIP_SMUDGE = '1'
    if (Test-Path -LiteralPath $dest) { throw "Destination already exists; left untouched: $dest" }
    if ($repo.source_path -and $repo.branch -eq $repo.previous_branch) {
        $output = git clone --local --single-branch --no-tags --branch $repo.branch -- $repo.source_path $dest 2>&1
        $cloneExit = $LASTEXITCODE
        if ($cloneExit -eq 0) {
            git -C $dest remote set-url origin "$($repo.url).git"
            if ($LASTEXITCODE -ne 0) { throw "Cannot set public source remote: $($repo.name)" }
        }
    } else {
        $output = git -c credential.interactive=never clone --depth 1 --single-branch --no-tags --branch $repo.branch -- "$($repo.url).git" $dest 2>&1
        $cloneExit = $LASTEXITCODE
    }
    $output | Set-Content -LiteralPath $log -Encoding utf8
    if ($cloneExit -ne 0) { throw "Clone failed: $($repo.full_name); see $log" }
    $head = (git -C $dest rev-parse HEAD).Trim()
    $branch = (git -C $dest branch --show-current).Trim()
    $dirty = @(git -C $dest status --porcelain)
    $fsck = @(git -C $dest fsck --connectivity-only 2>&1)
    $valid = ($LASTEXITCODE -eq 0) -and ($branch -eq $repo.branch) -and ($dirty.Count -eq 0)
    $alternates = Join-Path $dest '.git/objects/info/alternates'
    if (Test-Path -LiteralPath $alternates) { $valid = $false }
    if (!$valid) { throw "Source verification failed: $($repo.name)" }
    [pscustomobject]@{
        name = $repo.name; full_name = $repo.full_name; url = $repo.url
        branch = $branch; commit = $head; path = $dest; verified = $valid
        project_titles = $repo.project_titles; project_ids = $repo.project_ids
        occurrences = $repo.occurrences
    }
})
ConvertTo-Json -InputObject $results -Depth 25 |
    Set-Content -LiteralPath (Join-Path $targetRoot 'metadata/repositories.json') -Encoding utf8
Write-Output "Selected repositories: $($selection.Count)"
Write-Output "Created and verified repositories: $($results.Count)"
Write-Output "Output: $targetRoot"
