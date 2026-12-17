import fs from 'node:fs';
import { unzipSync, strFromU8 } from 'fflate';
import { MOD_ID } from './merge.mjs';
import { sha256 } from './common.mjs';

export function validateJar(bytes) {
  const entries = unzipSync(bytes);
  const descriptor = JSON.parse(strFromU8(entries['fabric.mod.json']));
  const registry = JSON.parse(strFromU8(entries['META-INF/oneclient-unified/components.json']));
  const errors = [];
  if (descriptor.id !== MOD_ID) errors.push('Wrong combined mod ID');
  if (descriptor.jars?.length) errors.push('Nested mod declarations remain');
  if (Object.keys(entries).some(n => n.endsWith('.jar'))) errors.push('Embedded JARs remain');
  const descriptors = Object.keys(entries).filter(n => /(^|\/)(fabric|quilt|ornithe)\.mod\.json$/.test(n));
  if (descriptors.length !== 1 || descriptors[0] !== 'fabric.mod.json') errors.push('Multiple loader descriptors remain');
  for (const [id, entry] of Object.entries(registry.entrypoints)) {
    const className = entry.value.split('::')[0];
    if (!entries[className.replaceAll('.', '/') + '.class']) errors.push(`Missing entrypoint class ${id}: ${className}`);
  }
  for (const mixin of descriptor.mixins ?? []) {
    const name = typeof mixin === 'string' ? mixin : mixin.config;
    if (!entries[name]) errors.push(`Missing mixin file ${name}`);
  }
  for (const component of registry.components) {
    if (!descriptor.provides.includes(component.id)) errors.push(`Missing alias ${component.id}`);
  }
  if (descriptor.accessWidener && !entries[descriptor.accessWidener]) errors.push('Missing combined access rules');
  if (errors.length) throw Error(errors.join('\n'));
  return { modId: descriptor.id, components: registry.components.length, entrypoints: Object.keys(registry.entrypoints).length,
    classes: Object.keys(entries).filter(n => n.endsWith('.class')).length, mixinFiles: descriptor.mixins?.length ?? 0,
    nestedJars: 0, loaderDescriptors: 1, sha256: sha256(bytes) };
}

if (process.argv[1]?.replaceAll('\\', '/').endsWith('/validate-jar.mjs') && process.argv[2]) {
  console.log(JSON.stringify(validateJar(fs.readFileSync(process.argv[2])), null, 2));
}
