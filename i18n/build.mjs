// Translations (owner, 2026-12-16): node i18n/build.mjs
// Reads the master file i18n/strings.jsonl (one line per text: {"k": English, "sq": …, "de": …, "es": …, "fr": …, "it": …, "tr": …}),
// finds every text the two apps use, checks the translations and writes:
//   i18n/<lang>.json                                  (web: only the texts index.html uses)
//   android/app/src/main/assets/i18n/<lang>.json      (Android: only the texts the Kotlin code uses)
// Checks: every used text is in the master file and has all six languages; {placeholders} and <tags> are the same
// in every language. --missing prints the texts that are not in the master file yet (as JSON lines to fill in).
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const LANGS = ['sq', 'de', 'es', 'fr', 'it', 'tr'];
const norm = s => s.replace(/\s+/g, ' ').trim();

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
  for (const l of LANGS) {
    const v = o[l];
    if (typeof v !== 'string' || !v.trim()) { console.error(l + ' missing: ' + k); bad++; continue; }
    if (ph(v) !== ph(k)) { console.error(l + ' placeholders differ: ' + k + '  =>  ' + v); bad++; }
    if (tags(v) !== tags(k)) { console.error(l + ' tags differ: ' + k + '  =>  ' + v); bad++; }
    if (/→/.test(v)) { console.error(l + ' has an arrow: ' + v); bad++; }
    if (v !== v.trim() && k === k.trim()) { console.error(l + ' extra spaces: ' + JSON.stringify(v)); bad++; }
  }
}
const unused = [...master.keys()].filter(k => !used.has(k));
if (unused.length) console.log(unused.length + ' texts in strings.jsonl are not used any more (kept): ' + unused.slice(0, 5).map(x => JSON.stringify(x)).join(', ') + (unused.length > 5 ? ', …' : ''));
if (bad) { console.error(bad + ' problems'); process.exit(1); }

// CLDR data from Node's ICU for the web, for browsers that do not have the language (Chrome has no Albanian: its dates and country
// names come out in English): "@c:AL" country names, "@l:sq" language names, "@mon" / "@wd" short month and weekday names (Jan… / Sun…),
// "@ap" am,pm and "@sep" the thousands separator. (Android has all of them in Java.)
const LOCS = { sq: 'sq-AL', de: 'de-DE', es: 'es-ES', fr: 'fr-FR', it: 'it-IT', tr: 'tr-TR' };
const html = fs.readFileSync(path.join(ROOT, 'index.html'), 'utf8');
const isoCodes = html.match(/const COUNTRY_LIST = (['"])([^'"]+)\1/)[2].split(';').map(r => r.slice(0, r.indexOf(' ')));
const langCodes = html.match(/const LANGS = '([^']+)'/)[1].split(';').map(r => r.slice(0, r.indexOf(' ')));
if (new Intl.DisplayNames(['sq'], { type: 'region' }).of('AL') !== 'Shqipëri') { console.error('this Node has no full ICU data (the names would be English)'); process.exit(1); }
function cldr(l) {
  const L = LOCS[l], d = {}, rn = new Intl.DisplayNames([L], { type: 'region' }), ln = new Intl.DisplayNames([L], { type: 'language' });
  for (const c of isoCodes) { const v = rn.of(c); if (v && v !== c) d['@c:' + c] = v; }
  for (const c of langCodes) { const v = ln.of(c); if (v && v !== c) d['@l:' + c] = v; }
  const mf = new Intl.DateTimeFormat(L, { month: 'short', timeZone: 'UTC' }), wf = new Intl.DateTimeFormat(L, { weekday: 'short', timeZone: 'UTC' });
  d['@mon'] = Array.from({ length: 12 }, (_, i) => mf.format(new Date(Date.UTC(2026, i, 15)))).join(',');
  d['@wd'] = Array.from({ length: 7 }, (_, i) => wf.format(new Date(Date.UTC(2026, 10, 1 + i)))).join(',');   // 1 Nov 2026 is a Sunday
  const ap = h => (new Intl.DateTimeFormat(L, { hour: 'numeric', hour12: true, timeZone: 'UTC' }).formatToParts(new Date(Date.UTC(2026, 0, 1, h))).find(p => p.type === 'dayPeriod') || {}).value || (h < 12 ? 'AM' : 'PM');
  d['@ap'] = ap(8) + ',' + ap(16);
  d['@sep'] = (new Intl.NumberFormat(L).formatToParts(1234567).find(p => p.type === 'group') || {}).value || ',';
  return d;
}

const out = (set, dir, extra) => {
  fs.mkdirSync(dir, { recursive: true });
  for (const l of LANGS) {
    const d = {}; [...set].sort().forEach(k => { const v = master.get(k)[l]; if (v !== en(k)) d[k] = v; });
    if (extra) Object.assign(d, extra(l));
    fs.writeFileSync(path.join(dir, l + '.json'), JSON.stringify(d));
  }
};
out(web, path.join(ROOT, 'i18n'), cldr);
out(and, path.join(ROOT, 'android/app/src/main/assets/i18n'));
console.log('ok: ' + web.size + ' web texts, ' + and.size + ' Android texts, ' + used.size + ' in all, ' + LANGS.length + ' languages');
