// Compares the shipped text and lines with independent sources. Differences of encoding are
// normalised by the rules below; anything else is "unexplained" and stops the build.
import { json } from './sources.mjs';

const MARK = /[\u064b-\u065f\u0670\u06df-\u06e8\u06ea-\u06ed]/;
const PUNCT = /[\u0640\u200b-\u200f\ufeff\u06d6-\u06dc\u06de\u06e9\u06e4\s]/g;

/** Same reading, one spelling: base letters with their marks in a fixed order. */
function canonical(text, map) {
  let s = [...text.replace(PUNCT, '')].map((c) => map[c] ?? c).join('').normalize('NFD');
  s = s.replace(/[\u0649\u06cc]/g, '\u064a').replace(/\u0655/g, '\u0654'); // dotless ya; hamza below
  const out = []; let marks = [];
  const flush = () => { out.push(...marks.sort()); marks = []; };
  for (const c of s) if (MARK.test(c)) marks.push(c); else { flush(); out.push(c); }
  flush();
  return out.join('');
}

// KFGQPC writes the sukun as 06E1 and the silent-letter ring as 0652; QUL writes 0652 and 06DF.
// KFGQPC has separate signs for open tanween; QUL does not.
const KFGQPC = { '\u0652': '\u06df', '\u06e1': '\u0652', '\u08f0': '\u064b', '\u08f1': '\u064c', '\u08f2': '\u064d' };

// Hamza with alef-madda: one letter in KFGQPC, a fathah and a raised hamza before alef in QUL.
export const canonicalHafs = (t) => canonical(t.replace(/\u0623\u0653/g, '\u064e\u0654\u0627'), KFGQPC);
// Iqlab tanween: KFGQPC writes one vowel and the small meem, QUL the tanween and the small meem.
const VOWEL = { '\u064b': '\u064e', '\u064c': '\u064f', '\u064d': '\u0650' };
export const canonicalSecond = (t) => canonical(t.replace(/([\u064b-\u064d])(?=[\u06e2\u06ed])/g, (c) => VOWEL[c]), {});

// Four words where the two encodings differ but the printed sign is the same, checked by eye
// against the 1441H page font. Exact canonical forms, so any other change here still fails.
const LISTED = {
  '2:72': ['\u0670\u0621\u0652', '\u0652\u0654\u0670', 'seat of the hamza'],
  '11:41': ['\u065c', '\u06ea', 'imalah sign'],
  '12:11': ['\u06ec', '\u06eb', 'ishmam sign'],
  '17:7': ['\u064f\u0654', '\u064f\u0653\u0654\u06e5', 'small waw: KFGQPC draws it from the font'],
};

export function compareText(ayahs, second) {
  const unexplained = [], explained = [];
  ayahs.forEach((x, index) => {
    const y = second[index];
    if (y.s !== x.s || y.a !== x.a) throw new Error(`order differs at ${x.s}:${x.a}`);
    const p = canonicalHafs(x.plain), q = canonicalSecond(y.text);
    if (p === q) return;
    const key = `${x.s}:${x.a}`, rule = LISTED[key];
    if (rule && p.replace(rule[0], rule[1]) === q) explained.push({ key, why: rule[2] });
    else unexplained.push({ index, key, p, q });
  });
  return { unexplained, explained };
}

/** Pages whose lines hold different words in the 1441H print. A word is identified by its letters. */
export function compareLines(hafs) {
  const { raw } = hafs, pageEnd = [...raw.page_starts.slice(1), raw.words.length], out = [];
  const letters = (t) => t.replace(/&#\d+;|#1969/g, '').normalize('NFD').replace(/[^\u0628-\u063a\u0641-\u0648]/g, '').replace(/\u0629/g, '\u0647');
  raw.page_starts.forEach((start, i) => {
    const page = json(`quran-qcf4/pages/${String(i + 1).padStart(3, '0')}.json`);
    const theirs = page.lines.map((l) => letters(l.words.filter((w) => w.type === 'word').map((w) => w.text).join(''))).filter(Boolean);
    const at = raw.line_starts.filter((l) => l >= start && l < pageEnd[i]);
    const ours = at.map((l, k) => letters(raw.words.slice(l, at[k + 1] ?? pageEnd[i]).join('')));
    if (ours.join('|') !== theirs.join('|')) out.push({ page: i + 1, ours, theirs });
  });
  return out;
}
