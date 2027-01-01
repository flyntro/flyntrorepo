// makes the 7 phone pictures of the Google Play page from the real web app (Firebase emulators running, see tests/README.md):
// W=405 H=720 node play-store/phone/shots.cjs play-store/phone/emma.jpg <out folder>   then copy the best fly-NN.png as phone-3-flight.png
const R = require('path').join(__dirname, '../..') + '/'; const { chromium } = require('playwright'); const geoMock = require(R + 'tests/geo-mock.cjs');
const http = require('http'), fs = require('fs'), path = require('path');
const [, , PHOTO, OUT] = process.argv, PORT = 8791, W = +process.env.W || 432, H = +process.env.H || 768, D = 1080 / W; fs.mkdirSync(OUT, { recursive: true });
let s = fs.readFileSync(R + 'index.html', 'utf8'); const rep = (a, b) => { if (!s.includes(a)) throw Error('missing ' + a); s = s.replace(a, () => b); };
// LANGS=1: the pictures of the 22 other languages (<out>/<Google Play language>/phone-N...png, texts of the people in texts.json), 24-hour clock and km as people there are used to
const LANGS = !!process.env.LANGS, TX = JSON.parse(fs.readFileSync(path.join(__dirname, 'texts.json'), 'utf8')), ONLY = (process.env.ONLY || '').split(',').filter(Boolean);
s = s.replace(/const APP_CHECK_KEY = [^;]*;/, 'const APP_CHECK_KEY = null;').replace(/const FIREBASE_CONFIG = \{[^}]*\};/, "const FIREBASE_CONFIG = { apiKey: 'fake-key', authDomain: 'demo-flyntro.firebaseapp.com', projectId: 'demo-flyntro', appId: '1:1:web:1' };");
rep("  fb = Object.assign({ auth: A.getAuth(app), db }, A, F); return fb;", "  const auth = A.getAuth(app); A.connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true }); F.connectFirestoreEmulator(db, '127.0.0.1', 8080);\n  fb = Object.assign({ auth, db }, A, F); window.__fb = fb; return fb;");
rep('\nfunction step(dt) {', '\nfunction step(dt) { if (window.__freeze) return; if (window.__fast) dt *= 4;');
rep('\nrealtimeInit();\n', '\nrealtimeInit();\nwindow.__T = { S, get me() { return me; }, updateSun };\n');
rep('sunDirection(Date.now() + clockOffset)', 'sunDirection(Date.now() + clockOffset + (window.__sun ?? 6.2) * 36e5)');
s = s.replace(/const TEXT_K = [\d.]+/, 'const TEXT_K = 1');   // (the Android app shows the normal text size)
const types = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.woff2': 'font/woff2', '.json': 'application/json', '.bin': 'application/octet-stream', '.png': 'image/png', '.svg': 'image/svg+xml', '.webmanifest': 'application/manifest+json' };
http.createServer((q, r) => { const u = decodeURIComponent(q.url.split('?')[0]); if (u === '/') { r.writeHead(200, { 'content-type': 'text/html', 'cache-control': 'no-store' }); return r.end(s); }
  fs.readFile(path.join(R, path.normalize(u)), (e, b) => { r.writeHead(e ? 404 : 200, { 'content-type': types[path.extname(u)] || 'application/octet-stream' }); r.end(b); }); }).listen(PORT, '127.0.0.1');
const sleep = ms => new Promise(r => setTimeout(r, ms)), t0 = Date.now(), log = (...a) => console.log(((Date.now() - t0) / 1e3).toFixed(0) + 's', ...a);
const CITY = { Paris: ['FR', 48.8566, 2.3522, 'Europe/Paris'], Tokyo: ['JP', 35.6762, 139.6503, 'Asia/Tokyo'] };
const J = b => ({ status: 200, contentType: 'application/json', headers: { 'access-control-allow-origin': '*' }, body: JSON.stringify(b) });
const own = { authorization: 'Bearer owner', 'content-type': 'application/json' }, DB = 'http://127.0.0.1:8080/v1/projects/demo-flyntro/databases/(default)/documents/';
let emma = '';
async function ctxOf(browser, city) {
  const o = city && CITY[city];
  const ctx = await browser.newContext({ viewport: { width: W, height: H }, deviceScaleFactor: D, hasTouch: true, isMobile: true, locale: 'en-US', ...(o ? { geolocation: { latitude: o[1], longitude: o[2] }, permissions: ['geolocation'] } : {}) });
  await geoMock(ctx);
  await ctx.addInitScript(() => { try { localStorage.setItem('flyntro_nfsnooze', String(Date.now())); } catch (e) {} });
  if (LANGS) await ctx.addInitScript(() => { try { localStorage.setItem('flyntro_clock24', '1'); localStorage.setItem('flyntro_km', '1'); } catch (e) {} });
  await ctx.route('https://cloudflare.com/cdn-cgi/trace', r => r.fulfill({ status: 200, headers: { 'access-control-allow-origin': '*' }, body: 'ts=' + Date.now() / 1e3 + '\nloc=US\n' }));
  await ctx.route('https://time.now/**', r => r.fulfill(J({ utc_datetime: new Date().toISOString() })));
  if (o) {
    await ctx.route('https://api.bigdatacloud.net/**', r => r.fulfill(J({ latitude: o[1], longitude: o[2], city, locality: city, countryCode: o[0] })));
    await ctx.route('https://geocoding-api.open-meteo.com/**', r => r.fulfill(J({ results: [{ name: city, country_code: o[0], latitude: o[1], longitude: o[2], feature_code: 'PPLC' }] })));
    await ctx.route('https://api.open-meteo.com/**', r => r.fulfill(J({ timezone: +new URL(r.request().url()).searchParams.get('longitude') > 50 ? 'Asia/Tokyo' : 'Europe/Paris' })));
    await ctx.route('https://photos.flyntro.com/v1/p/**', r => { const c = { 'access-control-allow-origin': '*', 'access-control-allow-headers': 'authorization, content-type, x-firebase-appcheck', 'access-control-allow-methods': 'GET, PUT, POST, DELETE' }; return r.request().method() === 'OPTIONS' ? r.fulfill({ status: 204, headers: c }) : r.fulfill({ status: 200, headers: { ...c, 'content-type': 'image/jpeg' }, body: fs.readFileSync(PHOTO) }); });
  }
  const p = await ctx.newPage(); p.on('pageerror', e => log('ERR', e.message)); await p.goto(`http://127.0.0.1:${PORT}/`); return p;
}
const list = () => Object.keys(TX).filter(l => l !== 'en-US' && (!ONLY.length || ONLY.includes(l)));
// the same moment of the flight in every language: the globe stands still, only the words of the hint change
async function flightAll(e) {
  await sleep(+process.env.FLYWAIT || 12000); await e.evaluate(() => { window.__freeze = true; document.getElementById('pinchHint').classList.add('show'); }); await sleep(1500);
  for (const l of list()) { fs.mkdirSync(path.join(OUT, l), { recursive: true }); const a = TX[l].app, t = JSON.parse(fs.readFileSync(R + 'i18n/' + a + '.json', 'utf8')), w = find(t, 'Pinch to zoom in or out');
    await e.evaluate(([w, a]) => { document.documentElement.lang = a; const h = document.getElementById('pinchHint'); h.classList.add('show'); h.lastChild.textContent = w; }, [w, a]); await sleep(450); await shot(e, l + '/phone-3-flight'); }
  await e.evaluate(() => { window.__freeze = false; window.__fast = true; });
}
const find = (o, k) => { if (typeof o[k] === 'string') return o[k]; for (const v of Object.values(o)) if (v && typeof v === 'object') { const x = find(v, k); if (x) return x; } return ''; };
async function langs(browser, e, k) {
  const id = [e.uid, k.uid].sort().join('_'), ready = p => p.waitForFunction(() => window.__T && window.__T.me && document.getElementById('overlay').classList.contains('hide'), null, { timeout: 45000 });
  const doc = await (await fetch(DB + 'chats/' + id, { headers: own })).json(), en = TX['en-US'].m;
  const login = await ctxOf(browser, null), setL = (p, a) => p.evaluate(a => localStorage.setItem('flyntro_lang', a), a);
  for (const l of list()) { const t = TX[l];
    const r = JSON.parse(JSON.stringify(doc.fields.r)); for (const u of Object.values(r.mapValue.fields)) for (const m of u.arrayValue.values) { const f = m.mapValue.fields; f.t.stringValue = t.m[en.indexOf(f.t.stringValue)]; }
    const a = await fetch(DB + 'chats/' + id + '?updateMask.fieldPaths=r&updateMask.fieldPaths=lastText', { method: 'PATCH', headers: own, body: JSON.stringify({ fields: { r, lastText: { stringValue: t.m[5] } } }) });
    const b = await fetch(DB + 'users/' + e.uid + '?updateMask.fieldPaths=bio', { method: 'PATCH', headers: own, body: JSON.stringify({ fields: { bio: { stringValue: t.bio } } }) }); if (!a.ok || !b.ok) throw Error('patch ' + a.status + b.status);
    await Promise.all([
      (async () => { await setL(login, t.app); await login.reload(); await sleep(3500); await shot(login, l + '/phone-1-login'); })(),
      (async () => { await setL(e, t.app); await e.goto(`http://127.0.0.1:${PORT}/`); await ready(e); await sleep(3000); await shot(e, l + '/phone-2-home'); await e.click('#btnFilt'); await sleep(1500); await shot(e, l + '/phone-6-filters'); await e.click('#btnFilt'); await sleep(900); await e.click('#btnSettings'); await sleep(1800); await shot(e, l + '/phone-7-settings'); })(),
      (async () => { await setL(k, t.app); await k.goto(`http://127.0.0.1:${PORT}/`); await ready(k); await sleep(600); await k.click('#btnChats'); await k.waitForSelector('#chats.open #chatList .crow'); await sleep(900); await k.click('#chatList .crow'); await k.waitForSelector('#sheet.open'); await k.waitForFunction(x => document.getElementById('messages').textContent.includes(x), t.m[0].slice(0, 6)); await sleep(3000); await shot(k, l + '/phone-4-chat'); await k.click('#pAvatar'); await sleep(2200); await shot(k, l + '/phone-5-profile'); })()]);
  }
}
const shot = async (p, n) => { await p.screenshot({ path: path.join(OUT, n + '.png') }); log(n); };
async function user(browser, name, g, age, bio, city) {
  const p = await ctxOf(browser, city); await p.click('#tabSignup'); await p.fill('#aName', name); await p.fill('#aEmail', name.toLowerCase() + '@example.com'); await p.fill('#aPass', 'password123'); await p.check('#chkAge'); await p.check('#chkTerms');
  await Promise.all([p.waitForNavigation({ timeout: 60000 }), p.click('#aSubmit')]); p.uid = (await geoMock.confirmMail(p)).uid;
  await p.waitForSelector('#profile.open', { timeout: 90000 }); await p.fill('#pfAge', String(age)); await p.click(`#pfGender button[data-v="${g}"]`);
  await p.evaluate(b => { document.getElementById('pfBio').value = b; }, bio); await p.check('#pfAge18'); await p.check('#pfTerms');
  await p.waitForFunction(() => !/Finding/.test(document.getElementById('pfPlace').textContent)); await p.click('#pfSave');
  if (name === 'Emma') { emma = p.uid; await sleep(2500);
    const sv = a => ({ arrayValue: { values: a.map(x => ({ stringValue: x })) } }), m = ['pics', 'vf', 'langs', 'ints', 'work', 'here'].map(f => 'updateMask.fieldPaths=' + f).join('&');
    const r = await fetch(DB + 'users/' + p.uid + '?' + m, { method: 'PATCH', headers: own, body: JSON.stringify({ fields: { pics: { arrayValue: { values: [1, 2, 3, 0].map(x => ({ integerValue: String(x) })) } }, vf: { booleanValue: true }, langs: sv(['fr', 'en']), ints: sv(['travel', 'photo', 'food']), here: sv(['friends']), work: { stringValue: 'Photographer' } } }) }); log('patch', r.status);
  }
  await p.waitForFunction(() => window.__T && window.__T.me, null, { timeout: 30000 }); await sleep(2500); await p.reload(); await p.waitForFunction(() => window.__T && window.__T.me && document.getElementById('overlay').classList.contains('hide'), null, { timeout: 45000 }); log(name, 'in'); return p;
}
(async () => {
  await fetch('http://127.0.0.1:8080/emulator/v1/projects/demo-flyntro/databases/(default)/documents', { method: 'DELETE' }); await fetch('http://127.0.0.1:9099/emulator/v1/projects/demo-flyntro/accounts', { method: 'DELETE', headers: own });
  const browser = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  try {
    const l = await ctxOf(browser, null); await sleep(4000); await shot(l, 'phone-1-login'); await l.context().close();
    const e = await user(browser, 'Emma', 'f', 30, 'Photographer from Paris. I love trying new food and learning Japanese. Ask me about the best cafés!', 'Paris');
    await sleep(3000); await shot(e, 'phone-2-home');
    if (process.env.SUN) for (const h of process.env.SUN.split(',')) { await e.evaluate(h => { window.__sun = +h; __T.updateSun(); }, h); await sleep(2500); await shot(e, 'sun' + h); }
    await e.click('#btnFilt'); await sleep(1500); await shot(e, 'phone-6-filters'); await e.click('#btnFilt'); await sleep(900);
    await e.click('#btnSettings'); await sleep(2500); await shot(e, 'phone-7-settings'); await e.evaluate(() => document.querySelector('#settingsPanel .x').click()); await sleep(900);
    if (process.env.STOP) return;
    const k = await user(browser, 'Kenji', 'm', 31, 'Hello from Tokyo!', 'Tokyo');
    await e.bringToFront(); await e.click('#flyBtn'); await sleep(1700); await k.click('#flyBtn');
    await e.waitForFunction(() => __T.S.mode === 'flying', null, { timeout: 40000 }); log('flying');
    if (LANGS) { await flightAll(e); } else for (let i = 0; i < 14 && !(await e.evaluate(() => document.getElementById('sheet').classList.contains('open'))); i++) { await sleep(1800); await shot(e, 'fly-' + String(i).padStart(2, '0')); }
    await k.evaluate(() => { window.__fast = true; }); await Promise.all([e, k].map(p => p.waitForSelector('#sheet.open', { timeout: 90000 }))); log('landed'); await sleep(1500);
    const say = async (p, t) => { await p.fill('#msg', t); await p.press('#msg', 'Enter'); await sleep(1300); };
    await say(k, 'Hi Emma! Greetings from Tokyo 👋'); await say(e, 'Hi Kenji! Bonjour from Paris 😊'); await say(k, 'I am learning French, can we practice a little?'); await say(e, 'Of course! And you can teach me some Japanese'); await say(k, 'Deal! What food should I try first in Paris?'); await sleep(1500); await say(e, 'Fresh croissants every morning, trust me 🥐');
    if (LANGS) return await langs(browser, e, k);
    await k.evaluate(() => document.activeElement.blur()); await sleep(2500); await shot(k, 'phone-4-chat');
    await k.click('#pAvatar'); await sleep(2500); await shot(k, 'phone-5-profile'); await k.click('#galMore'); await sleep(1200); await shot(k, 'profile-open');
  } catch (x) { console.log(x); } finally { await browser.close(); process.exit(); }
})();
