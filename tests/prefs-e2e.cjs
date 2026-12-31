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
  return s.replace('\nrealtimeInit();\n', '\nrealtimeInit();\nwindow.__T = { get me() { return me; }, get myLoc() { return myLoc; }, get finding() { return finding; }, save, persist };\n');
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
    await p.evaluate(() => { localStorage.setItem('flyntro_km', 'true'); localStorage.setItem('flyntro_clock24', 'true'); localStorage.setItem('flyntro_novibrate', 'true'); });
    await p.click('#btnSettings'); await sleep(600);
    await p.evaluate(() => { const b = [...document.querySelectorAll('#settingsPanel [data-v="m"], #settingsPanel button')].find(x => x.textContent.trim() === 'Men'); if (b) b.click(); });
    await sleep(6000);
    const doc = await p.evaluate(async () => { const f = window.__fb; const s = await f.getDoc(f.doc(f.db, 'prefs', f.auth.currentUser.uid)); return s.exists() ? s.data() : null; });
    check(doc && doc.s && doc.s.set.km && doc.s.set.clock24 && !doc.s.set.small && doc.s.set.novibrate, 'settings were written to prefs/{uid}: ' + JSON.stringify(doc && doc.s && doc.s.set));
    check(doc && doc.s.pref === 'm', 'Interested in = Men saved (' + (doc && doc.s.pref) + ')');
    // a second device (empty browser) logs in to the same account
    const q = await mk();
    await q.goto(`http://127.0.0.1:${PORT}/`);
    await q.fill('#aEmail', email); await q.fill('#aPass', 'password123');
    await Promise.all([q.waitForNavigation({ timeout: 60000 }), q.click('#aSubmit')]);
    await q.waitForFunction(() => window.__T && window.__T.me, null, { timeout: 120000 });
    await q.waitForFunction(() => localStorage.getItem('flyntro_km') === 'true', null, { timeout: 20000 }).catch(() => {});
    const got = await q.evaluate(() => ({ km: localStorage.getItem('flyntro_km'), c: localStorage.getItem('flyntro_clock24'), nv: localStorage.getItem('flyntro_novibrate') }));
    check(got.km === 'true' && got.c === 'true' && got.nv === 'true', 'second device got the settings: ' + JSON.stringify(got));
    // a change on the second device reaches the account
    await q.evaluate(() => localStorage.removeItem('flyntro_km')); await sleep(6000);
    const d2 = await q.evaluate(async () => { const f = window.__fb; const s = await f.getDoc(f.doc(f.db, 'prefs', f.auth.currentUser.uid)); return s.data(); });
    check(!d2.s.set.km && d2.s.set.clock24, 'change on the second device saved (km off, 24h still on)');
    // the first device picks it up at its next start
    await p.reload(); await p.waitForFunction(() => window.__T && window.__T.me, null, { timeout: 120000 }); await sleep(3000);
    check(await p.evaluate(() => !localStorage.getItem('flyntro_km') || localStorage.getItem('flyntro_km') === 'false'), 'first device took the newer copy after a restart');
    // both devices are open and change something at the same time: nothing of either is lost (before, the later copy replaced the other one: a blocked person was open again)
    const acc = () => q.evaluate(async () => { const f = window.__fb; const s = await f.getDocFromServer(f.doc(f.db, 'prefs', f.auth.currentUser.uid)); return s.data().s; });
    const has = (x, k) => x.evaluate(k => window.__T.save[k].slice(), k);
    await p.evaluate(() => { __T.save.blocked.push('u_troll'); __T.save.pinned.push('u_pal'); __T.persist(); });
    await q.evaluate(() => { __T.save.muted.push('u_loud'); __T.persist(); localStorage.setItem('flyntro_km', 'true'); });
    await sleep(10000); let s1 = await acc();
    check(s1.blocked.includes('u_troll') && s1.pinned.includes('u_pal') && s1.muted.includes('u_loud') && s1.set.km && s1.set.clock24, 'two devices at the same time: the account has the changes of both ' + JSON.stringify([s1.blocked, s1.pinned, s1.muted, s1.set]));
    // the first device takes the block back while the other one still has it: it stays taken back, and the other device follows
    await p.evaluate(() => { __T.save.blocked = __T.save.blocked.filter(x => x !== 'u_troll'); __T.persist(); }); await sleep(5500);
    check((await has(p, 'muted')).includes('u_loud'), 'the first device got the change of the other one together with its own save');
    await q.evaluate(() => { __T.save.pinned.push('u_two'); __T.persist(); }); await sleep(5500); s1 = await acc();
    check(!s1.blocked.includes('u_troll') && s1.pinned.includes('u_two') && s1.pinned.includes('u_pal') && !(await has(q, 'blocked')).includes('u_troll'), 'an unblock on one device holds on both ' + JSON.stringify([s1.blocked, s1.pinned]));
    // changed without a connection to the other device's newest copy (closed app): put together at the next start
    await q.evaluate(() => { __T.save.blocked.push('u_bad'); __T.persist(); }); await sleep(5500);
    await p.evaluate(() => { const k = Object.keys(localStorage).find(x => x.startsWith('worldfly_v05')) || ''; if (k) { const v = JSON.parse(localStorage.getItem(k)); v.muted = (v.muted || []).concat('u_noise'); localStorage.setItem(k, JSON.stringify(v)); } window.__k = k; });
    await p.reload(); await p.waitForFunction(() => window.__T && window.__T.me, null, { timeout: 120000 }); await sleep(6500); s1 = await acc();
    check((await has(p, 'blocked')).includes('u_bad') && s1.blocked.includes('u_bad') && s1.muted.includes('u_noise') && s1.muted.includes('u_loud'), 'at the next start both changes are there ' + JSON.stringify([s1.blocked, s1.muted]));
    // a newer version of the app: it waits while something is open, and comes when the app returns to the screen with nothing open
    await p.waitForFunction(() => document.getElementById('overlay').classList.contains('hide'), null, { timeout: 120000 });
    await p.route('**/version.json*', r => r.fulfill({ contentType: 'application/json', body: '{"v":"99999999999999"}' }));
    const back = () => p.evaluate(() => document.dispatchEvent(new Event('visibilitychange')));
    await p.click('#btnSettings'); await p.waitForSelector('#settingsPanel.open'); await p.click('#settingsPanel .stpen, #settingsPanel [data-act="profile"]').catch(() => {}); await p.waitForSelector('#profile.open', { timeout: 5000 });
    await back(); await sleep(1500);
    check(!/v=9999/.test(p.url()) && await p.isVisible('#profile.open'), 'the update waits while Edit profile is open');
    await p.click('#pfClose'); await sleep(500); await p.click('#closeSettings'); await sleep(500);
    await Promise.all([p.waitForURL(/v=99999999999999/, { timeout: 15000 }).catch(() => {}), back()]);
    check(/v=99999999999999/.test(p.url()), 'nothing open: the newer version is loaded');
    check(!p.errs.length && !q.errs.length, 'no page errors ' + JSON.stringify(p.errs.concat(q.errs)).slice(0, 300));
  } catch (e) { console.log('FAIL ' + e.message); fails++; }
  await browser.close(); srv.close();
  console.log(fails ? fails + ' FAILED' : 'ALL OK'); process.exit(fails ? 1 : 0);
})();
