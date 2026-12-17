[CmdletBinding()]
param([switch]$PrepareGuest)

$ErrorActionPreference = 'Stop'
$computer = Get-CimInstance Win32_ComputerSystem
if ("$($computer.Manufacturer) $($computer.Model)" -notmatch 'QEMU|VirtualBox|VMware|Virtual Machine') {
    throw 'Run this harness inside a disposable Windows test guest.'
}
$principal = [Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()
if (!$principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) { throw 'The guest test requires an administrator console.' }

if ($PrepareGuest) {
    & bcdedit.exe /set testsigning on
    if ($LASTEXITCODE -ne 0) { throw 'Could not enable test-signing in the guest.' }
    Restart-Computer -Force
    exit
}

$certificate = Join-Path $PSScriptRoot 'BAC-VM-Test.cer'
$driverDirectory = Join-Path $PSScriptRoot 'driver'
$driver = Join-Path $driverDirectory 'BadlionBacMonitor.sys'
$probe = Join-Path $PSScriptRoot 'bac-vm-probe.exe'
$name = 'BadlionBacMonitor'
if (Get-Service -Name $name -ErrorAction SilentlyContinue) { throw 'The test guest already has a BAC service.' }
foreach ($store in 'Root', 'TrustedPublisher') {
    & certutil.exe -f -addstore $store $certificate | Out-Host
    if ($LASTEXITCODE -ne 0) { throw 'Failed to trust the disposable guest certificate.' }
}

$signed = Get-AuthenticodeSignature -LiteralPath $driver
if ($signed.Status -ne 'Valid' -or $signed.SignerCertificate.Subject -ne 'CN=Badlion BAC Isolated VM Test') {
    throw 'The staged test driver failed guest signature verification.'
}

$report = [ordered]@{
    os = (Get-CimInstance Win32_OperatingSystem).Caption
    architecture = $env:PROCESSOR_ARCHITECTURE
    model = "$($computer.Manufacturer) $($computer.Model)"
    driverSha256 = (Get-FileHash -LiteralPath $driver -Algorithm SHA256).Hash.ToLowerInvariant()
    loadPassed = $false
    probePassed = $false
    unloadPassed = $false
    probeOutput = ''
}

try {
    & sc.exe create $name type= kernel start= demand binPath= $driver | Out-Host
    if ($LASTEXITCODE -ne 0) { throw 'Could not register the test driver.' }
    & sc.exe start $name | Out-Host
    if ($LASTEXITCODE -ne 0) { throw 'Could not load the test driver.' }
    $report.loadPassed = $true
    $report.probeOutput = [string]::Join("`n", @(& $probe))
    $report.probePassed = $LASTEXITCODE -eq 0
} finally {
    if ($report.loadPassed) {
        & sc.exe stop $name | Out-Host
        $report.unloadPassed = $LASTEXITCODE -eq 0
    }
    if (Get-Service -Name $name -ErrorAction SilentlyContinue) { & sc.exe delete $name | Out-Host }
    $report | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $PSScriptRoot 'guest-test.json') -Encoding utf8
}

$report | ConvertTo-Json
if (!$report.loadPassed -or !$report.probePassed -or !$report.unloadPassed) { exit 1 }
