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
  return s.replace('\nrealtimeInit();\n', '\nrealtimeInit();\nwindow.__T = { S, get me() { return me; }, realChats, get chatView() { return chatView; }, get finding() { return finding; }, save, stSet, persist };\n');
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
    await a.waitForFunction(() => { const t = document.querySelector('#messages .tkline'); return t && t.classList.contains('seen') && t.previousElementSibling && t.previousElementSibling.classList.contains('mine') && !document.querySelector('.bubble .tk'); }, null, { timeout: 20000 });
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
    // the chat follows the newest message by itself (owner, 2026-12-15), also after the keyboard made the box smaller
    const atEnd = p => p.evaluate(() => { const m = document.getElementById('messages'); return m.scrollHeight - m.scrollTop - m.clientHeight < 6; });
    check(await atEnd(b), 'B is at the newest message after 30 quick messages');
    await b.setViewportSize({ width: 420, height: 480 }); await sleep(500);   // (like the keyboard opening)
    check(await atEnd(b), 'still at the newest message when the box gets smaller (keyboard)');
    await a.fill('#msg', 'one more'); await a.press('#msg', 'Enter');
    await b.waitForFunction(() => [...document.querySelectorAll('#messages .bubble')].some(e => e.textContent === 'one more'), null, { timeout: 20000 }); await sleep(300);
    check(await atEnd(b), 'a new message with the small box: still at the newest one');
    await b.evaluate(() => { const m = document.getElementById('messages'); m.scrollTop = 0; m.dispatchEvent(new Event('scroll')); }); await sleep(200);
    await a.fill('#msg', 'while B reads above'); await a.press('#msg', 'Enter');
    await b.waitForFunction(() => [...document.querySelectorAll('#messages .bubble')].some(e => e.textContent === 'while B reads above'), null, { timeout: 20000 }); await sleep(300);
    check(await b.evaluate(() => document.getElementById('messages').scrollTop < 40), 'reading older messages: the chat does not jump down');
    // back to the Chats page, a new message comes, open the chat again: it opens at the newest message (fix 2026-12-15), also after reading above
    await b.click('#closeSheet'); await sleep(500);
    await a.fill('#msg', 'came while B was on the list'); await a.press('#msg', 'Enter');
    await b.waitForFunction(() => /came while B was on the list/.test(document.getElementById('chatList').textContent), null, { timeout: 20000 });
    // pull the Chats list down = refresh (owner, 2026-12-15): the network reconnects, the list stays and keeps updating
    const t0 = Date.now();
    const pr = b.evaluate(() => { __ptr.set(64); return __ptr.end(); });
    await sleep(200);
    check(await b.evaluate(() => __ptr.state().busy && document.getElementById('ptr').offsetHeight > 40), 'pull to refresh: the jet + Earth shows while refreshing');
    await pr;
    check(Date.now() - t0 < 10000, 'refresh ends (' + (Date.now() - t0) + ' ms)');
    await sleep(1800);
    check(await b.evaluate(() => !__ptr.state().busy && document.getElementById('ptr').offsetHeight === 0), 'after refresh the drawing is gone');
    check(await b.evaluate(() => /came while B was on the list/.test(document.getElementById('chatList').textContent)), 'after refresh the chat is still in the list');
    await a.fill('#msg', 'after the refresh'); await a.press('#msg', 'Enter');
    await b.waitForFunction(() => /after the refresh/.test(document.getElementById('chatList').textContent), null, { timeout: 20000 });
    check(true, 'after refresh new messages still arrive live');
    await b.click('#chatList .crow'); await sleep(700);
    check(await atEnd(b), 'reopened from the list: at the newest message');
    await b.click('#closeSheet'); await sleep(400); await b.click('#chatList .crow'); await sleep(700);
    check(await atEnd(b), 'reopened again: at the newest message');
    await b.setViewportSize({ width: 420, height: 800 });
    // swipe a message to the right = reply to it
    await b.evaluate(() => { const e = [...document.querySelectorAll('#messages .bubble')].find(x => x.textContent === 'n5'); e.scrollIntoView({ block: 'center' }); });
    await sleep(300);
    const bx = await b.evaluate(() => { const r = [...document.querySelectorAll('#messages .bubble')].find(x => x.textContent === 'n5').getBoundingClientRect(); return { x: r.left + 12, y: r.top + r.height / 2 }; });
    await b.mouse.move(bx.x, bx.y); await b.mouse.down();
    for (let i = 1; i <= 10; i++) await b.mouse.move(bx.x + i * 9, bx.y + 1);
    if (process.env.SHOTS) await b.screenshot({ path: require('path').join(process.env.SHOTS, 'reply-swipe.png') });
    await b.mouse.up(); await sleep(400);
    check(await b.evaluate(() => !document.getElementById('replyBar').hidden && /Arta/.test(document.getElementById('rbName').textContent) && document.getElementById('rbText').textContent === 'n5'), 'swipe right opens "Replying to Arta: n5"');
    if (process.env.SHOTS) await b.screenshot({ path: require('path').join(process.env.SHOTS, 'reply-bar.png') });
    await b.fill('#msg', 'This is my answer to n5'); await b.press('#msg', 'Enter');
    check(await b.evaluate(() => document.getElementById('replyBar').hidden), 'the reply bar closes after sending');
    await a.waitForFunction(() => [...document.querySelectorAll('#messages .bubble')].some(e => e.querySelector('.rq') && e.textContent.includes('This is my answer to n5')), null, { timeout: 20000 });
    const qa = await a.evaluate(() => { const e = [...document.querySelectorAll('#messages .bubble')].find(e => e.querySelector('.rq')); return e.querySelector('.rq b').textContent + '|' + e.querySelector('.rq span').textContent; });
    check(qa === 'You|n5', 'A sees the answer with the quote (' + qa + ')');
    if (process.env.SHOTS) { await sleep(400); await a.screenshot({ path: require('path').join(process.env.SHOTS, 'reply-seen.png') }); }
    const rq = await a.evaluate(async (id) => { const fb = window.__fb, d = (await fb.getDocFromServer(fb.doc(fb.db, 'chats', id))).data(); const it = Object.values(d.r).flat().find(x => x.q); return it && it.q; }, [uidA, uidB].sort().join('_'));
    check(rq && rq.t === 'n5' && rq.w === uidA && typeof rq.i === 'string', 'the message keeps q = {i, t, w} in the chat document');
    await sleep(2500);
    const dl = await a.evaluate(async (id) => { const fb = window.__fb, d = (await fb.getDocFromServer(fb.doc(fb.db, 'chats', id))).data(); return { dl: d.dl, last: d.lastId, from: d.lastFrom }; }, [uidA, uidB].sort().join('_'));
    check(dl.from === uidB && dl.dl && dl.dl[uidA] === dl.last, 'delivered: A\'s app wrote dl.<A> = the newest message id of B');
    await a.fill('#msg', 'tick test'); await a.press('#msg', 'Enter');
    await a.waitForFunction(() => { const t = document.querySelector('#messages .tkline'); return t && t.classList.contains('seen'); }, null, { timeout: 20000 });
    check(true, 'A: two blue ticks (seen) under the newest message');
    // "Online status" off (B): the time of the last visit leaves the profile, and A sees Offline although B is active and wrote a moment ago
    const chatId = [uidA, uidB].sort().join('_'), docOf = (p, c, id) => p.evaluate(async ([c, id]) => { const fb = window.__fb, x = await fb.getDocFromServer(fb.doc(fb.db, c, id)); return x.exists() ? JSON.parse(JSON.stringify(x.data())) : null; }, [c, id]);
    check(!!(await docOf(a, 'users', uidB)).lastSeen, 'B\'s profile has the last active time');
    await b.evaluate(() => window.__T.stSet('online', false)); await sleep(1200);
    check(!(await docOf(a, 'users', uidB)).lastSeen, 'Online status off: the time is gone from the profile');
    const header = async () => { await a.reload(); await a.waitForFunction(() => window.__T && window.__T.me && document.getElementById('overlay').classList.contains('hide'), null, { timeout: 90000 });
      await a.click('#btnChats'); await a.waitForSelector('#chats.open #chatList .crow'); await sleep(600); await a.click('#chatList .crow'); await a.waitForSelector('#sheet.open'); await sleep(2500); return a.textContent('#pLoc'); };
    const h0 = await header(); check(/Offline/.test(h0), 'A sees Offline (' + h0 + ')');
    await b.evaluate(() => window.__T.stSet('online', true)); await sleep(1200);
    check(!!(await docOf(a, 'users', uidB)).lastSeen, 'Online status on: the time is back');
    const h1 = await header(); check(/Online/.test(h1), 'A sees Online again (' + h1 + ')');
    // B blocked A on another device (the list came with the settings): B's app leaves the chat by itself at the next message, so A cannot go on writing
    await b.evaluate(id => window.__T.save.blocked.push('u_' + id), uidA);
    await a.fill('#msg', 'one more'); await a.press('#msg', 'Enter');
    await a.waitForFunction(() => document.querySelector('#messages .leftmsg'), null, { timeout: 20000 }).catch(() => {});
    const d1 = await docOf(a, 'chats', chatId);
    check(d1.un && d1.un.by === uidB && d1.h && d1.h[uidB] && !(await a.isVisible('#msg')), 'blocked on another device: the chat is left too, no message box for A any more');
    // the chat is opened again (as if FLY had paired them once more), then A reports and blocks B in the chat
    const rs = await fetch('http://127.0.0.1:8080/v1/projects/demo-flyntro/databases/(default)/documents/chats/' + chatId + '?updateMask.fieldPaths=un&updateMask.fieldPaths=h', { method: 'PATCH', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: '{"fields":{}}' });
    await b.evaluate(() => { window.__T.save.blocked.length = 0; window.__T.persist(); });
    await a.waitForSelector('#msg', { state: 'visible', timeout: 15000 }).catch(() => {});
    check(rs.ok && !(await docOf(a, 'chats', chatId)).un, 'the chat is open again');
    // (the two are friends by now: that ends for both)
    const fr = await fetch('http://127.0.0.1:8080/v1/projects/demo-flyntro/databases/(default)/documents/chats/' + chatId + '?updateMask.fieldPaths=fr', { method: 'PATCH', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify({ fields: { fr: { mapValue: { fields: { f: { stringValue: uidB }, st: { stringValue: 'ok' }, at: { timestampValue: new Date().toISOString() } } } } } }) });
    for (const [x, o] of [[a, uidB], [b, uidA]]) await x.evaluate(id => { if (!window.__T.save.friends.includes('u_' + id)) window.__T.save.friends.push('u_' + id); }, o); await sleep(800);
    await a.click('#reportBtn'); await a.waitForSelector('#rmodal.open'); await a.click('#rmodal input[value=spam]'); await a.click('#rDo'); await sleep(1500);
    const d2 = await docOf(a, 'chats', chatId), rp = await (await fetch('http://127.0.0.1:8080/v1/projects/demo-flyntro/databases/(default)/documents/reports', { headers: { authorization: 'Bearer owner' } })).json();
    check(d2.un && d2.un.by === uidA && d2.h && d2.h[uidA], 'Report and block leaves the chat too');
    const fA = await a.evaluate(id => window.__T.save.friends.includes('u_' + id), uidB), fB = await b.evaluate(id => window.__T.save.friends.includes('u_' + id), uidA);
    check(fr.ok && d2.fr && d2.fr.st === 'un' && !fA && !fB, 'and the two are not friends any more, on both sides ' + JSON.stringify([d2.fr && d2.fr.st, fA, fB]));
    check((rp.documents || []).some(x => x.fields.about.stringValue === uidB && x.fields.from.stringValue === uidA), 'the report was sent');
    check(!/Blerim/.test(await a.textContent('#chatList')), 'A: Blerim is gone from Chats');
    check(await b.evaluate(() => window.__T.realChats.size) > 0, 'B keeps the chat');
    // the first report warns B by itself, once
    await b.waitForSelector('#warnSheet.open', { timeout: 15000 }).catch(() => {});
    check(/reported your account/.test(await b.textContent('#warnSheet')) && await b.isVisible('#warnOk'), 'B gets the automatic warning'); await b.click('#warnOk'); await sleep(1200);
    check(!(await b.evaluate(() => document.getElementById('warnSheet').classList.contains('open'))), 'I UNDERSTAND closes it');
    // no connection to the database: the chats come from this browser's copy at once
    await b.route(/127\.0\.0\.1:8080/, r => r.abort());
    await b.reload();
    await b.waitForFunction(() => window.__T && window.__T.realChats && window.__T.realChats.size > 0, null, { timeout: 30000 }).catch(() => {});
    check(await b.evaluate(() => window.__T.realChats.size) > 0, 'offline: the chat is there from the device copy');
    await b.waitForFunction(() => document.getElementById('overlay').classList.contains('hide'), null, { timeout: 60000 }).catch(() => {});
    if (await b.evaluate(() => document.getElementById('overlay').classList.contains('hide'))) {
      await b.click('#btnChats'); await b.waitForSelector('#chats.open #chatList .crow', { timeout: 15000 }).catch(() => {});
      check(/Arta/.test(await b.textContent('#chatList')), 'offline: the Chats page shows Arta');
      if (process.env.SHOTS) await b.screenshot({ path: require('path').join(process.env.SHOTS, 'offline-chats.png') });
    } else check(false, 'offline: the app did not open');
    await b.unroute(/127\.0\.0\.1:8080/);
    console.log('errors A:', a.errs.join(' | ') || 'none'); console.log('errors B:', b.errs.join(' | ') || 'none');
  } catch (e) { console.log('FAIL exception', e); fails++; }
  await browser.close(); srv.close();
  console.log(fails ? fails + ' failed' : 'ALL OK'); process.exit(fails ? 1 : 0);
})();
