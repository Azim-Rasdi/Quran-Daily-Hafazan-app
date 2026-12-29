// Reads the pinned source packages. Nothing here edits the Quran text.
import fs from 'node:fs';

export const pkg = (p) => new URL(`./node_modules/${p}`, import.meta.url);
export const json = (p) => JSON.parse(fs.readFileSync(pkg(p)));

/** KFGQPC Hafs text with its printed pages and lines. */
export function loadHafs() {
  const d = json('@quran.ws/text/data/hafs.json');
  const marks = new Map();
  for (const [w, t] of d.marks) marks.set(w, [...(marks.get(w) ?? []), d.mark_types[t]]);
  const starts = [...d.ayah_starts, d.words.length];
  const words = d.words.map((plain, i) => ({
    plain,
    text: (marks.get(i) ?? []).reduce((s, m) => (m.side === 'after' ? s + m.sign : `${m.sign} ${s}`), plain),
  }));
  const ayahs = [];
  for (const s of d.surahs) for (let a = 1; a <= s.ayah_count; a++) {
    const i = ayahs.length, ws = words.slice(starts[i], starts[i + 1]);
    ayahs.push({ s: s.number, a, first: starts[i], end: starts[i + 1], plain: ws.map((w) => w.plain).join(' '), text: ws.map((w) => w.text).join(' ') });
  }
  return { raw: d, words, ayahs, surahs: d.surahs };
}

/** QUL's Uthmani text, used only for comparison. */
export function loadSecond() {
  return json('quran-validator/data/quran-verses.json').map((v) => ({ s: v.surah, a: v.ayah, text: v.text }));
}

/** IndoPak text: per ayah, words with their font features, and the ayah-end marker. */
export function loadIndopak() {
  const manifest = json('quran-madina-html/assets/db/v2/IndoPak-15/manifest.json');
  const byKey = new Map();
  for (let j = 1; j <= 30; j++) {
    for (const [s, i, , parts] of json(`quran-madina-html/assets/db/v2/IndoPak-15/juz-${String(j).padStart(2, '0')}.json`).d) {
      if (i < 2) continue; // 0 is the heading, 1 the basmalah line
      const key = `${s + 1}:${i - 1}`, list = byKey.get(key) ?? [];
      for (const p of parts) p.t.split(' ').forEach((text, k) => list.push({ text, features: p.f?.[k] ?? '' }));
      byKey.set(key, list);
    }
  }
  const ayahs = [...byKey].map(([key, tokens]) => {
    const [s, a] = key.split(':').map(Number);
    const marker = tokens.filter((t) => t.text.includes('\u06dd'));
    if (marker.length !== 1 || tokens.at(-1) !== marker[0]) throw new Error(`IndoPak ${key}: ayah marker`);
    return { s, a, words: tokens.slice(0, -1), marker: marker[0] };
  }).sort((x, y) => x.s - y.s || x.a - y.a);
  const names = manifest.suras.map(([name, , f]) => name.split(' ').map((text, k) => ({ text, features: f[k] ?? '' })));
  return { ayahs, names };
}
