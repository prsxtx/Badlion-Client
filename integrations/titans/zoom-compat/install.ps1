param([int]$WaitForProcessId = 0, [switch]$CheckOnly)
$ErrorActionPreference = 'Stop'
$workspace = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../../..'))
$evidence = Join-Path $workspace 'oneclient-unified/build/zoom-compat'
$metadata = Get-Content -LiteralPath (Join-Path $evidence 'artifact.json') -Raw | ConvertFrom-Json
$validation = Get-Content -LiteralPath (Join-Path $evidence 'validation.json') -Raw | ConvertFrom-Json
if (-not $validation.passed -or -not $validation.checks.'fixedFull26.2'.passed) { throw 'Native validation is missing.' }
$target = [IO.Path]::GetFullPath($metadata.baseline)
$expectedDirectory = [IO.Path]::GetFullPath((Join-Path $env:APPDATA 'Badlion Client/Badlion/clusters/Badlion 26.2/mods'))
if ([IO.Path]::GetDirectoryName($target) -ne $expectedDirectory) { throw 'Unexpected installation target.' }
$candidate = [IO.Path]::GetFullPath($metadata.artifact)
$backup = Join-Path $evidence 'titans-gameplay-1.10.0+gameplay.rollback.jar'
$stage = Join-Path $expectedDirectory 'titans-gameplay.zoom-fix.tmp'
$receipt = Join-Path $evidence 'installation.json'
function Hash([string]$Path) { (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash.ToLowerInvariant() }
function Record([string]$Status, [string]$Detail = '') {
    [ordered]@{status=$Status;installed=($Status -eq 'installed');path=$target;sha256=$metadata.sha256;
        backup=$backup;waitingForProcessId=$WaitForProcessId;detail=$Detail;time=[DateTimeOffset]::Now.ToString('o')} |
        ConvertTo-Json | Set-Content -LiteralPath $receipt -Encoding utf8
}
if ((Hash $candidate) -ne $metadata.sha256) { throw 'Candidate checksum changed.' }
$currentHash = Hash $target
if ($currentHash -notin @($metadata.baselineSha256, $metadata.sha256)) { throw 'Installed gameplay module changed; refusing to overwrite it.' }
if ($CheckOnly) {
    [ordered]@{ready=$true;target=$target;candidateSha256=$metadata.sha256;alreadyInstalled=($currentHash -eq $metadata.sha256)} | ConvertTo-Json
    exit 0
}
if ($currentHash -eq $metadata.sha256) { Record 'installed'; exit 0 }
try {
    if ($WaitForProcessId -gt 0) {
        Record 'waiting-for-game-exit'
        $game = Get-Process -Id $WaitForProcessId -ErrorAction SilentlyContinue
        if ($game) { $game.WaitForExit() }
    }
    # A launcher may restart Minecraft immediately; retry a sharing violation without touching its session.
    while ($true) {
        if ((Hash $target) -ne $metadata.baselineSha256) { throw 'The target changed while waiting.' }
        Copy-Item -LiteralPath $candidate -Destination $stage -Force
        try { [IO.File]::Replace($stage, $target, $backup); break }
        catch [System.IO.IOException] {
            if (($_.Exception.HResult -band 0xffff) -notin @(32, 33)) { throw }
            Record 'waiting-for-file-unlock' $_.Exception.Message
            Start-Sleep -Seconds 2
        }
    }
    if ((Hash $target) -ne $metadata.sha256 -or (Hash $backup) -ne $metadata.baselineSha256) { throw 'Post-install checksum mismatch.' }
    Record 'installed' 'Takes effect on the next Minecraft launch.'
} catch { Record 'failed' $_.Exception.Message; throw }
