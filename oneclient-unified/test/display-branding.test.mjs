import test from 'node:test';
import assert from 'node:assert/strict';
import {strFromU8, strToU8} from 'fflate';
import {displayText, brandTranslations} from '../tools/display-branding.mjs';

test('display branding preserves translation keys, placeholders, paths, links and unrelated words', () => {
  const source = {'oneconfig.welcome': "Welcome to OneConfig! Press '%s'.", 'polydium.options': 'Polydium settings', 'link': 'https://github.com/Polyfrost/OneConfig'};
  const branded = JSON.parse(strFromU8(brandTranslations('assets/oneconfig/lang/en_us.json', strToU8(JSON.stringify(source)))));
  assert.deepEqual(Object.keys(branded), Object.keys(source));
  assert.equal(branded['oneconfig.welcome'], "Welcome to Badlion Config! Press '%s'.");
  assert.equal(branded['polydium.options'], 'Badlion Performance settings');
  assert.equal(branded.link, source.link);
  assert.equal(displayText('OneConfig.json C:/OneConfig/config.json org.polyfrost.OneConfig PolyMC one polygon'), 'OneConfig.json C:/OneConfig/config.json org.polyfrost.OneConfig PolyMC one polygon');
  assert.equal(displayText(displayText('Poly+ (PolyPlus) and PolyFullBright')), 'Badlion Client and Badlion FullBright');
  assert.equal(strFromU8(brandTranslations('assets/oneconfig/en_default.lang', strToU8('oneconfig.title=OneConfig\n# Polyfrost attribution\n'))), 'oneconfig.title=Badlion Config\n# Polyfrost attribution\n');
});
