import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
const base=path.dirname(fileURLToPath(import.meta.url));
const root=path.dirname(base);
const app=path.join(root,'packages/oneclient_app');
const unified=path.join(root,'oneclient-unified');
function walk(dir){return fs.existsSync(dir)?fs.readdirSync(dir,{withFileTypes:true}).flatMap(e=>['build','.gradle','.git','node_modules','target'].includes(e.name)?[]:e.isDirectory()?walk(path.join(dir,e.name)):[path.join(dir,e.name)]):[];}
function edit(file,fn){const p=path.join(root,file);const before=fs.readFileSync(p,'utf8');const after=fn(before);if(after!==before)fs.writeFileSync(p,after);}
const launcher=s=>s.replace(/\bOneLauncher\b/g,'Badlion Launcher').replace(/\bOneClient\b/g,'Badlion Launcher').replace(/\bONECLIENT\b/g,'BADLION LAUNCHER');
const client=s=>s.replace(/\bOneLauncher\b/g,'Badlion Launcher').replace(/\bOneClient\b/g,'Badlion Client').replace(/\bONECLIENT\b/g,'BADLION CLIENT');

// UI strings only: keep Rust identifiers, protocol names, translation keys, paths and original copyrights.
for(const file of walk(path.join(root,'packages')).filter(f=>f.endsWith('.rs'))){
  const original=fs.readFileSync(file,'utf8');
  let next=original.replace(/"([^"\r\n]*(?:OneClient|OneLauncher|ONECLIENT)[^"\r\n]*)"/g,(quoted,value)=>{
    if(/https?:|org\.polyfrost|oneclient_app|OneClient-dev|[\\/]|UPDATER|POLYFROST/.test(value))return quoted;
    const isClient=/ClusterKind|TypeChoice|instance|active_cluster/.test(file) && (value==='OneClient'||value.startsWith('OneClient ·'));
    if(value==='Polyfrost'||value.includes('Copyright')||path.basename(file)==='translations.rs'||(path.basename(file)==='utils.rs'&&value==='OneClient'))return quoted;
    return '"'+(isClient?client(value):launcher(value))+'"';
  });
  // Storage and IPC names are compatibility identifiers, not display labels.
  if(/oneclient_common[\\/]src[\\/]paths.rs$|oneclient_app[\\/]src[\\/]ipc.rs$/.test(file))next=original;
  next=next.replaceAll('BADLION LAUNCHER_','ONECLIENT_');
  if(next!==original)fs.writeFileSync(file,next);
}
const languageFile=path.join(app,'lang/en_us.json');
const language=JSON.parse(fs.readFileSync(languageFile,'utf8'));
for(const key of Object.keys(language))if(typeof language[key]==='string') language[key]=launcher(language[key]);
fs.writeFileSync(languageFile,JSON.stringify(language,null,2)+'\n');
edit('packages/oneclient_app/src/constants.rs',s=>s.replace('WINDOW_APP_ID: &str = "oneclient_app"','WINDOW_APP_ID: &str = "badlion_launcher"'));
edit('packages/oneclient_core/src/migration/oneclient_v1.rs',s=>s.replace('.join("Badlion Launcher")','.join("OneClient")'));
edit('packages/oneclient_core/src/migration/mod.rs',s=>s.replace('MigrationSource::OneClientV1 => "Badlion Launcher"','MigrationSource::OneClientV1 => "Badlion Client (legacy)"'));
edit('packages/oneclient_app/src/view/app/clusters/page.rs',s=>s.replaceAll('"Badlion Launcher"','"Badlion Client"'));
edit('packages/oneclient_app/Cargo.toml',s=>{
  s=s.replace('description = "OneClient Freya App"','description = "Badlion Launcher"').replace('product-name = "OneClient"','product-name = "Badlion Launcher"');
  s=s.replace('identifier = "org.polyfrost.OneClient"','identifier = "local.badlion.launcher"');
  s=s.replace('publisher = "Polyfrost Inc."','publisher = "Titans Development"');
  s=s.replace('binaries = [{ path = "oneclient_app", main = true }]','binaries = [{ path = "badlion_launcher", main = true }]');
  s=s.replaceAll('target/release/oneclient_app','target/release/badlion_launcher').replaceAll('/usr/bin/oneclient_app','/usr/bin/badlion_launcher');
  s=s.replaceAll('oneclient_app.desktop','badlion_launcher.desktop').replaceAll('apps/oneclient_app.png','apps/badlion_launcher.png');
  s=s.replace('This build of OneClient needs','This build of Badlion Launcher needs');
  if(!s.includes('name = "badlion_launcher"'))s=s.replace('[features]','[[bin]]\nname = "badlion_launcher"\npath = "src/main.rs"\n\n[features]');
  return s;
});
edit('packages/oneclient_app/build.rs',s=>s.replace('"CompanyName", "Polyfrost Inc."','"CompanyName", "Titans Development"').replaceAll('"OneClient"','"Badlion Launcher"').replace('"oneclient_app.exe"','"badlion_launcher.exe"').replace('"InternalName", "oneclient_app"','"InternalName", "badlion_launcher"'));
edit('packages/oneclient_mc/src/arguments.rs',s=>s.replace('.replace("${launcher_name}", "OneClient")','.replace("${launcher_name}", "Badlion Launcher")'));
edit('packages/oneclient_auth/src/msa.rs',launcher);
edit('packages/oneclient_app/src/file_content.rs',s=>s.replace('with OneClient','with Badlion Launcher').replace('Name=OneClient','Name=Badlion Launcher'));
edit('packages/oneclient_app/distribution/linux/org.polyfrost.oneclient.template',s=>s.replace('Name=OneClient','Name=Badlion Launcher'));
edit('packages/oneclient_app/distribution/Info.plist',s=>s.replace('<string>OneClient</string>','<string>BadlionLauncher</string>'));

const composer=path.join(app,'icons/BadlionLauncher.icon');fs.mkdirSync(path.join(composer,'Assets'),{recursive:true});
fs.copyFileSync(path.join(base,'logo-1024.png'),path.join(composer,'Assets/badlion-mark.png'));
fs.writeFileSync(path.join(composer,'icon.json'),JSON.stringify({fill:'automatic',groups:[{layers:[{'blend-mode':'normal',fill:'automatic',glass:false,hidden:false,'image-name':'badlion-mark.png',name:'badlion-mark',position:{scale:0.9,'translation-in-points':[0,0]}}],shadow:{kind:'neutral',opacity:0.25},translucency:{enabled:false,value:0}}],'supported-platforms':{circles:['watchOS'],squares:'shared'}},null,2)+'\n');
for(const file of walk(path.join(root,'.github/workflows')).filter(f=>f.endsWith('.yml'))){
  let s=fs.readFileSync(file,'utf8');
  s=s.replaceAll('icons/OneClient.icon','icons/BadlionLauncher.icon').replaceAll('--app-icon OneClient','--app-icon BadlionLauncher').replaceAll('--bin oneclient_app','--bin badlion_launcher');
  s=s.replaceAll('target/release/oneclient_app.exe','target/release/badlion_launcher.exe').replaceAll('signed-bin/oneclient_app.exe','signed-bin/badlion_launcher.exe');
  s=s.replaceAll('oneclient_app.desktop','badlion_launcher.desktop');
  fs.writeFileSync(file,s.replaceAll('switchToBadlion Client','switchToOneClient'));
}

// The integrated client's visible branding, without renaming its APIs or saved configuration keys.
const poly=path.join(unified,'modules/PolyPlus');
for(const file of walk(path.join(poly,'src/main')).filter(f=>/\.(java|kt)$/.test(f))){
  let s=fs.readFileSync(file,'utf8');
  s=s.replace(/"([^"\r\n]*(?:OneClient|OneLauncher|ONECLIENT)[^"\r\n]*)"/g,(quoted,value)=>{
    if(/https?:|org\.|net\.|OneClient-dev|[\\/]|^[A-Z_]+$/.test(value)&&value!=='ONECLIENT')return quoted;
    if(value==='OneClient'&&/LauncherEnvironment|LauncherAccountStore/.test(file))return quoted;
    return '"'+client(value)+'"';
  });
  fs.writeFileSync(file,s.replaceAll('switchToBadlion Client','switchToOneClient'));
}
const polyLanguage=path.join(poly,'src/main/resources/assets/polyplus/lang/en_us.json');
const messages=JSON.parse(fs.readFileSync(polyLanguage,'utf8'));
for(const key of Object.keys(messages))if(typeof messages[key]==='string')messages[key]=client(messages[key]);
fs.writeFileSync(polyLanguage,JSON.stringify(messages,null,2)+'\n');
const resources=path.join(poly,'src/main/resources');
fs.copyFileSync(path.join(base,'logo.png'),path.join(resources,'icon.png'));
fs.copyFileSync(path.join(base,'logo.png'),path.join(resources,'assets/polyplus/mainmenu/badlion.png'));
fs.copyFileSync(path.join(base,'client-wordmark.svg'),path.join(resources,'assets/polyplus/brand/badlion.svg'));
fs.copyFileSync(path.join(base,'logo.svg'),path.join(resources,'assets/polyplus/mainmenu/logo.svg'));
fs.copyFileSync(path.join(base,'logo.svg'),path.join(resources,'assets/polyplus/mainmenu/footer-logo.svg'));
const menu=path.join(poly,'src/main/kotlin/org/polyfrost/polyplus/client/gui/PolyPlusMainMenuScreen.kt');
let menuSource=fs.readFileSync(menu,'utf8');
if(!menuSource.includes('        "badlion.png",'))menuSource=menuSource.replace('        "avatar.png",','        "badlion.png",\n        "avatar.png",');
menuSource=menuSource.replace(/        Icon\(ASSETS \+ "logo.svg", Color\(0x33000000\), Modifier.size\(96.dp\).offset\(y = 3.dp\)\)\r?\n        Icon\(ASSETS \+ "logo.svg", Color.White, Modifier.size\(96.dp\)\)/,'        RasterImage(ASSETS + "badlion.png", Modifier.size(96.dp))');
menuSource=menuSource.replace('Icon(ASSETS + "footer-logo.svg", Color.White, Modifier.size(25.dp))','RasterImage(ASSETS + "badlion.png", Modifier.size(25.dp))');
menuSource=menuSource.replace(/SocialText\("BADLION CLIENT", fontSize = 42.sp/g,'SocialText("BADLION CLIENT", fontSize = 34.sp');
fs.writeFileSync(menu,menuSource);
const integration=path.join(poly,'src/main/kotlin/org/polyfrost/polyplus/client/gui/PolyPlusOneConfigIntegration.kt');
fs.writeFileSync(integration,fs.readFileSync(integration,'utf8').replace('brand/oneclient.svg','brand/badlion.svg'));
const brandingJava=path.join(poly,'src/main/java/org/polyfrost/polyplus/client/ClientBranding.java');
fs.mkdirSync(path.dirname(brandingJava),{recursive:true});
fs.copyFileSync(path.join(unified,'patches/ClientBranding.java'),brandingJava);
const minecraftMixin=path.join(poly,'src/main/java/org/polyfrost/polyplus/mixin/client/MixinMinecraft.java');
let mixin=fs.readFileSync(minecraftMixin,'utf8');
if(!mixin.includes('import org.polyfrost.polyplus.client.ClientBranding;'))mixin=mixin.replace('import net.minecraft.client.Minecraft;','import net.minecraft.client.Minecraft;\nimport org.polyfrost.polyplus.client.ClientBranding;');
mixin=mixin.replaceAll('        MenuPanorama.beginPass();','        ClientBranding.update();\n        MenuPanorama.beginPass();').replaceAll('        ClientBranding.update();\n        ClientBranding.update();','        ClientBranding.update();');
fs.writeFileSync(minecraftMixin,mixin);
const environment=path.join(poly,'src/main/kotlin/org/polyfrost/polyplus/privacy/LauncherEnvironment.kt');
fs.writeFileSync(environment,fs.readFileSync(environment,'utf8').replace('System.getProperty(BRAND_PROPERTY)?.trim().equals(BRAND, ignoreCase = true)',
  'System.getProperty(BRAND_PROPERTY)?.trim().let { value ->\n            value.equals(BRAND, ignoreCase = true) || value.equals("Badlion Launcher", ignoreCase = true)\n        }'));
fs.mkdirSync(path.join(unified,'branding'),{recursive:true});
for(const name of ['branding.json','logo.png','logo.svg'])fs.copyFileSync(path.join(base,name),path.join(unified,'branding',name));
console.log('Applied Badlion Client / Badlion Launcher display branding and logo resources.');
