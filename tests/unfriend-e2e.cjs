// End-to-end: Delete chat (leave: "<name> left the chat" for the other) and Unfriend (only for friends). Two browsers + the Firebase emulators.
// Usage (repo root, emulators running): node tests/unfriend-e2e.cjs
const { chromium } = require('playwright');
const geoMock = require('./geo-mock.cjs');
const http = require('http'), fs = require('fs'), path = require('path'), os = require('os');
const ROOT = path.join(__dirname, '..'), PORT = 8772;
/** index.html with Firebase pointed at the local emulators (demo project) and a few internals exposed for the checks */
function page() {
  let s = fs.readFileSync(path.join(ROOT, 'index.html'), 'utf8');
  s = s.replace(/const APP_CHECK_KEY = [^;]*;/, 'const APP_CHECK_KEY = null;');
  s = s.replace(/const FIREBASE_CONFIG = \{[^}]*\};/, "const FIREBASE_CONFIG = { apiKey: 'fake-key', authDomain: 'demo-flyntro.firebaseapp.com', projectId: 'demo-flyntro', appId: '1:1:web:1' };");
  const init = "  fb = Object.assign({ auth: A.getAuth(app), db }, A, F); return fb;";
  if (!s.includes(init)) throw Error('fbInit() changed: update tests/unfriend-e2e.cjs');
  s = s.replace(init, "  const auth = A.getAuth(app); A.connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true }); F.connectFirestoreEmulator(db, '127.0.0.1', 8080);\n  fb = Object.assign({ auth, db }, A, F); window.__fb = fb; return fb;");
  if (!s.includes('\nrealtimeInit();\n')) throw Error('the realtimeInit() call changed: update tests/unfriend-e2e.cjs');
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

(async () => {
  await fetch('http://127.0.0.1:8080/emulator/v1/projects/demo-flyntro/databases/(default)/documents', { method: 'DELETE' });
  const browser = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] });
  try {
    const a = await user(browser, 'Arta', 'f', 42.6629, 21.1655), b = await user(browser, 'Blerim', 'm', 51.5072, -0.1276);
    const uidA = await a.evaluate(() => window.__T.me.uid), uidB = await b.evaluate(() => window.__T.me.uid);
    await a.click('#flyBtn'); await sleep(700); await b.click('#flyBtn');
    await Promise.all([a, b].map(p => p.waitForSelector('#sheet.open', { timeout: 150000 })));
    check(true, 'paired and landed');
    await a.fill('#msg', 'one'); await a.press('#msg', 'Enter');
    await b.waitForFunction(() => document.getElementById('messages').innerText.includes('one'), null, { timeout: 20000 });
    const bw = await b.evaluate(() => { const e = [...document.querySelectorAll('#messages .bubble:not(.sys):not(.mine)')].pop(), r = e.getBoundingClientRect(), m = document.getElementById('messages').getBoundingClientRect(); return { w: Math.round(r.width), left: Math.round(r.left - m.left) }; });
    check(bw.w < 90 && bw.left < 20, 'a short message from the other person: a small bubble on the left ' + JSON.stringify(bw));
    await b.fill('#msg', 'two'); await b.press('#msg', 'Enter');
    await a.waitForFunction(() => document.getElementById('messages').innerText.includes('two'), null, { timeout: 20000 });
    // A: Chats list, back button on the left of the title
    await a.click('#closeSheet'); await sleep(400); if (!(await a.evaluate(() => document.getElementById('chats').classList.contains('open')))) await a.click('#btnChats'); await a.waitForSelector('#chats.open'); await sleep(700);
    const bx = await a.evaluate(() => { const btn = document.getElementById('closeChats'), t = document.querySelector('#chats .cbar>b'); return btn.getBoundingClientRect().left < t.getBoundingClientRect().left; });
    check(bx, 'back button is left of "Chats"');
    // not a friend yet: the menu has no Unfriend
    await hold(a, '#chatList .crow'); await a.waitForSelector('#cmodal.open', { timeout: 3000 });
    check(!(await a.evaluate(() => document.getElementById('sheet').classList.contains('open'))), 'holding did not open the chat');
    check(!(await a.isVisible('#cPick [data-a=unf]')) && await a.isVisible('#cPick [data-a=del]'), 'not a friend: Delete chat but no Unfriend in the menu');
    await shot(a, 'menu-notfriend');
    await a.mouse.click(210, 40); await a.waitForTimeout(400);   // (tap outside the sheet closes it)
    // add as friend, then Unfriend shows (menu + profile view in the chat)
    await a.click('#chatList .crow'); await a.waitForSelector('#sheet.open'); await sleep(600);
    await a.click('#addFriend');
    await a.waitForSelector('#messages .frq.mine', { timeout: 10000 });
    check(!(await a.evaluate(() => window.__T && false)) && /Friend request sent/.test(await a.textContent('#messages .frq.mine')), 'A: "Friend request sent" in the chat');
    await b.waitForSelector('#messages .frq .yes', { timeout: 15000 });
    check(/Arta wants to add you as a friend/.test(await b.textContent('#messages .frq')), 'B: "Arta wants to add you as a friend" with Accept / Decline');
    await shot(b, 'friend-request');
    await b.click('#messages .frq .yes');
    await b.waitForFunction(() => !document.querySelector('#messages .frq'), null, { timeout: 10000 });
    await a.waitForFunction(() => !document.querySelector('#messages .frq'), null, { timeout: 15000 });
    for (const x of [a, b]) await x.waitForFunction(() => document.getElementById('addFriend').title.startsWith('Friends'), null, { timeout: 10000 }).catch(() => {});   // (the asker adds the friend when it sees 'ok' come back)
    check(await a.evaluate(() => document.getElementById('addFriend').title.startsWith('Friends')) && await b.evaluate(() => document.getElementById('addFriend').title.startsWith('Friends')), 'both are friends after Accept');
    await a.click('#pAvatar'); await a.waitForSelector('#gal.open');
    check(await a.evaluate(() => document.getElementById('galAdd').textContent.trim() === 'Friends' && !document.getElementById('galActs').hidden), 'friend: the profile view says Friends (tap = unfriend)');
    await a.click('#galClose'); await a.click('#closeSheet'); await sleep(700);   // (back from a chat always goes to the Chats page)
    await hold(a, '#chatList .crow'); await a.waitForSelector('#cmodal.open', { timeout: 3000 });
    check(await a.isVisible('#cPick [data-a=unf]'), 'friend: Unfriend in the menu too');
    await shot(a, 'menu-friend');
    // Delete chat: Yes / No first
    await a.click('#cPick [data-a=del]'); await shot(a, 'confirm-leave');
    check((await a.textContent('#cDo')) === 'Yes' && (await a.textContent('#cCancel')) === 'No', 'asks Yes / No before leaving');
    await a.click('#cDo');
    await a.waitForFunction(() => /No chats yet/.test(document.getElementById('chatList').innerText), null, { timeout: 15000 });
    check(true, 'A: chat gone after Delete chat');
    // B: the chat stays, with "Arta left the chat" and no message box
    await b.waitForFunction(() => document.querySelector('#messages .leftmsg'), null, { timeout: 15000 });
    check(/Arta left the chat/.test(await b.textContent('#messages .leftmsg')), 'B (chat open) sees "Arta left the chat"');
    check(!(await b.isVisible('#msg')), 'B: no message box any more');
    const bB = await bubbles(b); check(bB.includes('one') && bB.includes('two'), 'B still sees the old messages');
    await sleep(900); await shot(b, 'left');
    await b.click('#closeSheet'); await sleep(300); if (!(await b.evaluate(() => document.getElementById('chats').classList.contains('open')))) await b.click('#btnChats'); await sleep(700);
    check(/Arta left the chat/.test(await listText(b)), 'B: list says "Arta left the chat"');
    await shot(b, 'list-left');
    // B opens the chat from the list and reports Arta: the Chats page comes back in front (bright, in its place) without her; then unblocked again for the next steps
    await b.click('#chatList .crow'); await b.waitForSelector('#sheet.open'); await sleep(600);
    await b.click('#reportBtn'); await b.waitForSelector('#rmodal.open'); await b.click('#rmodal input[name=rr]'); await b.click('#rDo'); await sleep(700);
    const aft = await b.evaluate(() => { const c = document.getElementById('chats'), r = c.getBoundingClientRect(); return { open: c.classList.contains('open'), under: c.classList.contains('under'), left: Math.round(r.left), sheet: document.getElementById('sheet').classList.contains('open'), list: document.getElementById('chatList').innerText, blocked: window.__T.save.blocked.length }; });
    check(aft.open && !aft.under && aft.left === 0 && !aft.sheet && !/Arta/.test(aft.list) && aft.blocked === 1, 'B reports from a chat of the list: back on the Chats page, Arta is gone from it ' + JSON.stringify(aft));
    await shot(b, 'list-after-report');
    await b.click('#closeChats'); await b.evaluate(id => { window.__T.save.blocked.length = 0; window.__T.save.friends.push('u_' + id); }, uidA); await sleep(500); await b.click('#btnChats'); await sleep(700);
    // B deletes it too: gone for B, no Unfriend (B never added Arta)
    await hold(b, '#chatList .crow'); await b.waitForSelector('#cmodal.open', { timeout: 3000 });
    check(await b.isVisible('#cPick [data-a=unf]'), 'B: Unfriend too (B accepted the request)');
    await b.click('#cPick [data-a=del]'); await b.click('#cDo');
    await b.waitForFunction(() => /No chats yet/.test(document.getElementById('chatList').innerText), null, { timeout: 15000 });
    check(true, 'B: chat gone after B deletes it too');
    const avA = await a.evaluate(() => mySearchAvoid()), avB = await b.evaluate(() => mySearchAvoid());
    check(avA.includes(uidB) && avB.includes(uidA), 'both avoid each other in FLY for now (24 h)');
    const errs = [...a.errs, ...b.errs].filter(e => !/Failed to load resource|photos\.flyntro|flagcdn|bigdatacloud|open-meteo|time\.now|cloudflare|gstatic|recaptcha/.test(e));
    check(!errs.length, 'no errors ' + errs.slice(0, 5).join(' / '));
  } catch (e) { console.log('FAIL', e.message); fails++; }
  finally { await browser.close(); srv.close(); }
  console.log(fails ? fails + ' FAILED' : 'ALL OK'); process.exit(fails ? 1 : 0);
})();
