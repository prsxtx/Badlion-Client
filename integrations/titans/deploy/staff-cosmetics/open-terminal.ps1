$ErrorActionPreference = 'Stop'
$staffPython = Join-Path $PSScriptRoot '../../../../oneclient-unified/build/titans-ssh/Scripts/python.exe'
& $staffPython (Join-Path $PSScriptRoot 'deploy.py')
if ($LASTEXITCODE -ne 0) { throw 'Das Server-Update fuer die private Cape-/Schildsammlung ist fehlgeschlagen.' }
