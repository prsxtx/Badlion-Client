import fs from 'node:fs';
import {strFromU8, strToU8} from 'fflate';

const names = new Map(fs.readFileSync(new URL('../runtime/src/main/resources/META-INF/badlion/display-names.properties', import.meta.url), 'utf8')
  .split(/\r?\n/).filter(line => line && !line.startsWith('#')).map(line => {
    const separator = line.indexOf('=');
    if (separator < 1) throw Error('Invalid display name');
    return [line.slice(0, separator), line.slice(separator + 1)];
  }));
const escape = text => text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
const product = new RegExp('(?<![\\p{L}\\p{N}_])(?:' + [...names.keys()].sort((a, b) => b.length - a.length).map(escape).join('|') + ')(?![\\p{L}\\p{N}_])', 'gu');

export function displayText(value) {
  return value.replaceAll('Poly+ (PolyPlus)', 'Badlion Client').replace(product, (match, offset, text) => {
    let start = offset, end = offset + match.length;
    while (start > 0 && !/\s/u.test(text[start - 1])) start--;
    while (end < text.length && !/\s/u.test(text[end])) end++;
    const token = text.slice(start, end);
    return /[\\/]|org\.polyfrost\.|\.(?:json|jar)$/.test(token) ? match : names.get(match);
  });
}

export function brandTranslations(name, bytes) {
  if (!name.startsWith('assets/')) return bytes;
  const source = strFromU8(bytes);
  if (/\/lang\/[^/]+\.json$/.test(name)) {
    const map = JSON.parse(source);
    for (const key of Object.keys(map)) if (typeof map[key] === 'string') map[key] = displayText(map[key]);
    return strToU8(JSON.stringify(map, null, 2) + '\n');
  }
  if (name.endsWith('.lang')) return strToU8(source.split(/(?<=\n)/).map(line => {
    const separator = line.indexOf('=');
    return separator < 0 || /^\s*#/.test(line) ? line : line.slice(0, separator + 1) + displayText(line.slice(separator + 1));
  }).join(''));
  return bytes;
}
