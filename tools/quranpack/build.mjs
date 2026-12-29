import { createHash } from 'node:crypto';
import fs from 'node:fs';
import { Tajweed, applyScheme, schemeLegend } from '@quran.ws/tajweed';
import { json, loadHafs, loadIndopak, loadSecond } from './sources.mjs';
import { compareLines, compareText } from './verify.mjs';
import { loadFont, shapeWord } from './shape.mjs';
import { writePack } from './packformat.mjs';

const out = new URL('../../app/src/main/assets/quran/', import.meta.url);
const must = (ok, message) => { if (!ok) throw new Error(`STOP: ${message}`); };
const hafs = loadHafs(), { raw, words, ayahs, surahs } = hafs;

// 1. Verify before writing anything.
must(surahs.length === 114 && ayahs.length === 6236 && raw.page_starts.length === 604, 'counts');
const text = compareText(ayahs, loadSecond());
must(text.unexplained.length === 0, `text differs: ${text.unexplained.map((x) => x.key)}`);
const lines = compareLines(hafs);
must(lines.map((l) => l.page).join() === '345,577', `lines differ on pages ${lines.map((l) => l.page)}`);

// 2. Pages: text lines plus the heading and basmalah lines of each surah.
const surahAt = new Map(raw.surah_starts.map((w, i) => [w, i + 1]));
const pageEnd = [...raw.page_starts.slice(1), words.length];
const pages = raw.page_starts.map((start, p) => {
  const at = raw.line_starts.filter((l) => l >= start && l < pageEnd[p]);
  return at.flatMap((l, k) => {
    const s = surahAt.get(l), line = [['t', l, at[k + 1] ?? pageEnd[p]]];
    if (s) line.unshift(['h', s], ...(s === 1 || s === 9 ? [] : [['b', s]]));
    return line;
  });
});
const pageOfWord = (w) => raw.page_starts.findLastIndex((s) => s <= w) + 1;

// 3. Tajwid colours by letter, following the Dar al-Ma'rifah printed scheme.
const scheme = json('@quran.ws/tajweed-schemes/dar-al-maarifa.json');
const engine = new Tajweed(json('@quran.ws/tajweed-rules/rules.json'));
const legend = schemeLegend(scheme), palette = [...new Set(legend.map((l) => l.color))];
const colourOf = (t) => {
  const c = new Array(t.length).fill(0);
  for (const s of applyScheme(t, engine.analyze(t), scheme)) c.fill(palette.indexOf(s.color) + 1, s.start, s.end);
  return c;
};

// 4. Shape.
function pack(font, runs, ayahStarts, colours) {
  const ids = new Map(), outlines = [];
  for (const r of Object.values(runs).flat()) for (const g of r.glyphs) {
    if (!ids.has(g.id)) { ids.set(g.id, outlines.length); outlines.push(font.glyphToJson(g.id)); }
    g.id = ids.get(g.id);
  }
  const e = font.hExtents();
  return writePack({ upem: font.face.upem, ascent: e.ascender, descent: e.descender, colours, outlines, ...runs, ayahStarts });
}
const arabicDigits = (n) => String(n).replace(/\d/g, (d) => String.fromCharCode(0x660 + Number(d)));

const uf = await loadFont('uthmani'), uw = [];
for (const y of ayahs) {
  const colours = colourOf(y.text); let at = 0;
  for (const w of words.slice(y.first, y.end)) { uw.push(shapeWord(uf, w.text, colours.slice(at, at + w.text.length))); at += w.text.length + 1; }
}
const uthmani = pack(uf, {
  words: uw,
  markers: ayahs.map((y) => shapeWord(uf, `\u06dd${arabicDigits(y.a)}`)),
  names: surahs.map((s) => shapeWord(uf, s.name_ar)),
}, ayahs.map((y) => y.first), palette.map((c) => (0xff000000 | parseInt(c.slice(1), 16)) >>> 0));

const ip = loadIndopak(), pf = await loadFont('indopak'), starts = []; let count = 0;
must(ip.ayahs.length === 6236 && ip.ayahs.every((y, i) => y.s === ayahs[i].s && y.a === ayahs[i].a), 'IndoPak ayat');
for (const y of ip.ayahs) { starts.push(count); count += y.words.length; }
const joinRuns = (tokens) => tokens.map((t) => shapeWord(pf, t.text, null, t.features)).reverse()
  .reduce((r, x) => ({ advance: r.advance + 300 + x.advance, glyphs: [...r.glyphs, ...x.glyphs.map((g) => ({ ...g, x: g.x + r.advance + 300 }))] }));
const indopak = pack(pf, {
  words: ip.ayahs.flatMap((y) => y.words.map((w) => shapeWord(pf, w.text, null, w.features))),
  markers: ip.ayahs.map((y) => shapeWord(pf, y.marker.text, null, y.marker.features)),
  names: ip.names.map(joinRuns),
}, starts, []);

// 5. Translations, exactly as published.
const en = json('quran-json/dist/quran_en.json').flatMap((s) => s.verses.map((v) => v.translation));
must(en.length === 6236, 'English translation');
const malay = fs.readFileSync(new URL('vendor/ms.basmeih.txt', import.meta.url)); // tanzil.net, ms.basmeih, 7 Sep 2012
must(createHash('sha256').update(malay).digest('hex') === '51548b7d7c65f36c4b26b58d81c9c994d96869d06577efb350968968b4ab01b6', 'Malay file changed');
const ms = malay.toString().split(/\r?\n/).filter((l) => /^\d+\|/.test(l)).map((l, i) => {
  const [, s, a, t] = l.match(/^(\d+)\|(\d+)\|(.*)$/);
  must(+s === ayahs[i]?.s && +a === ayahs[i]?.a, `Malay order at ${s}:${a}`);
  return t.trim();
});
must(ms.length === 6236, 'Malay translation');

fs.mkdirSync(out, { recursive: true });
const write = (f, v) => fs.writeFileSync(new URL(f, out), v instanceof Buffer ? v : JSON.stringify(v));
write('uthmani.bin', uthmani); write('indopak.bin', indopak);
write('text.json', ayahs.map((y) => y.text)); write('en.json', en); write('ms.json', ms);
write('meta.json', {
  surahs: surahs.map((s) => ({ n: s.number, ar: s.name_ar, en: s.name_en, ayahCount: s.ayah_count, firstAyah: s.first_ayah, page: pageOfWord(raw.surah_starts[s.number - 1]) })),
  ayahs: ayahs.map((y) => ({ s: y.s, a: y.a, word: y.first, page: pageOfWord(y.first) })),
  juz: raw.juz_starts.map((w, i) => ({ n: i + 1, page: pageOfWord(w), ayah: ayahs.findLastIndex((y) => y.first <= w) })),
  pages, legend: legend.map((l) => ({ en: l.label.en, color: l.color })), wordCount: words.length,
});
fs.writeFileSync(new URL('reports/text.md', import.meta.url), `# Text and line check

Shipped text: King Fahd Complex (KFGQPC) Hafs v3, via @quran.ws/text. Compared with QUL's Uthmani text.

- Ayat compared: 6236. Unexplained differences: 0.
- Listed encoding differences, same printed sign: ${text.explained.map((x) => `${x.key} (${x.why})`).join('; ')}.
- Pages whose lines differ from the newer 1441H print: ${lines.map((l) => l.page).join(', ')}. One word sits on the neighbouring line. The app follows the KFGQPC Hafs release.
`);
console.log('pack written', { words: words.length, indopakWords: count, uthmani: uthmani.length, indopak: indopak.length, listed: text.explained.length });
