$ErrorActionPreference = 'Stop'
$capePython = Join-Path $PSScriptRoot '../../../../oneclient-unified/build/titans-ssh/Scripts/python.exe'
& $capePython (Join-Path $PSScriptRoot 'deploy.py')
if ($LASTEXITCODE -ne 0) { throw 'Das Update des Cape-Katalogs ist fehlgeschlagen.' }
