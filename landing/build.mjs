// The pages people see before they have the app: download.html (English, flyntro.com/download) and one page for every other language of the Google Play
// listing (de.html = flyntro.com/de, ...). All of them are made here, never edited by hand. Sources: page.html (layout), texts/<language>.txt (the words),
// earth.js (the Earth and the jet). Also made: lib/landing-<hash>.js, the list of pages at the top of index.html, sitemap.xml and (--shots) the pictures in icons/shots/.
//   node landing/build.mjs            makes everything
//   node landing/build.mjs --check    writes nothing, only says whether the pages are up to date (tests/landing.cjs asks this)
//   node landing/build.mjs --shots    also makes the pictures again (after new ones in play-store/, needs Python with Pillow)
// It stops when a text is missing, has an arrow or a dating word (CLAUDE.md rules 7 and 8), names the iPhone (the owner does not want it here), or is too long for a search result.
import { readFileSync, writeFileSync, existsSync, readdirSync, unlinkSync } from 'node:fs';
import { createHash } from 'node:crypto';
import { execFileSync } from 'node:child_process';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { BAD, ARROWS } from '../i18n/words.mjs';
const HERE = dirname(fileURLToPath(import.meta.url)), ROOT = join(HERE, '..'), SITE = 'https://flyntro.com/', PLAY = 'https://play.google.com/store/apps/details?id=com.flyntro.app';
const read = f => readFileSync(join(ROOT, f), 'utf8');
// page: the address; lang: <html lang>; hl: what Google calls it (hreflang); app: the language in i18n/strings.jsonl; store: the folder in play-store/screens; w: the longest line of the headline in letter heights (tests/landing.cjs measures it)
const LANGS = [
  { page: 'download', lang: 'en', hl: ['en', 'x-default'], name: 'English', app: 'en', store: '', w: 5.9 },
  { page: 'sq', lang: 'sq', name: 'Shqip', store: 'sq', w: 7.8 },
  { page: 'id', lang: 'id', name: 'Bahasa Indonesia', store: 'id', w: 7.9 },
  { page: 'da', lang: 'da', name: 'Dansk', store: 'da-DK', w: 7.5 },
  { page: 'de', lang: 'de', name: 'Deutsch', store: 'de-DE', w: 9.2 },
  { page: 'es', lang: 'es-ES', hl: ['es-ES'], name: 'Español (España)', app: 'es', store: 'es-ES', w: 8.5 },
  { page: 'es-419', lang: 'es-419', hl: ['es'], name: 'Español (Latinoamérica)', app: 'es-MX', store: 'es-419', w: 8.5 },   // (Google does not know "es-419": plain "es" is everybody outside Spain)
  { page: 'fr', lang: 'fr', name: 'Français', store: 'fr-FR', w: 9.4 },
  { page: 'it', lang: 'it', name: 'Italiano', store: 'it-IT', w: 8.3 },
  { page: 'nl', lang: 'nl', name: 'Nederlands', store: 'nl-NL', w: 9.4 },
  { page: 'no', lang: 'nb', hl: ['no', 'nb'], name: 'Norsk', app: 'nb', store: 'no-NO', w: 7.4 },
  { page: 'pl', lang: 'pl', name: 'Polski', store: 'pl-PL', w: 7.7 },
  { page: 'pt-br', lang: 'pt-BR', hl: ['pt-BR'], name: 'Português (Brasil)', app: 'pt-BR', store: 'pt-BR', w: 8.3 },
  { page: 'pt', lang: 'pt-PT', hl: ['pt'], name: 'Português (Portugal)', app: 'pt-PT', store: 'pt-PT', w: 8.3 },
  { page: 'fi', lang: 'fi', name: 'Suomi', store: 'fi-FI', w: 8.3 },
  { page: 'sv', lang: 'sv', name: 'Svenska', store: 'sv-SE', w: 8.2 },
  { page: 'tr', lang: 'tr', name: 'Türkçe', store: 'tr-TR', w: 10.7 },
  { page: 'el', lang: 'el', name: 'Ελληνικά', store: 'el-GR', w: 9.9 },
  { page: 'ru', lang: 'ru', name: 'Русский', store: 'ru-RU', w: 10.6 },
  { page: 'sr', lang: 'sr', name: 'Српски', store: 'sr', w: 6.7 },
  { page: 'ja', lang: 'ja', name: '日本語', store: 'ja-JP', w: 6.1 },
  { page: 'zh-cn', lang: 'zh-Hans', hl: ['zh-Hans'], name: '简体中文', app: 'zh-Hans', store: 'zh-CN', w: 5.1 },
  { page: 'zh-tw', lang: 'zh-Hant', hl: ['zh-Hant'], name: '繁體中文', app: 'zh-Hant', store: 'zh-TW', w: 5.1 }];
const errors = [], fail = m => errors.push(m), esc = s => s.replace(/&/g, '&amp;').replace(/"/g, '&quot;');
const HYREP = ['es-ES', 'es-419', 'pt-BR', 'pt-PT', 'pl', 'sr'];   // (these repeat the hyphen on the next line when a word is split at it, which browsers cannot do: no split there, as in i18n/build.mjs)

const texts = page => {
  const f = join(HERE, 'texts', (page === 'download' ? 'en' : page) + '.txt'); if (!existsSync(f)) { fail('no texts for ' + page); return null; }
  const fr = s => page === 'fr' ? s.replace(/ ([?!:;%»])/g, '\u00a0$1').replace(/« /g, '«\u00a0') : s;   // (French: no line break in front of these signs)
  return Object.fromEntries(readFileSync(f, 'utf8').split('\n').filter(l => l.trim()).map(l => { const i = l.indexOf(': '); if (i < 1) fail(`${page}: line without a name: ${l}`); return [l.slice(0, i), fr(l.slice(i + 2).trim())]; }));
};
const EN = texts('download'), APP = Object.fromEntries(read('i18n/strings.jsonl').split('\n').filter(Boolean).map(l => { const o = JSON.parse(l); return [o.k, o]; }));
const code = read('landing/earth.js'), hash = createHash('sha256').update(code).digest('hex').slice(0, 8), js = `lib/landing-${hash}.js`;
const page = read('landing/page.html'), head = LANGS.map(l => (l.hl || [l.lang]).map(h => `<link rel="alternate" hreflang="${h}" href="${SITE}${l.page}">`).join('\n')).join('\n');

// the letters: fonts/fonts.css stands in the page itself and the two fonts of the first screen are asked for at once (a slow phone shows the text half a second earlier)
const fonts = read('fonts/fonts.css').replace(/\/\*[\s\S]*?\*\//g, '').trim().replace(/url\(/g, 'url(fonts/');
const first = l => [/^(ru|sr)/.test(l) ? 'manrope-23-cyrillic' : l === 'el' ? 'manrope-23-greek' : /^(ja|zh)/.test(l) ? '' : 'spacegrotesk-22-latin', 'dmsans-17-latin'].filter(Boolean).map(f => { if (!fonts.includes(f + '.woff2')) fail('fonts/fonts.css has no ' + f); return `<link rel="preload" href="fonts/${f}.woff2" as="font" type="font/woff2" crossorigin>`; }).join('\n');

const out = {};
for (const l of LANGS) {
  const t = texts(l.page); if (!t) continue;
  for (const k of Object.keys(EN)) if (!t[k]) fail(`${l.page}: "${k}" is missing`);
  for (const [k, v] of Object.entries(t)) {
    if (!(k in EN)) fail(`${l.page}: "${k}" does not exist in English`);
    if (ARROWS.test(v)) fail(`${l.page} ${k}: arrow (CLAUDE.md rule 7)`);
    const bad = BAD[l.app || l.lang]; if (bad && bad.test(v)) fail(`${l.page} ${k}: dating word (CLAUDE.md rule 8): ${v}`);
    if (/ {2}|^ | $|18\s?\+|iPhone|iPad/i.test(v)) fail(`${l.page} ${k}: double space, "18+" or iPhone`);
    if ((v.match(/<\/?b>/g) || []).join() !== ((EN[k] || '').match(/<\/?b>/g) || []).join() || /<(?!\/?b>)/.test(v)) fail(`${l.page} ${k}: tags differ from English`);
  }
  const wide = s => [...s || ''].reduce((n, c) => n + (/[\u3000-\u9fff\uff00-\uffef]/.test(c) ? 2 : 1), 0);   // (a Chinese or Japanese character takes the place of two letters)
  // the title (browser tab, search result, link preview) is "Flyntro: " and the slogan, in the words of the headline, nothing else (the owner, 2027-01-01)
  const plain = s => (s || '').toLowerCase().replace(/[\s.。]/g, '').replace('：', ':'); if (plain(t.title) !== 'flyntro:' + plain(t.h1a + t.h1b)) fail(`${l.page}: the title is not the slogan "${t.h1a} ${t.h1b}"`);
  if (wide(t.desc) > 165) fail(`${l.page}: description has ${wide(t.desc)} letters (165 at most)`);
  const app = k => { const s = APP[k]; if (!s) { fail('not in i18n/strings.jsonl: ' + k); return k; } return l.app === 'en' ? k : s[l.app || l.lang]; };
  // who is behind the site, for the site's name in search results (no "MobileApplication": without ratings Google shows nothing of it and reports an error for every page)
  const url = SITE + l.page, data = { '@context': 'https://schema.org', '@graph': [
    { '@type': 'Organization', '@id': SITE + '#org', name: 'Flyntro', url: SITE, logo: SITE + 'icons/icon-512.png', sameAs: [PLAY] },
    { '@type': 'WebSite', '@id': SITE + '#site', name: 'Flyntro', url: SITE, publisher: { '@id': SITE + '#org' } }] };
  const own = { PAGE: l.page, LANG: l.lang, NAME: l.name, URL: url, W: l.w, JS: js, FONTS: fonts, PRELOAD: first(l.lang), PLAY, IOS: l.page === 'download' ? ' || phone' : '', ALTERNATES: head, DATA: JSON.stringify(data).replace(/</g, '\\u003c'),
    LANGS: LANGS.map(x => `<a href="${x.page}" hreflang="${x.lang}" lang="${x.lang}"${x === l ? ' aria-current="page"' : ''}>${x.name}</a>`).join('') };
  const h = page.replace(/\{\{(@?)([^}]+)\}\}/g, (m, at, k) => {
    if (at) return esc(app(k)); if (k in own) return own[k]; if (!(k in EN)) { fail('page.html: unknown ' + m); return m; }
    return esc(HYREP.includes(l.lang) && !['title', 'desc', 'play'].includes(k) ? (t[k] || '').replace(/(\p{L})-(?=\p{L})/gu, '$1-\u2060') : t[k] || '');
  });
  out[l.page + '.html'] = h;
}
if (errors.length && !process.argv.includes('--draft')) { console.error(errors.join('\n') + `\n${errors.length} problem(s), nothing written`); process.exit(1); }
errors.forEach(e => console.log('draft: ' + e));

const today = new Date().toISOString().slice(0, 10), old = read('sitemap.xml'), since = u => (old.match(new RegExp(`<loc>${u.replace(/[.]/g, '\\.')}</loc><lastmod>([\\d-]+)</lastmod>`)) || [])[1];
const CHECK = process.argv.includes('--check'), stale = [];
const put = (f, s) => { const same = existsSync(join(ROOT, f)) && read(f) === s; if (!same) CHECK ? stale.push(f) : writeFileSync(join(ROOT, f), s); return same; };
for (const f of readdirSync(join(ROOT, 'lib'))) if (/^landing-[0-9a-f]+\.js$/.test(f) && 'lib/' + f !== js) CHECK ? stale.push('lib/' + f) : unlinkSync(join(ROOT, 'lib', f));
put(js, code);
// the date of a page in the sitemap changes only when its words change (not for a new look)
const words = s => s.replace(/<script[\s\S]*?<\/script>|<style[\s\S]*?<\/style>|<head>[\s\S]*?<title>|<svg[\s\S]*?<\/svg>/g, '').replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ');
const rows = []; let n = 0;
for (const [f, h] of Object.entries(out)) {
  const u = SITE + f.slice(0, -5), before = existsSync(join(ROOT, f)) ? read(f) : ''; rows.push(`  <url><loc>${u}</loc><lastmod>${words(before) === words(h) && since(u) || today}</lastmod></url>`);
  if (!put(f, h)) n++;
}
const app = read('index.html'), line = /var PAGES = '[^']*';/, mine = `var PAGES = ' ${LANGS.slice(1).map(l => l.page).join(' ')} ';`;
if (!line.test(app)) { console.error('index.html: the line "var PAGES" is gone'); process.exit(1); }
if (!put('index.html', app.replace(line, mine))) console.log('index.html: list of pages changed');
put('sitemap.xml', `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n${rows.join('\n')}\n${['terms', 'privacy', 'child-safety', 'delete-account'].map(p => `  <url><loc>${SITE}${p}</loc></url>`).join('\n')}\n</urlset>\n`);
if (CHECK) { console.log(stale.length ? 'not up to date (run node landing/build.mjs): ' + stale.join(', ') : 'up to date'); process.exit(stale.length ? 1 : 0); }
if (process.argv.includes('--shots')) execFileSync('python3', [join(HERE, 'shots.py'), ...LANGS.map(l => `${l.page}=${l.store}`)], { stdio: 'inherit' });
for (const l of LANGS) for (const k of ['fly', 'chat', 'filters']) if (!existsSync(join(ROOT, `icons/shots/${l.page}-${k}.webp`))) console.log(`no picture icons/shots/${l.page}-${k}.webp (run with --shots)`);
console.log(`${Object.keys(out).length} pages, ${n} changed, ${js} (${Math.round(code.length / 1024)} KB)`);
