// Compares our tajwid marking with Quran.com's, word by word. A report for a teacher; not a gate.
import fs from 'node:fs';
import { Tajweed, applyScheme } from '@quran.ws/tajweed';
import { json, loadHafs } from './sources.mjs';

const IDS = ['ham_wasl', 'laam_shamsiyah', 'slnt', 'madda_normal', 'madda_permissible', 'madda_obligatory', 'madda_necessary', 'qalaqah', 'ghunnah', 'ikhafa', 'ikhafa_shafawi', 'idgham_ghunnah', 'idgham_wo_ghunnah', 'idgham_shafawi', 'iqlab', 'idgham_mutajanisayn', 'idgham_mutaqaribayn', 'tafkhim', 'tarqiq'];
const RULES = { qalaqah: 'Qalqalah', ghunnah: 'Ghunnah (doubled noon or meem)', ikhafa: 'Ikhfa', ikhafa_shafawi: 'Ikhfa shafawi', iqlab: 'Iqlab', idgham_ghunnah: 'Idgham with ghunnah', idgham_wo_ghunnah: 'Idgham without ghunnah', idgham_shafawi: 'Idgham shafawi', madda_necessary: 'Madd lazim', madda_obligatory: 'Madd wajib and jaiz munfasil', madda_permissible: 'Madd arid' };
const scheme = json('@quran.ws/tajweed-schemes/qurancom.json');
const nameOf = Object.fromEntries(scheme.classes.map((c) => [c.id, c.label.qurancom]));
const engine = new Tajweed(json('@quran.ws/tajweed-rules/rules.json'));
const theirs = [];
for (let s = 1; s <= 114; s++) theirs.push(...json(`react-native-quran-tajweed/src/data/surah_${String(s).padStart(3, '0')}.json`).ayahs);

const tally = Object.fromEntries(Object.keys(RULES).map((r) => [r, { both: 0, ours: [], theirs: [] }]));
const skipped = [];
loadHafs().ayahs.forEach((y, i) => {
  // Drop separate signs so both sides have the same words.
  const words = (marks) => {
    const list = [new Set()]; let blank = true;
    for (const [ch, rules] of marks) {
      if (ch === ' ') { if (!blank) { list.push(new Set()); blank = true; } continue; }
      if (/[\u0621-\u064a\u0671]/.test(ch)) blank = false;
      rules.forEach((r) => list.at(-1).add(r));
    }
    if (blank) list.pop();
    return list;
  };
  const per = [...y.text].map((c) => [c, []]);
  for (const s of applyScheme(y.text, engine.analyze(y.text), scheme)) per[s.start][1].push(nameOf[s.classId]);
  const a = words(per), b = words(theirs[i].s.flatMap(([t, r]) => [...t].map((c, k) => [c, k === t.search(/\S/) ? r.map((x) => IDS[x]) : []])));
  if (a.length !== b.length) { skipped.push(`${y.s}:${y.a}`); return; }
  a.forEach((set, w) => { for (const r of Object.keys(RULES)) {
    // Idgham joins two words; the sources tag either one, so look one word around.
    const near = (list) => list[w].has(r) || (r.startsWith('idgham') && [w - 1, w + 1].some((k) => list[k]?.has(r) && !(list === a ? b : a)[k].has(r)));
    const p = set.has(r), q = b[w].has(r), at = `${y.s}:${y.a} word ${w + 1}`;
    if (p && near(b)) tally[r].both++; else if (p) tally[r].ours.push(at); else if (q && !near(a)) tally[r].theirs.push(at);
  } });
});
const rows = Object.entries(tally).map(([r, t]) => `| ${RULES[r]} | ${t.both} | ${t.ours.length} | ${t.theirs.length} | ${(100 * t.both / (t.both + t.ours.length + t.theirs.length)).toFixed(2)}% |`);
const detail = Object.entries(tally).map(([r, t]) => `## ${RULES[r]}\n\nOnly in this app: ${t.ours.join('; ') || 'none'}\n\nOnly in Quran.com: ${t.theirs.join('; ') || 'none'}\n`);
fs.writeFileSync(new URL('reports/tajwid.md', import.meta.url), `# Tajwid colour check

Words marked with each rule here and in Quran.com's data. For review by a teacher: a difference is
not automatically an error, because sources follow different conventions.
Ayat not compared because their words are divided differently: ${skipped.join(', ') || 'none'}.

| Rule | Both | Only here | Only Quran.com | Agreement |
|---|---|---|---|---|
${rows.join('\n')}

${detail.join('\n')}`);
console.log(rows.join('\n'), skipped.length);
