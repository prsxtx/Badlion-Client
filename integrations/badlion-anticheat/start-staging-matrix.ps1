[CmdletBinding()]
param(
    [Parameter(Mandatory)] [string] $Directory,
    [string] $JavaHome = $env:JAVA_HOME,
    [switch] $ProxyOnly
)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path -LiteralPath $Directory).Path
$java = Join-Path $JavaHome 'bin/java.exe'
$keytool = Join-Path $JavaHome 'bin/keytool.exe'
$backends = 'verification', 'bac-game', 'bac-second'
if (!$ProxyOnly) {
    foreach ($name in $backends) {
        $eula = Join-Path $root "$name/eula.txt"
        if (!(Test-Path -LiteralPath $eula -PathType Leaf) -or
            !(Select-String -Quiet -LiteralPath $eula -Pattern '^eula=true\s*$')) {
            throw "Paper at $name requires the operator's Minecraft EULA acceptance."
        }
    }
}

$ports = if ($ProxyOnly) { 29443, 29447 } else { 29443..29447 }
if (Get-NetTCPConnection -State Listen -LocalPort $ports -ErrorAction SilentlyContinue) {
    throw 'One or more BAC staging ports are already in use.'
}

$tls = Join-Path $root 'loopback-tls'
New-Item -ItemType Directory -Force -Path $tls | Out-Null
$key = Join-Path $tls 'key.p12'
$certificate = Join-Path $tls 'localhost.crt'
$trust = Join-Path $tls 'proxy-trust'
$passwordPath = Join-Path $tls 'local-test-password.txt'
if (!(Test-Path -LiteralPath $trust)) {
    if (!(Test-Path -LiteralPath $passwordPath)) {
        $secret = [Convert]::ToHexString([Security.Cryptography.RandomNumberGenerator]::GetBytes(24))
        Set-Content -LiteralPath $passwordPath -Value $secret -Encoding ascii
    }
    if (!(Test-Path -LiteralPath $key)) {
        $generate = @('-genkeypair','-alias','bac-staging','-keyalg','RSA','-keysize','2048','-validity','30',
            '-dname','CN=localhost','-ext','SAN=DNS:localhost,IP:127.0.0.1','-storetype','PKCS12',
            '-keystore',$key,'-storepass:file',$passwordPath)
        & $keytool @generate
        if ($LASTEXITCODE -ne 0) { throw 'Could not make a local BAC staging certificate.' }
    }
    & $keytool -exportcert -alias bac-staging -keystore $key -storepass:file $passwordPath -file $certificate
    if ($LASTEXITCODE -ne 0) { throw 'Could not export the local BAC staging certificate.' }
    $stagedTrust = "$trust.partial"
    Copy-Item -LiteralPath (Join-Path $JavaHome 'lib/security/cacerts') -Destination $stagedTrust -Force
    & $keytool -importcert -noprompt -alias bac-staging -file $certificate -keystore $stagedTrust -storepass changeit
    if ($LASTEXITCODE -ne 0) { throw 'Could not add the certificate to the proxy staging truststore.' }
    Move-Item -LiteralPath $stagedTrust -Destination $trust
}

function Start-LocalJava {
    param([string] $Name, [string] $WorkingDirectory, [string[]] $JavaArguments)
    if ($JavaArguments -match '"') { throw 'Unsupported quote in Java argument.' }
    $commandLine = ($JavaArguments | ForEach-Object { if ($_ -match '\s') { '"' + $_ + '"' } else { $_ } }) -join ' '
    $arguments = @{
        FilePath = $java
        ArgumentList = $commandLine
        WorkingDirectory = $WorkingDirectory
        WindowStyle = 'Hidden'
        RedirectStandardOutput = (Join-Path $root "$Name.log")
        RedirectStandardError = (Join-Path $root "$Name.stderr.log")
        PassThru = $true
    }
    $process = Start-Process @arguments
    [pscustomobject]@{ service = $Name; pid = $process.Id }
}

$services = @(
    Start-LocalJava -Name 'blocklist' -WorkingDirectory $tls -JavaArguments @(
        (Join-Path $PSScriptRoot 'staging-loopback-blocklist.java'), $key, $passwordPath)
    if (!$ProxyOnly) {
        foreach ($name in $backends) {
            $argsForPaper = @('-Xms512m','-Xmx1536m','-jar','paper.jar','--nogui')
            Start-LocalJava -Name $name -WorkingDirectory (Join-Path $root $name) -JavaArguments $argsForPaper
        }
    }
    $argsForProxy = @('-Xmx512m',"-Djavax.net.ssl.trustStore=$trust",'-Djavax.net.ssl.trustStorePassword=changeit','-jar','velocity.jar')
    Start-LocalJava -Name 'proxy' -WorkingDirectory (Join-Path $root 'proxy') -JavaArguments $argsForProxy
)
$services | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $root 'processes.json') -Encoding utf8
$services
