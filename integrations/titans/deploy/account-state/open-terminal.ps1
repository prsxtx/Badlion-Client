param([Parameter(Mandatory=$true)][string]$StatusDirectory)
$ErrorActionPreference = 'Stop'
$Host.UI.RawUI.WindowTitle = 'Badlion / Titans - einmalige verdeckte Server-Anmeldung'
$taskRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../../../..'))
$taskPython = Join-Path $taskRoot 'oneclient-unified/build/titans-ssh/Scripts/python.exe'
$taskArchive = Join-Path $PSScriptRoot 'titans-account-state-20261110.tar.gz'
& $taskPython (Join-Path $PSScriptRoot 'ssh_once.py') --archive $taskArchive --status-dir $StatusDirectory
Write-Host ''
Write-Host 'Der Ablauf ist beendet. Das Passwort wurde nicht gespeichert.'
Read-Host 'Enter zum Schliessen'
