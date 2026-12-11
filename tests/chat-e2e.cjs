// End-to-end: two real browsers (Playwright + Chromium) against the Firebase emulators. Sign up, create profiles, FLY, land,
// chat both ways, ticks, unread, reopen from the list, 30 quick messages in order. See README.md.
// Usage (repo root, emulators running): node tests/chat-e2e.cjs
const { chromium } = require('playwright');
const geoMock = require('./geo-mock.cjs');
const http = require('http'), fs = require('fs'), path = require('path'), os = require('os');
const ROOT = path.join(__dirname, '..'), PORT = 8771;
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

(async () => {
  await fetch('http://127.0.0.1:8080/emulator/v1/projects/demo-flyntro/databases/(default)/documents', { method: 'DELETE' });   // start from an empty database
  const browser = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  try {
    const a = await user(browser, 'Arta', 'f', 42.6629, 21.1655);   // Pristina
    const b = await user(browser, 'Blerim', 'm', 51.5072, -0.1276);   // London
    console.log('both signed in');
    const uidA = await a.evaluate(() => window.__T.me.uid), uidB = await b.evaluate(() => window.__T.me.uid);
    if (process.env.SHOTS) {   // pictures of the bottom bar: idle, Filters open, searching
      const P = n => require('path').join(process.env.SHOTS, n);
      await sleep(1500); await a.screenshot({ path: P('dock-idle.png') });
      await a.click('#btnFilt'); await sleep(600); await a.screenshot({ path: P('dock-filters.png') });
      await a.click('#btnFilt'); await sleep(500);
    }
    await a.click('#flyBtn');
    if (process.env.SHOTS) { await sleep(1200); await a.screenshot({ path: require('path').join(process.env.SHOTS, 'dock-searching.png') }); }
    await sleep(700); await b.click('#flyBtn');
    await Promise.all([a, b].map(p => p.waitForFunction(() => window.__T.S.mode === 'flying' || window.__T.S.mode === 'searching', null, { timeout: 30000 })));
    check(true, 'both found each other and are flying');
    const tA = await a.evaluate(() => window.__T.S.target.uid), tB = await b.evaluate(() => window.__T.S.target.uid);
    check(tA === uidB && tB === uidA, 'they fly to each other');
    await Promise.all([a, b].map(p => p.waitForSelector('#sheet.open', { timeout: 120000 })));
    check(true, 'both landed, chat open');
    await sleep(1200);
    const sysA = await a.textContent('#messages .sys');
    check(/Say hi to Blerim/.test(sysA), 'hello line: ' + sysA);
    // A writes
    await a.fill('#msg', 'Hello from Pristina'); await a.press('#msg', 'Enter');
    await b.waitForFunction(() => [...document.querySelectorAll('#messages .bubble:not(.mine):not(.sys)')].some(e => e.textContent.includes('Hello from Pristina')), null, { timeout: 20000 });
    check(true, 'B sees the message');
    await a.waitForFunction(() => { const t = document.querySelector('#messages .tkline'); return t && t.textContent === '✓✓' && t.previousElementSibling && t.previousElementSibling.classList.contains('mine') && !document.querySelector('.bubble .tk'); }, null, { timeout: 20000 });
    check(true, 'A sees two ticks (seen)');
    // B replies
    await b.fill('#msg', 'Hi Arta, greetings from London'); await b.press('#msg', 'Enter');
    await a.waitForFunction(() => [...document.querySelectorAll('#messages .bubble:not(.mine):not(.sys)')].some(e => e.textContent.includes('greetings from London')), null, { timeout: 20000 });
    check(true, 'A sees the reply');
    const doc = await a.evaluate(async (id) => { const fb = window.__fb, s = await fb.getDocFromServer(fb.doc(fb.db, 'chats', id)), d = s.data(); const m = await fb.getDocsFromServer(fb.collection(fb.db, 'chats', id, 'messages')); return { rs: d.rs, fly: d.fly && d.fly.st, rA: (d.r || {})[window.__T.me.uid], keys: Object.keys(d).sort(), sub: m.size, lastText: d.lastText }; }, [uidA, uidB].sort().join('_'));
    const nc = a.context().pushCalls.filter(c => c.method === 'POST' && c.url.includes('/v1/n/' + uidB));
    check(nc.length === 1 && nc[0].body && nc[0].body.id === doc.rA[0].i, 'sending told the notification server (id of the message): ' + nc.length);
    check(doc.rs === true, 'chat document holds the chat (rs: ' + doc.rs + ')');
    check(doc.fly === 'ok', 'fly state ok');
    check(doc.sub === 0, 'no message documents (one write per message): ' + doc.sub);
    check(Array.isArray(doc.rA) && doc.rA.length === 1 && doc.rA[0].t === 'Hello from Pristina', 'r.<A> has the message');
    const subA = await a.evaluate(() => window.__T.chatView && window.__T.chatView.sub), subB = await b.evaluate(() => window.__T.chatView && window.__T.chatView.sub);
    check(subA === false && subB === false, 'no messages listener (opening costs no reads)');
    // B closes the chat, A writes again: B gets an unread dot
    await b.click('#closeSheet'); await sleep(800);
    await a.fill('#msg', 'Are you still there?'); await a.press('#msg', 'Enter');
    await b.waitForFunction(() => getComputedStyle(document.getElementById('unread')).display !== 'none' && document.getElementById('unread').textContent === '1', null, { timeout: 20000 });
    check(true, 'B has 1 unread');
    // B reloads and opens the chat from the list
    await b.reload();
    await b.waitForFunction(() => window.__T && window.__T.me && document.getElementById('overlay').classList.contains('hide') && window.__T.realChats.size > 0, null, { timeout: 120000 });
    await sleep(1500);
    const unreadAfter = await b.textContent('#unread');
    check(unreadAfter === '1', 'still 1 unread after reload: ' + unreadAfter);
    await b.click('#btnChats'); await b.waitForSelector('#chats.open #chatList .crow', { timeout: 15000 });
    const items = await b.$$eval('#chatList .crow', els => els.map(e => e.textContent));
    check(items.length === 1 && /Arta/.test(items[0]), 'chat list: ' + items.join(' | '));
    check(await b.$eval('#chatList .crow', e => e.classList.contains('new') && e.querySelector('.cbadge') && e.querySelector('.cbadge').textContent === '1'), 'unread row shows the count of new messages (1)');
    if (process.env.SHOTS) { await sleep(700); await b.screenshot({ path: require('path').join(process.env.SHOTS, 'chats-list.png') }); }
    await b.click('#chatList .crow');
    await b.waitForSelector('#sheet.open'); await sleep(1500);
    const bubbles = await b.$$eval('#messages .bubble:not(.sys)', els => els.map(e => (e.classList.contains('mine') ? 'me: ' : 'them: ') + e.firstChild.textContent));
    check(bubbles.length === 3 && bubbles[0] === 'them: Hello from Pristina' && bubbles[1] === 'me: Hi Arta, greetings from London' && bubbles[2] === 'them: Are you still there?', 'messages after reload: ' + JSON.stringify(bubbles));
    check(await b.textContent('#unread') === '0' || !(await b.isVisible('#unread')), 'unread cleared');
    const onl = await b.textContent('#pLoc');
    check(/Online/.test(onl), 'header: ' + onl);
    await a.screenshot({ path: path.join(os.tmpdir(), 'flyntro_a_chat.png') }); await b.screenshot({ path: path.join(os.tmpdir(), 'flyntro_b_chat.png') });
    // 30 quick messages from A: order kept, no duplicates
    for (let i = 1; i <= 30; i++) { await a.fill('#msg', 'n' + i); await a.press('#msg', 'Enter'); }
    await b.waitForFunction(() => [...document.querySelectorAll('#messages .bubble')].some(e => e.firstChild && e.firstChild.textContent === 'n30'), null, { timeout: 30000 });
    const seq = await b.$$eval('#messages .bubble:not(.sys):not(.mine)', els => els.map(e => e.firstChild.textContent).filter(t => /^n\d+$/.test(t)));
    check(seq.length === 30 && seq.every((t, i) => t === 'n' + (i + 1)), 'thirty quick messages in order: ' + seq.length);
    console.log('errors A:', a.errs.join(' | ') || 'none'); console.log('errors B:', b.errs.join(' | ') || 'none');
  } catch (e) { console.log('FAIL exception', e); fails++; }
  await browser.close(); srv.close();
  console.log(fails ? fails + ' failed' : 'ALL OK'); process.exit(fails ? 1 : 0);
})();
