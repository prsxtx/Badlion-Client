[CmdletBinding()]
param([string]$KitVersion = '10.0.28000.0', [switch]$Package)

$ErrorActionPreference = 'Stop'
if ($KitVersion -notmatch '^10\.0\.\d+\.\d+$') { throw 'Enter an installed WDK version.' }
$kits = Join-Path ${env:ProgramFiles(x86)} 'Windows Kits/10'
$headers = Join-Path $kits "Include/$KitVersion"
$libraries = Join-Path $kits "Lib/$KitVersion/km/x64"
$vswhere = Join-Path ${env:ProgramFiles(x86)} 'Microsoft Visual Studio/Installer/vswhere.exe'
$studio = & $vswhere -latest -products '*' -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath
if (!$studio) { throw 'Visual Studio with x64 C++ tools is required.' }
$msvc = Get-ChildItem -LiteralPath (Join-Path $studio 'VC/Tools/MSVC') -Directory | Sort-Object { [version]$_.Name } -Descending | Select-Object -First 1
if (!$msvc -or !(Test-Path -LiteralPath (Join-Path $headers 'km/ntddk.h'))) { throw 'The x64 MSVC tools and WDK headers are required.' }
$tools = Join-Path $msvc.FullName 'bin/Hostx64/x64'
$output = Join-Path $PSScriptRoot 'build/x64'
[void][IO.Directory]::CreateDirectory($output)
$object = Join-Path $output 'bac_monitor.obj'
$driver = Join-Path $output 'BadlionBacMonitor.sys'

& (Join-Path $tools 'cl.exe') /nologo /c /kernel /GS /O2 /W4 /WX /Zl /D_AMD64_ /DAMD64 /DNTDDI_VERSION=0x0A000008 `
    "/I$(Join-Path $headers 'km')" "/I$(Join-Path $headers 'shared')" "/I$(Join-Path $headers 'ucrt')" "/I$(Join-Path $msvc.FullName 'include')" `
    "/Fo$object" (Join-Path $PSScriptRoot 'bac_monitor.c')
if ($LASTEXITCODE -ne 0) { throw 'Kernel compilation failed.' }

& (Join-Path $tools 'link.exe') /nologo /WX /NODEFAULTLIB /DRIVER /KERNEL /SUBSYSTEM:NATIVE,10.00 /MACHINE:X64 `
    /ENTRY:GsDriverEntry /DYNAMICBASE /NXCOMPAT /INTEGRITYCHECK "/OUT:$driver" $object `
    (Join-Path $libraries 'ntoskrnl.lib') (Join-Path $libraries 'wdmsec.lib') (Join-Path $libraries 'BufferOverflowK.lib')
if ($LASTEXITCODE -ne 0) { throw 'Kernel linking failed.' }

if ($Package) {
    $catalogTool = Join-Path $kits "bin/$KitVersion/x86/Inf2Cat.exe"
    if (!(Test-Path -LiteralPath $catalogTool)) { throw 'Inf2Cat is required to create the driver catalog.' }
    $packageFolder = Join-Path $output 'package'
    [void][IO.Directory]::CreateDirectory($packageFolder)
    Copy-Item -LiteralPath $driver, (Join-Path $PSScriptRoot 'BadlionBacMonitor.inf') -Destination $packageFolder
    & $catalogTool "/driver:$packageFolder" '/os:10_VB_X64,10_CO_X64,10_NI_X64,10_GE_X64' '/pageHashes:BadlionBacMonitor.sys'
    if ($LASTEXITCODE -ne 0) { throw 'Driver package validation failed.' }
}

Get-FileHash -LiteralPath $driver -Algorithm SHA256
