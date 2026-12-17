"""Package corresponding source/build inputs without caches, profiles or credentials."""
import argparse
import hashlib
import json
import os
import tomllib
from pathlib import Path
import zipfile

ROOT=Path(__file__).resolve().parents[2]
EXCLUDED={'.git','.gradle','.kotlin','.idea','node_modules','build','dist','target','run','logs','screenshots','worlds','saves','private','keys','profiles','.deleted'}
SUFFIXES={'.kt','.java','.kts','.gradle','.toml','.properties','.md','.txt','.json','.yaml','.yml','.xml','.cfg','.json5','.png','.jpg','.jpeg','.webp','.gif','.svg','.ttf','.otf','.frag','.vert','.glsl','.fsh','.vsh','.params','.jsonc','.accesswidener','.mixins','.bat','.ps1','.sh','.mjs','.js','.py','.html','.css','.csv','.mcmeta','.fbs','.h','.cpp','.rs','.lock','.sql','.ico','.icns','.tiff','.plist','.template'}

def main(output, version):
    assert version in {"0.1.48", "0.1.49", "0.1.50", "0.1.51", "0.1.52", "0.1.53", "0.1.54", "0.1.55", "0.1.56"}
    roots=[ROOT/'oneclient-unified/modules/PolyPlus',ROOT/'oneclient-unified/modules/OneConfig',ROOT/'oneclient-unified/modules/PolySprint',
        ROOT/'oneclient-unified/runtime',ROOT/'oneclient-unified/gradle',ROOT/'oneclient-unified/tools',
        ROOT/'oneclient-unified/config',ROOT/'oneclient-unified/test',ROOT/'integrations/liquidbounce/upstream-0.43.0',ROOT/'integrations/liquidbounce/minecraft-agent']
    if version == '0.1.56': roots += [ROOT/'packages',ROOT/'.cargo',ROOT/'.sqlx',
        ROOT/'integrations/badlion-anticheat/shared',ROOT/'integrations/titans/src/main/resources',
        ROOT/'integrations/titans/src/gametest/resources',ROOT/'integrations/titans/protocol',ROOT/'branding/vserver']
    selected={}
    for source in roots:
        paths=[]
        for directory,children,names in os.walk(source):
            children[:]=[name for name in children if name not in EXCLUDED]
            paths.extend(Path(directory)/name for name in names)
        for path in paths:
            if not path.is_file() or any(part in EXCLUDED for part in path.relative_to(source).parts):continue
            if path.name.startswith('.env') or path.suffix in {'.pem','.key','.p12','.jks'}:continue
            if path.suffix not in SUFFIXES and path.name not in {'LICENSE','COPYING','NOTICE','gradlew','gradle-wrapper.jar','.gitignore','.gitmodules'} and 'resources' not in path.relative_to(source).parts and source.name!='resources':continue
            if path.suffix=='.jar' and path.name!='gradle-wrapper.jar':continue
            selected[path.relative_to(ROOT).as_posix()]=path
    for name in ['package.json','package-lock.json','README.md']:
        path=ROOT/'oneclient-unified'/name;selected[path.relative_to(ROOT).as_posix()]=path
    if version == '0.1.56':
        for name in ['Cargo.toml','Cargo.lock','rust-toolchain.toml','LICENSE','ATTRIBUTION.md','README.md','branding/vserver/build-launcher.ps1',
                     'integrations/titans/LICENSE-Titans','integrations/titans/src/service/cosmetics/catalog.json']:
            path=ROOT/name
            if path.exists():selected[name]=path
    # Rebuild tools used for the reviewed flattened delta, never personal runtime profiles.
    for name in ['build-admin-tools-prototype.py','prepare-scaffold-geometry.py','check-combat-models.py','build-admin-visuals.py','generate-visual-gpu-resources.py']:
        path=ROOT/'oneclient-unified/build/inspection'/name;selected[path.relative_to(ROOT).as_posix()]=path
    if version=='0.1.56':
        path=ROOT/'oneclient-unified/build/inspection/esp_sftp_delta.py';selected[path.relative_to(ROOT).as_posix()]=path
    if version in {'0.1.51', '0.1.52', '0.1.53', '0.1.54'}:
        for name in ['AdminVisualProbe.java','MovementProbe.java','AdminMenuProbe.java','JumpDelayProbe.java','AdminToolsProbe.java','run-admin-visuals.mjs']:
            path=ROOT/'oneclient-unified/build/inspection'/name
            selected[path.relative_to(ROOT).as_posix()]=path
        path=ROOT/'oneclient-unified/build/admin-tools-port/TabPerformanceProbe.java'
        selected[path.relative_to(ROOT).as_posix()]=path
    if version in {'0.1.53', '0.1.54'}:
        path=ROOT/'oneclient-unified/build/inspection/CapeEquipUiProbe.java'
        selected[path.relative_to(ROOT).as_posix()]=path
    if version == '0.1.54':
        path=ROOT/'oneclient-unified/build/inspection/ResourcePackSearchProbe.java'
        selected[path.relative_to(ROOT).as_posix()]=path
    manifest=[]
    output.parent.mkdir(parents=True,exist_ok=True)
    with zipfile.ZipFile(output,'w',zipfile.ZIP_DEFLATED,compresslevel=6) as archive:
        for name,path in sorted(selected.items()):
            data=path.read_bytes();archive.writestr(name,data)
            manifest.append({'path':name,'size':len(data),'sha256':hashlib.sha256(data).hexdigest()})
        source_manifest={'clientVersion':version,'liquidBounce':'0.43.0',
            'agentCommit':'0abf69ac35157f33348310326017f4e3fea6b95f','files':manifest}
        if version=='0.1.56':source_manifest['launcherVersion']=tomllib.loads((ROOT/'Cargo.toml').read_text(encoding='utf-8-sig'))['workspace']['package']['version']
        archive.writestr('SOURCE-MANIFEST.json',json.dumps(source_manifest,indent=2)+'\n')
        if version == '0.1.50':
            baseline=json.loads((ROOT/'docs/titans-port/artifacts-latest.json').read_text())
            assert baseline['buildVersion']=='0.1.49'
            pinned={'buildVersion':'0.1.49','versions':[]}
            for row in baseline['versions']:
                name=Path(row['artifact']).name
                pinned['versions'].append({'minecraft':row['minecraft'],'loader':row['loader'],
                    'sha256':row['sha256'],'artifact':'baseline/'+name,
                    'url':'https://169.58.79.130/badlion/files/'+row['sha256']+'/'+name})
            archive.writestr('BASELINE-ARTIFACTS-0.1.49.json',json.dumps(pinned,indent=2)+'\n')
            archive.writestr('BUILDING-ESP-HOTFIX.md','''# Client 0.1.50 reconstruction

Use the prerequisites and native source-build commands in BUILDING.md. The
0.1.50 delta is built on the verified 0.1.49 artifacts, pinned with immutable
download URLs and SHA-256 in BASELINE-ARTIFACTS-0.1.49.json. Download each file
to its listed baseline/ path and verify its checksum.

From the extracted archive root, build all seven PolyPlus variants with
`node oneclient-unified/tools/build.mjs --module=PolyPlus`. Then run
`python oneclient-unified/tools/build-esp-hotfix.py --baseline BASELINE-ARTIFACTS-0.1.49.json`.
This replaces NativeVisualRenderer.class, legacy VisualGl.class and version/source metadata,
while preserving all unrelated compressed ZIP records from 0.1.49.

The renderer restores a balanced OpenGL state scope after resource setup and
after each offscreen model/composite pair. Legacy fullscreen passes also disable
alpha testing so zero-alpha distance-field pixels survive. The crowded legacy GPU regression
fixture and guard are included under oneclient-unified/test/fixtures/esp-render-state.
Signing keys, credentials, personal runtime profiles and worlds are excluded.
''')
        if version == '0.1.54':
            baseline=json.loads((ROOT/'docs/titans-port/artifacts-latest.json').read_text());assert baseline['buildVersion']=='0.1.53'
            archive.writestr('BASELINE-ARTIFACTS-0.1.53.json',json.dumps(baseline,indent=2)+'\n')
            archive.writestr('BUILDING-PACK-SEARCH.md','''# Client 0.1.54 resource pack search

Build PolyPlus with tools/build.mjs --module=PolyPlus. The builder
tools/build-resourcepack-search.py adds the search only on 1.8.9 and 1.21.1.
It uses the verified 0.1.53 baseline pinned in BASELINE-ARTIFACTS-0.1.53.json.
Modern versions already include native search and retain their 0.1.53 JARs.
Update local baseline paths in docs/titans-port/artifacts-latest.json to the
verified content-addressed downloads before rebuilding the two deltas.
The seven-version native menu fixture checks search, clearing and selection.
1.8.9 also tests the existing Packed Packs replacement and the vanilla fallback.
Source, resource and native rendering entries unrelated to search are retained.
Signing keys, personal profiles, authentication data and worlds are excluded.
''')
        if version == '0.1.55':
            baseline=json.loads((ROOT/'docs/titans-port/artifacts-latest.json').read_text(encoding='utf-8-sig'))
            assert baseline['buildVersion']=='0.1.54'
            archive.writestr('BASELINE-ARTIFACTS-0.1.54.json',json.dumps(baseline,indent=2)+'\n')
            archive.writestr('BUILDING-COSMETICS-SCROLLBAR.md','''# Client 0.1.55: cosmetic selection scrollbar

This document supersedes the older baseline/delta examples in BUILDING.md.
Build the runtime and all seven PolyPlus variants with the normal source-build
commands. tools/build-cosmetics-scrollbar.py applies the native source-built
TitansCosmeticGridKt classes to the verified 0.1.54 baseline. Resolve its local
artifact paths using BASELINE-ARTIFACTS-0.1.54.json and verify their SHA-256 values.
The immutable download URL is /badlion/files/<sha256>/<artifact filename> on
the existing release host. Set the builder output directory for your environment.

The scrollbar uses Compose's LazyListState adapter, a separate gutter, a minimum
thumb size and the active OneConfig theme. It remains hidden for lists that fit.
The native pointer fixture under test/fixtures/cosmetics-scrollbar verifies drag,
track clicks, empty search and restoring search in Minecraft 26.2. The runner uses
the preserved local offline world and test dependencies; it does not contain
personal game worlds or authenticated profiles. All seven source variants compile.
''')
        if version == '0.1.53':
            baseline=json.loads((ROOT/'docs/titans-port/artifacts-latest.json').read_text());assert baseline['buildVersion']=='0.1.52'
            archive.writestr('BASELINE-ARTIFACTS-0.1.52.json',json.dumps(baseline,indent=2)+'\n')
            archive.writestr('BUILDING-VISUAL-OVERHEAD.md','''# Client 0.1.53

Build all PolyPlus variants using tools/build.mjs --module=PolyPlus, then run
tools/build-visual-overhead.py with verified 0.1.52 baseline artifacts. Update
the local paths in docs/titans-port/artifacts-latest.json to the downloaded
content-addressed files pinned in BASELINE-ARTIFACTS-0.1.52.json.
The delta changes only the visual renderer classes and version/source metadata.
Native fixtures cover ESP/Chams styles, crowded rendering and GL state safety.
The asynchronous GPU/CPU benchmark accepts --visual-targets=64 and
--visual-distance to test distance colors as well as identical colors.
Signing keys, personal profiles, credentials and worlds are excluded.
''')
        if version == '0.1.52':
            baseline=json.loads((ROOT/'docs/titans-port/artifacts-latest.json').read_text());assert baseline['buildVersion']=='0.1.51'
            archive.writestr('BASELINE-ARTIFACTS-0.1.51.json',json.dumps(baseline,indent=2)+'\n')
            archive.writestr('BUILDING-ADMIN-MENU.md','''# Client 0.1.52

Build PolyPlus and PolySprint for all seven versions with tools/build.mjs.
Then run tools/build-admin-module-menu.py against the verified 0.1.51 baseline
JARs pinned in BASELINE-ARTIFACTS-0.1.51.json. The builder replaces only the
reviewed menu, binding, config and jump-hook classes, retaining rendering,
cosmetic assets and unrelated compressed entries from 0.1.51.
Build reports are produced by tools/build.mjs. The offline AdminMenuProbe and
JumpDelayProbe fixtures exercise the module registry, authority and native
cooldown behavior. See tools/run-admin-module-menu-checks.mjs for the matrix.
Signing keys, personal profiles, worlds and authentication data are excluded.
''')
        if version == '0.1.51':
            baseline=json.loads((ROOT/'docs/titans-port/artifacts-latest.json').read_text());assert baseline['buildVersion']=='0.1.50'
            archive.writestr('BASELINE-ARTIFACTS-0.1.50.json',json.dumps(baseline,indent=2)+'\n')
            archive.writestr('BUILDING-PERFORMANCE.md','''# Client 0.1.51

Build PolyPlus for all versions and PolySprint for 1.8.9 with tools/build.mjs.
Run tools/build-runtime.mjs once to populate its compiler dependency metadata.
Then tools/build-visual-performance.py replaces only the reviewed renderer,
cosmetic-layer, texture upload and legacy movement classes plus metadata on 0.1.50.
The builder also compiles the two reviewed runtime image decoder classes with
JDK 25, the baseline client and the Gson path in build/runtime/classpath.json.
The baseline hashes are pinned in BASELINE-ARTIFACTS-0.1.50.json. Its artifact
file names and hashes identify the public files under
https://169.58.79.130/badlion/files/<sha256>/<filename>.
Local baseline metadata paths must point to those downloaded and verified JARs.
The source-build reports are produced by tools/build.mjs. This archive also
contains the native state guard, asynchronous GPU/CPU benchmark and movement
regressions under oneclient-unified/test/fixtures and build tools under tools/.
No release signing key is needed to build a local candidate.
''')
        if version == '0.1.56':
            baseline=json.loads((ROOT/'docs/titans-port/artifacts-latest.json').read_text(encoding='utf-8-sig'))
            assert baseline['buildVersion']=='0.1.55'
            pinned={'buildVersion':'0.1.55','versions':[]}
            for row in baseline['versions']:
                name=Path(row['artifact']).name
                pinned['versions'].append({'minecraft':row['minecraft'],'loader':row['loader'],'artifact':'baseline/'+name,'sha256':row['sha256'],
                    'url':'https://169.58.79.130/badlion/files/'+row['sha256']+'/'+name})
            archive.writestr('BASELINE-ARTIFACTS-0.1.55.json',json.dumps(pinned,indent=2)+'\n')
            archive.writestr('BUILDING.md','''# Client 0.1.56 and corresponding launcher sources

This document supersedes BUILDING-LEGACY.md. The source manifest records all
included Java/Kotlin/Rust sources, resources, build scripts and pinned inputs.
Personal profiles, test stores, caches, worlds, private photos and signing keys
are excluded. Original licenses and notices remain in their source trees.

Install JDK 25, Node.js/npm, Python 3 and the Rust toolchain pinned by
rust-toolchain.toml. See the legacy guide for Minecraft Agent/native prerequisites.
From oneclient-unified, run npm ci, node tools/build-runtime.mjs, then
node tools/build.mjs --module=PolyPlus and --module=PolySprint for all versions.
Download the seven immutable baseline JARs in BASELINE-ARTIFACTS-0.1.55.json to
their listed baseline/ paths and verify each SHA-256. From the archive root run:

    python oneclient-unified/tools/build-expansion-candidate.py --minecraft 26.2 --version 0.1.56 --baseline BASELINE-ARTIFACTS-0.1.55.json --output output --report output/artifacts.json

Repeat for all seven Minecraft versions. The builder replaces owned native
PolyPlus/PolySprint classes, reviewed mixin metadata, shared runtime classes and
generated model LOD resources, retaining unrelated raw ZIP records. Before the
runtime build, generate the LOD resources with tools/generate-model-lods.py and
the included CC0 model inputs. The runtime build also runs this generation step.
No signing key is needed for local artifacts.

The launcher is built from the archive root with cargo build --locked --release
-p oneclient_app --bin badlion_launcher. Its pinned Cargo.lock includes dependency
source identifiers. Optional release endpoint/public-key environment variables
are required for a configured public update channel; private signing keys are
used only when publishing signed installers or catalogs. CARGO_TARGET_DIR may
point at another disk. The packaging script respects that directory.

Native fixtures and bounded startup/frame/UI runners are under oneclient-unified
test/fixtures and tools. Offline test worlds and runtime caches are local test
prerequisites and are not distributed. Hardware and authenticated multiplayer
acceptance are distinct from source compilation and offline fixtures.
''')
        archive.writestr('BUILDING-LEGACY.md' if version=='0.1.56' else 'BUILDING.md',('''# Client VERSION corresponding sources

This archive contains the PolyPlus and OneConfig source trees, the shared client
runtime, native mappings, Gradle wrappers/build scripts, tests, the original
LiquidBounce references and pinned Minecraft Agent source. Original license
and copyright files are retained. Personal profiles, service credentials, world
saves, caches and release-signing keys are excluded.

Prerequisites: JDK 25, Node.js/npm, Python 3, the Gradle/Maven dependencies and
official game/mapping artifacts for the seven versions in
`oneclient-unified/config/versions.json`. `npm ci` installs the Node build tools.
The wrappers and version-catalog files pin the Java/Kotlin/Gradle dependencies.
Build Minecraft Agent common first using its included wrapper; PolyPlus's build
script resolves the common JAR from `integrations/liquidbounce/minecraft-agent`.
Build the shared runtime with `node oneclient-unified/tools/build-runtime.mjs`.
Then `node oneclient-unified/tools/build.mjs --module=PolyPlus` builds all seven
native adapters; `--module=OneConfig` builds the UI dependency. `--offline` may
be used only after all game/Gradle dependencies have been populated.

The distributed client is a flattened delta on the verified mixed 0.1.47 client.
`oneclient-unified/build/inspection/build-admin-tools-prototype.py` documents
the exact class/resource selection and preserves unrelated ZIP records. Obtain
the base JARs from the signed 0.1.47 catalog's content-addressed URLs. Its six
modern base artifacts are 0.1.46; its 1.8.9 artifact is 0.1.47. Local baseline
metadata must point at those verified files; local source-build reports are
generated by the build tools. Change only the development version metadata to
0.1.48 for a release. No signing key is needed for a local build.

Minecraft, mappings and independent bundled dependencies retain their own
licenses. The LiquidBounce/Minecraft Agent adaptations are GPL-3.0-or-later;
see the included COPYING/NOTICE files. This is a source distribution, not an
endorsement by the upstream authors. See SOURCE-MANIFEST.json for file hashes.
''').replace('VERSION',version)+(('\nClient 0.1.49 adds Chams/ESP and visible bindings on the verified 0.1.48 base.\nThe exact additional class/resource selection is documented in\n`oneclient-unified/build/inspection/build-admin-visuals.py`. Source-build all\nseven PolyPlus variants, then run that script against the verified 0.1.48\nbaseline. Metadata is stamped 0.1.49 by that script.\n') if version=='0.1.49' else ''))
    with zipfile.ZipFile(output) as archive:
        assert archive.testzip() is None
        for item in manifest:assert hashlib.sha256(archive.read(item['path'])).hexdigest()==item['sha256']
    print(json.dumps({'artifact':str(output),'files':len(manifest),'size':output.stat().st_size,
        'sha256':hashlib.sha256(output.read_bytes()).hexdigest()}))

if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('--output',type=Path,required=True)
    parser.add_argument('--version',default='0.1.48');args=parser.parse_args();main(args.output.resolve(),args.version)
