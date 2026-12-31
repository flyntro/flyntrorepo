// End-to-end: the start of the web app when the location is slow. The profile loads at once (it does not wait for the location);
// FLY tapped early waits ("Searching…" + "Finding your location…") and starts by itself; a location that never answers shows the
// lock screen with a hint after 12 s, and its button asks again. Usage (repo root, emulators running): node tests/start-e2e.cjs
const { chromium } = require('playwright');
const geoMock = require('./geo-mock.cjs');
const http = require('http'), fs = require('fs'), path = require('path');
const ROOT = path.join(__dirname, '..'), PORT = 8774;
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
  await geoMock(ctx);   // fixed city answers (see geo-mock.cjs)
  await ctx.addInitScript(GEO);
  const p = await ctx.newPage(); p.errs = [];
  p.on('pageerror', e => p.errs.push(e.message));
  p.on('console', m => { if (m.type() === 'error' && !/favicon|404|net::ERR|Failed to load resource|429/.test(m.text())) p.errs.push('console: ' + m.text().slice(0, 200)); });
  try {
    // the login page needs neither the 3D library nor the map (2026-12-23): it opens and works without them, and "Continue with Google" opens its window at once
    await ctx.route('**/lib/**', r => r.abort());
    await p.goto(`http://127.0.0.1:${PORT}/`);
    await p.waitForSelector('#aSubmit', { state: 'visible', timeout: 5000 }); await p.waitForFunction(() => window.__fb, null, { timeout: 20000 }); await sleep(1500);
    const [pop] = await Promise.all([p.waitForEvent('popup', { timeout: 10000 }).catch(() => null), p.click('#aGoogle')]);
    check(!!pop, 'login page without the 3D library: Continue with Google opens its window');
    if (pop) await pop.close();
    check(p.errs.length === 0, 'login page: no page errors' + (p.errs.length ? ': ' + p.errs.join(' | ') : ''));
    await ctx.unroute('**/lib/**');
    // a normal sign-up first (email confirmed through the Auth emulator, profile saved)
    await p.goto(`http://127.0.0.1:${PORT}/`);
    // Forgot password: the app asks our photos Worker for the designed email first (/v1/mail, faked in geo-mock), in the app language
    await p.fill('#aEmail', 'someone@test.dev'); await p.click('#aForgot');
    await p.waitForFunction(() => /\S/.test(document.getElementById('aErr').textContent), null, { timeout: 20000 });
    check(ctx.mailCalls.some(c => c.body && c.body.k === 'reset' && c.body.email === 'someone@test.dev' && c.body.lang === 'en' && !c.auth), 'forgot password: our email server is asked first ' + JSON.stringify(ctx.mailCalls));
    await p.click('#tabSignup');
    await p.fill('#aName', 'Ana'); await p.fill('#aEmail', 'ana' + Date.now() + '@test.dev'); await p.fill('#aPass', 'password123');
    await p.check('#chkAge'); await p.check('#chkTerms');
    await Promise.all([p.waitForNavigation({ timeout: 60000 }), p.click('#aSubmit')]);
    const gr = await require('./geo-mock.cjs').confirmMail(p);
    check(ctx.mailCalls.some(c => c.body && c.body.k === 'verify' && c.auth), 'sign-up: the confirmation email is asked from our email server with the sign-in');
    check(gr.lockedAtFirst && gr.waited > 5000, 'new account: "1 hour to confirm" sheet, GOT IT opens only after 10 s (waited ' + Math.round(gr.waited / 1000) + ' s)');
    check(await p.evaluate(() => document.getElementById('mailGate').hidden), 'the app is not locked during the first hour');
    await p.waitForSelector('#profile.open', { timeout: 90000 });
    await p.fill('#pfAge', '30'); await p.click('#pfGender button[data-v="f"]'); await p.check('#pfAge18'); await p.check('#pfTerms');
    await p.waitForFunction(() => !/Finding/.test(document.getElementById('pfPlace').textContent), null, { timeout: 30000 });
    await p.click('#pfSave');
    await p.waitForFunction(() => window.__T && window.__T.me && document.getElementById('overlay').classList.contains('hide'), null, { timeout: 120000 });
    check(true, 'signed up with a profile');

    // 1) slow location: the profile is there before the location; FLY waits and then starts by itself
    await p.evaluate(() => localStorage.setItem('test_geo', 'slow'));
    await p.reload();
    await p.waitForFunction(() => window.__T && window.__T.me, null, { timeout: 30000 });
    check(await p.evaluate(() => !window.__T.myLoc), 'the profile loads while the location is still being found');
    await p.waitForFunction(() => document.getElementById('overlay').classList.contains('hide'), null, { timeout: 15000 });
    check(await p.evaluate(() => !window.__T.myLoc), 'the globe opens (after 6 s) although the location is not there yet');
    await p.click('#flyBtn');
    await sleep(400);
    const st = await p.evaluate(() => ({ busy: document.getElementById('flyBtn').classList.contains('busy'), text: document.body.innerText }));
    check(st.busy, 'FLY tapped early: the button says Searching…');
    check(/Finding your location/.test(st.text), 'the status line says "Finding your location…"');
    check(!/still loading/i.test(st.text), 'no "Your profile is still loading" message');
    await shot(p, 'start-1-waiting');
    await p.waitForFunction(() => window.__T.myLoc && window.__T.finding && window.__T.finding.fs, null, { timeout: 20000 });
    check(true, 'the search starts by itself once the location is found');
    const q = await p.evaluate(async () => { const f = window.__fb; return (await f.getDoc(f.doc(f.db, 'queue', f.auth.currentUser.uid))).exists(); });
    check(q, 'the queue document is written (live search)');
    await p.click('#flyBtn'); await sleep(600);
    check(await p.evaluate(() => !window.__T.finding && !document.getElementById('flyBtn').classList.contains('busy')), 'tapping again stops it');

    // 2) a location request that never answers: lock screen with a hint after 12 s; its button asks again
    await p.evaluate(() => localStorage.setItem('test_geo', 'never'));
    await p.reload();
    await p.waitForFunction(() => document.getElementById('overlay').classList.contains('hide'), null, { timeout: 15000 });
    await p.click('#flyBtn');
    await p.waitForFunction(() => !document.getElementById('locGate').hidden, null, { timeout: 15000 });
    const gm = await p.evaluate(() => document.getElementById('locMsg').textContent);
    check(/Finding your location/.test(gm) && /tap Allow/.test(gm), 'after 12 s the lock screen explains what to do: ' + JSON.stringify(gm.slice(0, 60)));
    await shot(p, 'start-2-gate');
    await p.click('#locBtn');
    await p.waitForFunction(() => document.getElementById('locGate').hidden && window.__T.myLoc, null, { timeout: 15000 });
    check(true, 'TRY AGAIN asks once more; the location is found and the lock screen closes');
    await p.waitForFunction(() => window.__T.finding && window.__T.finding.fs, null, { timeout: 15000 });
    check(true, 'the FLY tapped before starts by itself');
    await p.click('#flyBtn'); await sleep(400);
    check(p.errs.length === 0, 'no page errors' + (p.errs.length ? ': ' + p.errs.join(' | ') : ''));

    // 2b) the phone gives no position at all, but the internet connection tells the city: the app opens without the lock screen
    const byIp = route => new URL(route.request().url()).searchParams.get('latitude') ? route.fallback()
      : route.fulfill({ status: 200, contentType: 'application/json', headers: { 'access-control-allow-origin': '*' }, body: JSON.stringify({ latitude: 41.33, longitude: 19.82, city: 'Tirana', locality: 'Tirana', countryCode: 'AL' }) });
    await ctx.route('https://api.bigdatacloud.net/**', byIp);
    await p.evaluate(() => { localStorage.setItem('test_geo', 'never'); localStorage.removeItem('flyntro_geocell'); });
    await p.reload();
    await p.waitForFunction(() => window.__T && window.__T.myLoc, null, { timeout: 30000 });
    const ipl = await p.evaluate(() => ({ l: window.__T.myLoc, gate: !document.getElementById('locGate').hidden, sign: document.getElementById('country').textContent }));
    check(ipl.l.ip && ipl.l.city === 'Tirana' && !ipl.gate && /Tirana/.test(ipl.sign), 'no position from the phone: the city comes from the internet connection ' + JSON.stringify(ipl));
    await p.evaluate(() => localStorage.removeItem('test_geo')); await ctx.unroute('https://api.bigdatacloud.net/**', byIp);   // (only this one: the fixed answers of geo-mock stay)
    // 2c) the city service is busy: still the city of the last time when the person is near it, not the nearest city of the app's own list (it can be in another country)
    const busy = route => route.fulfill({ status: 429, headers: { 'access-control-allow-origin': '*' }, body: '' });
    await ctx.route('https://api.bigdatacloud.net/**', busy);
    const last = async (dLat, name) => {
      await p.evaluate(([la, n]) => localStorage.setItem('flyntro_geocell', JSON.stringify({ c: la + ',19.82', p: { city: n, country: 'Albania', lat: la, lng: 19.82 } })), [41.34 + dLat, name]);   // (the test phone is at 41.33, 19.82)
      await p.reload(); await p.waitForFunction(() => window.__T && window.__T.myLoc, null, { timeout: 30000 });
      return p.evaluate(() => window.__T.myLoc.city);
    };
    const nearBy = await last(.1, 'Lasttown'), farOff = await last(2, 'Farville');   // 12 km and 220 km away
    check(nearBy === 'Lasttown' && farOff !== 'Farville', 'no answer about the city: the city of the last time counts while I am near it ' + JSON.stringify([nearBy, farOff]));
    await ctx.unroute('https://api.bigdatacloud.net/**', busy); await p.evaluate(() => localStorage.removeItem('flyntro_geocell'));
    await p.waitForFunction(() => window.__fb && window.__T.me, null, { timeout: 30000 });   // (signed in again after the reload, before Delete account is tapped)
    // 3) Delete account long after signing in: Firebase would refuse it, so nothing may be removed before; right after a sign-in it works
    const dialogs = []; p.on('dialog', d => { dialogs.push(d.type() + ': ' + d.message()); d.accept(); });
    const userDoc = () => p.evaluate(async () => { const f = window.__fb; return (await f.getDoc(f.doc(f.db, 'users', f.auth.currentUser.uid))).exists(); });
    await p.evaluate(() => { const n = Date.now; Date.now = () => n() + 10 * 60000; });   // 10 minutes later
    await p.evaluate(() => document.getElementById('aDel').click()); await sleep(1500);
    check(dialogs.some(d => /^alert: For safety, log out, log in again/.test(d)), 'old sign-in: "log in again" message' + ' ' + JSON.stringify(dialogs));
    check(await userDoc(), 'old sign-in: the profile was NOT deleted');
    // the browser holds a session, but Firebase has no signed-in person (its storage was emptied): it must not look as if the account was deleted
    const nd = dialogs.length, signedOut = await p.evaluate(async () => {
      const a = window.__fb.auth, u = a.currentUser; a.currentUser = null;
      document.getElementById('aDel').click(); await new Promise(r => setTimeout(r, 2500)); a.currentUser = u;
      return { back: !!u && a.currentUser === u, session: !!localStorage.getItem('flyntro_session') };
    });
    check(signedOut.back && signedOut.session && dialogs.slice(nd).some(d => /^alert: For safety, log out, log in again/.test(d)), 'not signed in to Firebase: "log in again", and this device keeps its session ' + JSON.stringify([signedOut, dialogs.slice(nd)]));
    check(await userDoc(), 'not signed in to Firebase: the profile was NOT deleted');
    await p.evaluate(() => { location.reload(); });   // (Date.now back to normal)
    await p.waitForFunction(() => window.__T && window.__T.me, null, { timeout: 30000 });
    const uid2 = await p.evaluate(() => window.__fb.auth.currentUser.uid);
    // the photos server does not do its part (three tries): nothing is deleted and the person is told
    ctx.meStatus = 403; const nd2 = dialogs.length; await p.evaluate(() => document.getElementById('aDel').click());
    for (let i = 0; i < 40 && !dialogs.slice(nd2).some(d => d.startsWith('alert')); i++) await sleep(250);
    check(ctx.meCalls === 3 && dialogs.slice(nd2).some(d => /^alert: Something went wrong/.test(d)) && await userDoc(), 'the photos server refuses: an error is shown and the account stays ' + JSON.stringify([ctx.meCalls, dialogs.slice(nd2)]));
    ctx.meStatus = 200;
    await Promise.all([p.waitForNavigation({ timeout: 60000 }), p.evaluate(() => document.getElementById('aDel').click())]);
    const gone = await fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:lookup?key=fake-key', { method: 'POST', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify({ localId: [uid2] }) }).then(r => r.json());
    check(!gone.users && ctx.meCalls === 4, 'right after signing in: Delete account removes the photos, then the account');
  } catch (e) { check(false, 'error: ' + (e && e.message || e)); await shot(p, 'start-error'); }
  // 4) the first hour is over and the email is still not confirmed: the app locks until it is
  const c2 = await browser.newContext({ viewport: { width: 420, height: 800 }, geolocation: { latitude: 41.33, longitude: 19.82 }, permissions: ['geolocation'] });
  await geoMock(c2); await c2.addInitScript(GEO);
  const q = await c2.newPage();
  try {
    await q.goto(`http://127.0.0.1:${PORT}/`);
    await q.click('#tabSignup');
    await q.fill('#aName', 'Lea'); await q.fill('#aEmail', 'lea' + Date.now() + '@test.dev'); await q.fill('#aPass', 'password123');
    await q.check('#chkAge'); await q.check('#chkTerms');
    await Promise.all([q.waitForNavigation({ timeout: 60000 }), q.click('#aSubmit')]);
    await q.waitForSelector('#graceSheet.open', { timeout: 90000 });
    const uid = await q.evaluate(() => window.__fb.auth.currentUser.uid);
    await q.evaluate(u => localStorage.setItem('flyntro_grace_' + u, String(Date.now() - 1000)), uid);   // (as if the hour ended: the app keeps its end on the device)
    await q.reload();
    await q.waitForFunction(() => !document.getElementById('mailGate').hidden, null, { timeout: 90000 });
    check(await q.evaluate(() => !document.getElementById('graceSheet').classList.contains('open')), 'after the hour: the app is locked (verify your email)');
    const r = await fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:update?key=fake-key', { method: 'POST', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify({ localId: uid, emailVerified: true }) });
    if (!r.ok) throw Error('verify email ' + r.status);
    await q.click('#mailBtn');
    await q.waitForSelector('#profile.open', { timeout: 90000 });
    check(await q.evaluate(() => document.getElementById('mailGate').hidden), 'confirmed: the app opens again');
  } catch (e) { check(false, 'lock after the hour: ' + (e && e.message || e)); await shot(q, 'grace-error'); }
  await browser.close(); srv.close();
  console.log(fails ? fails + ' FAILED' : 'all passed'); process.exit(fails ? 1 : 0);
})();
