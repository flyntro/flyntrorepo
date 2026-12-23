// End-to-end: a second account made on a device that already has one is deleted at once (never kept). Usage: node tests/device-e2e.cjs
// (helpers copied from start-e2e.cjs)
// The profile loads at once (it does not wait for the location);
// FLY tapped early waits ("Searching…" + "Finding your location…") and starts by itself; a location that never answers shows the
// lock screen with a hint after 12 s, and its button asks again. Usage (repo root, emulators running): node tests/start-e2e.cjs
const { chromium } = require('playwright');
const geoMock = require('./geo-mock.cjs');
const http = require('http'), fs = require('fs'), path = require('path');
const ROOT = path.join(__dirname, '..'), PORT = 8777;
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
const SHOT = process.env.SHOTS || null;
const shot = (p, n) => SHOT ? p.screenshot({ path: path.join(SHOT, n + '.png') }) : null;

// geolocation for the test: localStorage.test_geo = 'slow' (every answer 8 s late) or 'never' (the first request never answers)
const GEO = `(() => { const g = navigator.geolocation; if (!g) return; const orig = g.getCurrentPosition.bind(g); window.__geoCalls = 0;
  g.getCurrentPosition = (ok, bad, o) => { const n = ++window.__geoCalls, mode = localStorage.getItem('test_geo') || '';
    if (mode === 'never' && n === 1) return;
    setTimeout(() => orig(ok, bad, o), mode === 'slow' ? 8000 : 0); }; })();`;

(async () => {
  const browser = await chromium.launch();
  const ctx = await browser.newContext({ viewport: { width: 420, height: 800 }, geolocation: { latitude: 41.33, longitude: 19.82 }, permissions: ['geolocation'] });
  await geoMock(ctx); const p = await ctx.newPage(); p.errs = []; p.on('pageerror', e => p.errs.push(e.message));
  const signup = async (email, name) => {
    await p.goto(`http://127.0.0.1:${PORT}/`); await p.click('#tabSignup');
    await p.fill('#aName', name); await p.fill('#aEmail', email); await p.fill('#aPass', 'password123');
    await p.check('#chkAge'); await p.check('#chkTerms');
    await Promise.all([p.waitForNavigation({ timeout: 60000 }), p.click('#aSubmit')]);
  };
  try {
    const a = 'dva' + Date.now() + '@test.dev', b = 'dvb' + Date.now() + '@test.dev';
    await signup(a, 'Ana'); await geoMock.confirmMail(p);
    await p.waitForSelector('#profile.open', { timeout: 90000 });
    await p.fill('#pfAge', '30'); await p.click('#pfGender button[data-v="f"]'); await p.check('#pfAge18'); await p.check('#pfTerms');
    await p.waitForFunction(() => !/Finding/.test(document.getElementById('pfPlace').textContent), null, { timeout: 30000 });
    await p.click('#pfSave');
    await p.waitForFunction(() => window.__T && window.__T.me, null, { timeout: 120000 });
    await p.evaluate(async () => { await window.__fb.signOut(window.__fb.auth); localStorage.removeItem('flyntro_session'); });
    console.log('A ok'); await signup(b, 'Bea'); console.log('B signed up'); await geoMock.confirmMail(p).catch(() => {});
    await p.waitForFunction(() => !document.getElementById('devGate').hidden, null, { timeout: 90000 });
    await p.waitForFunction(() => !document.getElementById('devNew').hidden, null, { timeout: 20000 }).catch(() => {});
    check(await p.evaluate(() => !document.getElementById('devNew').hidden), 'the gate says the new account was not kept');
    await p.waitForFunction(() => /LOG IN AS ANA/.test(document.getElementById('devOut').textContent), null, { timeout: 10000 }).catch(() => {});
    check(/LOG IN AS ANA/.test(await p.textContent('#devOut')), 'the button names the account that owns the phone (' + (await p.textContent('#devOut')).trim() + ')');
    check(await p.evaluate(() => document.getElementById('devBan').hidden), 'no red ban line while the phone is not banned');
    await shot(p, 'dev-owner');
    const r = await p.evaluate(async (b) => { const f = window.__fb; try { await f.signInWithEmailAndPassword(f.auth, b, 'password123'); return 'still there'; } catch (e) { return e.code; } }, b);
    check(r === 'auth/user-not-found' || r === 'auth/invalid-credential', 'the second account was deleted from sign-in (' + r + ')');
    const r2 = await p.evaluate(async (a) => { const f = window.__fb; try { await f.signInWithEmailAndPassword(f.auth, a, 'password123'); return 'ok'; } catch (e) { return e.code; } }, a);
    check(r2 === 'ok', 'the first account still works');
    // the admin pauses, then closes the account: devices/{id}.pause / .banned → a new account sees the red line and the reason on a red button
    const dev = await p.evaluate(() => localStorage.getItem('flyntro_dev'));
    const setDev = fields => fetch(`http://127.0.0.1:8080/v1/projects/demo-flyntro/databases/(default)/documents/devices/${dev}?` + Object.keys(fields).map(k => 'updateMask.fieldPaths=' + k).join('&'),
      { method: 'PATCH', headers: { authorization: 'Bearer owner', 'content-type': 'application/json' }, body: JSON.stringify({ fields }) });
    const again = async (nm) => {
      await p.evaluate(async () => { await window.__fb.signOut(window.__fb.auth); localStorage.removeItem('flyntro_session'); });
      await signup('dv' + nm + Date.now() + '@test.dev', nm); await geoMock.confirmMail(p).catch(() => {});
      await p.waitForFunction(() => !document.getElementById('devGate').hidden, null, { timeout: 90000 });
      await p.waitForFunction(() => !document.getElementById('devBan').hidden, null, { timeout: 15000 }).catch(() => {});
    };
    check((await setDev({ pause: { timestampValue: new Date(Date.now() + 2.5 * 864e5).toISOString() } })).ok, 'phone paused in the emulator');
    await again('Cora');
    check(await p.evaluate(() => !document.getElementById('devBan').hidden && document.getElementById('devOut').classList.contains('ban')), 'paused: red line + red button');
    check(/SUSPENDED · 3 DAYS LEFT/.test(await p.textContent('#devOut')), 'paused: button says how long (' + (await p.textContent('#devOut')).trim() + ')');
    check(await p.evaluate(() => !document.querySelector('#devOut .devav') && !document.getElementById('devWho').hidden && /Ana/.test(document.getElementById('devWho').textContent)), 'red: no photo on the button, name + photo under it');
    await shot(p, 'dev-paused');
    check((await setDev({ banned: { booleanValue: true } })).ok, 'phone banned in the emulator');
    await again('Dina');
    check(/ACCOUNT CLOSED/.test(await p.textContent('#devOut')) && !/LOG IN/.test(await p.textContent('#devOut')), 'closed: button says ACCOUNT CLOSED (' + (await p.textContent('#devOut')).trim() + ')');
    check(await p.evaluate(() => /closed/.test(document.getElementById('devBan').textContent)), 'closed: the red line says it was closed');
    await shot(p, 'dev-banned');
    check(!p.errs.length, 'no page errors ' + JSON.stringify(p.errs).slice(0, 300));
  } catch (e) { console.log('FAIL ' + e.message); fails++; }
  await browser.close(); srv.close();
  console.log(fails ? fails + ' FAILED' : 'ALL OK'); process.exit(fails ? 1 : 0);
})();
