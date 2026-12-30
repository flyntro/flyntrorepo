// checks the Google Play texts of every language (length limits, forbidden words of i18n/build.mjs, arrows). Run: node play-store/check-listings.mjs
import fs from 'node:fs';
const D = new URL('./', import.meta.url).pathname, src = fs.readFileSync(D + '../i18n/build.mjs', 'utf8');
const BAD = new Function(src.match(/const BAD = \{[\s\S]*?\n\};/)[0] + ' return BAD;')();
const app = { 'es-419': 'es-MX', 'zh-CN': 'zh-Hans', 'zh-TW': 'zh-Hant', 'no-NO': 'nb', 'pt-BR': 'pt-BR', 'pt-PT': 'pt-PT' };
let bad = 0; const no = (f, w) => { console.error(f + ': ' + w); bad++; }, len = s => [...s].length;
const langs = fs.readdirSync(D + 'listings').map(f => f.replace('.json', ''));
for (const l of langs) {
  const o = JSON.parse(fs.readFileSync(D + 'listings/' + l + '.json', 'utf8')), n = fs.existsSync(D + 'whatsnew/whatsnew-' + l) ? fs.readFileSync(D + 'whatsnew/whatsnew-' + l, 'utf8').trim() : '';
  if (!n) no(l, 'no release notes');
  for (const [k, t, max] of [['title', o.title, 30], ['short', o.short, 80], ['full', o.full, 4000], ['notes', n, 500]]) {
    if (len(t) > max) no(l, k + ' has ' + len(t) + ' of ' + max);
    const m = t.match(BAD[app[l] || l.split('-')[0]]); if (m) no(l, k + ': "' + m[0] + '"');
    if (/[→←♥❤]| {2}/.test(t)) no(l, k + ': arrow, heart or two spaces');
  }
}
for (const f of fs.readdirSync(D + 'whatsnew')) if (!langs.includes(f.slice(9)) && f !== 'whatsnew-en-US') no(f, 'notes without a listing');
console.log(langs.length + ' languages, ' + bad + ' problems'); process.exit(bad ? 1 : 0);
