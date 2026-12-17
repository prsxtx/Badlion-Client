import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile,readdir} from 'node:fs/promises';

test('container build copies every relative runtime module imported by the service',async()=>{
  const root=new URL('../',import.meta.url),docker=await readFile(new URL('Dockerfile',root),'utf8');
  const copied=new Set(docker.split(/\r?\n/).filter(line=>line.startsWith('COPY ')).flatMap(line=>line.split(/\s+/).slice(1).filter(part=>!part.startsWith('--'))));
  for(const file of (await readdir(root)).filter(file=>file.endsWith('.mjs'))){
    const source=await readFile(new URL(file,root),'utf8');
    for(const match of source.matchAll(/(?:from\s+|import\s*\()['"]\.\/([^'"]+\.mjs)['"]/g))
      assert(copied.has(match[1]),`${file} imports ${match[1]}, which is absent from the container`);
  }
});
