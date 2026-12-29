// Checks that every qari in the app has all 6236 recordings on EveryAyah, and records their sizes.
import fs from 'node:fs';
import { execFileSync } from 'node:child_process';

const root = new URL('../../', import.meta.url);
const kotlin = fs.readFileSync(new URL('core/src/main/kotlin/hafazan/core/Recital.kt', root), 'utf8');
const folders = [...kotlin.matchAll(/^ {4}[A-Z_]+\("([^"]+)"/gm)].map((m) => m[1]);
if (folders.length !== 8) throw new Error(`expected 8 qaris, found ${folders.length}`);
const { ayahs } = JSON.parse(fs.readFileSync(new URL('app/src/main/assets/quran/meta.json', root)));
const pad = (n) => String(n).padStart(3, '0');
const out = Buffer.alloc(folders.length * ayahs.length * 4);
folders.forEach((folder, q) => {
  const page = execFileSync('curl', ['-sf', '--retry', '2', `https://everyayah.com/data/${folder}/`], { maxBuffer: 1 << 25 }).toString();
  const sizes = new Map([...page.matchAll(/href="[^"]*?([^"/]+\.mp3)"[^]*?data-order="(\d+)"/g)].map((m) => [m[1], +m[2]]));
  let sum = 0;
  ayahs.forEach(({ s, a }, i) => {
    const size = sizes.get(`${pad(s)}${pad(a)}.mp3`);
    if (!(size > 1000)) throw new Error(`${folder}: ${s}:${a} is missing`);
    out.writeInt32LE(size, (q * ayahs.length + i) * 4); sum += size;
  });
  console.log(folder, `${ayahs.length} ayat`, `${Math.round(sum / 1e6)} MB`);
});
fs.mkdirSync(new URL('app/src/main/assets/audio/', root), { recursive: true });
fs.writeFileSync(new URL('app/src/main/assets/audio/sizes.bin', root), out);
