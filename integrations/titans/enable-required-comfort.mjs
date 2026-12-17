import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'../..');
const file=path.join(root,'oneclient-unified/config/versions.json');
const versions=JSON.parse(fs.readFileSync(file,'utf8'));
// The later Titans port explicitly requests Fullbright on every configured version.
// Reuse the existing upstream source module, which already declares all seven build nodes.
for(const version of versions)if(!version.modules.includes('PolyFullBright')){
 const position=version.modules.indexOf('PolyNametag');
 version.modules.splice(position<0?version.modules.length:position,0,'PolyFullBright');
}
fs.writeFileSync(file,JSON.stringify(versions,null,2)+'\n');
