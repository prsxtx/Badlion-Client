[CmdletBinding()]
param(
    [string]$SourcePath = (Join-Path $env:USERPROFILE 'Downloads\sativa v10.jar'),
    [string]$GameDirectory = (Join-Path $env:APPDATA 'Badlion Client\Badlion\.minecraft'),
    [switch]$CheckOnly
)
$ErrorActionPreference = 'Stop'
$expected = '3b668a283f05cacc67af40f3a2de22a234459fc03ac7a59eafad1db99766ef20'
$source = Get-Item -LiteralPath $SourcePath
if ($source.Length -ne 951771 -or (Get-FileHash -LiteralPath $source.FullName -Algorithm SHA256).Hash.ToLowerInvariant() -ne $expected) {
    throw 'This file is not the reviewed Sativa v10 build.'
}
$game = Get-Item -LiteralPath $GameDirectory
if (-not $game.PSIsContainer) { throw 'The Minecraft directory does not exist.' }
$directory = Join-Path $game.FullName '.badlion\admin-mods\1.8.9'
$destination = Join-Path $directory 'sativa-v10.jar'
if ($CheckOnly) {
    Write-Output "Verified Sativa v10. Destination: $destination"
    Write-Output 'Activation requires client 0.1.24 and a live, verified Minecraft admin account.'
    return
}
New-Item -ItemType Directory -Path $directory -Force | Out-Null
$temporary = Join-Path $directory ('sativa-v10.' + [Guid]::NewGuid().ToString('N') + '.pending')
try {
    Copy-Item -LiteralPath $source.FullName -Destination $temporary
    if ((Get-FileHash -LiteralPath $temporary -Algorithm SHA256).Hash.ToLowerInvariant() -ne $expected) { throw 'The copied addon failed verification.' }
    Move-Item -LiteralPath $temporary -Destination $destination -Force
} finally {
    if (Test-Path -LiteralPath $temporary) { Remove-Item -LiteralPath $temporary -Force }
}
Write-Output "Installed verified Sativa v10: $destination"
Write-Output 'Start Badlion 1.8.9 with a verified admin account. Default menu key: Right Control.'
