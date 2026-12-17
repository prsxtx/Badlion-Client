param(
    [Parameter(Mandatory=$true)][string]$StatusDirectory
)

$ErrorActionPreference = 'Stop'
$Host.UI.RawUI.WindowTitle = 'Badlion Updatekanal - AKTIVE Server-Anmeldung'
$workspace = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../..')).Path
$taskPython = Join-Path $workspace 'oneclient-unified/build/titans-ssh/Scripts/python.exe'
$release = Join-Path $env:LOCALAPPDATA 'BadlionRelease/TitansVServer'
$identity = Join-Path $env:USERPROFILE '.ssh/badlion-release/badlion_release_ed25519'

$arguments = @(
    (Join-Path $PSScriptRoot 'bootstrap.py'),
    '--status-dir', $StatusDirectory,
    '--public', (Join-Path $release 'public'),
    '--identity', $identity
)
& $taskPython @arguments
exit $LASTEXITCODE
