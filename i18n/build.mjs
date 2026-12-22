// Translations (owner, 2026-12-16): node i18n/build.mjs
// Reads the master file i18n/strings.jsonl (one line per text: {"k": English, "sq": …, "de": …, "es": …, "fr": …, "it": …, "tr": …, "ru": …}),
// finds every text the two apps use, checks the translations and writes:
//   i18n/<lang>.json                                  (web: only the texts index.html uses)
//   android/app/src/main/assets/i18n/<lang>.json      (Android: only the texts the Kotlin code uses)
// Checks: every used text is in the master file and has every language; {placeholders} and <tags> are the same
// in every language; no arrows and no dating words (BAD, CLAUDE.md rules 7 and 8). --missing prints the texts that are not in the master file yet (as JSON lines to fill in).
// Numbers (2026-12-17): a translation can be an object of plural forms {"one": …, "few": …, "many": …, "other": …} with exactly the
// CLDR categories of the language (Russian 1 / 2–4 / 5+…); the apps pick the form from {n} (web Intl.PluralRules, Android ICU PluralRules).
// Serbian: only the Cyrillic "sr" is written in strings.jsonl; "sr-Latn" is made from it letter by letter (latin()).
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
// every language of the apps except English (keep in sync: index.html head script + LANG_NAMES, Android I18n.CODES)
const ALL = ['sq', 'de', 'es', 'es-MX', 'fr', 'it', 'tr', 'sr', 'ru', 'pl', 'el', 'fi', 'ja', 'zh-Hans', 'zh-Hant', 'pt-BR', 'pt-PT', 'id', 'nl', 'da', 'sv', 'nb'];
const DERIVED = { 'sr-Latn': ['sr', v => typeof v === 'string' ? latin(v) : Object.fromEntries(Object.entries(v).map(([c, f]) => [c, latin(f)]))] };
const LOCS = { sq: 'sq-AL', de: 'de-DE', es: 'es-ES', 'es-MX': 'es-MX', fr: 'fr-FR', it: 'it-IT', tr: 'tr-TR', sr: 'sr-Cyrl-RS', 'sr-Latn': 'sr-Latn-RS', ru: 'ru-RU', pl: 'pl-PL', el: 'el-GR', fi: 'fi-FI', ja: 'ja-JP', 'zh-Hans': 'zh-Hans-CN', 'zh-Hant': 'zh-Hant-TW', 'pt-BR': 'pt-BR', 'pt-PT': 'pt-PT', id: 'id-ID', nl: 'nl-NL', da: 'da-DK', sv: 'sv-SE', nb: 'nb-NO' };
// Serbian Cyrillic to Latin (Љ Њ Џ = Lj Nj Dž, all capitals inside a word in capitals: ЉУДИ = LJUDI); Latin words in the Cyrillic text stay
const SRL = { а: 'a', б: 'b', в: 'v', г: 'g', д: 'd', ђ: 'đ', е: 'e', ж: 'ž', з: 'z', и: 'i', ј: 'j', к: 'k', л: 'l', љ: 'lj', м: 'm', н: 'n', њ: 'nj', о: 'o', п: 'p', р: 'r', с: 's', т: 't', ћ: 'ć', у: 'u', ф: 'f', х: 'h', ц: 'c', ч: 'č', џ: 'dž', ш: 'š' };
function latin(s) {
  const up = c => !!c && c !== c.toLowerCase();
  return [...s].map((ch, i, a) => {
    const lo = ch.toLowerCase(), r = SRL[lo];
    if (r == null) { if (/[\u0400-\u04FF]/.test(ch)) throw new Error('sr: no Latin letter for ' + ch + ' in ' + s); return ch; }
    if (ch === lo) return r;
    if (r.length === 1) return r.toUpperCase();
    return up(a[i + 1]) || (!/\p{L}/u.test(a[i + 1] || '') && up(a[i - 1])) ? r.toUpperCase() : r[0].toUpperCase() + r.slice(1);
  }).join('');
}
const norm = s => s.replace(/\s+/g, ' ').trim();
// Flyntro is not a dating app (CLAUDE.md rule 8): words that would make it look like one, per language (the build refuses them;
// the line "Made with ♥ in Kosovo" is the one allowed heart)
const BAD = {
  en: /\bmatch|\bdat(e|es|ed|ing)\b|\bsingles?\b|\bcrush|\blove/i,
  sq: /dashuri|dashuro|beqar|flirt|match|romant|\btakim/i, de: /dating|\bdates?\b|liebe|verlieb|single|flirt|match|partnersuche|romant/i,
  fr: /rencontre|\bdates?\b|\bamour|amoureu|célibat|flirt|match|crush|romant/i, it: /appuntament|\bamore|innamor|single|flirt|match|crush|romant/i,
  tr: /flört|\başk|sevgili|bekar|eşleş|randevu|romant|match/i, ru: /знакомств|свидани|любов|влюб|романти|флирт|сердеч/i,
  sr: /упознавањ|љубав|забављ|спој|свидан|флерт|романти/i, 'sr-Latn': /upoznavanj|ljubav|zabavlj|spoj|svidan|flert|romanti/i,
  pl: /randk|miłoś|zakoch|flirt|singl|romant/i, ja: /出会い|デート|恋|婚活|マッチ|カップル|ときめき/, 'zh-Hans': /约会|配对|恋|缘分|交友|相亲|脱单|情侣|心动/,
  'zh-Hant': /約會|配對|戀|緣分|交友|相親|脫單|情侶|心動/, 'pt-BR': /namor|paquer|encontro|solteir|\bamor|flert|match|crush|casal|romant/i,
  'pt-PT': /namor|engat|encontro|solteir|\bamor|flirt|match|crush|casal|romant/i, es: /\bcitas?\b|\bligar|\bligue|solter|\bamor|pareja|flirt|match|crush|enamor|romant/i,
  'es-MX': /\bcitas?\b|\bligar|\bligue|solter|\bamor|pareja|flirt|match|crush|enamor|romant/i, id: /kencan|jodoh|pacar|cinta|naksir|gebet|match|romant/i,
  nl: /daten|\bdates?\b|liefde|verliefd|single|flirt|match|crush|relatie|romant/i, da: /\bdat(e|ing)|kærlighed|forelsk|single|flirt|match|kæreste|romant/i,
  nb: /\bdat(e|ing)|kjærlighet|forelsk|singel|flørt|match|kjæreste|romant/i, sv: /dejt|dating|kärlek|förälsk|singel|flört|match|pojkvän|flickvän|romant/i,
  fi: /treff|rakkau|ihastu|sinkku|flirt|match|deitti|seurustel|romant/i, el: /ραντεβού|έρωτ|ερωτικ|αγάπ|ταίρι|γνωριμί|φλερτ|match|ρομαντ/i,
};

// ---------- JavaScript / Kotlin string literals ----------
function readLit(src, i, q, kotlin) {   // src[i] is the opening quote; returns [value, endIndex] or null
  let j = i + 1, raw = '';
  while (j < src.length) {
    const c = src[j];
    if (c === '\\') { raw += src.slice(j, j + 2); j += 2; continue; }
    if (c === q) break;
    if (kotlin && c === '$' && /[{A-Za-z_]/.test(src[j + 1] || '')) return null;   // a Kotlin template: not a plain text
    if (c === '\n') return null;
    raw += c; j++;
  }
  if (j >= src.length) return null;
  let v;
  if (kotlin) v = raw.replace(/\\u([0-9a-fA-F]{4})|\\(.)/g, (m, u, ch) => u ? String.fromCharCode(parseInt(u, 16)) : ({ n: '\n', t: '\t', r: '\r', b: '\b' }[ch] ?? ch));
  else v = new Function('return ' + q + raw + q)();
  return [v, j];
}
function callKeys(src, names, kotlin) {
  const out = [];
  const re = new RegExp('(?<![\\w$.])(?:' + names.join('|') + ')\\(\\s*(["\'])', 'g');
  for (let m; (m = re.exec(src));) {
    const q = m[1], at = m.index + m[0].length - 1;
    if (kotlin && q !== '"') continue;
    if (kotlin && src.startsWith('"""', at)) continue;
    const r = readLit(src, at, q, kotlin);
    if (!r) continue;
    // only a whole literal as the first argument counts (T('a' + b) is a mistake: report it)
    const after = src.slice(r[1] + 1).match(/^\s*([,)+])/);
    if (after && after[1] === '+') { console.error('  concatenated text inside T(): ' + JSON.stringify(r[0]).slice(0, 80)); process.exitCode = 1; }
    out.push(r[0]);
  }
  return out;
}

// ---------- static HTML (index.html body + <title>) ----------
const ENT = { amp: '&', lt: '<', gt: '>', quot: '"', apos: "'", nbsp: ' ', rsquo: '’', lsquo: '‘', ldquo: '“', rdquo: '”', hellip: '…', middot: '·', ndash: '–', mdash: '—', times: '×', copy: '©' };
const decode = s => s.replace(/&(#x?[0-9a-fA-F]+|\w+);/g, (m, e) => e[0] === '#' ? String.fromCodePoint(e[1] === 'x' || e[1] === 'X' ? parseInt(e.slice(2), 16) : parseInt(e.slice(1), 10)) : (ENT[e] ?? m));
const VOID = new Set(['br', 'img', 'input', 'meta', 'link', 'hr', 'source', 'path', 'circle', 'rect', 'line', 'polyline', 'polygon', 'stop', 'use', 'ellipse']);
function htmlKeys(html) {
  const keys = [];
  html = html.replace(/<!--[\s\S]*?-->/g, '').replace(/<script\b[\s\S]*?<\/script>/gi, '').replace(/<style\b[\s\S]*?<\/style>/gi, '');
  const tagRe = /<\/?([a-zA-Z][\w-]*)\b([^>]*?)(\/?)>/g;
  let pos = 0, skip = 0;   // skip > 0 while inside a [data-i18n] element or an <svg>
  const stack = [];
  const text = t => { const k = norm(decode(t)); if (k && /\p{L}{2}/u.test(k)) keys.push(k); };
  for (let m; (m = tagRe.exec(html));) {
    if (!skip) text(html.slice(pos, m.index));
    pos = tagRe.lastIndex;
    const close = m[0][1] === '/', tag = m[1].toLowerCase(), attrs = m[2];
    if (close) {
      // pop to the matching tag
      for (let i = stack.length - 1; i >= 0; i--) if (stack[i].tag === tag) {
        const el = stack[i]; stack.length = i;
        if (el.i18n) { keys.push(norm(html.slice(el.start, m.index))); skip--; }
        else if (el.svg) skip--;
        break;
      }
      continue;
    }
    for (const a of ['placeholder', 'title', 'aria-label', 'alt']) {
      const am = attrs.match(new RegExp('(?:^|\\s)' + a + '="([^"]*)"'));
      if (am && !skip) { const k = norm(decode(am[1])); if (/\p{L}{2}/u.test(k)) keys.push(k); }
    }
    if (VOID.has(tag) || m[3]) continue;
    const el = { tag, start: pos };
    if (/(?:^|\s)data-i18n(?:[\s=]|$)/.test(attrs)) { el.i18n = true; skip++; }
    else if (tag === 'svg' || /(?:^|\s)translate="no"/.test(attrs)) { el.svg = true; skip++; }   // (the admin pages stay English)
    stack.push(el);
  }
  if (!skip) text(html.slice(pos));
  return keys;
}

// ---------- the apps ----------
const idx = fs.readFileSync(path.join(ROOT, 'index.html'), 'utf8');
const web = new Set();
const title = idx.match(/<title>([^<]*)<\/title>/); if (title) web.add(norm(decode(title[1])));
const body = idx.slice(idx.indexOf('<body'));
for (const k of htmlKeys(body)) web.add(k);
for (const m of idx.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/g)) for (const k of callKeys(m[1], ['T', 'TK', 'window\\.Tr'], false)) web.add(k);
for (const name of ['INTS', 'HERE']) {   // labels of the profile chips: 'key emoji Label;…'
  const m = idx.match(new RegExp('const ' + name + " = '([^']*)'"));
  if (m) m[1].split(';').forEach(r => { const [, , ...n] = r.split(' '); web.add(n.join(' ')); });
}

const and = new Set();
const KT = path.join(ROOT, 'android/app/src/main/java');
const walk = d => fs.readdirSync(d, { withFileTypes: true }).flatMap(e => e.isDirectory() ? walk(path.join(d, e.name)) : e.name.endsWith('.kt') ? [path.join(d, e.name)] : []);
if (fs.existsSync(KT)) for (const f of walk(KT)) for (const k of callKeys(fs.readFileSync(f, 'utf8'), ['T', 'TK', 'Th', 'Tb'], true)) and.add(k);

// ---------- master file ----------
const MASTER = path.join(ROOT, 'i18n/strings.jsonl');
const master = new Map();
if (fs.existsSync(MASTER)) fs.readFileSync(MASTER, 'utf8').split('\n').forEach((l, n) => {
  if (!l.trim()) return;
  let o; try { o = JSON.parse(l); } catch (e) { console.error('strings.jsonl line ' + (n + 1) + ': ' + e.message); process.exitCode = 1; return; }
  if (master.has(o.k)) { console.error('strings.jsonl: twice: ' + o.k); process.exitCode = 1; }
  master.set(o.k, o);
});

const used = new Set([...web, ...and]);
// a language counts once strings.jsonl has it at all (then every used text must have it); the others are not started yet
const LANGS = ALL.filter(l => [...master.values()].some(o => o[l] != null));
const skipped = ALL.filter(l => !LANGS.includes(l));
if (skipped.length) console.log('not in strings.jsonl yet (no dictionary): ' + skipped.join(', '));
const OUTL = [...LANGS, ...Object.keys(DERIVED).filter(d => LANGS.includes(DERIVED[d][0]))];
const val = (o, l) => DERIVED[l] ? DERIVED[l][1](o[DERIVED[l][0]]) : o[l];
if (process.argv.includes('--missing')) {
  for (const k of used) if (!master.has(k)) console.log(JSON.stringify({ k }));
  process.exit(0);
}
if (process.argv.includes('--list')) { for (const k of used) console.log(k); process.exit(0); }

const en = k => k.split('##')[0];   // 'All##people' = the English 'All' with its own translations
const ph = s => (s.match(/\{\w+\}/g) || []).sort().join(' ');
const tags = s => (s.match(/<\/?[a-z][^>]*>/gi) || []).map(t => t.replace(/\s+/g, ' ')).sort().join(' ');
let bad = 0;
for (const k of used) {
  const o = master.get(k);
  if (!o) { console.error('missing: ' + k); bad++; continue; }
  if (BAD.en.test(k.split('##')[0])) { console.error('dating word (CLAUDE.md rule 8): ' + k); bad++; }
  for (const l of OUTL) {
    let w; try { w = val(o, l); } catch (e) { console.error(e.message); bad++; continue; }
    if (w && typeof w === 'object') {   // plural forms
      const need = [...new Intl.PluralRules(LOCS[l]).resolvedOptions().pluralCategories].sort().join(','), have = Object.keys(w).sort().join(',');
      if (have !== need) { console.error(l + ' plural forms ' + have + ' (the language has ' + need + '): ' + k); bad++; }
      if (!/\{n\}/.test(k)) { console.error(l + ' plural forms on a text without {n}: ' + k); bad++; }
    }
    for (const v of w && typeof w === 'object' ? Object.values(w) : [w]) {
      if (typeof v !== 'string' || !v.trim()) { console.error(l + ' missing: ' + k); bad++; continue; }
      if (ph(v) !== ph(k)) { console.error(l + ' placeholders differ: ' + k + '  =>  ' + v); bad++; }
      if (tags(v) !== tags(k)) { console.error(l + ' tags differ: ' + k + '  =>  ' + v); bad++; }
      if (/→/.test(v)) { console.error(l + ' has an arrow: ' + v); bad++; }
      if (BAD[l] && BAD[l].test(v)) { console.error(l + ' dating word (CLAUDE.md rule 8): ' + v); bad++; }
      if (v !== v.trim() && k === k.trim()) { console.error(l + ' extra spaces: ' + JSON.stringify(v)); bad++; }
    }
  }
}
const unused = [...master.keys()].filter(k => !used.has(k));
if (unused.length) console.log(unused.length + ' texts in strings.jsonl are not used any more (kept): ' + unused.slice(0, 5).map(x => JSON.stringify(x)).join(', ') + (unused.length > 5 ? ', …' : ''));
if (bad) { console.error(bad + ' problems'); process.exit(1); }

// CLDR data from Node's ICU for the web, for browsers that do not have the language (Chrome has no Albanian: its dates and country
// names come out in English): "@c:AL" country names, "@l:sq" language names, "@mon" / "@wd" short month and weekday names (Jan… / Sun…),
// "@ap" am,pm and "@sep" the thousands separator. (Android has all of them in Java.)
const html = fs.readFileSync(path.join(ROOT, 'index.html'), 'utf8');
const isoCodes = html.match(/const COUNTRY_LIST = (['"])([^'"]+)\1/)[2].split(';').map(r => r.slice(0, r.indexOf(' ')));
const langCodes = html.match(/const LANGS = '([^']+)'/)[1].split(';').map(r => r.slice(0, r.indexOf(' ')));
if (new Intl.DisplayNames(['sq'], { type: 'region' }).of('AL') !== 'Shqipëri') { console.error('this Node has no full ICU data (the names would be English)'); process.exit(1); }
function cldr(l) {
  const L = LOCS[l], d = {}, rn = new Intl.DisplayNames([L], { type: 'region' }), ln = new Intl.DisplayNames([L], { type: 'language' });
  for (const c of isoCodes) { const v = rn.of(c); if (v && v !== c) d['@c:' + c] = v; }
  for (const c of [...new Set([...langCodes, ...ALL, ...Object.keys(DERIVED)])]) { const v = ln.of(c); if (v && v !== c) d['@l:' + c] = v; }   // (+ the app languages: Settings > Language)
  const mf = new Intl.DateTimeFormat(L, { month: 'short', timeZone: 'UTC' }), wf = new Intl.DateTimeFormat(L, { weekday: 'short', timeZone: 'UTC' });
  d['@mon'] = Array.from({ length: 12 }, (_, i) => mf.format(new Date(Date.UTC(2026, i, 15)))).join(',');
  d['@wd'] = Array.from({ length: 7 }, (_, i) => wf.format(new Date(Date.UTC(2026, 10, 1 + i)))).join(',');   // 1 Nov 2026 is a Sunday
  const ap = h => (new Intl.DateTimeFormat(L, { hour: 'numeric', hour12: true, timeZone: 'UTC' }).formatToParts(new Date(Date.UTC(2026, 0, 1, h))).find(p => p.type === 'dayPeriod') || {}).value || (h < 12 ? 'AM' : 'PM');
  d['@ap'] = ap(8) + ',' + ap(16);
  d['@sep'] = (new Intl.NumberFormat(L).formatToParts(1234567).find(p => p.type === 'group') || {}).value || ',';
  return d;
}

// Spanish, Portuguese, Polish and Serbian repeat the hyphen on the next line when a word is split at it ("e-" / "-mail",
// "palavra-" / "-passe", "Google-" / "-а"); browsers and Android cannot do that, so there a word is never split at its hyphen:
// a word joiner (U+2060, invisible) after every hyphen inside a word, outside <tags> (the account emails and auth.html do the same)
const HYREP = new Set(['es', 'es-MX', 'pt-BR', 'pt-PT', 'pl', 'sr', 'sr-Latn']);
const keepHy = s => s.replace(/(<[^>]*>)|(\S)-(?=[^\s\u2060])/g, (m, tag, c) => tag || c + '-\u2060');
const hyOf = (l, v) => !HYREP.has(l) ? v : typeof v === 'string' ? keepHy(v) : Object.fromEntries(Object.entries(v).map(([c, f]) => [c, keepHy(f)]));
const out = (set, dir, extra) => {
  fs.mkdirSync(dir, { recursive: true });
  for (const l of OUTL) {
    const d = {}; [...set].sort().forEach(k => { const v = val(master.get(k), l); if (v !== en(k)) d[k] = hyOf(l, v); });
    if (extra) Object.assign(d, extra(l));
    fs.writeFileSync(path.join(dir, l + '.json'), JSON.stringify(d));
  }
};
out(web, path.join(ROOT, 'i18n'), cldr);
out(and, path.join(ROOT, 'android/app/src/main/assets/i18n'));
console.log('ok: ' + web.size + ' web texts, ' + and.size + ' Android texts, ' + used.size + ' in all, ' + OUTL.length + ' languages + English');
