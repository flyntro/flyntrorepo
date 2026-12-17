// Language work 2026-12-17 (temporary): node i18n/work/merge.mjs <lang> [--show a-b] [--write]
// Reads i18n/work/<lang>/*.json ({"index": "text"} or {"index": {"one": …, "few": …, "many": …, "other": …}}, index from keys.json),
// checks every text, prints what is missing; --show prints "index | English | translation"; --write puts the language into strings.jsonl
// (only when every text is there and nothing is wrong).
import fs from 'node:fs';
const lang = process.argv[2];
const LOCS = { sq: 'sq-AL', de: 'de-DE', es: 'es-ES', 'es-MX': 'es-MX', fr: 'fr-FR', it: 'it-IT', tr: 'tr-TR', sr: 'sr-Cyrl-RS', ru: 'ru-RU', ja: 'ja-JP', 'zh-Hans': 'zh-Hans-CN', 'zh-Hant': 'zh-Hant-TW', 'pt-BR': 'pt-BR', 'pt-PT': 'pt-PT', id: 'id-ID', nl: 'nl-NL', da: 'da-DK', pl: 'pl-PL', sv: 'sv-SE', nb: 'nb-NO', fi: 'fi-FI', el: 'el-GR' };
if (!LOCS[lang]) { console.error('language?'); process.exit(1); }
const keys = JSON.parse(fs.readFileSync('i18n/work/keys.json', 'utf8'));
const dir = 'i18n/work/' + lang;
const tr = {};
if (fs.existsSync(dir)) for (const f of fs.readdirSync(dir).filter(f => f.endsWith('.json')).sort()) {
  let o; try { o = JSON.parse(fs.readFileSync(dir + '/' + f, 'utf8')); } catch (e) { console.error(f + ': ' + e.message); process.exit(1); }
  for (const [i, v] of Object.entries(o)) { if (!keys[+i - 1]) { console.error(f + ': no key ' + i); process.exitCode = 1; } tr[i] = v; }
}
const DE = new Map(fs.readFileSync('i18n/strings.jsonl', 'utf8').split('\n').filter(Boolean).map(l => JSON.parse(l)).map(o => [o.k, o.de]));   // (the German keeps a brand word = it must stay)
const cats = new Intl.PluralRules(LOCS[lang]).resolvedOptions().pluralCategories;
const ph = s => (s.match(/\{\w+\}/g) || []).sort().join(' ');
const tags = s => (s.match(/<\/?[a-z][^>]*>/gi) || []).map(t => t.replace(/\s+/g, ' ')).sort().join(' ');
const BAD = {   // words that would make it look like a dating app (CLAUDE.md rule 8), per language
  ru: /знакомств|свидани|любов|влюб|романти|флирт|сердеч/i, sr: /упознавањ|љубав|забављ|спој|свидан|флерт|романти/i,
  pl: /randk|miłoś|zakoch|flirt|singl|romant/i, ja: /出会い|デート|恋|婚活|マッチ|カップル|ときめき/, 'zh-Hans': /约会|配对|恋|缘分|交友|相亲|脱单|情侣|心动/,
  'zh-Hant': /約會|配對|戀|緣分|交友|相親|脫單|情侶|心動/, 'pt-BR': /namor|paquer|encontro|solteir|\bamor|flert|match|crush|casal|romant/i,
  'pt-PT': /namor|engat|encontro|solteir|\bamor|flirt|match|crush|casal|romant/i, es: /\bcitas?\b|ligar|ligue|solter|\bamor|pareja|flirt|match|crush|enamor|romant/i,
  'es-MX': /\bcitas?\b|ligar|ligue|solter|\bamor|pareja|flirt|match|crush|enamor|romant/i, id: /kencan|jodoh|pacar|cinta|naksir|gebet|match|romant/i,
  nl: /daten|\bdates?\b|liefde|verliefd|single|flirt|match|crush|relatie|romant/i, da: /\bdat(e|ing)|kærlighed|forelsk|single|flirt|match|kæreste|romant/i,
  nb: /\bdat(e|ing)|kjærlighet|forelsk|singel|flørt|match|kjæreste|romant/i, sv: /dejt|dating|kärlek|förälsk|singel|flört|match|pojkvän|flickvän|romant/i,
  fi: /treff|rakkau|ihastu|sinkku|flirt|match|deitti|seurustel|romant/i, el: /ραντεβού|έρωτ|ερωτικ|αγάπ|ταίρι|γνωριμί|φλερτ|match|ρομαντ/i,
};
const CASED = !['ja', 'zh-Hans', 'zh-Hant'].includes(lang);
let bad = 0, warn = 0, done = 0;
const problem = (i, m) => { console.log('  ✗ ' + i + ' ' + m); bad++; };
const note = (i, m) => { console.log('  ? ' + i + ' ' + m); warn++; };
keys.forEach((k, n) => {
  const i = String(n + 1), v = tr[i];
  if (v == null) return;
  done++;
  const en = k.split('##')[0];
  const forms = typeof v === 'string' ? [v] : Object.values(v);
  if (typeof v === 'object') {
    const have = Object.keys(v).sort().join(','), need = [...cats].sort().join(',');
    if (have !== need) problem(i, 'plural forms ' + have + ', the language has ' + need);
    if (!k.includes('{n}')) problem(i, 'plural forms on a text without {n}');
  }
  for (const s of forms) {
    if (typeof s !== 'string' || !s.trim()) { problem(i, 'empty'); continue; }
    if (ph(s) !== ph(k)) problem(i, 'placeholders: ' + s);
    if (tags(s) !== tags(k)) problem(i, 'tags: ' + s);
    if (/→|->/.test(s)) problem(i, 'arrow: ' + s);
    if (/ {2}/.test(s) || s !== s.trim()) problem(i, 'spaces: ' + JSON.stringify(s));
    if (BAD[lang] && BAD[lang].test(s)) problem(i, 'dating word: ' + s);
    for (const w of s.split(/[^\p{L}]+/u)) if (/[A-Za-z]/.test(w) && /[\u0370-\u03FF\u0400-\u04FF]/.test(w)) problem(i, 'Latin and Cyrillic/Greek letters in one word: ' + w);
    if (/[♥❤💕💘💖💗💓💞💝]/u.test(s) && !/♥/.test(k)) problem(i, 'heart: ' + s);
    for (const w of ['Flyntro', 'FLY', 'Google']) if (new RegExp('\\b' + w + '\\b').test(k) && !s.includes(w) && (DE.get(k) || '').includes(w)) problem(i, w + ' lost: ' + s);
    if (en.endsWith('…') && !s.endsWith('…')) note(i, 'no … at the end: ' + s);
    if (/[.!?]$/.test(en) && !/[.!?;。！？…»"”」』)]$/.test(s)) note(i, 'no full stop: ' + s);
    if (!/[.!?:]$/.test(en) && /[.。]$/.test(s) && !/\.\.\.|…/.test(s)) note(i, 'full stop added: ' + s);
    const letters = en.replace(/\{\w+\}|<[^>]+>|\b(FLY|OK)\b/g, '');
    if (CASED && /\p{Lu}{3}/u.test(letters) && !/\p{Ll}/u.test(letters) && /\p{Ll}/u.test(s.replace(/\{\w+\}|<[^>]+>|Flyntro|Google|\bs\b/g, ''))) note(i, 'English is in capitals: ' + s);
    if (lang === 'el' && /[ΆΈΉΊΌΎΏ]/.test(s) && !/\p{Ll}/u.test(s.replace(/\{\w+\}|<[^>]+>|Flyntro|Google/g, ''))) problem(i, 'Greek capitals keep no accents: ' + s);
  }
});
console.log(lang + ': ' + done + ' of ' + keys.length + ' done, ' + bad + ' problems, ' + warn + ' to look at');
const show = process.argv.indexOf('--show');
if (show > 0) {
  const [a, b] = process.argv[show + 1].split('-').map(Number);
  for (let n = a; n <= b; n++) { const v = tr[n]; console.log(n + ' | ' + keys[n - 1] + ' | ' + (v == null ? '—' : typeof v === 'string' ? v : JSON.stringify(v))); }
}
if (process.argv.includes('--write')) {
  if (bad || done !== keys.length) { console.error('not written: ' + (keys.length - done) + ' missing, ' + bad + ' problems'); process.exit(1); }
  const lines = fs.readFileSync('i18n/strings.jsonl', 'utf8').split('\n').filter(Boolean).map(l => JSON.parse(l));
  const at = new Map(keys.map((k, n) => [k, String(n + 1)]));
  let miss = 0;
  for (const o of lines) { const i = at.get(o.k); if (i == null) { miss++; continue; } o[lang] = tr[i]; }
  fs.writeFileSync('i18n/strings.jsonl', lines.map(o => JSON.stringify(o)).join('\n') + '\n');
  console.log('written into strings.jsonl' + (miss ? ' (' + miss + ' newer texts still need ' + lang + ')' : ''));
}
