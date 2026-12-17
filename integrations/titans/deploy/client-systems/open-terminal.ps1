$ErrorActionPreference = 'Stop'
$workspace = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../../../..')).Path
$python = Join-Path $workspace 'oneclient-unified/build/titans-ssh/Scripts/python.exe'
if (-not (Test-Path -LiteralPath $python)) { $python = Join-Path $env:LOCALAPPDATA 'Programs/Python/Python312/python.exe' }
& $python (Join-Path $PSScriptRoot 'connect.py')
if ($LASTEXITCODE -ne 0) { throw 'Die Dienstverbindung wurde beendet. Details stehen in connection-error.json.' }
