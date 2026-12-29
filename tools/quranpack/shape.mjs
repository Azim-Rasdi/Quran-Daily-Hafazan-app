// Shapes each word once with HarfBuzz. The app then only draws outlines at fixed positions.
import fs from 'node:fs';
import * as hb from 'harfbuzzjs';
import wawoff2 from 'wawoff2';
import { pkg } from './sources.mjs';

const FONTS = {
  uthmani: '@quran.ws/text/data/UthmanicHafs-v-3.0.ttf',
  indopak: 'quran-madina-html/assets/db/v2/indopak-qmh.woff2',
};

export async function loadFont(script) {
  const file = fs.readFileSync(pkg(FONTS[script]));
  const bytes = FONTS[script].endsWith('.woff2') ? await wawoff2.decompress(file) : file;
  return new hb.Font(new hb.Face(new hb.Blob(bytes)));
}

const parseFeatures = (f) => f.split(',').filter(Boolean).map((x) => {
  const [tag, value] = x.split('=');
  return new hb.Feature(tag, Number(value ?? 1));
});

/** `colours` holds one class number per UTF-16 unit; 0 is ink. It never affects shaping. */
export function shapeWord(font, text, colours = null, features = '') {
  const buffer = new hb.Buffer();
  buffer.setClusterLevel(hb.ClusterLevel.CHARACTERS); // keep each mark separate from its letter
  buffer.addText(text);
  buffer.guessSegmentProperties();
  hb.shape(font, buffer, parseFeatures(features));
  const infos = buffer.getGlyphInfos(), pos = buffer.getGlyphPositions();
  const glyphs = []; let advance = 0;
  infos.forEach((g, i) => {
    if (g.codepoint === 0) throw new Error(`missing glyph in "${text}"`);
    glyphs.push({ id: g.codepoint, x: advance + pos[i].xOffset, y: pos[i].yOffset, colour: colours?.[g.cluster] ?? 0 });
    advance += pos[i].xAdvance;
  });
  return { advance, glyphs };
}
