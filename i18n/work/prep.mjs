// Language work 2026-12-17 (temporary folder, removed when all languages are in strings.jsonl).
// node i18n/work/prep.mjs: freezes the key order (keys.json, 1-based index) and writes en-1..4.txt to read while translating:
//   "N  English text" (+ "  [de: … | fr: …]" for short texts and ## keys, so the meaning is clear)
import fs from 'node:fs';
const L = fs.readFileSync('i18n/strings.jsonl', 'utf8').split('\n').filter(Boolean).map(l => JSON.parse(l));
fs.writeFileSync('i18n/work/keys.json', JSON.stringify(L.map(o => o.k), null, 0));
let part = 1, size = 0, out = [];
const flush = () => { fs.writeFileSync('i18n/work/en-' + part + '.txt', out.join('\n') + '\n'); part++; size = 0; out = []; };
L.forEach((o, i) => {
  const ref = o.k.length <= 30 || o.k.includes('##') ? '  [de: ' + o.de + ' | fr: ' + o.fr + ']' : '';
  out.push((i + 1) + '  ' + o.k + ref);
  size += o.k.length;
  if (size > 6000 && L.length - i > 40) flush();
});
flush();
console.log('keys', L.length, 'parts', part - 1);
