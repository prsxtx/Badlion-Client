import test from 'node:test';
import assert from 'node:assert/strict';
import {createHash} from 'node:crypto';
import { zipSync, unzipSync, strToU8, strFromU8 } from 'fflate';
import { mergeJars, mergeConstraints, mergeAccess, safePath } from '../tools/merge.mjs';

const runtimeBytes = zipSync({ 'org/oneclient/unified/runtime/Bridge.class': new Uint8Array([1]) });
const context = { minecraft: '1.21.1', loader: 'fabric', runtimeBytes };
const jar = (metadata, files = {}) => zipSync({ 'fabric.mod.json': strToU8(JSON.stringify(metadata)), ...files });
const input = (id, extra = {}, files = {}) => ({ source: id, bytes: jar({ schemaVersion: 1, id, version: '1.0.0', name: id, ...extra }, files) });
const text = bytes => JSON.parse(strFromU8(bytes));

test('produces one actual mod descriptor with direct classes and no nested mod JARs', () => {
  const result = mergeJars([input('oneconfig', {}, { 'a/Config.class': new Uint8Array([1]) }), input('feature', { depends: { oneconfig: '>=1' } }, { 'b/Feature.class': new Uint8Array([2]) })], context);
  const files = unzipSync(result.bytes);
  assert.equal(text(files['fabric.mod.json']).id, 'oneclient_unified');
  assert.deepEqual(result.descriptor.provides, ['feature', 'oneconfig']);
  assert(!result.descriptor.depends.oneconfig);
  assert(files['a/Config.class'] && files['b/Feature.class']);
  assert.equal(Object.keys(files).filter(n => n.endsWith('fabric.mod.json')).length, 1);
  assert.deepEqual(result.report.nestedJars, []);
});

test('flattens nested dependencies and preserves their component identities', () => {
  const dependency = jar({ schemaVersion: 1, id: 'library', version: '1' }, { 'Library.class': new Uint8Array([3]) });
  const result = mergeJars([input('feature', { jars: [{ file: 'META-INF/jars/library.jar' }] }, { 'META-INF/jars/library.jar': dependency })], context);
  const files = unzipSync(result.bytes);
  assert(files['Library.class']); assert(!files['META-INF/jars/library.jar']);
  assert(result.descriptor.provides.includes('library'));
});

test('orders feature entrypoints after their source-integrated dependencies', () => {
  const result = mergeJars([input('feature', { depends: { core: '*' }, entrypoints: { client: ['Feature'] } }), input('core', { entrypoints: { client: ['Core'] } })], context);
  const registry = text(unzipSync(result.bytes)['META-INF/oneclient-unified/components.json']);
  assert.deepEqual(Object.values(registry.entrypoints).map(e => e.component), ['core', 'feature']);
  assert.deepEqual(Object.values(registry.entrypoints).map(e => e.value), ['Core', 'Feature']);
});

test('refuses conflicting classes instead of silently choosing an implementation', () => {
  assert.throws(() => mergeJars([input('a', {}, { 'Same.class': new Uint8Array([1]) }), input('b', {}, { 'Same.class': new Uint8Array([2]) })], context), /Conflicting class/);
  const reviewedName = 'net/kyori/adventure/platform/AudienceProvider.class';
  assert.throws(() => mergeJars([input('a', {}, { [reviewedName]: new Uint8Array([1]) }), input('b', {}, { [reviewedName]: new Uint8Array([2]) })], context), /Conflicting class/);
});

test('identical shared classes are deduplicated', () => {
  const result = mergeJars([input('a', {}, { 'Same.class': new Uint8Array([1]) }), input('b', {}, { 'Same.class': new Uint8Array([1]) })], context);
  assert.equal(unzipSync(result.bytes)['Same.class'][0], 1);
});

test('deduplicates identical library contents despite different ZIP compression and directory records', () => {
  const entries = { 'fabric.mod.json': strToU8(JSON.stringify({schemaVersion: 1, id: 'library', version: '1'})), 'x/Shared.class': new Uint8Array([1, 2, 3]) };
  const a = zipSync(entries, {level: 0});
  const b = zipSync({'x/': new Uint8Array(), ...entries}, {level: 9});
  const result = mergeJars([{source: 'a', bytes: a}, {source: 'b', bytes: b}], context);
  assert.equal(result.report.components.length, 1);
});

test('writes one version-correct resource pack header and retains original legacy descriptors', () => {
  const result = mergeJars([input('a', {}, {'pack.mcmeta': strToU8('{"pack":{"pack_format":6}}'), 'mcmod.info': strToU8('A')}),
    input('b', {}, {'pack.mcmeta': strToU8('{"pack":{"pack_format":1}}'), 'mcmod.info': strToU8('B')})], context);
  const files = unzipSync(result.bytes);
  assert.equal(text(files['pack.mcmeta']).pack.pack_format, 34);
  assert(!files['mcmod.info']);
  assert.equal(strFromU8(files['META-INF/oneclient-unified/original-descriptors/b/mcmod.info']), 'B');
});

test('combines ServiceLoader registrations and keeps both projects licenses', () => {
  const result = mergeJars([input('a', {}, { 'META-INF/services/Service': strToU8('impl.A\n'), LICENSE: strToU8('License A') }), input('b', {}, { 'META-INF/services/Service': strToU8('impl.B\n'), LICENSE: strToU8('License B') })], context);
  const files = unzipSync(result.bytes);
  assert.equal(strFromU8(files['META-INF/services/Service']), 'impl.A\nimpl.B\n');
  assert.equal(strFromU8(files['META-INF/licenses/a/LICENSE']), 'License A');
  assert.equal(strFromU8(files['META-INF/licenses/b/LICENSE']), 'License B');
});

test('combines Netty module version registries and rejects contradictory versions', () => {
  const key = 'META-INF/io.netty.versions.properties';
  const result = mergeJars([input('a', {}, {[key]: strToU8('netty-buffer.version=4.2\n')}), input('b', {}, {[key]: strToU8('netty-common.version=4.2\n')})], context);
  assert.equal(strFromU8(unzipSync(result.bytes)[key]), 'netty-buffer.version=4.2\nnetty-common.version=4.2\n');
  assert.throws(() => mergeJars([input('a', {}, {[key]: strToU8('netty-buffer.version=4.2\n')}), input('b', {}, {[key]: strToU8('netty-buffer.version=4.1\n')})], context), /Contradictory Netty/);
});

test('retains separate icons and module metadata for the shared config UI', () => {
  const result = mergeJars([input('a', { icon: 'icon.png' }, { 'icon.png': new Uint8Array([1]) }), input('b', { icon: 'icon.png' }, { 'icon.png': new Uint8Array([2]) })], context);
  const files = unzipSync(result.bytes), registry = text(files['META-INF/oneclient-unified/components.json']);
  assert.notEqual(registry.components[0].icon, registry.components[1].icon);
  assert.equal(files[registry.components[1].icon][0], 2);
});

test('intersects required dependency ranges and unions forbidden ranges', () => {
  assert.equal(mergeConstraints(['>=1.0', '>=2.0', '*']), '>=1.0 >=2.0');
  assert.deepEqual(mergeConstraints([['1.x', '2.x'], '>=1.5']), ['1.x >=1.5', '2.x >=1.5']);
  const result = mergeJars([input('a', { breaks: { external: '<1' } }), input('b', { breaks: { external: '>=3' } })], context);
  assert.deepEqual(result.descriptor.breaks.external, ['<1', '>=3']);
});

test('merges access rules and rejects mismatching mapped namespaces', () => {
  const files = [{ name: 'a', bytes: strToU8('accessWidener v2 intermediary\naccessible class x/Y\n') }, { name: 'b', bytes: strToU8('classTweaker v2 intermediary\nmutable field x/Y a I\n') }];
  const merged = strFromU8(mergeAccess(files));
  assert(merged.includes('classTweaker v2 intermediary')); assert(merged.includes('accessible class x/Y')); assert(merged.includes('mutable field x/Y a I'));
  assert.throws(() => mergeAccess([files[0], { name: 'bad', bytes: strToU8('accessWidener v2 named\n') }]), /Mixed class access namespaces/);
  assert(strFromU8(mergeAccess([{name:'tabs', bytes: strToU8('classTweaker\tv1\tintermediary\naccessible\tclass\tx/Y\n')}])).startsWith('classTweaker v1 intermediary'));
});

test('does not confuse access-widener and class-tweaker format version numbers', () => {
  const result = strFromU8(mergeAccess([{ name: 'a', bytes: strToU8('accessWidener v2 intermediary\naccessible class A\n') },
    { name: 'b', bytes: strToU8('classTweaker v1 intermediary\ninject-interface A I\n') }]));
  assert(result.startsWith('classTweaker v1 intermediary\n'));
  assert(result.indexOf('accessible class A') < result.indexOf('inject-interface A I'));
});

test('refuses missing mixin configs, undeclared payload JARs, and archive traversal', () => {
  assert.throws(() => mergeJars([input('a', { mixins: ['missing.json'] })], context), /Missing merged mixin/);
  assert.throws(() => mergeJars([input('a', {}, { 'payload.jar': new Uint8Array([1]) })], context), /Undeclared embedded JAR/);
  for (const name of ['../escape', '/absolute', 'C:/absolute', 'dir\\escape']) assert.throws(() => safePath(name), /Unsafe archive path/);
});

test('integrates the private GUI API shim as isolated class resources, without a nested JAR', () => {
  const shim = zipSync({ 'isolated/Api.class': new Uint8Array([7]) });
  const result = mergeJars([input('oneconfig', {}, { 'META-INF/oneconfig/modmenu-api-shim.jar': shim })], context);
  const files = unzipSync(result.bytes);
  assert(!Object.keys(files).some(n => n.endsWith('.jar')));
  assert.equal(files['META-INF/oneclient-unified/modmenu-shim/isolated/Api.class'][0], 7);
  assert.equal(strFromU8(files['META-INF/oneclient-unified/modmenu-shim/index.txt']), 'isolated/Api.class\n');
});

test('the same inputs generate reproducible output bytes', () => {
  const inputs = [input('a')]; assert.deepEqual(mergeJars(inputs, context).bytes, mergeJars(inputs, context).bytes);
});

test('uses the checksum matching the actual replacement native binary', () => {
  const native = new Uint8Array([1, 2, 3]);
  const key = 'META-INF/macos/x64/libExample.dylib.sha1';
  const expected = createHash('sha1').update(native).digest('hex');
  const result = mergeJars([input('library', {}, {[key]: strToU8('0'.repeat(40))}), input('replacement', {}, {[key]: strToU8(expected), 'macos/x64/libExample.dylib': native})], context);
  assert.equal(strFromU8(unzipSync(result.bytes)[key]), expected);
  assert.throws(() => mergeJars([input('bad', {}, {[key]: strToU8('0'.repeat(40)), 'macos/x64/libExample.dylib': native})], context), /No declared SHA-1 matches/);
});

test('omits only legacy integration entrypoints whose upstream source classes are excluded', () => {
  const result = mergeJars([input('oneconfig', {entrypoints:{modmenu:['OnlyModern']}})], {...context, minecraft:'1.8.9'});
  assert(!result.descriptor.entrypoints.modmenu);
  assert.equal(result.report.omittedEntrypoints.length, 1);
  const available = mergeJars([input('oneconfig', {entrypoints:{modmenu:['Present']}}, {'Present.class':new Uint8Array([1])})], {...context, minecraft:'1.8.9'});
  assert.equal(available.descriptor.entrypoints.modmenu.length, 1);
});
