[CmdletBinding()]
param(
    [string] $ProfilesDirectory,
    [switch] $CheckLauncher,
    [switch] $RunBenchmark
)

$ErrorActionPreference = 'Stop'
$repository = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$pom = Join-Path $PSScriptRoot 'pom.xml'
$mavenOptions = @('-o', '-f', $pom)
if ($ProfilesDirectory) {
    $resolvedProfiles = (Resolve-Path -LiteralPath $ProfilesDirectory).Path
    $mavenOptions += "-Dbac.testProfiles=$resolvedProfiles"
}

function Invoke-BacVerificationCommand {
    param([string] $Program, [string[]] $Arguments)
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "BAC verification command '$Program' failed with exit code $LASTEXITCODE."
    }
}

Push-Location -LiteralPath $repository
try {
    Invoke-BacVerificationCommand -Program 'mvn.cmd' -Arguments ($mavenOptions + @('clean', 'package'))
    $version = ([xml](Get-Content -Raw -LiteralPath $pom)).project.version
    foreach ($module in 'shared', 'velocity', 'paper', 'spigot') {
        Get-FileHash -LiteralPath (Join-Path $PSScriptRoot "$module/target/badlion-anticheat-$module-$version.jar")
    }
    $service = 'integrations/titans/src/service/cosmetics'
    $serviceTests = (Get-ChildItem -LiteralPath "$service/test" -Filter '*.test.mjs' -File).FullName
    Invoke-BacVerificationCommand -Program 'node.exe' -Arguments (@('--test') + $serviceTests)
    Invoke-BacVerificationCommand -Program 'node.exe' -Arguments @(
        '--test', 'integrations/badlion-anticheat/paper/src/test/replay-viewer.test.mjs'
    )
    if ($CheckLauncher) {
        Invoke-BacVerificationCommand -Program 'cargo.exe' -Arguments @('check', '--offline', '-p', 'oneclient_app')
    }
    if ($RunBenchmark) {
        Invoke-BacVerificationCommand -Program 'node.exe' -Arguments @("$service/test/bac-blocklist-benchmark.mjs")
    }
} finally {
    Pop-Location
}
