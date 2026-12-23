// End-to-end: the blue tick. Bora asks for a pose, takes the selfie; the administrator sees it next to her profile photos and approves; the tick shows.
// photos.flyntro.com (/v1/v, /v1/vadm, /v1/admin, /v1/p) is replaced by a small fake with the same answers as photos-worker/worker.js.
// Usage (repo root, emulators running): node tests/verify-e2e.cjs   (SHOTS=<folder> saves screenshots)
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
  if (!s.includes(init)) throw Error('fbInit() changed: update tests/verify-e2e.cjs');
  s = s.replace(init, "  const auth = A.getAuth(app); A.connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true }); F.connectFirestoreEmulator(db, '127.0.0.1', 8080);\n  fb = Object.assign({ auth, db }, A, F); window.__fb = fb; return fb;");
  if (!s.includes('\nrealtimeInit();\n')) throw Error('the realtimeInit() call changed: update tests/verify-e2e.cjs');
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

async function user(browser, name, gender, lat, lng, login) {
  const ctx = await browser.newContext({ viewport: { width: 420, height: 800 }, geolocation: { latitude: lat, longitude: lng }, permissions: ['geolocation'] });
  await geoMock(ctx);   // fixed city answers (see geo-mock.cjs)
  await fakePhotos(ctx);
  const p = await ctx.newPage(); p.errs = [];
  p.on('pageerror', e => p.errs.push(e.message)); p.on('response', r => { if (r.status() >= 400) p.errs.push(r.status() + ' ' + r.request().method() + ' ' + r.url().slice(0, 160)); });
  p.on('console', m => { if (m.type() === 'error' && !/favicon|404|net::ERR/.test(m.text())) p.errs.push('console: ' + m.text().slice(0, 200)); });
  await p.goto(`http://127.0.0.1:${PORT}/`);
  if (login) {
    await p.fill('#aEmail', login); await p.fill('#aPass', 'password123');
    await Promise.all([p.waitForNavigation({ timeout: 60000 }), p.click('#aSubmit')]);
    await p.waitForSelector('#profile.open', { timeout: 90000 });
  } else {
  await p.click('#tabSignup');
  await p.fill('#aName', name); await p.fill('#aEmail', name.toLowerCase() + Date.now() + '@test.dev'); await p.fill('#aPass', 'password123');
  await p.check('#chkAge'); await p.check('#chkTerms');
  await Promise.all([p.waitForNavigation({ timeout: 60000 }), p.click('#aSubmit')]);
  // new email accounts must confirm their email first: the gate shows, we confirm it in the Auth emulator, the gate notices by itself
  const { uid } = await require('./geo-mock.cjs').confirmMail(p);
  await p.waitForSelector('#profile.open', { timeout: 90000 });
  }
  await p.fill('#pfAge', '30'); await p.click(`#pfGender button[data-v="${gender}"]`);
  await p.check('#pfAge18'); await p.check('#pfTerms');
  await p.waitForFunction(() => !/Finding/.test(document.getElementById('pfPlace').textContent), null, { timeout: 30000 });
  await p.click('#pfSave');
  await p.waitForFunction(() => window.__T && window.__T.me && document.getElementById('overlay').classList.contains('hide'), null, { timeout: 120000 });
  p.ctx = ctx; return p;
}



// the fake verification store (shared by all browsers, like the real server)
const V = new Map();   // uid -> {pose, posed, status, at, selfie, why}
const uidOf = auth => { try { return JSON.parse(Buffer.from(auth.split('.')[1], 'base64url').toString()).user_id; } catch (e) { return null; } };
async function fakePhotos(ctx) {
  await ctx.route(/https:\/\/photos\.flyntro\.com\/v1\/(v|vadm|admin|p)(\/.*)?(\?.*)?$/, async route => {
    const r = route.request(), u = new URL(r.url()), seg = u.pathname.split('/').filter(Boolean), me = uidOf((r.headers().authorization || '').slice(7));
    const json = (status, o) => route.fulfill({ status, contentType: 'application/json', headers: { 'access-control-allow-origin': '*' }, body: JSON.stringify(o) });
    if (!me) return json(401, { error: 'sign in' });
    const info = x => x ? { status: x.status, pose: x.pose, posed: x.posed, at: x.at, why: x.why || '', left: x.status === 'pose' ? Math.max(0, x.posed + 900000 - Date.now()) : 0 } : { status: 'none' };
    const m = r.method();
    if (seg[1] === 'v') {
      const x = V.get(me);
      if (m === 'GET') return json(200, info(x));
      if (m === 'POST') { if (x && x.status === 'pending') return json(409, { error: 'waiting', ...info(x) }); const n = { pose: (x ? x.pose + 7 : 5) % 20, posed: Date.now(), status: 'pose', at: Date.now() }; V.set(me, n); return json(200, info(n)); }
      if (m === 'PUT') { if (!x || x.status !== 'pose') return json(409, { error: 'Ask for a pose first' }); x.status = 'pending'; x.at = Date.now(); x.selfie = r.postDataBuffer(); x.type = r.headers()['content-type']; return json(200, info(x)); }
      V.set(me, undefined); V.delete(me); return json(200, { status: 'none' });
    }
    if (seg[1] === 'vadm') {
      if (me !== ADMIN) return json(403, { error: 'administrator only' });
      if (seg.length === 2) return json(200, { list: [...V].filter(([, x]) => x.status === 'pending').map(([uid, x]) => ({ uid, pose: x.pose, posed: x.posed, at: x.at })) });
      const x = V.get(seg[2]);
      if (m === 'GET') return x && x.selfie ? route.fulfill({ status: 200, contentType: x.type || 'image/jpeg', headers: { 'access-control-allow-origin': '*' }, body: x.selfie }) : json(404, { error: 'no selfie' });
      if (m === 'PUT') { if (x) { x.status = seg[3]; x.selfie = null; let b = {}; try { b = r.postDataJSON() || {}; } catch (e) {} x.why = b.why || ''; } return json(200, { ok: true }); }
    }
    if (seg[1] === 'admin') return json(200, { photos: [] });
    return json(404, { error: 'no photo' });
  });
}
const ADMIN = 'YfAjaQigwqR7ME1eQBSKUQdfmGQ2';
const SHOT = process.env.SHOTS || null;
const shot = (p, n) => SHOT ? p.screenshot({ path: path.join(SHOT, n + '.png') }) : null;
(async () => {
  const emu = (p, b) => fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/' + p + '?key=fake-key', { method: 'POST', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify(b) });
  const acct = { localId: ADMIN, email: 'admin@test.dev', password: 'password123', emailVerified: true, displayName: 'Mendur' };
  let r = await emu('projects/demo-flyntro/accounts', acct); if (!r.ok) r = await emu('accounts:update', acct);
  if (!r.ok) throw Error('admin account ' + r.status);
  for (const c of ['users', 'mod', 'priv']) await fetch(`http://127.0.0.1:8080/v1/projects/demo-flyntro/databases/(default)/documents/${c}/${ADMIN}`, { method: 'DELETE', headers: { authorization: 'Bearer owner' } });
  const browser = await chromium.launch();
  try {
    const bora = await user(browser, 'Bora', 'f', 42.46, 21.47);
    const boraUid = await bora.evaluate(() => window.__fb.auth.currentUser.uid);
    await bora.click('#btnSettings'); await bora.waitForSelector('[data-act="verify"]', { timeout: 5000 });
    check(/Get the blue tick/.test(await bora.innerText('[data-act="verify"]')), 'Settings: "Verified profile" row (not verified yet)');
    await bora.click('[data-act="verify"]'); await bora.waitForSelector('#vSheet.open #vStart', { timeout: 10000 }); await sleep(500);
    check((await bora.$$('#vBody .vex img.pose')).length === 4, 'the sheet shows example poses'); await shot(bora, 'v1-intro');
    await bora.click('#vStart'); await bora.waitForSelector('#vBody .vpose', { timeout: 10000 }); await sleep(400);
    const pose = await bora.innerText('#vBody .vpose');
    check(pose.length > 10 && /Time left: 1[45]:/.test(await bora.innerText('#vLeft')), 'a random pose with 15 minutes: "' + pose + '"'); await shot(bora, 'v2-pose');
    check(!(await bora.$('#vNew')) && !/another pose/i.test(await bora.innerText('#vBody')), 'no "Give me another pose" button');
    const jpg = Buffer.from((await bora.evaluate(() => { const c = document.createElement('canvas'); c.width = 300; c.height = 400; const g = c.getContext('2d'); g.fillStyle = '#c96'; g.fillRect(0, 0, 300, 400); return c.toDataURL('image/jpeg', 0.8); })).split(',')[1], 'base64');
    await bora.setInputFiles('#vFile', { name: 'selfie.jpg', mimeType: 'image/jpeg', buffer: jpg });
    await bora.waitForFunction(() => /Waiting for review/.test(document.getElementById('vBody').innerText), null, { timeout: 15000 }); await sleep(300);
    check(V.get(boraUid) && V.get(boraUid).status === 'pending' && V.get(boraUid).selfie.length > 100, 'the selfie reached the server and waits for review'); await shot(bora, 'v3-pending');
    await bora.click('#vClose'); await bora.click('#closeSettings');
    const self = await bora.evaluate(async () => { try { await window.__fb.setDoc(window.__fb.doc(window.__fb.db, 'users', window.__fb.auth.currentUser.uid), { vf: true }, { merge: true }); return true; } catch (e) { return false; } });
    check(!self, 'nobody can give themselves the tick');

    // FLY flights: 10 without the blue tick (a warning from the 5th, then FLY stops)
    const setFlights = n => fetch(`http://127.0.0.1:8080/v1/projects/demo-flyntro/databases/(default)/documents/flights/${boraUid}`, { method: 'PATCH', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify({ fields: { n: { integerValue: String(n) } } }) });
    const reopen = async n => {
      await setFlights(n); await bora.reload(); await bora.waitForFunction(() => document.getElementById('overlay').classList.contains('hide'), null, { timeout: 60000 });
      await bora.waitForFunction(() => window.__T && window.__T.me, null, { timeout: 60000 }); await sleep(1200);
    };
    await reopen(5); await bora.click('#flyBtn'); await bora.waitForSelector('#flySheet.open', { timeout: 10000 }); await sleep(450);
    check(/5 flights left/.test(await bora.innerText('#flsTitle')) && /verify your profile after 10 flights/.test(await bora.innerText('#flsText')) && /For safety, verification is required/.test(await bora.innerText('#flySheet')) && (await bora.$$('#flsDots i.on')).length === 5, 'after 5 flights FLY reminds: "5 flights left", verify after 10, verification is required'); await shot(bora, 'v3b-flights-5');
    await bora.click('#flsLater'); await sleep(600);
    check(await bora.evaluate(() => document.getElementById('flyBtn').classList.contains('busy')), '"Not now, fly" still searches'); await bora.click('#flyBtn'); await sleep(400);
    await reopen(10);
    check(await bora.waitForFunction(() => { const b = document.getElementById('flyBtn'); return b.classList.contains('verify') && /VERIFY TO FLY/.test(b.innerText); }, null, { timeout: 15000 }).then(() => true, () => false), 'after 10 flights the FLY pill says VERIFY TO FLY'); await sleep(300); await shot(bora, 'v3c-flights-10');
    await bora.click('#flyBtn'); await bora.waitForSelector('#vSheet.open', { timeout: 10000 });
    await bora.waitForFunction(() => /Waiting for review/.test(document.getElementById('vBody').innerText), null, { timeout: 15000 });
    check(!(await bora.$('#flySheet.open')) && !(await bora.evaluate(() => document.getElementById('flyBtn').classList.contains('busy'))), 'VERIFY TO FLY opens the verification straight away (no search)'); await bora.click('#vClose');

    const adm = await user(browser, 'Mendur', 'm', 42.66, 21.17, 'admin@test.dev');
    await adm.click('#btnSettings'); await adm.waitForSelector('[data-act="admin"]', { timeout: 5000 }); await adm.click('[data-act="admin"]');
    await adm.waitForSelector('#adTabs [data-t="verify"]', { timeout: 15000 }); await adm.click('#adTabs [data-t="verify"]');
    await adm.waitForFunction(() => /Bora/.test(document.getElementById('adList').innerText), null, { timeout: 15000 });
    check((await adm.innerText('#adList')).includes(pose), 'Admin → Verify lists Bora with the pose she got'); await sleep(500); await shot(adm, 'v4-admin-list');
    await adm.click('#adList .adrow'); await adm.waitForSelector('#admUser.open #auSelf', { timeout: 15000 });
    await adm.waitForFunction(() => /url\(/.test(document.getElementById('auSelf').style.backgroundImage), null, { timeout: 10000 });
    check(await adm.evaluate(() => !!document.querySelector('.advf img.pose') && !!document.querySelector('.advf .pics')), 'the person page shows the selfie, the pose and the profile photos together'); await sleep(400); await shot(adm, 'v5-admin-person');
    await adm.click('[data-a="vok"]'); await adm.waitForSelector('#admAsk.open'); await adm.click('#aaOk');
    await adm.waitForFunction(() => /Verified ✓/.test(document.getElementById('auBody').innerText), null, { timeout: 15000 });
    check(V.get(boraUid).status === 'ok' && !V.get(boraUid).selfie, 'approved: the selfie is deleted on the server');
    const vf = await (await fetch(`http://127.0.0.1:8080/v1/projects/demo-flyntro/databases/(default)/documents/users/${boraUid}`, { headers: { authorization: 'Bearer owner' } })).json();
    check(vf.fields && vf.fields.vf && vf.fields.vf.booleanValue === true, 'users/{uid}.vf = true (the blue tick)');
    await bora.reload(); await bora.waitForFunction(() => window.__T && window.__T.me && window.__T.me.vf === true, null, { timeout: 60000 });
    await bora.waitForFunction(() => document.getElementById('overlay').classList.contains('hide'), null, { timeout: 60000 });
    await bora.click('#btnSettings'); await bora.waitForSelector('#stBody .stp .vtick', { timeout: 5000 });
    check(/You have the blue tick/.test(await bora.innerText('[data-act="verify"]')), 'Bora sees the tick next to her name in Settings'); await sleep(400); await shot(bora, 'v6-verified');
    await bora.click('#stBody .stp [data-tk="v"]'); await bora.waitForSelector('#tkSheet.open', { timeout: 3000 }); await sleep(400);
    check(/Verified profile/.test(await bora.textContent('#tkSheet')) && /with a photo/.test(await bora.textContent('#tkSheet')) && !(await bora.$('#gal.open')), 'a tap on the blue tick says the profile was verified with a photo');
    await bora.click('#tkOk'); await sleep(400);
    await bora.click('#stBody .stp .nm span'); await bora.waitForSelector('#galVf:not([hidden]) .vtick', { timeout: 5000 });
    check(/Verified/.test(await bora.innerText('#galVf')) && !(await bora.$('#galName .vtick')), 'and on her profile as others see it: "✓ Verified" at the bottom'); await sleep(500); await shot(bora, 'v7-profile');
    await bora.click('#galClose'); await bora.click('#closeSettings').catch(() => {}); await sleep(400);
    check(await bora.evaluate(() => /^FLY$/.test(document.getElementById('flyBtn').innerText.trim())), 'verified: the pill says FLY again');
    await bora.click('#flyBtn'); await sleep(1500);
    check(!(await bora.$('#flySheet.open')) && await bora.evaluate(() => document.getElementById('flyBtn').classList.contains('busy')), 'verified: FLY searches again after 10 flights'); await bora.click('#flyBtn');
    for (const p of [bora, adm]) { const e = p.errs.filter(x => !/40[134]|409|429|v1\/mail|status of 503/.test(x)); check(!e.length, 'no page errors ' + e.slice(0, 3).join(' | ')); }
  } catch (e) { check(false, 'error: ' + (e && e.stack || e)); }
  await browser.close(); srv.close();
  console.log(fails ? fails + ' FAILED' : 'ALL OK'); process.exit(fails ? 1 : 0);
})();
