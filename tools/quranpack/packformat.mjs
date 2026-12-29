// Binary glyph pack, little-endian:
//   "QPK1" u16 upem  i16 ascent  i16 descent
//   u8 colours, u32 ARGB each
//   u32 outlines, each: u16 byte length, commands (u8 0=M 1=L 2=Q 3=C 4=Z, i16 coordinates)
//   u32 words, u32 markers, u32 names, then the runs in that order,
//     each: u16 advance, u8 glyphs, glyph = u16 outline, i16 x, i16 y, u8 colour (0 = ink)
//   u32 ayahs, u32 first word of each
const ARGS = { M: [0, 2], L: [1, 2], Q: [2, 4], C: [3, 6], Z: [4, 0] };
const COUNT = [2, 2, 4, 6, 0];

export function writePack({ upem, ascent, descent, colours, outlines, words, markers, names, ayahStarts }) {
  const chunks = []; let buf = Buffer.alloc(1 << 16), n = 0;
  const room = (k) => { if (n + k > buf.length) { chunks.push(buf.subarray(0, n)); buf = Buffer.alloc(1 << 16); n = 0; } };
  const u8 = (v) => { room(1); n = buf.writeUInt8(v, n); };
  const u16 = (v) => { room(2); n = buf.writeUInt16LE(v, n); };
  const i16 = (v) => { room(2); n = buf.writeInt16LE(Math.round(v), n); };
  const u32 = (v) => { room(4); n = buf.writeUInt32LE(v, n); };
  [...'QPK1'].forEach((c) => u8(c.charCodeAt(0)));
  u16(upem); i16(ascent); i16(descent);
  u8(colours.length); colours.forEach(u32);
  u32(outlines.length);
  for (const o of outlines) {
    u16(o.reduce((s, c) => s + 1 + 2 * c.values.length, 0));
    for (const c of o) {
      const [op, args] = ARGS[c.type];
      if (args !== c.values.length) throw new Error(`bad ${c.type}`);
      u8(op); c.values.forEach(i16);
    }
  }
  u32(words.length); u32(markers.length); u32(names.length);
  for (const r of [...words, ...markers, ...names]) {
    u16(r.advance); u8(r.glyphs.length);
    for (const g of r.glyphs) { u16(g.id); i16(g.x); i16(g.y); u8(g.colour); }
  }
  u32(ayahStarts.length); ayahStarts.forEach(u32);
  chunks.push(buf.subarray(0, n));
  return Buffer.concat(chunks);
}

export function readPack(b) {
  let n = 0;
  const u8 = () => b.readUInt8(n++), u16 = () => b.readUInt16LE((n += 2) - 2), i16 = () => b.readInt16LE((n += 2) - 2), u32 = () => b.readUInt32LE((n += 4) - 4);
  const list = (k, f) => Array.from({ length: k }, f);
  if (list(4, () => String.fromCharCode(u8())).join('') !== 'QPK1') throw new Error('not a pack');
  const upem = u16(), ascent = i16(), descent = i16(), colours = list(u8(), u32);
  const outlines = list(u32(), () => {
    const end = u16() + n, cmds = [];
    while (n < end) { const op = u8(); cmds.push({ op, values: list(COUNT[op], i16) }); }
    return cmds;
  });
  const [w, m, s] = [u32(), u32(), u32()];
  const run = () => ({ advance: u16(), glyphs: list(u8(), () => ({ id: u16(), x: i16(), y: i16(), colour: u8() })) });
  const words = list(w, run), markers = list(m, run), names = list(s, run), ayahStarts = list(u32(), u32);
  if (n !== b.length) throw new Error('trailing bytes');
  return { upem, ascent, descent, colours, outlines, words, markers, names, ayahStarts };
}
