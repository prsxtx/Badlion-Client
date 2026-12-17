$ErrorActionPreference = 'Stop'
$rpcPython = Join-Path $PSScriptRoot '../../../../oneclient-unified/build/titans-ssh/Scripts/python.exe'
& $rpcPython (Join-Path $PSScriptRoot 'deploy.py')
if ($LASTEXITCODE -ne 0) { throw 'The Badlion chat service update did not complete.' }
