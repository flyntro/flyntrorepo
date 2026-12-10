// Profile photos end-to-end: two browsers against the Firebase emulators; photos.flyntro.com is replaced by a fake store in this test
// (the real Worker is tested in photos-worker/test.mjs). A adds 2 photos, B flies to A and sees A's main photo and the gallery.
// Usage (repo root, emulators running): node tests/photos-e2e.cjs
const { chromium } = require('playwright');
const http = require('http'), fs = require('fs'), path = require('path'), os = require('os');
const ROOT = path.join(__dirname, '..'), PORT = 8773;
/** index.html with Firebase pointed at the local emulators (demo project) and a few internals exposed for the checks */
function page() {
  let s = fs.readFileSync(path.join(ROOT, 'index.html'), 'utf8');
  s = s.replace(/const APP_CHECK_KEY = [^;]*;/, 'const APP_CHECK_KEY = null;');
  s = s.replace(/const FIREBASE_CONFIG = \{[^}]*\};/, "const FIREBASE_CONFIG = { apiKey: 'fake-key', authDomain: 'demo-flyntro.firebaseapp.com', projectId: 'demo-flyntro', appId: '1:1:web:1' };");
  const init = "  fb = Object.assign({ auth: A.getAuth(app), db }, A, F); return fb;";
  if (!s.includes(init)) throw Error('fbInit() changed: update tests/chat-e2e.cjs');
  s = s.replace(init, "  const auth = A.getAuth(app); A.connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true }); F.connectFirestoreEmulator(db, '127.0.0.1', 8080);\n  fb = Object.assign({ auth, db }, A, F); window.__fb = fb; return fb;");
  if (!s.includes('\nrealtimeInit();\n')) throw Error('the realtimeInit() call changed: update tests/chat-e2e.cjs');
  return s.replace('\nrealtimeInit();\n', '\nrealtimeInit();\nwindow.__T = { S, get me() { return me; }, realChats, get chatView() { return chatView; }, get finding() { return finding; }, save };\n');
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

async function user(browser, name, gender, lat, lng) {
  const ctx = await browser.newContext({ viewport: { width: 420, height: 800 }, geolocation: { latitude: lat, longitude: lng }, permissions: ['geolocation'] });
  await photoRoute(ctx);
  const p = await ctx.newPage(); p.errs = [];
  p.on('pageerror', e => p.errs.push(e.message)); p.on('response', r => { if (r.status() >= 400) p.errs.push(r.status() + ' ' + r.request().method() + ' ' + r.url().slice(0, 160)); });
  p.on('console', m => { if (m.type() === 'error' && !/favicon|404|net::ERR/.test(m.text())) p.errs.push('console: ' + m.text().slice(0, 200)); });
  await p.goto(`http://127.0.0.1:${PORT}/`);
  await p.click('#tabSignup');
  await p.fill('#aName', name); await p.fill('#aEmail', name.toLowerCase() + Date.now() + '@test.dev'); await p.fill('#aPass', 'password123');
  await p.check('#chkAge'); await p.check('#chkTerms');
  await Promise.all([p.waitForNavigation({ timeout: 60000 }), p.click('#aSubmit')]);
  // new email accounts must confirm their email first: the gate shows, we confirm it in the Auth emulator, the gate notices by itself
  await p.waitForFunction(() => !document.getElementById('mailGate').hidden, null, { timeout: 90000 });
  const uid = await p.evaluate(() => window.__fb.auth.currentUser.uid);
  const r = await fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:update?key=fake-key', { method: 'POST', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify({ localId: uid, emailVerified: true }) });
  if (!r.ok) throw Error('verify email ' + r.status);
  await p.click('#mailBtn');
  await p.waitForSelector('#profile.open', { timeout: 90000 });
  await p.fill('#pfAge', '30'); await p.click(`#pfGender button[data-v="${gender}"]`);
  await p.check('#pfAge18'); await p.check('#pfTerms');
  await p.waitForFunction(() => !document.getElementById('pfPlace').hidden, null, { timeout: 30000 });
  await p.click('#pfSave');
  await p.waitForFunction(() => window.__T && window.__T.me && document.getElementById('overlay').classList.contains('hide'), null, { timeout: 120000 });
  p.ctx = ctx; return p;
}


// fake photos.flyntro.com: same API as photos-worker/worker.js; refuses requests without a Firebase token
const store = new Map(); let calls = { put: 0, get: 0, noAuth: 0, snapPut: 0, snapGet: 0 }; const snaps = new Map();
const subOf = h => { try { return JSON.parse(Buffer.from((h || '').replace('Bearer ', '').split('.')[1], 'base64url')).user_id; } catch (e) { return null; } };
async function photoRoute(ctx) {
  await ctx.route('https://photos.flyntro.com/**', async route => {
    const q = route.request(), u = new URL(q.url()), seg = u.pathname.split('/').filter(Boolean), me = subOf(q.headers()['authorization']);
    const cors = { 'access-control-allow-origin': 'http://127.0.0.1:' + PORT, 'access-control-allow-headers': 'authorization, content-type', 'access-control-allow-methods': 'GET, PUT, DELETE, OPTIONS' };
    if (q.method() === 'OPTIONS') return route.fulfill({ status: 204, headers: cors });
    if (!me) { calls.noAuth++; return route.fulfill({ status: 401, headers: cors, body: '{}' }); }
    if (seg[1] === 's') {   // chat photos: view once (the real Worker also checks the 5 + 5 messages; see photos-worker/test.mjs)
      if (q.method() === 'PUT') { calls.snapPut++; const id = require('crypto').randomBytes(16).toString('hex'); snaps.set(id, { to: seg[2], secs: +u.searchParams.get('secs'), body: q.postDataBuffer(), type: q.headers()['content-type'] }); return route.fulfill({ status: 200, headers: { ...cors, 'content-type': 'application/json' }, body: JSON.stringify({ id }) }); }
      const x = snaps.get(seg[2]);
      if (q.method() === 'DELETE') { snaps.delete(seg[2]); return route.fulfill({ status: 200, headers: cors, body: '{}' }); }
      if (!x || x.to !== me) return route.fulfill({ status: 404, headers: { ...cors, 'content-type': 'application/json' }, body: '{}' });
      snaps.delete(seg[2]); calls.snapGet++;
      return route.fulfill({ status: 200, headers: { ...cors, 'content-type': x.type, 'x-snap-secs': String(x.secs), 'access-control-expose-headers': 'x-snap-secs' }, body: x.body });
    }
    if (q.method() === 'PUT') { calls.put++; const ver = Date.now(); store.set(me + '/' + seg[2], { ver, body: q.postDataBuffer(), type: q.headers()['content-type'] }); return route.fulfill({ status: 200, headers: { ...cors, 'content-type': 'application/json' }, body: JSON.stringify({ ver }) }); }
    if (q.method() === 'DELETE') { if (seg[1] === 'me') { for (const k of [...store.keys()]) if (k.startsWith(me + '/')) store.delete(k); } else store.delete(me + '/' + seg[2]); return route.fulfill({ status: 200, headers: cors, body: '{}' }); }
    calls.get++; const x = store.get(seg[2] + '/' + seg[3]);
    if (!x) return route.fulfill({ status: 404, headers: cors, body: '{}' });
    return route.fulfill({ status: 200, headers: { ...cors, 'content-type': x.type }, body: x.body });
  });
}
(async () => {
  await fetch('http://127.0.0.1:8080/emulator/v1/projects/demo-flyntro/databases/(default)/documents', { method: 'DELETE' });
  const browser = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  const img = path.join(os.tmpdir(), 'flyntro-photo-test.png');
  try {
    { const pg = await browser.newPage({ viewport: { width: 1600, height: 1200 } }); await pg.setContent('<body style="margin:0;background:linear-gradient(135deg,#ff7a59,#3b82f6)"></body>'); await pg.screenshot({ path: img }); await pg.close(); }
    const a = await user(browser, 'Arta', 'f', 42.6629, 21.1655);
    const b = await user(browser, 'Blerim', 'm', 51.5072, -0.1276);
    // A adds two photos in her profile
    await a.evaluate(() => window.openProfile(false));
    for (const i of [0, 2]) {
      const [fc] = await Promise.all([a.waitForEvent('filechooser'), a.click(`#pfPics .pic[data-i="${i}"]`)]);
      await fc.setFiles(img);
      await a.waitForFunction(i => { const e = document.querySelector(`#pfPics .pic[data-i="${i}"]`); return e && e.classList.contains('has') && e.querySelector('img'); }, i, { timeout: 30000 });
    }
    check(calls.put === 2, 'two photos uploaded: ' + calls.put);
    const sizes = [...store.values()].map(x => x.body.length);
    check(sizes.every(n => n > 2000 && n <= 380 * 1024), 'photos made smaller before upload (bytes: ' + sizes.join(', ') + ')');
    check([...store.values()].every(x => /image\/(webp|jpeg)/.test(x.type)), 'sent as WebP/JPEG');
    const pics = await a.evaluate(async () => { const fb = window.__fb; return (await fb.getDocFromServer(fb.doc(fb.db, 'users', fb.auth.currentUser.uid))).data().pics; });
    check(Array.isArray(pics) && pics[0] > 0 && pics[1] === 0 && pics[2] > 0 && pics[3] === 0, 'profile keeps the photo list: ' + JSON.stringify(pics));
    await a.screenshot({ path: process.argv[2] || path.join(os.tmpdir(), 'pf.png') });
    await a.click('#pfClose');
    // both fly, B lands at A and sees her photo
    await a.click('#flyBtn'); await sleep(700); await b.click('#flyBtn');
    await Promise.all([a, b].map(p => p.waitForSelector('#sheet.open', { timeout: 150000 })));
    await b.waitForFunction(() => document.querySelector('#pAvatar img'), null, { timeout: 20000 });
    check(true, 'B sees A\'s main photo in the chat header');
    await b.click('#pAvatar');
    await b.waitForFunction(() => document.querySelector('#gal.open #galImg img') && document.querySelectorAll('#galBar i').length === 2, null, { timeout: 20000 });
    check(true, 'gallery opens with 2 photos');
    await sleep(600); await b.screenshot({ path: process.argv[3] || path.join(os.tmpdir(), 'gal.png') });
    await b.click('#galNext'); await sleep(500);
    check(await b.evaluate(() => document.querySelectorAll('#galBar i')[1].classList.contains('on')), 'next photo');
    check(await b.evaluate(() => document.getElementById('galCnt').textContent.trim() === '2 of 2'), 'counter says 2 of 2');
    check(await b.isVisible('#galAdd') && await b.isVisible('#galRep'), 'Add friend + Report in the profile of the open chat');
    await b.mouse.click(210, 330);   // a tap in the middle: the photo grows to full screen
    await b.waitForFunction(() => document.querySelector('#gview.open #gvImg img'), null, { timeout: 10000 });
    check(await b.evaluate(() => document.getElementById('gvCnt').textContent === '2 of 2'), 'full screen photo shows 2 of 2');
    await sleep(600); await b.screenshot({ path: path.join(path.dirname(process.argv[3] || path.join(os.tmpdir(), 'gal.png')), 'gview.png') });
    await b.mouse.move(330, 400); await b.mouse.down(); await b.mouse.move(120, 405, { steps: 6 }); await b.mouse.up(); await sleep(500);
    check(await b.evaluate(() => document.getElementById('gvCnt').textContent === '1 of 2' && document.getElementById('galCnt').textContent.trim() === '1 of 2'), 'swipe in full screen goes to 1 of 2');
    await b.click('#gvClose'); await sleep(300);
    check(await b.evaluate(() => !document.getElementById('gview').classList.contains('open') && document.getElementById('gal').classList.contains('open')), 'closing full screen goes back to the profile');
    check(calls.noAuth === 0, 'every photo request carried a sign-in token');
    await b.click('#galClose');
    // chat photos: locked until 5 messages from each person
    check(await b.evaluate(() => { const x = document.getElementById('snapBtn'); return !x.hidden && x.classList.contains('locked'); }), 'camera button is locked at the start');
    for (let k = 0; k < 5; k++) {
      for (const [p, w] of [[a, 'A'], [b, 'B']]) { await p.fill('#msg', w + ' message ' + k); await p.click('#send'); await sleep(250); }
    }
    await a.waitForFunction(() => !document.getElementById('snapBtn').classList.contains('locked'), null, { timeout: 20000 });
    await b.waitForFunction(() => !document.getElementById('snapBtn').classList.contains('locked'), null, { timeout: 20000 });
    check(true, 'camera unlocks for both after 5 + 5 messages');
    const [fc2] = await Promise.all([a.waitForEvent('filechooser'), a.click('#snapBtn')]);
    await fc2.setFiles(img);
    await a.waitForSelector('#smodal.open'); await a.click('#sSecs button[data-s="3"]');
    await a.screenshot({ path: path.join(os.tmpdir(), 'snap-send.png') });
    await a.click('#sSend');
    await a.waitForFunction(() => !document.getElementById('smodal').classList.contains('open'), null, { timeout: 20000 });
    check(calls.snapPut === 1 && [...snaps.values()][0].secs === 3, 'A sends a 3-second photo');
    await a.waitForFunction(() => [...document.querySelectorAll('#messages .bubble.snap.mine')].some(e => /3 s/.test(e.textContent)), null, { timeout: 10000 });
    check(true, 'A sees "Photo · 3 s · view once"');
    await b.waitForSelector('#messages .bubble.snap.view', { timeout: 20000 });
    check(true, 'B sees "Tap to view photo"');
    await b.click('#messages .bubble.snap.view');
    await b.waitForSelector('#sview.open #sImg img', { timeout: 10000 });
    check(snaps.size === 0, 'the photo is deleted from the server as soon as B opens it');
    await b.evaluate(() => window.dispatchEvent(new Event('focus')));
    await b.screenshot({ path: path.join(os.tmpdir(), 'snap-view.png') });
    await b.waitForFunction(() => !document.getElementById('sview').classList.contains('open'), null, { timeout: 8000 });
    check(true, 'the viewer closes by itself after 3 s');
    check(await b.evaluate(() => !!document.querySelector('#messages .bubble.snap.gone')), 'B sees "Photo opened" and cannot open it again');
    // A removes a photo
    await a.click('#closeSheet'); await a.evaluate(() => window.openProfile(false));
    await a.click('#pfPics .pic[data-i="2"] .rm');
    await a.waitForFunction(() => !document.querySelector('#pfPics .pic[data-i="2"]').classList.contains('has'), null, { timeout: 10000 });
    await sleep(800);
    const pics2 = await a.evaluate(async () => { const fb = window.__fb; return (await fb.getDocFromServer(fb.doc(fb.db, 'users', fb.auth.currentUser.uid))).data().pics; });
    check(pics2[2] === 0 && store.size === 1, 'removing a photo deletes it: ' + JSON.stringify(pics2));
    for (const p of [a, b]) if (p.errs.filter(e => !/bigdatacloud|open-meteo/.test(e)).length) console.log('errors:', p.errs);
  } catch (e) { check(false, String(e && e.stack || e)); }
  finally { await browser.close(); srv.close(); console.log(fails ? fails + ' FAILED' : 'ALL OK'); process.exit(fails ? 1 : 0); }
})();
