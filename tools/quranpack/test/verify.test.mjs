import test from 'node:test';
import assert from 'node:assert/strict';
import { loadHafs, loadSecond } from '../sources.mjs';
import { compareText } from '../verify.mjs';
import { shapeWord, loadFont } from '../shape.mjs';

test('sources agree', () => assert.deepEqual(compareText(loadHafs().ayahs, loadSecond()).unexplained, []));

test('a single changed vowel or letter is caught', () => {
  const a = loadHafs().ayahs.map((x) => ({ ...x })), b = loadSecond();
  a[100].plain = a[100].plain.replace('\u064e', '\u0650');
  a[200].plain = a[200].plain.replace(/[\u0628-\u063a]/, '\u0643');
  assert.deepEqual(compareText(a, b).unexplained.map((x) => x.index), [100, 200]);
});

test('colouring changes neither glyphs nor positions', async () => {
  const { words } = loadHafs(); const font = await loadFont('uthmani');
  for (const w of [0, 7, 500, 77000]) {
    const plain = shapeWord(font, words[w].text), col = shapeWord(font, words[w].text, [...words[w].text].map((_, i) => 1 + (i % 3)));
    const strip = (r) => [r.advance, r.glyphs.map(({ id, x, y }) => [id, x, y])];
    assert.deepEqual(strip(plain), strip(col));
  }
});
