param([int]$ThrottleLimit = 5)

$ErrorActionPreference = 'Stop'
$sourceRoot = $PSScriptRoot
$repos = @(Get-Content -Raw -LiteralPath (Join-Path $sourceRoot 'metadata/polyfrost-repositories.json') | ConvertFrom-Json)
$groups = [ordered]@{
    mods = @(
        'REDACTION', 'BehindYouV3', 'DamageTint', 'Hytils-Reborn', 'CrashPatch',
        'Chatting', 'VanillaHUD', 'GlintColorizer', 'PolySprint', 'PolyTime',
        'PolyBlur', 'OverflowAnimationsV2', 'PolyWeather', 'PolyPatcher',
        'EvergreenHUD', 'Spice', 'PolyNametag', 'PolyHitbox', 'PolyCrosshair',
        'BlockOverlay', 'OverflowParticles', 'Legacy-Crafty-Crashes',
        'ColorSaturation', 'PolyPlus', 'ColoredBedsDataModV1', 'OverlayTweaks',
        'ScrollTweaks', 'ShakeTweaks', 'DroppedItemTweaks', 'MountOpacity',
        'NumericalEnchantments', 'RenderTweaks', 'ConfirmDisconnect',
        'BetterScreens', 'FPSLimiter', 'LegacyTweaks', 'PolyFullBright',
        'SoundTweaks', 'ChatTweaks', 'WindowedFullscreen', 'PackManager',
        'SmartSearch', 'PolyDebug', 'PolyZoom', 'LegacySkinLayers',
        'LegacyWaveyCapes', 'PolyReflex', 'Polydium', 'Legacy-Starlight',
        'AutoText', 'ForgeCompat', 'OneClient', 'flashback-legacy',
        'PolySnapper', 'PolyWaypoints'
    )
    libraries = @(
        'OneConfig', 'OneConfigLoader', 'PolyIO', 'UniversalCraft', 'JTokens',
        'lwjgl3-repacked', 'isolated-lwjgl3-loader', 'ursa-minor',
        'PolyMixin', 'pylon', 'SkyblockAPI', 'plusrenderer', 'Server-API', 'skiko'
    )
    maintained_forks = @(
        'Snapper', 'View-Model', 'sodium', 'quick-pack', 'Tooltip-Scroll-Fabric',
        'Dynamic-FPS', 'betterhurtcam', 'Blur', 'Argentum', 'Sarcio',
        'spark', 'packed_packs'
    )
    archived_mods = @(
        'Tabulous', 'CrosshairV2', 'Canelex-KeyStrokes-Revamp', 'Easeify',
        'OverflowAnimations', 'ColoredBedsDataMod', 'Keystrokes-Reborn',
        'PolyZoomOld', 'PolyPack', 'FOVTweaks', 'VintageFix'
    )
    archived_libraries = @(
        'Crashylizer', 'OneConfigWrapper', 'OneConfig-Bootstrap',
        'interlaced', 'keventbus-forge', 'Elementa', 'OmniCore'
    )
    build_tools = @('polyfrost-gradle-toolkit', 'architectury-loom', 'blossom', 'PolySigner')
    examples = @('OneConfigExampleMod', 'ExamplePolyUIMod')
}

$selection = [System.Collections.Generic.List[object]]::new()
foreach ($category in $groups.Keys) {
    foreach ($name in $groups[$category]) {
        $repo = $repos | Where-Object name -EQ $name | Select-Object -First 1
        if (!$repo) { throw "Repository missing from public inventory: $name" }
        $selection.Add([pscustomobject]@{
            name = $repo.name
            full_name = $repo.full_name
            category = $category
            branch = $repo.default_branch
            url = $repo.html_url
            clone_url = $repo.clone_url
            archived = [bool]$repo.archived
            fork = [bool]$repo.fork
            size_kb = $repo.size
            description = $repo.description
            license = $repo.license.spdx_id
        })
    }
}

$polyuiPath = Join-Path $sourceRoot 'metadata/polyui-repository.json'
if (Test-Path -LiteralPath $polyuiPath) {
    $repo = Get-Content -Raw -LiteralPath $polyuiPath | ConvertFrom-Json
    $selection.Add([pscustomobject]@{
        name = $repo.name; full_name = $repo.full_name; category = 'libraries'
        branch = $repo.default_branch; url = $repo.html_url; clone_url = $repo.clone_url
        archived = [bool]$repo.archived; fork = [bool]$repo.fork; size_kb = $repo.size
        description = $repo.description; license = $repo.license.spdx_id
    })
}

New-Item -ItemType Directory -Path (Join-Path $sourceRoot 'metadata/clone-logs') -Force | Out-Null
ConvertTo-Json -InputObject $selection.ToArray() -Depth 10 |
    Set-Content -LiteralPath (Join-Path $sourceRoot 'metadata/selection.json') -Encoding utf8

$results = [System.Collections.Generic.List[object]]::new()
$selection.ToArray() | ForEach-Object -ThrottleLimit $ThrottleLimit -Parallel {
    $repo = $_
    $sourceRoot = $using:sourceRoot
    $dest = Join-Path $sourceRoot "$($repo.category)/$($repo.name)"
    $log = Join-Path $sourceRoot "metadata/clone-logs/$($repo.name).log"
    $env:GIT_TERMINAL_PROMPT = '0'
    $env:GCM_INTERACTIVE = 'Never'
    $env:GIT_LFS_SKIP_SMUDGE = '1'
    $status = 'failed'
    $commit = $null
    $detail = $null
    try {
        if ($repo.size_kb -eq 0) {
            $status = 'empty_repository'
            $detail = 'The public repository contains no commits/source snapshot.'
        } elseif (Test-Path -LiteralPath (Join-Path $dest '.git')) {
            $status = 'present'
            $commit = (git -C $dest rev-parse HEAD).Trim()
        } elseif (Test-Path -LiteralPath $dest) {
            $detail = 'Destination exists without Git metadata; left untouched.'
        } else {
            New-Item -ItemType Directory -Path (Split-Path -Parent $dest) -Force | Out-Null
            $cloneOutput = git -c credential.interactive=never clone --depth 1 --single-branch --no-tags --branch $repo.branch -- $repo.clone_url $dest 2>&1
            $cloneExit = $LASTEXITCODE
            $cloneOutput | Set-Content -LiteralPath $log -Encoding utf8
            if ($cloneExit -eq 0) {
                $status = 'downloaded'
                $commit = (git -C $dest rev-parse HEAD).Trim()
            } else {
                $detail = "git clone failed with exit code $cloneExit; see $log"
            }
        }
    } catch {
        $detail = $_.Exception.Message
    }
    [pscustomobject]@{
        name = $repo.name; full_name = $repo.full_name; category = $repo.category
        branch = $repo.branch; commit = $commit; status = $status
        path = $dest; url = $repo.url; archived = $repo.archived; fork = $repo.fork
        license = $repo.license; description = $repo.description; detail = $detail
        downloaded_at_utc = [DateTime]::UtcNow.ToString('o')
    }
} | ForEach-Object {
    $results.Add($_)
    Write-Output ('[{0}/{1}] {2}: {3}' -f $results.Count, $selection.Count, $_.name, $_.status)
    ConvertTo-Json -InputObject $results.ToArray() -Depth 10 |
        Set-Content -LiteralPath (Join-Path $sourceRoot 'metadata/download-results.json') -Encoding utf8
}

$polyuiRoot = Join-Path $sourceRoot 'libraries/polyui-jvm'
if (Test-Path -LiteralPath (Join-Path $polyuiRoot '.gitmodules')) {
    $env:GIT_TERMINAL_PROMPT = '0'
    $env:GCM_INTERACTIVE = 'Never'
    git -c credential.interactive=never -C $polyuiRoot submodule update --init --depth 1 -- format
    if ($LASTEXITCODE -ne 0) { throw 'Could not download the pinned PolyUI BuildFormat submodule.' }
    [pscustomobject]@{
        name = 'BuildFormat'
        url = 'https://github.com/Polyfrost/BuildFormat'
        path = (Join-Path $polyuiRoot 'format')
        commit = (git -C (Join-Path $polyuiRoot 'format') rev-parse HEAD).Trim()
    } | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $sourceRoot 'metadata/submodules.json') -Encoding utf8
}

$results | Group-Object status | Select-Object Name,Count | Format-Table -AutoSize
if (@($results | Where-Object status -EQ 'failed').Count -gt 0) { exit 1 }
