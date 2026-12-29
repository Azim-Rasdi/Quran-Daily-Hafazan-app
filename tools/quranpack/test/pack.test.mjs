import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import { readPack } from '../packformat.mjs';

const dir = new URL('../../../app/src/main/assets/quran/', import.meta.url);
const json = (f) => JSON.parse(fs.readFileSync(new URL(f, dir)));
const meta = () => json('meta.json');

test('has 114 surahs, 6236 ayat, 604 pages, 30 juz', () => {
  const m = meta();
  assert.deepEqual([m.surahs.length, m.ayahs.length, m.pages.length, m.juz.length], [114, 6236, 604, 30]);
  assert.equal(m.surahs.reduce((n, s) => n + s.ayahCount, 0), 6236);
});

test('text lines place every word exactly once and in order', () => {
  let next = 0;
  for (const line of meta().pages.flat()) if (line[0] === 't') {
    assert.equal(line[1], next); assert.ok(line[2] > line[1]); next = line[2];
  }
  assert.equal(next, meta().wordCount);
});

test('every ordinary page has 15 lines', () => {
  meta().pages.slice(2).forEach((p, i) => assert.equal(p.length, 15, `page ${i + 3}`));
});

test('every surah has one heading; basmalah line on all but al-Fatihah and at-Tawbah', () => {
  const lines = meta().pages.flat();
  assert.deepEqual(lines.filter((l) => l[0] === 'h').map((l) => l[1]), [...Array(114)].map((_, i) => i + 1));
  assert.deepEqual(lines.filter((l) => l[0] === 'b').map((l) => l[1]), [...Array(114)].map((_, i) => i + 1).filter((n) => n !== 1 && n !== 9));
  assert.equal(meta().pages[603].filter((l) => l[0] === 'h').length, 3);
});

for (const script of ['uthmani', 'indopak']) test(`${script} pack is complete and has no missing glyphs`, () => {
  const p = readPack(fs.readFileSync(new URL(`${script}.bin`, dir)));
  const m = meta();
  assert.equal(p.markers.length, 6236); assert.equal(p.names.length, 114);
  if (script === 'uthmani') assert.equal(p.words.length, m.wordCount);
  assert.equal(p.ayahStarts.length, 6236);
  p.ayahStarts.forEach((s, i) => assert.ok((p.ayahStarts[i + 1] ?? p.words.length) > s, `ayah ${i}`));
  for (const r of [...p.words, ...p.markers, ...p.names]) {
    assert.ok(r.glyphs.length > 0 && r.advance > 0);
    for (const g of r.glyphs) assert.ok(g.id < p.outlines.length && g.colour <= p.colours.length);
  }
});

test('only Uthmani is coloured', () => {
  const coloured = (f) => readPack(fs.readFileSync(new URL(f, dir))).words.some((w) => w.glyphs.some((g) => g.colour));
  assert.equal(coloured('uthmani.bin'), true); assert.equal(coloured('indopak.bin'), false);
});

test('screen-reader text and translations are complete and free of markup', () => {
  for (const f of ['text.json', 'en.json', 'ms.json']) {
    const t = json(f);
    assert.equal(t.length, 6236, f);
    t.forEach((s, i) => { assert.ok(s.trim(), `${f} ${i}`); assert.doesNotMatch(s, /<[^>]+>|&\w+;/, `${f} ${i}`); });
  }
});

test('each Uthmani ayah marker is the font\'s own numbered medallion', () => {
  // One glyph per number. Separate digits would be laid out right to left, turning 10 into 01.
  const p = readPack(fs.readFileSync(new URL('uthmani.bin', dir))), byNumber = new Map();
  meta().ayahs.forEach(({ a }, i) => {
    assert.equal(p.markers[i].glyphs.length, 1, `ayah ${i}`);
    const id = p.markers[i].glyphs[0].id;
    assert.equal(byNumber.get(a) ?? id, id); byNumber.set(a, id);
  });
  assert.equal(new Set(byNumber.values()).size, 286);
});
