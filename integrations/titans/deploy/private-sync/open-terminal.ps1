$ErrorActionPreference = 'Stop'
$taskRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../../../..'))
$taskPython = Join-Path $taskRoot 'oneclient-unified/build/titans-ssh/Scripts/python.exe'
$taskOrigin = 'https://169.58.79.130'
$taskHealth = Invoke-RestMethod -Uri "$taskOrigin/health" -TimeoutSec 15
if ($taskHealth.capabilities -notcontains 'privateSync' -or $taskHealth.capabilities -notcontains 'cosmeticSizes') {
    & $taskPython (Join-Path $PSScriptRoot 'deploy.py')
    if ($LASTEXITCODE -ne 0) { throw 'Das Badlion-Server-Update konnte nicht abgeschlossen werden.' }
    $taskHealth = Invoke-RestMethod -Uri "$taskOrigin/health" -TimeoutSec 15
}
if ($taskHealth.capabilities -notcontains 'privateSync' -or $taskHealth.capabilities -notcontains 'cosmeticSizes') {
    throw 'Der vServer meldet die neuen Funktionen noch nicht als aktiv.'
}

$taskActive = Invoke-RestMethod -Uri "$taskOrigin/badlion/launcher.json" -TimeoutSec 15
if ([version]$taskActive.version -lt [version]'2.9.8') {
    $taskPublic = Join-Path $env:LOCALAPPDATA 'BadlionRelease/TitansVServer/public'
    $taskStaged = Get-Content -LiteralPath (Join-Path $taskPublic 'launcher.json') -Raw | ConvertFrom-Json
    if ($taskStaged.version -ne '2.9.8') { throw 'Der vorbereitete Launcher 2.9.8 fehlt.' }
    $taskPublisher = Join-Path $taskRoot 'branding/vserver/publish.py'
    $taskIdentity = Join-Path $env:USERPROFILE '.ssh/badlion-release/badlion_release_ed25519'
    & $taskPython $taskPublisher launcher --public $taskPublic --identity $taskIdentity
    if ($LASTEXITCODE -ne 0) { throw 'Der Launcher-Update-Kanal konnte nicht aktiviert werden.' }
    $taskActive = Invoke-RestMethod -Uri "$taskOrigin/badlion/launcher.json" -TimeoutSec 15
    if ([version]$taskActive.version -lt [version]'2.9.8') { throw 'Der Update-Kanal meldet noch eine ältere Version.' }
}
Write-Host "Cloud-Sync und Cosmetic-Groessen sind aktiv. Launcher im Update-Kanal: $($taskActive.version)."
