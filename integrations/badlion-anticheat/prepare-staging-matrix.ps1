[CmdletBinding()]
param(
    [Parameter(Mandatory)] [string] $OutputDirectory,
    [Parameter(Mandatory)] [string] $ServerFiles,
    [Parameter(Mandatory)] [string] $ProfilesDirectory
)

$ErrorActionPreference = 'Stop'
$out = [IO.Path]::GetFullPath($OutputDirectory)
if (Test-Path -LiteralPath $out) { throw 'Choose a new directory for the isolated BAC staging servers.' }
$paper = Join-Path $ServerFiles 'paper-26.3.jar'
$velocity = Join-Path $ServerFiles 'velocity.jar'
$profiles = @(Get-ChildItem -LiteralPath $ProfilesDirectory -Filter '*.bac' -File)
if ($profiles.Count -ne 7) { throw 'Seven signed BAC profiles are required for the matrix.' }
$pom = Join-Path $PSScriptRoot 'pom.xml'
if (Test-Path -LiteralPath $pom -PathType Leaf) {
    $version = ([xml](Get-Content -Raw -LiteralPath $pom)).project.version
    $paperBac = Join-Path $PSScriptRoot "paper/target/badlion-anticheat-paper-$version.jar"
    $velocityBac = Join-Path $PSScriptRoot "velocity/target/badlion-anticheat-velocity-$version.jar"
} else {
    $distribution = Split-Path -Parent $PSScriptRoot
    $paperFiles = @(Get-ChildItem -LiteralPath (Join-Path $distribution 'plugins/paper') -Filter 'badlion-anticheat-paper-*.jar' -File)
    $velocityFiles = @(Get-ChildItem -LiteralPath (Join-Path $distribution 'plugins/velocity') -Filter 'badlion-anticheat-velocity-*.jar' -File)
    if ($paperFiles.Count -ne 1 -or $velocityFiles.Count -ne 1) { throw 'Expected one Paper plugin and one Velocity plugin in the preview.' }
    $paperBac = $paperFiles[0].FullName
    $velocityBac = $velocityFiles[0].FullName
}
$dependencies = foreach ($name in 'ViaVersion', 'ViaBackwards', 'ViaRewind', 'LuckPerms') {
    Join-Path $ServerFiles "$name.jar"
}
foreach ($file in @($paper, $velocity, $paperBac, $velocityBac) + $dependencies) {
    if (!(Test-Path -LiteralPath $file -PathType Leaf)) { throw "Missing staging dependency $file" }
}

$backendKey = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(32)).ToLowerInvariant()
$proxy = Join-Path $out 'proxy'
$velocityConfig = Join-Path $proxy 'plugins/badlion-anticheat'
$velocityProfiles = Join-Path $velocityConfig 'profiles'
New-Item -ItemType Directory -Path $velocityProfiles -Force | Out-Null
Copy-Item -LiteralPath $velocity -Destination (Join-Path $proxy 'velocity.jar')
Copy-Item -LiteralPath $velocityBac -Destination (Join-Path $proxy 'plugins')
$profiles | Copy-Item -Destination $velocityProfiles
@'
config-version = "2.9"
bind = "127.0.0.1:29443"
motd = "BAC staging"
online-mode = true
force-key-authentication = false
player-info-forwarding-mode = "legacy"
forwarding-secret-file = "forwarding.secret"
enable-player-address-logging = false

[servers]
verification = "127.0.0.1:29444"
bac-game = "127.0.0.1:29445"
bac-second = "127.0.0.1:29446"
try = ["bac-game"]

[forced-hosts]
"localhost" = ["bac-game"]
"127.0.0.1" = ["bac-game"]
'@ | Set-Content -LiteralPath (Join-Path $proxy 'velocity.toml') -Encoding utf8
$metrics = Join-Path $proxy 'plugins/bStats'
New-Item -ItemType Directory -Path $metrics -Force | Out-Null
'enabled: false' | Set-Content -LiteralPath (Join-Path $metrics 'config.txt') -Encoding ascii
@"
enabled=true
require-signed-profiles=true
protected-hosts=127.0.0.1,localhost
protected-servers=bac-game,bac-second
verification-server=verification
enhanced-trust-servers=bac-game,bac-second
runtime-profile-servers=bac-game,bac-second
backend-key=$backendKey
blocklist-url=https://localhost:29447/v1/bac/blocklist
"@ | Set-Content -LiteralPath (Join-Path $velocityConfig 'config.properties') -Encoding utf8

$ports = [ordered]@{ verification = 29444; 'bac-game' = 29445; 'bac-second' = 29446 }
foreach ($name in $ports.Keys) {
    $server = Join-Path $out $name
    $plugins = Join-Path $server 'plugins'
    $bacConfig = Join-Path $plugins 'BadlionAntiCheat'
    New-Item -ItemType Directory -Path $bacConfig -Force | Out-Null
    Copy-Item -LiteralPath $paper -Destination (Join-Path $server 'paper.jar')
    Copy-Item -LiteralPath $dependencies -Destination $plugins
    Copy-Item -LiteralPath $paperBac -Destination $plugins
    @"
server-ip=127.0.0.1
server-port=$($ports[$name])
online-mode=false
enforce-secure-profile=false
view-distance=4
simulation-distance=4
max-players=5
"@ | Set-Content -LiteralPath (Join-Path $server 'server.properties') -Encoding ascii
    @'
settings:
  bungeecord: true
'@ | Set-Content -LiteralPath (Join-Path $server 'spigot.yml') -Encoding utf8
    $paperConfig = Join-Path $server 'config'
    New-Item -ItemType Directory -Path $paperConfig | Out-Null
    @'
proxies:
  bungee-cord:
    online-mode: true
  velocity:
    enabled: false
'@ | Set-Content -LiteralPath (Join-Path $paperConfig 'paper-global.yml') -Encoding utf8
    @"
backend-key: '$backendKey'
luckperms-permission: 'badlion.anticheat.staging'
replay:
  enabled: true
detection:
  enabled: true
"@ | Set-Content -LiteralPath (Join-Path $bacConfig 'config.yml') -Encoding utf8
}

Write-Output "BAC loopback staging files prepared at $out"
Write-Output 'Paper will require Minecraft EULA acceptance before it serves joins.'
