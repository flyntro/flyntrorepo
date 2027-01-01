// The pages before the app (landing/build.mjs: /download and one per language) in a real browser, without emulators: node tests/landing.cjs (about a minute)
// 1. who gets which page: computers and Android the page in their language, search engines the same, iPhone and the installed web app the app
// 2. every page: words, links, pictures and the languages in its head are complete; nothing is wider than the screen; the headline fits (w in landing/build.mjs)
// SHOTS=<folder> saves every page at 412 and 1366 px
const { chromium } = require('playwright'), http = require('http'), fs = require('fs'), path = require('path');
const ROOT = path.join(__dirname, '..'), SITE = 'https://flyntro.com/', SHOTS = process.env.SHOTS;
const TYPE = { html: 'text/html; charset=utf-8', js: 'text/javascript', css: 'text/css', webp: 'image/webp', png: 'image/png', svg: 'image/svg+xml', json: 'application/json', woff2: 'font/woff2', xml: 'text/xml' };
const file = u => { let f = path.join(ROOT, decodeURIComponent(u.split(/[?#]/)[0])); if (f.endsWith('/')) f += 'index.html'; if (!fs.existsSync(f) && fs.existsSync(f + '.html')) f += '.html'; return fs.existsSync(f) && fs.statSync(f).isFile() ? f : null; };   // (/de is de.html, as on GitHub Pages)
const srv = http.createServer((q, r) => { const f = file(q.url); if (!f) { r.writeHead(404); return r.end(); } r.writeHead(200, { 'content-type': TYPE[f.split('.').pop()] || 'application/octet-stream' }); fs.createReadStream(f).pipe(r); });
const UA = {
  pc: 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/145.0.0.0 Safari/537.36',
  droid: 'Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/145.0.0.0 Mobile Safari/537.36',
  iphone: 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1',
  ipad: 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Safari/605.1.15',
  google: 'Mozilla/5.0 (Linux; Android 6.0.1; Nexus 5X Build/MMB29P) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/145.0.0.0 Mobile Safari/537.36 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)',
  googlepc: 'Mozilla/5.0 AppleWebKit/537.36 (KHTML, like Gecko; compatible; Googlebot/2.1; +http://www.google.com/bot.html) Chrome/145.0.0.0 Safari/537.36' };
let bad = 0, good = 0; const ok = (c, m) => { if (c) good++; else { bad++; console.log('FAILED  ' + m); } };
const pool = async (list, n, f) => { const q = [...list.entries()]; await Promise.all(Array.from({ length: n }, async () => { for (let e; (e = q.shift());) await f(e[1], e[0]); })); };

(async () => {
  await new Promise(r => srv.listen(0, r)); const B = `http://flyntro.test:${srv.address().port}/`;   // (not "localhost": there index.html always opens the app)
  const b = await chromium.launch({ args: ['--host-resolver-rules=MAP flyntro.test 127.0.0.1', '--no-proxy-server'] });
  const open = async (o, set) => { const c = await b.newContext(o), p = await c.newPage(); p.errs = []; p.on('pageerror', e => p.errs.push(e.message)); await p.route(u => u.hostname !== 'flyntro.test', r => r.abort()); if (set) await set(p, c); return p; };
  const device = k => k === 'pc' || k === 'googlepc' ? { userAgent: UA[k], viewport: { width: 1366, height: 768 } } : { userAgent: UA[k], viewport: k === 'ipad' ? { width: 820, height: 1180 } : { width: 412, height: 915 }, hasTouch: true, isMobile: true };

  /* 1: who gets which page */
  const PAGES = fs.readdirSync(path.join(ROOT, 'landing/texts')).map(f => f.slice(0, -4).replace(/^en$/, 'download')).sort();
  const who = [   // device, languages of the browser, address, where it ends, opened as installed app
    ['pc', 'en-US', '', 'download'], ['pc', 'de-DE', '', 'de'], ['pc', 'es-ES', '', 'es'], ['pc', 'es-MX', '', 'es-419'], ['pc', 'es', '', 'es'], ['pc', 'pt-BR', '', 'pt-br'], ['pc', 'pt-PT', '', 'pt'], ['pc', 'zh-TW', '', 'zh-tw'],
    ['pc', 'zh-Hant-HK', '', 'zh-tw'], ['pc', 'zh-CN', '', 'zh-cn'], ['pc', 'nb-NO', '', 'no'], ['pc', 'sr-Latn-RS', '', 'sr'], ['pc', 'in-ID', '', 'id'], ['pc', 'hi-IN', '', 'download'], ['pc', 'hi-IN,sq,en', '', 'sq'], ['pc', 'en-GB,sq', '', 'download'],
    ['droid', 'fr-FR', '', 'fr'], ['droid', 'sq-AL', '', 'sq'], ['droid', 'en-US', 'de', 'de'], ['droid', 'de-DE', 'download', 'download'], ['google', 'en-US', '', 'download'], ['googlepc', 'en-US', '', 'download'], ['google', 'en-US', 'ja', 'ja'],
    ['iphone', 'de-DE', '', ''], ['iphone', 'en-US', 'download', ''], ['iphone', 'de-DE', 'de', 'de'], ['ipad', 'it-IT', '', ''], ['ipad', 'it-IT', 'it', 'it'],
    ['droid', 'en-US', '', '', 1], ['droid', 'de-DE', 'de', '', 1], ['droid', 'en-US', 'download', '', 1], ['iphone', 'de-DE', 'de', '', 1]];
  const rules = pool(who, 3, async ([d, langs, from, to, installed]) => {
    const p = await open(device(d), async (p, c) => {
      await p.addInitScript(l => { Object.defineProperty(navigator, 'languages', { get: () => l }); Object.defineProperty(navigator, 'language', { get: () => l[0] }); }, langs.split(','));
      if (installed) await p.addInitScript(() => { const m = window.matchMedia.bind(window); window.matchMedia = q => /display-mode: standalone/.test(q) ? { matches: true, addEventListener() {}, addListener() {} } : m(q); });
      await p.route('**/*.{js,bin,webp}', r => r.abort());
    });
    await p.goto(B + from, { waitUntil: 'domcontentloaded' }).catch(() => {}); const name = `${d}${installed ? ' (installed app)' : ''}, ${langs}: /${from}`;
    await p.waitForURL(u => u.pathname === '/' + to, { timeout: 8000 }).catch(() => {}); await p.waitForLoadState('domcontentloaded'); await p.waitForTimeout(250);
    const at = new URL(p.url()).pathname; ok(at === '/' + to, `${name} ends at ${at}, not /${to}`);
    if (at !== '/' + to) { /* told above */ } else if (to) {
      const s = await p.evaluate(() => { const v = q => [...document.querySelectorAll(q)].map(e => e.getClientRects().length > 0); return { badge: v('.badge'), open: v('.open'), qr: v('.qr'), href: document.querySelector('.open').getAttribute('href') }; }), ios = d === 'iphone' || d === 'ipad', pc = d === 'pc' || d === 'googlepc';
      ok(s.badge.every(x => x === !ios) && s.open.every(x => x === ios) && s.qr[0] === pc && s.href === '/', `${name}: buttons ${JSON.stringify(s)}`);
    } else ok(await p.evaluate(() => !!document.querySelector('#authBox')), `${name}: this is not the app`);
    await p.context().close();
  });

  /* 2: every page */
  try { require('child_process').execFileSync('node', [path.join(ROOT, 'landing/build.mjs'), '--check'], { stdio: 'pipe' }); ok(true); } catch (e) { ok(false, String(e.stdout || e).trim()); }
  const list = (fs.readFileSync(path.join(ROOT, 'index.html'), 'utf8').match(/var PAGES = ' ([^']*) ';/) || [])[1] || '', map = fs.readFileSync(path.join(ROOT, 'sitemap.xml'), 'utf8'), heads = {};
  ok(JSON.stringify(list.split(' ').sort()) === JSON.stringify(PAGES.filter(p => p !== 'download')), 'index.html does not know the same pages: run node landing/build.mjs');
  // the icon: every page names the same version of it (the number behind "?"), and /favicon.ico is there for everybody who does not read the page
  const icons = ['index.html', 'landing/page.html', '404.html', 'auth.html'].map(f => [...fs.readFileSync(path.join(ROOT, f), 'utf8').matchAll(/rel="(?:icon|apple-touch-icon)"[^>]*href="([^"?]+)(\?\d+)?"/g)].map(m => (file('/' + m[1].replace(/^\//, '')) ? '' : m[1] + ' missing ') + (m[2] || 'no number')));
  ok(icons.every(x => x.length) && new Set(icons.flat()).size === 1 && /^\?\d+$/.test(icons[0][0]) && file('/favicon.ico'), 'icons: ' + JSON.stringify(icons));
  const pages = pool(PAGES, 4, async name => {
    const p = await open({ viewport: { width: 1366, height: 768 }, reducedMotion: 'reduce' }, p => p.route('**/landing-*.js', r => r.abort()));   // (without the Earth: quicker, and it has no words)
    await p.goto(B + name); await p.evaluate(() => document.fonts.ready);
    const h = heads[name] = await p.evaluate(() => { const a = (q, k) => [...document.querySelectorAll(q)].map(e => e.getAttribute(k));
      return { lang: document.documentElement.lang, title: document.title, desc: a('meta[name=description]', 'content')[0], canonical: a('link[rel=canonical]', 'href'), alt: [...document.querySelectorAll('link[rel=alternate]')].map(e => e.hreflang + ' ' + e.getAttribute('href')).sort(),
        data: a('script[type="application/ld+json"]', 'x').length && JSON.parse(document.querySelector('script[type="application/ld+json"]').textContent)['@graph'].length, langs: a('.lang a', 'href'), now: document.querySelector('.lang a[aria-current]').getAttribute('href'),
        files: [...a('img', 'src'), ...a('link[rel~=icon],link[rel=stylesheet],link[rel=apple-touch-icon]', 'href'), ...a('script[src]', 'src'), ...a('footer a', 'href').filter(x => !/^mailto/.test(x))], h1: document.querySelectorAll('h1').length, left: document.body.innerText.match(/\{\{|undefined/) }; });
    ok(h.canonical.length === 1 && h.canonical[0] === SITE + name, `${name}: canonical ${h.canonical}`); ok(h.now === name && h.langs.length === PAGES.length && h.langs.every(x => PAGES.includes(x)), `${name}: list of languages`);
    ok(h.title && h.desc && h.h1 === 1 && !h.left && h.data === 2, `${name}: title, description, headline or data`); ok(map.includes(`<loc>${SITE}${name}</loc>`), `${name}: not in sitemap.xml`);
    for (const f of new Set(h.files)) ok(file('/' + f), `${name}: ${f} does not exist`);
    // the headline: w of build.mjs must be as wide as the longest line and not much wider (else it is too small on phones)
    const w = await p.evaluate(async () => { const h = document.querySelector('h1'), w = +h.style.getPropertyValue('--w'); h.style.setProperty('font-size', '100px', 'important'); await document.fonts.ready; await new Promise(r => setTimeout(r, 120)); const m = Math.max(...[...h.children].map(e => { const g = document.createRange(); g.selectNodeContents(e); return g.getBoundingClientRect().width / 100; })); h.style.removeProperty('font-size'); return [w, +m.toFixed(2)]; });
    ok(w[0] >= w[1] && w[0] < w[1] + .35, `${name}: the headline is ${w[1]} letter heights wide, landing/build.mjs says w: ${w[0]}`);
    await p.evaluate(() => document.querySelectorAll('.faq details').forEach(d => d.open = true));
    for (const [W, H] of [[1920, 1080], [1366, 768], [1280, 1024], [1024, 768], [768, 1024], [412, 915], [360, 740], [320, 640]]) {
      await p.setViewportSize({ width: W, height: H }); await p.waitForTimeout(40);
      const r = await p.evaluate(() => { const o = [], sw = document.documentElement.scrollWidth - innerWidth; if (sw > 0) o.push(`${sw} px wider than the screen`);
        for (const e of document.querySelectorAll('h1>*,h2,h3,p,summary,.pt b,.pt span,.more,footer a,footer small')) { const box = e.closest('.pt,.qr,.step,.two>div,.faq,.end,.sec,.hero,.wrap,.lang').getBoundingClientRect(), g = document.createRange(); g.selectNodeContents(e); const q = g.getBoundingClientRect(); if (q.width && (q.right > box.right + 1 || q.left < box.left - 1)) o.push(`"${e.textContent.slice(0, 30)}" comes out of its box by ${Math.round(Math.max(q.right - box.right, box.left - q.left))} px`); }
        const q = document.querySelector(innerWidth > 900 ? '.more' : '.badge').getBoundingClientRect(); if (q.bottom > innerHeight) o.push(`${innerWidth > 900 ? '"How it works"' : 'the Google Play button'} is ${Math.round(q.bottom - innerHeight)} px under the first screen`); return o; });
      ok(!r.length, `${name} ${W}x${H}: ${r.join(' | ')}`);
      if (SHOTS && (W === 1366 || W === 412)) { await p.evaluate(() => Promise.all([...document.images].map(i => { i.loading = 'eager'; return i.decode().catch(() => {}); }))); await p.screenshot({ path: path.join(SHOTS, `${name}-${W}.png`), fullPage: true }); }
    }
    ok(!p.errs.length, `${name}: ${p.errs[0]}`); await p.context().close();
  });

  /* 3: with the Earth (one computer, one phone), and without JavaScript */
  const more = (async () => {
    for (const [k, n] of [['pc', 'download'], ['droid', 'sq']]) { const p = await open(device(k)); await p.goto(B + n); await p.waitForSelector('#earth.on', { timeout: 20000 }).catch(() => {}); ok(await p.evaluate(() => !!document.querySelector('#earth.on')) && !p.errs.length, `${k} /${n}: the Earth does not come up ${p.errs[0] || ''}`);
      // the light of the sky fades out by itself: no straight line where the first screen ends (owner, 2027-01-01)
      await p.addStyleTag({ content: '#earth,#fly,.wrap,.sec{visibility:hidden}' }); const v = p.viewportSize(), png = (await p.screenshot({ fullPage: true, clip: { x: Math.round(v.width * .6), y: v.height - 8, width: 100, height: 16 } })).toString('base64');
      const step = await p.evaluate(async s => { const i = new Image(); i.src = 'data:image/png;base64,' + s; await i.decode(); const c = document.createElement('canvas'), g = c.getContext('2d'); c.width = 100; c.height = 16; g.drawImage(i, 0, 0); const sum = y => g.getImageData(0, y, 100, 8).data.reduce((n, x, j) => n + (j % 4 < 3 ? x : 0), 0) / 800; return Math.abs(sum(0) - sum(8)); }, png);
      ok(step < 4, `${k} /${n}: a line in the sky where the first screen ends (step ${step.toFixed(1)})`); await p.context().close(); }
    const p = await open({ ...device('pc'), javaScriptEnabled: false }); await p.goto(B); ok((await p.locator('a[href="/download"]').count()) === 1, 'without JavaScript: no way from / to /download'); await p.goto(B + 'download'); ok(await p.locator('.faq summary').first().isVisible(), 'without JavaScript: /download is empty'); await p.context().close();
  })();
  await Promise.all([rules, pages, more]);
  const all = Object.values(heads); ok(all.every(h => JSON.stringify(h.alt) === JSON.stringify(all[0].alt)) && all[0].alt.length >= PAGES.length + 1, 'the pages do not name the same languages (hreflang)');
  for (const a of all[0].alt) ok(PAGES.includes(a.split(SITE)[1]), 'hreflang names a page that does not exist: ' + a); ok(new Set(all.map(h => h.title)).size === all.length && new Set(all.map(h => h.desc)).size === all.length, 'two pages have the same title or description');
  console.log(bad ? `${bad} FAILED, ${good} ok` : `ok: ${good} checks, ${PAGES.length} pages`); await b.close(); srv.close(); process.exit(bad ? 1 : 0);
})().catch(e => { console.error(e); process.exit(1); });
