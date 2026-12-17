import fs from 'node:fs';
import path from 'node:path';
import {pathToFileURL} from 'node:url';
import { ROOT, readJson, writeJson, walk, sha256 } from './common.mjs';

const original = path.resolve(ROOT, '..', 'oneclient-mod-sources');
const records = readJson(path.join(original, 'metadata/repositories.json'));
const catalog = readJson(path.join(original, 'metadata/catalog.json'));
const copied = [];
for (const repo of records) {
  const dest = path.join(ROOT, 'modules', repo.name);
  if (!fs.existsSync(dest)) {
    fs.cpSync(repo.path, dest, { recursive: true, filter: p => !['.git', '.gradle', '.kotlin', 'build', 'node_modules'].includes(path.basename(p)) });
  }
  if (repo.name === 'OneConfig') {
    fs.copyFileSync(path.join(ROOT, 'patches/ModMenuShimLoader.java'), path.join(dest, 'minecraft/src/main/java/org/polyfrost/oneconfig/internal/compat/ModMenuShimLoader.java'));
    for (const relative of ['buildSrc/src/main/kotlin/OneConfigSetupPlugin.kt', 'modules/root.gradle.kts']) {
      const setupFile = path.join(dest, relative);
      const setup = fs.readFileSync(setupFile, 'utf8');
      fs.writeFileSync(setupFile, setup.replace(/^.*maven\("https:\/\/nexus\.prsm\.wtf\/repository\/maven-public\/maven-repo\/releases\/"\).*\r?\n/gm, ''));
    }
    const setupFile = path.join(dest, 'buildSrc/src/main/kotlin/OneConfigSetupPlugin.kt');
    let setup = fs.readFileSync(setupFile, 'utf8');
    if (!setup.includes('remapModMenuApiShimJar')) {
      setup = 'import net.fabricmc.loom.task.RemapJarTask\n' + setup;
      setup = setup.replace('            tasks.named<ProcessResources>("processResources") {\n                from(modMenuApiShimJar) {',
        '            val packagedModMenuShim = if (stonecutter.eval(stonecutter.current.version, "<26.1")) {\n' +
        '                tasks.register<RemapJarTask>("remapModMenuApiShimJar") {\n' +
        '                    inputFile.set(modMenuApiShimJar.flatMap { it.archiveFile })\n' +
        '                    archiveFileName.set("modmenu-api-shim.jar")\n' +
        '                    destinationDirectory.set(layout.buildDirectory.dir("remapped-shim"))\n' +
        '                    addNestedDependencies.set(false)\n' +
        '                    dependsOn(modMenuApiShimJar)\n' +
        '                }\n' +
        '            } else modMenuApiShimJar\n' +
        '            tasks.named<ProcessResources>("processResources") {\n                from(packagedModMenuShim) {');
      fs.writeFileSync(setupFile, setup);
    }
    const catalogFile = path.join(dest, 'gradle/libs.versions.toml');
    fs.writeFileSync(catalogFile, fs.readFileSync(catalogFile, 'utf8').replace('mixin-squared = "0.3.7-beta.1"', 'mixin-squared = "0.3.7-beta.3"'));
  }
  if (repo.name === 'Argentum') {
    const ceraBuild = path.join(dest, 'cera/build.gradle.kts');
    fs.writeFileSync(ceraBuild, fs.readFileSync(ceraBuild, 'utf8').replace('forRepository { mavenLocal() }',
      'forRepository { maven { url = uri(rootProject.file("../../.cache/legacy-maven")) } }'));
  }
  if (repo.name === 'PolyBlur') {
    const motion = path.join(dest, 'src/main/kotlin/org/polyfrost/polyblur/client/blur/motion/MotionVelocity.kt');
    const source = fs.readFileSync(motion, 'utf8');
    if (!source.includes('MathHelper as Mth')) fs.writeFileSync(motion, source.replace('import net.minecraft.util.Mth',
      '//? if >1.8.9 {\nimport net.minecraft.util.Mth\n//?} else {\n/*import net.minecraft.util.math.MathHelper as Mth\n*///?}'));
  }
  if (['OverflowParticles', 'OverflowAnimationsV2'].includes(repo.name)) {
    // Its Stonecutter import replacements include a literal LF. Windows checkouts must match it.
    for (const file of walk(path.join(dest, 'src'))) if (/\.(java|kt)$/.test(file)) {
      const before = fs.readFileSync(file, 'utf8');
      if (before.includes('\r\n')) fs.writeFileSync(file, before.replaceAll('\r\n', '\n'));
    }
  }
  if (repo.name === 'PolyHitbox') {
    const props = path.join(dest, 'stonecutter.properties.toml');
    fs.writeFileSync(props, fs.readFileSync(props, 'utf8').replace('deps.oneconfig = "1.7.0"', 'deps.oneconfig = "1.6.2"'));
    const descriptor = path.join(dest, 'src/main/resources/fabric.mod.json');
    fs.writeFileSync(descriptor, fs.readFileSync(descriptor, 'utf8').replace('"oneconfigv1": ">=1.7.0"', '"oneconfigv1": ">=1.6.2"'));
    const buildFile = path.join(dest, 'build.gradle.kts');
    fs.writeFileSync(buildFile, fs.readFileSync(buildFile, 'utf8').replace(/} else if \(sc\.current\.parsed >= "26\.1"\) \{\s*loomx\.applyMojangMappings\(\)\s*} else \{\s*@Suppress\("UnstableApiUsage"\)\s*mappings\(loom\.layered \{ officialMojangMappings\(\) }\)\s*}/,
      '} else {\n        loomx.applyMojangMappings()\n    }'));
  }
  if (repo.name === 'spark') {
    const gradle = path.join(dest, 'build.gradle');
    const before = fs.readFileSync(gradle, 'utf8');
    if (!before.includes("findProperty('unifiedSourceVersion')")) fs.writeFileSync(gradle, before.replace('def determinePatchVersion() {',
      "def determinePatchVersion() {\n    // Source archive builds retain an explicit upstream-commit version instead of requiring .git.\n    def archiveVersion = rootProject.findProperty('unifiedSourceVersion')\n    if (archiveVersion != null) return archiveVersion\n"));
  }
  if (repo.name === 'VanillaHUD') {
    const migrator = path.join(dest, 'src/main/kotlin/org/polyfrost/vanillahud/util/HudConfigMigrator.kt');
    const before = fs.readFileSync(migrator, 'utf8');
    if (!before.includes('noExistingVanillaHuds')) fs.writeFileSync(migrator, before.replace('        if (from >= SCHEMA_VERSION) return',
      '        if (from >= SCHEMA_VERSION) return\n' +
      '        // A fresh profile has no old HUDs to migrate. Let the registered providers create complete instances.\n' +
      '        val hudFolder = folder.resolve("huds")\n' +
      '        val noExistingVanillaHuds = !Files.isDirectory(hudFolder) || Files.newDirectoryStream(hudFolder).use { entries ->\n' +
      '            entries.none { Files.isRegularFile(it) && it.fileName.toString().startsWith("vanillahud-") }\n' +
      '        }\n' +
      '        if (from == 0 && noExistingVanillaHuds) {\n' +
      '            writeStamp(stamp)\n' +
      '            return\n' +
      '        }'));
    const test = path.join(dest, 'src/test/kotlin/org/polyfrost/vanillahud/test/HudFreshProfileTest.kt');
    fs.mkdirSync(path.dirname(test), {recursive:true}); fs.copyFileSync(path.join(ROOT, 'patches/HudFreshProfileTest.kt'), test);
  }
  if (repo.name === 'Blur') {
    const renderer = path.join(dest, 'src/main/java/eu/midnightdust/blur/BlurRenderer.java');
    const rendererSource = fs.readFileSync(renderer, 'utf8');
    fs.writeFileSync(renderer, rendererSource.replace('BLUR_PROGRAM = "fade_in_blur"', 'BLUR_PROGRAM = "unified_legacygui_fade_in_blur"'));
    const resources = path.join(dest, 'src/main/resources/assets/minecraft/shaders/program');
    for (const extension of ['fsh', 'json']) {
      const old = path.join(resources, `fade_in_blur.${extension}`);
      const target = path.join(resources, `unified_legacygui_fade_in_blur.${extension}`);
      if (fs.existsSync(old)) fs.renameSync(old, target);
      if (extension === 'json') fs.writeFileSync(target, fs.readFileSync(target, 'utf8').replace('"fragment": "fade_in_blur"', '"fragment": "unified_legacygui_fade_in_blur"'));
    }
  }
  let filesPatched = 0, callsPatched = 0;
  for (const file of walk(dest, e => !['.git', '.gradle', '.kotlin', 'build'].includes(e.name))) {
    if (!/\.(java|kt)$/.test(file) || !file.replaceAll('\\', '/').includes('/src/')) continue;
    const before = fs.readFileSync(file, 'utf8');
    let after = before.replace(/\b(?:net\.fabricmc\.loader\.api\.)?FabricLoader\.getInstance\s*\(\s*\)/g, () => {
      callsPatched++; return 'org.oneclient.unified.runtime.UnifiedPlatform.loader()';
    });
    if (after.includes('org.oneclient.unified.runtime.UnifiedPlatform.')) {
      after = after.replaceAll('org.oneclient.unified.runtime.UnifiedPlatform.', 'UnifiedPlatform.');
      const statement = file.endsWith('.java') ? 'import org.oneclient.unified.runtime.UnifiedPlatform;' : 'import org.oneclient.unified.runtime.UnifiedPlatform';
      if (!after.includes(statement)) after = after.replace(/^(package[^\n]*\r?\n)/m, `$1\n${statement}\n`);
      const withoutImports = after.replace(/^import[^\n]*\n/gm, '');
      if (!/\bFabricLoader\b/.test(withoutImports)) after = after.replace(/^import net\.fabricmc\.loader\.api\.FabricLoader;?\r?\n/gm, '');
    }
    if (after !== before) { fs.writeFileSync(file, after); filesPatched++; }
  }
  copied.push({ name: repo.name, upstream: repo.url, commit: repo.commit, branch: repo.branch, projectTitles: repo.project_titles,
    versions: [...new Set(repo.occurrences.map(o => o.mc_version))], filesPatched, callsPatched });
  console.log(`${repo.name}: ${filesPatched} source files integrated`);
}
const versions = Object.keys(catalog.versions).map(mc => ({
  minecraft: mc, loader: Object.keys(catalog.versions[mc])[0], sourceVersion: mc === '26.1.2' ? '26.1' : mc,
  modules: copied.filter(r => r.versions.includes(mc)).map(r => r.name),
}));
fs.mkdirSync(path.join(ROOT, 'config'), { recursive: true });
writeJson(path.join(ROOT, 'config/upstreams.json'), copied);
writeJson(path.join(ROOT, 'config/versions.json'), versions);
const bundleMods = readJson(path.join(original, 'metadata/all-bundle-mods.json'));
writeJson(path.join(ROOT, 'config/bundle-mods.json'), bundleMods.filter(mod => mod.project_id !== 'x9BrsVME'));
console.log(`Prepared ${copied.length} source modules for ${versions.length} targets.`);
const brandingTool = path.resolve(ROOT, '..', 'branding/apply-branding.mjs');
if (fs.existsSync(brandingTool)) await import(pathToFileURL(brandingTool).href);
