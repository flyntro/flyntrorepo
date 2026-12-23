// Security: HTML/script in every text another person controls (profile fields, messages, replies) must show as text, never run. Two browsers + emulators.
// Usage (repo root, emulators running): node tests/xss-e2e.cjs
const { chromium } = require('playwright');
const geoMock = require('./geo-mock.cjs');
const http = require('http'), fs = require('fs'), path = require('path'), os = require('os');
const ROOT = path.join(__dirname, '..'), PORT = 8779;
/** index.html with Firebase pointed at the local emulators (demo project) and a few internals exposed for the checks */
function page() {
  let s = fs.readFileSync(path.join(ROOT, 'index.html'), 'utf8');
  s = s.replace(/const APP_CHECK_KEY = [^;]*;/, 'const APP_CHECK_KEY = null;');
  s = s.replace(/const FIREBASE_CONFIG = \{[^}]*\};/, "const FIREBASE_CONFIG = { apiKey: 'fake-key', authDomain: 'demo-flyntro.firebaseapp.com', projectId: 'demo-flyntro', appId: '1:1:web:1' };");
  const init = "  fb = Object.assign({ auth: A.getAuth(app), db }, A, F); return fb;";
  if (!s.includes(init)) throw Error('fbInit() changed: update tests/xss-e2e.cjs');
  s = s.replace(init, "  const auth = A.getAuth(app); A.connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true }); F.connectFirestoreEmulator(db, '127.0.0.1', 8080);\n  fb = Object.assign({ auth, db }, A, F); window.__fb = fb; return fb;");
  if (!s.includes('\nrealtimeInit();\n')) throw Error('the realtimeInit() call changed: update tests/xss-e2e.cjs');
  return s.replace('\nrealtimeInit();\n', '\nrealtimeInit();\nwindow.__T = { S, get me() { return me; }, realChats, get chatView() { return chatView; }, get finding() { return finding; }, save };\nwindow.mySearchAvoid = () => mySearch().avoid;\n');
}
const HTML = page();
const types = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.woff2': 'font/woff2', '.json': 'application/json', '.bin': 'application/octet-stream', '.png': 'image/png', '.svg': 'image/svg+xml', '.webmanifest': 'application/manifest+json' };
const srv = http.createServer((q, r) => {
  const u = decodeURIComponent(q.url.split('?')[0]);
  if (u === '/' || u === '/index.html') { r.writeHead(200, { 'content-type': 'text/html', 'cache-control': 'no-store' }); r.end(HTML); return; }
  const f = path.join(ROOT, path.normalize(u));
  if (!f.startsWith(ROOT)) { r.writeHead(404); r.end(); return; }
  fs.readFile(f, (e, b) => { if (e) { r.writeHead(404); r.end(); return; } r.writeHead(200, { 'content-type': types[path.extname(f)] || 'application/octet-stream', 'cache-control': 'no-store' }); r.end(b); });
}).listen(PORT, '127.0.0.1');
const sleep = ms => new Promise(r => setTimeout(r, ms));
let fails = 0; const check = (ok, msg) => { console.log((ok ? 'ok   ' : 'FAIL ') + msg); if (!ok) fails++; };

async function user(browser, name, gender, lat, lng) {
  const ctx = await browser.newContext({ viewport: { width: 420, height: 800 }, geolocation: { latitude: lat, longitude: lng }, permissions: ['geolocation'] });
  await geoMock(ctx);   // fixed city answers (see geo-mock.cjs)
  const p = await ctx.newPage(); p.errs = [];
  p.on('pageerror', e => p.errs.push(e.message)); p.on('response', r => { if (r.status() >= 400) p.errs.push(r.status() + ' ' + r.request().method() + ' ' + r.url().slice(0, 160)); });
  p.on('console', m => { if (m.type() === 'error' && !/favicon|404|net::ERR/.test(m.text())) p.errs.push('console: ' + m.text().slice(0, 200)); });
  await p.goto(`http://127.0.0.1:${PORT}/`);
  await p.click('#tabSignup');
  await p.fill('#aName', name); await p.fill('#aEmail', name.toLowerCase() + Date.now() + '@test.dev'); await p.fill('#aPass', 'password123');
  await p.check('#chkAge'); await p.check('#chkTerms');
  await Promise.all([p.waitForNavigation({ timeout: 60000 }), p.click('#aSubmit')]);
  // new email accounts must confirm their email first: the gate shows, we confirm it in the Auth emulator, the gate notices by itself
  const { uid } = await require('./geo-mock.cjs').confirmMail(p);
  await p.waitForSelector('#profile.open', { timeout: 90000 });
  await p.fill('#pfAge', '30'); await p.click(`#pfGender button[data-v="${gender}"]`);
  await p.check('#pfAge18'); await p.check('#pfTerms');
  await p.waitForFunction(() => !/Finding/.test(document.getElementById('pfPlace').textContent), null, { timeout: 30000 });
  await p.click('#pfSave');
  await p.waitForFunction(() => window.__T && window.__T.me && document.getElementById('overlay').classList.contains('hide'), null, { timeout: 120000 });
  p.ctx = ctx; return p;
}

const SHOT = process.env.SHOTS || null;   // a folder for screenshots (optional)
const shot = (p, n) => SHOT ? p.screenshot({ path: path.join(SHOT, n + '.png') }) : null;
const listText = p => p.evaluate(() => document.getElementById('chatList').innerText);
async function hold(p, sel) { const b = await p.$(sel), r = await b.boundingBox(); await p.mouse.move(r.x + r.width / 2, r.y + r.height / 2); await p.mouse.down(); await sleep(800); await p.mouse.up(); }
const bubbles = p => p.evaluate(() => [...document.querySelectorAll('#messages .bubble:not(.sys)')].map(e => e.textContent));


const X = n => `"><img src=x onerror=__xss('${n}')>`;   // (≤ 40 letters, so it passes the rules for a name)
(async () => {
  await fetch('http://127.0.0.1:8080/emulator/v1/projects/demo-flyntro/databases/(default)/documents', { method: 'DELETE' });
  const browser = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  try {
    const a = await user(browser, 'Arta', 'f', 42.6629, 21.1655), b = await user(browser, 'Blerim', 'm', 51.5072, -0.1276);
    const hits = []; for (const p of [a, b]) { await p.exposeFunction('__xss', n => hits.push(n)); }
    // B puts HTML into every text field of its profile (what a modified app could write)
    const bad = { name: X('name'), city: X('city'), country: X('country'), bio: X('bio'), from: X('from'), work: X('work'), talk: X('talk'),
      langs: [X('lang')], ints: [X('int')], here: [X('here')], photo: 'https://example.invalid/x.png?a"><img src=x onerror=__xss(1)>' };
    const wr = await b.evaluate(async bad => { const f = window.__fb; try { await f.updateDoc(f.doc(f.db, 'users', f.auth.currentUser.uid), bad); return 'ok'; } catch (e) { return e.code || e.message; } }, bad);
    console.log('     B wrote the bad profile: ' + wr);
    if (wr !== 'ok') { bad.photo = ''; delete bad.photo; const w2 = await b.evaluate(async bad => { const f = window.__fb; try { await f.updateDoc(f.doc(f.db, 'users', f.auth.currentUser.uid), bad); return 'ok'; } catch (e) { return e.code || e.message; } }, bad); console.log('     without photo: ' + w2); }
    await b.reload(); await b.waitForFunction(() => window.__T && window.__T.me && document.getElementById('overlay').classList.contains('hide'), null, { timeout: 120000 });
    await a.click('#flyBtn'); await sleep(700); await b.click('#flyBtn');
    await Promise.all([a, b].map(p => p.waitForSelector('#sheet.open', { timeout: 150000 })));
    check(true, 'paired and landed');
    await b.fill('#msg', X('msg')); await b.press('#msg', 'Enter');
    await a.waitForFunction(() => document.getElementById('messages').innerText.includes('onerror'), null, { timeout: 20000 });
    check(true, 'A sees the message as text');
    // a reply that quotes the bad message, and a quote whose text and author were written by hand
    await b.evaluate(async x => { const f = window.__fb, cv = window.__T.chatView, me = f.auth.currentUser.uid; const ref = f.doc(f.db, 'chats', cv.id);
      const d = (await f.getDoc(ref)).data(); const r = (d.r && d.r[me]) || []; r.push({ i: 'zz' + Date.now(), t: x, a: Date.now(), q: { i: r[0] ? r[0].i : 'q', t: x, w: x } });
      await f.updateDoc(ref, { ['r.' + me]: r, lastText: x, lastFrom: me, lastId: r[r.length - 1].i, updatedAt: f.serverTimestamp() }); }, X('quote'));
    await sleep(2500);
    await a.click('#pAvatar'); await a.waitForSelector('#gal.open'); await sleep(800);
    await a.click('#galClose'); await sleep(300);
    await a.click('#reportBtn'); await sleep(500); await a.keyboard.press('Escape'); await a.evaluate(() => document.getElementById('rmodal').classList.remove('open'));
    await a.click('#closeSheet'); await sleep(500); if (!(await a.evaluate(() => document.getElementById('chats').classList.contains('open')))) await a.click('#btnChats'); await a.waitForSelector('#chats.open'); await sleep(900);
    await hold(a, '#chatList .crow'); await a.waitForSelector('#cmodal.open', { timeout: 3000 }); await sleep(300);
    await a.click('#cPick [data-a=del]'); await sleep(400);
    await a.mouse.click(210, 40); await sleep(400);
    // B: own Settings card and profile view (self)
    await b.click('#closeSheet'); await sleep(500); await b.evaluate(() => document.getElementById('btnSettings').click()); await sleep(800);
    await b.evaluate(() => { const c = document.querySelector('[data-act=viewme]'); if (c) c.click(); }); await sleep(800);
    await b.evaluate(() => { const c = document.querySelector('[data-act=profile]'); if (c) c.click(); }); await sleep(1200);
    const imgs = await Promise.all([a, b].map(p => p.evaluate(() => [...document.querySelectorAll('img')].filter(i => /^x$|example\.invalid/.test(i.getAttribute('src') || '')).length)));
    check(!hits.length, 'no script from other people ran ' + hits.join(','));
    check(imgs[0] === 0 && imgs[1] === 0, 'no injected <img> in the page (A ' + imgs[0] + ', B ' + imgs[1] + ')');
  } catch (e) { console.log('FAIL', e.message); fails++; }
  finally { await browser.close(); srv.close(); }
  console.log(fails ? fails + ' FAILED' : 'ALL OK'); process.exit(fails ? 1 : 0);
})();
