param([switch]$SkipBuild, [string]$PublicDirectory)

$ErrorActionPreference = 'Stop'
$workspace = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../..')).Path
$release = Join-Path $env:LOCALAPPDATA 'BadlionRelease/TitansVServer'
if (-not $PublicDirectory) { $PublicDirectory = Join-Path $release 'public' }
$packager = Join-Path $release 'toolchain/bin/cargo-packager.exe'
$taskPython = Join-Path $workspace 'oneclient-unified/build/titans-ssh/Scripts/python.exe'
$privateKey = Join-Path $release 'keys/launcher.key'
$publicKey = $privateKey + '.pub'
$baseUrl = 'https://169.58.79.130/badlion/'

$env:BADLION_MODS_ENDPOINT = $baseUrl + 'mods.json'
$env:BADLION_MODS_PUBKEY = (Get-Content -LiteralPath (Join-Path $release 'keys/mods-public.txt') -Raw).Trim()
$env:BADLION_UPDATER_ENDPOINT = $baseUrl + 'launcher.json'
$env:BADLION_UPDATER_PUBKEY = (Get-Content -LiteralPath $publicKey -Raw).Trim()
$env:CARGO_PROFILE_RELEASE_LTO = 'false'
$env:CARGO_PROFILE_RELEASE_CODEGEN_UNITS = '16'
$env:CARGO_PROFILE_RELEASE_OPT_LEVEL = '1'
$env:CARGO_PROFILE_RELEASE_DEBUG = '0'

Push-Location $workspace
try {
    if (-not $SkipBuild) {
        cargo +1.97.0 build --locked --release -p oneclient_app --bin badlion_launcher -j 4
        if ($LASTEXITCODE -ne 0) { throw 'Launcher build failed' }
    }
    $buildTarget = if ($env:CARGO_TARGET_DIR) {
        if ([System.IO.Path]::IsPathRooted($env:CARGO_TARGET_DIR)) { $env:CARGO_TARGET_DIR }
        else { Join-Path $workspace $env:CARGO_TARGET_DIR }
    } else { Join-Path $workspace 'target' }
    $binaryDir = (Resolve-Path -LiteralPath (Join-Path $buildTarget 'release')).Path
    $env:BADLION_PACKAGER_INPUT_EXE = Join-Path $binaryDir 'badlion_launcher.exe'
    node -e "const exe=require('node:fs').readFileSync(process.env.BADLION_PACKAGER_INPUT_EXE); for(const variable of ['BADLION_MODS_ENDPOINT','BADLION_MODS_PUBKEY','BADLION_UPDATER_ENDPOINT','BADLION_UPDATER_PUBKEY']) if(!exe.includes(process.env[variable])) throw new Error(variable+' is missing from the compiled launcher');"
    if ($LASTEXITCODE -ne 0) { throw 'Launcher is missing release channel configuration' }
    $installerRoot = Join-Path $release 'installers'
    New-Item -ItemType Directory -Path $installerRoot -Force | Out-Null
    $env:BADLION_PACKAGE_OUTPUT = $installerRoot
    $config = Join-Path $installerRoot 'windows-packager.json'
    $env:BADLION_PACKAGE_CONFIG = $config
    $makeConfig = @'
import json, os, tomllib
from pathlib import Path

root = Path.cwd()
app = root / "packages" / "oneclient_app"
version = tomllib.loads((root / "Cargo.toml").read_text(encoding="utf-8"))["workspace"]["package"]["version"]
meta = tomllib.loads((app / "Cargo.toml").read_text(encoding="utf-8"))["package"]["metadata"]["packager"]
config = {name: meta[name] for name in ("product-name", "identifier", "publisher", "copyright", "category", "nsis", "windows")}
config.update(name="oneclient_app", version=version, formats=["nsis"], binaries=meta["binaries"],
              icons=[str(app / "icons" / "icon.ico")],
              outDir=os.environ["BADLION_PACKAGE_OUTPUT"],
              binariesDir=str(Path(os.environ["BADLION_PACKAGER_INPUT_EXE"]).parent),
              licenseFile=str(root / "LICENSE"),
              resources=[{"src": str(root / "ATTRIBUTION.md"), "target": "ATTRIBUTION.md"}])
Path(os.environ["BADLION_PACKAGE_CONFIG"]).write_text(json.dumps(config), encoding="utf-8")
print(version)
'@
    $version = ($makeConfig | & $taskPython - | Select-Object -Last 1)
    if ($LASTEXITCODE -ne 0 -or -not $version) { throw 'Windows packager config generation failed' }
    & $packager packager --config $config --formats nsis --binaries-dir $binaryDir --private-key $privateKey --password ''
    if ($LASTEXITCODE -ne 0) { throw 'NSIS packaging or signing failed' }
    $installerPattern = '*_' + $version + '_*-setup.exe'
    $installer = Get-ChildItem -LiteralPath $installerRoot -File -Filter $installerPattern | Select-Object -First 1
    if (-not $installer) { throw 'Signed Windows installer not found' }
    node oneclient-unified/tools/badlion-update.mjs launcher $version $installer.FullName $baseUrl $PublicDirectory
    if ($LASTEXITCODE -ne 0) { throw 'Windows release manifest generation failed' }
    $installer.FullName
}
finally {
    Pop-Location
}
