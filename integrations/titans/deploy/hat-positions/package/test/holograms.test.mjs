import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { cleanHologram } from '../holograms.mjs';
const corpus=JSON.parse(await readFile(new URL('../../../gametest/resources/hologram-markup.json',import.meta.url),'utf8'));
test('shared Java/service corpus accepts multistop gradients and per-letter HEX without counting markup',()=>{
  for(const c of corpus.valid)assert.equal(cleanHologram(c.raw),c.normalized,c.raw);
  assert.equal(cleanHologram('<gradient:#ff0000:#00ff00>&l</gradient>'),null);
  assert.equal(cleanHologram('§#FF98D8Hi'),'&#ff98d8Hi');
});
test('shared Java/service corpus rejects malformed, nested, oversized and obfuscated holograms',()=>{
  for(const raw of corpus.invalid)assert.throws(()=>cleanHologram(raw),{status:422},raw);
});
