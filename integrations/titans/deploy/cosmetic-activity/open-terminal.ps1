$ErrorActionPreference = 'Stop'
$activityPython = Join-Path $PSScriptRoot '../../../../oneclient-unified/build/titans-ssh/Scripts/python.exe'
& $activityPython (Join-Path $PSScriptRoot 'deploy.py')
if ($LASTEXITCODE -ne 0) { throw 'Das Badlion-Update fuer Emote-Ereignisse ist fehlgeschlagen.' }
