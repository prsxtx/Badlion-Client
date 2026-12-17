$ErrorActionPreference = 'Stop'
& 'C:\Users\TX\Desktop\OneLauncher-main\oneclient-unified\build\titans-ssh\Scripts\python.exe' (Join-Path $PSScriptRoot 'deploy.py')
if ($LASTEXITCODE -ne 0) { throw 'Das Update der Hat-Positionen ist fehlgeschlagen.' }
