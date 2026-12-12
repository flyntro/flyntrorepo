// End-to-end: settings + filters are kept in the account (prefs/{uid}) and come back on another device. Usage (repo root, emulators running): node tests/prefs-e2e.cjs
// (helpers copied from start-e2e.cjs)
// The profile loads at once (it does not wait for the location);
// FLY tapped early waits ("Searching…" + "Finding your location…") and starts by itself; a location that never answers shows the
// lock screen with a hint after 12 s, and its button asks again. Usage (repo root, emulators running): node tests/start-e2e.cjs
const { chromium } = require('playwright');
const geoMock = require('./geo-mock.cjs');
const http = require('http'), fs = require('fs'), path = require('path');
const ROOT = path.join(__dirname, '..'), PORT = 8776;
function page() {
  let s = fs.readFileSync(path.join(ROOT, 'index.html'), 'utf8');
  s = s.replace(/const APP_CHECK_KEY = [^;]*;/, 'const APP_CHECK_KEY = null;');
  s = s.replace(/const FIREBASE_CONFIG = \{[^}]*\};/, "const FIREBASE_CONFIG = { apiKey: 'fake-key', authDomain: 'demo-flyntro.firebaseapp.com', projectId: 'demo-flyntro', appId: '1:1:web:1' };");
  const init = "  fb = Object.assign({ auth: A.getAuth(app), db }, A, F); return fb;";
  if (!s.includes(init)) throw Error('fbInit() changed: update tests/start-e2e.cjs');
  s = s.replace(init, "  const auth = A.getAuth(app); A.connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true }); F.connectFirestoreEmulator(db, '127.0.0.1', 8080);\n  fb = Object.assign({ auth, db }, A, F); window.__fb = fb; return fb;");
  if (!s.includes('\nrealtimeInit();\n')) throw Error('the realtimeInit() call changed: update tests/start-e2e.cjs');
  return s.replace('\nrealtimeInit();\n', '\nrealtimeInit();\nwindow.__T = { get me() { return me; }, get myLoc() { return myLoc; }, get finding() { return finding; } };\n');
}
const HTML = page();
const types = { '.html': 'text/html', '.js': 'text/javascript', '.json': 'application/json', '.bin': 'application/octet-stream', '.png': 'image/png', '.svg': 'image/svg+xml', '.webmanifest': 'application/manifest+json' };
const srv = http.createServer((q, r) => {
  const u = decodeURIComponent(q.url.split('?')[0]);
  if (u === '/' || u === '/index.html') { r.writeHead(200, { 'content-type': 'text/html', 'cache-control': 'no-store' }); r.end(HTML); return; }
  const f = path.join(ROOT, path.normalize(u));
  if (!f.startsWith(ROOT)) { r.writeHead(404); r.end(); return; }
  fs.readFile(f, (e, b) => { if (e) { r.writeHead(404); r.end(); return; } r.writeHead(200, { 'content-type': types[path.extname(f)] || 'application/octet-stream', 'cache-control': 'no-store' }); r.end(b); });
}).listen(PORT, '127.0.0.1');
const sleep = ms => new Promise(r => setTimeout(r, ms));
let fails = 0; const check = (ok, msg) => { console.log((ok ? 'ok   ' : 'FAIL ') + msg); if (!ok) fails++; };
const SHOT = process.env.SHOTS || null;
const shot = (p, n) => SHOT ? p.screenshot({ path: path.join(SHOT, n + '.png') }) : null;

// geolocation for the test: localStorage.test_geo = 'slow' (every answer 8 s late) or 'never' (the first request never answers)
const GEO = `(() => { const g = navigator.geolocation; if (!g) return; const orig = g.getCurrentPosition.bind(g); window.__geoCalls = 0;
  g.getCurrentPosition = (ok, bad, o) => { const n = ++window.__geoCalls, mode = localStorage.getItem('test_geo') || '';
    if (mode === 'never' && n === 1) return;
    setTimeout(() => orig(ok, bad, o), mode === 'slow' ? 8000 : 0); }; })();`;

(async () => {
  const browser = await browser0();
  async function browser0() { return chromium.launch(); }
  const mk = async () => { const ctx = await browser.newContext({ viewport: { width: 420, height: 800 }, geolocation: { latitude: 41.33, longitude: 19.82 }, permissions: ['geolocation'] });
    await geoMock(ctx); const p = await ctx.newPage(); p.errs = []; p.on('pageerror', e => p.errs.push(e.message)); return p; };
  const email = 'pref' + Date.now() + '@test.dev';
  try {
    const p = await mk();
    await p.goto(`http://127.0.0.1:${PORT}/`);
    await p.click('#tabSignup');
    await p.fill('#aName', 'Ana'); await p.fill('#aEmail', email); await p.fill('#aPass', 'password123');
    await p.check('#chkAge'); await p.check('#chkTerms');
    await Promise.all([p.waitForNavigation({ timeout: 60000 }), p.click('#aSubmit')]);
    await geoMock.confirmMail(p);
    await p.waitForSelector('#profile.open', { timeout: 90000 });
    await p.fill('#pfAge', '30'); await p.click('#pfGender button[data-v="f"]'); await p.check('#pfAge18'); await p.check('#pfTerms');
    await p.waitForFunction(() => !/Finding/.test(document.getElementById('pfPlace').textContent), null, { timeout: 30000 });
    await p.click('#pfSave');
    await p.waitForFunction(() => window.__T && window.__T.me && document.getElementById('overlay').classList.contains('hide'), null, { timeout: 120000 });
    // change settings the way the Settings page does
    await p.evaluate(() => { localStorage.setItem('flyntro_km', 'true'); localStorage.setItem('flyntro_clock24', 'true'); localStorage.setItem('flyntro_small', 'true'); localStorage.setItem('flyntro_novibrate', 'true'); });
    await p.click('#btnSettings'); await sleep(600);
    await p.evaluate(() => { const b = [...document.querySelectorAll('#settingsPanel [data-v="m"], #settingsPanel button')].find(x => x.textContent.trim() === 'Men'); if (b) b.click(); });
    await sleep(6000);
    const doc = await p.evaluate(async () => { const f = window.__fb; const s = await f.getDoc(f.doc(f.db, 'prefs', f.auth.currentUser.uid)); return s.exists() ? s.data() : null; });
    check(doc && doc.s && doc.s.set.km && doc.s.set.clock24 && doc.s.set.small && doc.s.set.novibrate, 'settings were written to prefs/{uid}: ' + JSON.stringify(doc && doc.s && doc.s.set));
    check(doc && doc.s.pref === 'm', 'Interested in = Men saved (' + (doc && doc.s.pref) + ')');
    // a second device (empty browser) logs in to the same account
    const q = await mk();
    await q.goto(`http://127.0.0.1:${PORT}/`);
    await q.fill('#aEmail', email); await q.fill('#aPass', 'password123');
    await Promise.all([q.waitForNavigation({ timeout: 60000 }), q.click('#aSubmit')]);
    await q.waitForFunction(() => window.__T && window.__T.me, null, { timeout: 120000 });
    await q.waitForFunction(() => localStorage.getItem('flyntro_km') === 'true', null, { timeout: 20000 }).catch(() => {});
    const got = await q.evaluate(() => ({ km: localStorage.getItem('flyntro_km'), c: localStorage.getItem('flyntro_clock24'), small: document.documentElement.classList.contains('small'), nv: localStorage.getItem('flyntro_novibrate') }));
    check(got.km === 'true' && got.c === 'true' && got.small && got.nv === 'true', 'second device got the settings: ' + JSON.stringify(got));
    // a change on the second device reaches the account
    await q.evaluate(() => localStorage.removeItem('flyntro_km')); await sleep(6000);
    const d2 = await q.evaluate(async () => { const f = window.__fb; const s = await f.getDoc(f.doc(f.db, 'prefs', f.auth.currentUser.uid)); return s.data(); });
    check(!d2.s.set.km && d2.s.set.clock24, 'change on the second device saved (km off, 24h still on)');
    // the first device picks it up at its next start
    await p.reload(); await p.waitForFunction(() => window.__T && window.__T.me, null, { timeout: 120000 }); await sleep(3000);
    check(await p.evaluate(() => !localStorage.getItem('flyntro_km') || localStorage.getItem('flyntro_km') === 'false'), 'first device took the newer copy after a restart');
    check(!p.errs.length && !q.errs.length, 'no page errors ' + JSON.stringify(p.errs.concat(q.errs)).slice(0, 300));
  } catch (e) { console.log('FAIL ' + e.message); fails++; }
  await browser.close(); srv.close();
  console.log(fails ? fails + ' FAILED' : 'ALL OK'); process.exit(fails ? 1 : 0);
})();
