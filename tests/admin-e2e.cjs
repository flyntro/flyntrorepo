// End-to-end: the Admin page. A reports B; the administrator sees the report, warns B (B must tap I understand), pauses B (lock screen), reopens B.
// Usage (repo root, emulators running): node tests/admin-e2e.cjs   (SHOTS=<folder> saves screenshots)
const { chromium } = require('playwright');
const geoMock = require('./geo-mock.cjs');
const http = require('http'), fs = require('fs'), path = require('path'), os = require('os');
const ROOT = path.join(__dirname, '..'), PORT = 8774;
/** index.html with Firebase pointed at the local emulators (demo project) and a few internals exposed for the checks */
function page() {
  let s = fs.readFileSync(path.join(ROOT, 'index.html'), 'utf8');
  s = s.replace(/const APP_CHECK_KEY = [^;]*;/, 'const APP_CHECK_KEY = null;');
  s = s.replace(/const FIREBASE_CONFIG = \{[^}]*\};/, "const FIREBASE_CONFIG = { apiKey: 'fake-key', authDomain: 'demo-flyntro.firebaseapp.com', projectId: 'demo-flyntro', appId: '1:1:web:1' };");
  const init = "  fb = Object.assign({ auth: A.getAuth(app), db }, A, F); return fb;";
  if (!s.includes(init)) throw Error('fbInit() changed: update tests/admin-e2e.cjs');
  s = s.replace(init, "  const auth = A.getAuth(app); A.connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true }); F.connectFirestoreEmulator(db, '127.0.0.1', 8080);\n  fb = Object.assign({ auth, db }, A, F); window.__fb = fb; return fb;");
  if (!s.includes('\nrealtimeInit();\n')) throw Error('the realtimeInit() call changed: update tests/admin-e2e.cjs');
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


const SHOT = process.env.SHOTS || null;
const shot = (p, n) => SHOT ? p.screenshot({ path: path.join(SHOT, n + '.png') }) : null;
(async () => {
  const ADMIN = 'YfAjaQigwqR7ME1eQBSKUQdfmGQ2';
  // the administrator's account in the Auth emulator (same uid as the real one, so the rules treat it as the administrator)
  const emu = (p, b) => fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/' + p + '?key=fake-key', { method: 'POST', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify(b) });
  const acct = { localId: ADMIN, email: 'admin@test.dev', password: 'password123', emailVerified: true, displayName: 'Mendur' };
  let r = await emu('projects/demo-flyntro/accounts', acct); if (!r.ok) r = await emu('accounts:update', acct);
  if (!r.ok) throw Error('admin account ' + r.status);
  // the administrator's old profile from an earlier run would skip the profile form: remove it (the emulator's owner token skips the rules)
  for (const c of ['users', 'mod', 'priv']) await fetch(`http://127.0.0.1:8080/v1/projects/demo-flyntro/databases/(default)/documents/${c}/${ADMIN}`, { method: 'DELETE', headers: { authorization: 'Bearer owner' } });
  const browser = await chromium.launch();
  try {
    const arta = await user(browser, 'Arta', 'f', 41.33, 19.82);
    const bora = await user(browser, 'Bora', 'f', 42.46, 21.47);
    const artaUid = await arta.evaluate(() => window.__fb.auth.currentUser.uid), boraUid = await bora.evaluate(() => window.__fb.auth.currentUser.uid);
    // reports are only for people FLY paired me with (rules, 2026-12-31): the chats exist
    const met = async (a, b) => { const m = [a, b].sort(), t = { timestampValue: new Date().toISOString() }, r = await fetch(`http://127.0.0.1:8080/v1/projects/demo-flyntro/databases/(default)/documents/chats/${m.join('_')}`, { method: 'PATCH', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' },
      body: JSON.stringify({ fields: { members: { arrayValue: { values: m.map(x => ({ stringValue: x })) } }, lastText: { stringValue: 'hi' }, lastFrom: { stringValue: a }, lastId: { stringValue: 'm1' }, lastAt: t, updatedAt: t } }) }); if (!r.ok) throw Error('chat ' + r.status); };
    await met(artaUid, boraUid); await met(artaUid, ADMIN);
    await bora.evaluate(uid => window.__fb.addDoc(window.__fb.collection(window.__fb.db, 'reports'), { from: window.__fb.auth.currentUser.uid, about: uid, reason: 'harassment', at: window.__fb.serverTimestamp() }), artaUid);
    // the first report warns the person by itself (flag/{uid}, owner 2026-12-11)
    await bora.evaluate(uid => window.__fb.setDoc(window.__fb.doc(window.__fb.db, 'flag', uid), { at: window.__fb.serverTimestamp() }), artaUid);
    await arta.waitForSelector('#warnSheet.open', { timeout: 15000 });
    check(/Someone reported your account/.test(await arta.textContent('#warnSheet')) && /can be closed/.test(await arta.textContent('#warnSheet')), 'the first report shows the reported person an automatic warning');
    await arta.click('#warnOk'); await sleep(600);
    check(await arta.evaluate(uid => window.__fb.getDoc(window.__fb.doc(window.__fb.db, 'flag', uid)).then(s => !!s.data().ack), artaUid), 'reading it is saved (ack)');
    await arta.click('#btnSettings'); await sleep(400);
    check(!(await arta.$('[data-act="admin"]')), 'a normal user does not see the Admin panel in Settings');
    // notifications group (owner, 2026-12-11): "Show message text" is off by default; turning it on shows the small sheet and tells the Worker
    check(await arta.evaluate(() => { const r = [...document.querySelectorAll('#stBody .str')].find(x => x.textContent.includes('Show message text')); return !!r && !r.querySelector('.stsw.on'); }), 'Settings: "Show message text" is there and off by default');
    await arta.evaluate(() => [...document.querySelectorAll('#stBody .str')].find(x => x.textContent.includes('Show message text')).click());
    await arta.waitForSelector('#pvSheet.open', { timeout: 3000 }); await sleep(400);
    await arta.screenshot({ path: process.env.SHOT_DIR ? process.env.SHOT_DIR + '/pv-sheet.png' : '/tmp/pv-sheet.png' });
    check(/other person turned it on too/.test(await arta.textContent('#pvSheet')), 'turning it on explains that both must turn it on');
    await sleep(800);
    check(arta.context().pushCalls.some(c => c.method === 'PUT' && c.body && c.body.pv === true), 'the choice is sent to the notification server');
    await arta.click('#pvOk'); await sleep(400);
    if (process.env.SHOT_DIR) { await arta.evaluate(() => [...document.querySelectorAll('#stBody .stgt')].find(x => x.textContent === 'Notifications').scrollIntoView()); await arta.screenshot({ path: process.env.SHOT_DIR + '/settings-notif.png' }); }
    await arta.click('#closeSettings');
    const adm = await user(browser, 'Mendur', 'm', 42.66, 21.17, 'admin@test.dev');
    check(await adm.evaluate(() => window.__fb.auth.currentUser.uid) === ADMIN, 'the administrator is signed in');
    // only 1 person reported Arta: not in the list yet; a second, different person reports her: now she is
    await adm.click('#btnSettings'); await adm.waitForSelector('[data-act="admin"]', { timeout: 5000 });
    // the founder's gold tick next to the name (owner, 2026-12-11); a tap explains it and does not open the profile
    check(!!(await adm.$('#stBody .stp [data-tk="f"]')), 'Settings: the founder has the gold tick');
    await adm.click('#stBody .stp [data-tk="f"]'); await adm.waitForSelector('#tkSheet.open', { timeout: 3000 }); await sleep(400);
    check(/Founder of Flyntro/.test(await adm.textContent('#tkSheet')) && !(await adm.$('#gal.open')), 'tapping it says "Founder of Flyntro"');
    await adm.screenshot({ path: '/tmp/claude-0/founder-sheet.png' });
    await adm.click('#tkOk'); await sleep(400);
    await adm.screenshot({ path: '/tmp/claude-0/founder-settings.png' });
    // the pencil on the Settings card opens Edit profile (it was lost on Android on 2026-12-10)
    await adm.click('#stBody .stp .ed'); await adm.waitForSelector('#profile.open', { timeout: 5000 });
    check(!(await adm.$('#gal.open')), 'the pencil opens Edit profile, not the profile as others see it');
    await adm.click('#pfClose'); await sleep(500);
    await adm.click('[data-act="admin"]'); await adm.waitForFunction(() => /No open reports/.test(document.getElementById('adList').innerText), null, { timeout: 15000 });
    check(true, 'reported by 1 person: not in the admin list (warned by itself)');
    await adm.evaluate(() => document.getElementById('adminPanel').classList.remove('open'));
    await adm.evaluate(uid => window.__fb.addDoc(window.__fb.collection(window.__fb.db, 'reports'), { from: window.__fb.auth.currentUser.uid, about: uid, reason: 'spam', at: window.__fb.serverTimestamp() }), artaUid);

    check(true, 'the administrator sees "Admin panel" in Settings'); await shot(adm, 'a1-settings');
    await adm.click('[data-act="admin"]');
    await adm.waitForSelector('#adminPanel.open .adrow', { timeout: 15000 });
    await adm.ctx.route('https://photos.flyntro.com/v1/admin/*/mail', r => r.fulfill(r.request().method() === 'OPTIONS' ? { status: 204, headers: { 'access-control-allow-origin': '*', 'access-control-allow-headers': '*' } }
      : { status: 200, headers: { 'access-control-allow-origin': '*' }, contentType: 'application/json', body: '{"email":"arta@test.dev","ok":false,"off":false}' }));
    await adm.waitForFunction(() => /Arta/.test(document.getElementById('adList').innerText), null, { timeout: 10000 });
    check(/Harassment/.test(await adm.innerText('#adList')), 'the report about Arta is listed with its reason');
    await sleep(800); await shot(adm, 'a2-reports');
    await adm.click('#adList .adrow');
    await adm.waitForSelector('#admUser.open [data-a="warn"]', { timeout: 15000 });
    check(/Arta, 30/.test(await adm.innerText('#auBody')), 'the person page shows Arta');
    await adm.waitForFunction(() => /arta@test\.dev/.test((document.getElementById('auMail') || {}).textContent || ''), null, { timeout: 10000 }).catch(() => {});
    check(/arta@test\.dev · Not confirmed/.test(await adm.innerText('#auMail').catch(() => '')), 'the person page shows the email of the account');
    check(await adm.evaluate(() => document.querySelectorAll('.adstats div').length === 3 && !document.getElementById('asQ')), 'three numbers on top, no Searching');
    await shot(adm, 'admin-person'); await adm.evaluate(() => document.querySelector('#auMail').scrollIntoView({ block: 'center' })); await shot(adm, 'admin-email');
    await sleep(600); await shot(adm, 'a3-person');
    await adm.click('[data-a="warn"]'); await adm.waitForSelector('#admAsk.open');
    await adm.click('#aaC button:first-child'); await sleep(300); await shot(adm, 'a4-warn');
    await adm.click('#aaOk');
    await arta.waitForSelector('#warnSheet.open', { timeout: 15000 });
    check(/respectful/.test(await arta.innerText('#warnT')), 'Arta sees the warning at once');
    await sleep(400); await shot(arta, 'b1-warning');
    await arta.click('#warnOk'); await sleep(1500);
    check(await adm.evaluate(async uid => { const s = await window.__fb.getDoc(window.__fb.doc(window.__fb.db, 'mod', uid)); return !!(s.data().ack); }, artaUid), 'Arta tapped "I understand" (saved as read)');
    await adm.waitForSelector('#admUser.open [data-a="pause"]', { timeout: 15000 });
    await adm.click('[data-a="pause"]'); await adm.waitForSelector('#admAsk.open');
    await adm.click('#aaC button:nth-child(2)'); await adm.fill('#aaI', 'Insults in chat'); await adm.click('#aaOk');
    await arta.waitForFunction(() => !document.getElementById('banGate').hidden, null, { timeout: 15000 });
    check(/PAUSED/.test(await arta.innerText('#banT')) && /Insults in chat/.test(await arta.innerText('#banWhy')), 'Arta sees "ACCOUNT PAUSED" with the reason');
    await sleep(400); await shot(arta, 'b2-paused');
    const canWrite = () => arta.evaluate(async () => { try { await window.__fb.setDoc(window.__fb.doc(window.__fb.db, 'users', window.__fb.auth.currentUser.uid), { bio: 'x' }, { merge: true }); return true; } catch (e) { return false; } });
    check(!(await canWrite()), 'a paused account cannot write');
    await adm.waitForSelector('#admUser.open [data-a="reopen"]', { timeout: 15000 });
    await adm.click('[data-a="reopen"]'); await adm.waitForSelector('#admAsk.open');
    await Promise.all([arta.waitForNavigation({ timeout: 30000 }), adm.click('#aaOk')]);   // Arta's page starts again by itself
    await arta.waitForFunction(() => window.__T && window.__T.me && document.getElementById('banGate').hidden, null, { timeout: 60000 });
    check(await canWrite(), 'reopened: Arta can use Flyntro again (the page reloaded by itself)');
    await adm.click('#closeAdmUser'); await adm.click('#adTabs [data-t="log"]');
    await adm.waitForFunction(() => /Account reopened/.test(document.getElementById('adList').innerText), null, { timeout: 10000 });
    check(/Warning sent/.test(await adm.innerText('#adList')) && /Account paused/.test(await adm.innerText('#adList')), 'History lists the warning, the pause and the reopening');
    await shot(adm, 'a5-history');
    await adm.click('#adTabs [data-t="people"]'); await adm.waitForSelector('#adQ'); await adm.fill('#adQ', 'bor');
    await adm.waitForFunction(() => /Bora/.test(document.getElementById('adRes').innerText), null, { timeout: 10000 });
    check(true, 'People: searching "bor" finds Bora');
    // New: newest profile first, in groups by country, 10 at a time; going back to a tab reads nothing again (owner, 2027-01-01)
    const PR = 'paged' + Date.now();
    for (let i = 0; i < 12; i++) {
      const at = new Date(Date.now() + 60000 + i * 1000), S = v => ({ stringValue: v }), [city, country] = i % 2 ? ['Berlin', 'Germany'] : ['Oslo', 'Norway'];
      const r = await fetch(`http://127.0.0.1:8080/v1/projects/demo-flyntro/databases/(default)/documents/users/${PR}${i}`, { method: 'PATCH', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' },
        body: JSON.stringify({ fields: { name: S('Pg' + i), age: { integerValue: 30 }, gender: S('m'), city: S(city), country: S(country), lat: { doubleValue: 1 }, lng: { doubleValue: 1 }, bio: S(''), photo: S(''), lastSeen: { timestampValue: at.toISOString() }, accepted: { mapValue: { fields: { at: S(at.toISOString()) } } } } }) });
      if (!r.ok) throw Error('profile ' + r.status);
    }
    await adm.click('#closeAdmin'); await adm.evaluate(() => { const f = window.__fb, g = f.getDocs; window.__reads = []; f.getDocs = async q => { const s = await g(q); window.__reads.push(s.size); return s; }; });
    await adm.evaluate(() => { if (!document.querySelector('[data-act="admin"]')) document.getElementById('btnSettings').click(); }); await sleep(400);
    await adm.evaluate(() => document.querySelector('[data-act="admin"]').click()); await sleep(1500);
    const before = await adm.evaluate(() => window.__reads.length);
    await adm.click('#adTabs [data-t="new"]'); await adm.waitForFunction(() => /Pg11, 30/.test(document.getElementById('adList').innerText), null, { timeout: 10000 });
    const look = () => adm.evaluate(() => ({ heads: [...document.querySelectorAll('#adList .stgt')].map(x => x.textContent.trim()), rows: document.querySelectorAll('#adList .adrow').length, more: !!document.querySelector('#adList .admore'), first: document.querySelector('#adList .adrow').innerText, reads: window.__reads.slice() }));
    let v = await look(); await shot(adm, 'a6-new');
    check(v.rows === 10 && v.more && v.reads.length === before + 1 && v.reads[before] === 10, 'New: only 10 profiles are read, with "Show more" under them');
    check(v.heads.join() === 'Germany · 5,Norway · 5' && /Profile since .*20\d\d/.test(v.first), 'New: in groups by country, with the day and time the profile was made');
    await adm.click('#adList .admore'); await adm.waitForFunction(() => document.querySelectorAll('#adList .adrow').length > 10, null, { timeout: 10000 });
    v = await look(); check(v.heads[0] === 'Germany · 6' && v.heads[1] === 'Norway · 6' && v.rows > 12 && new Set(await adm.evaluate(() => [...document.querySelectorAll('#adList .adrow')].map(x => x.innerText))).size === v.rows, 'New: "Show more" adds the next ones to their countries, nobody twice');
    await adm.click('#adTabs [data-t="people"]'); await adm.waitForFunction(() => document.querySelectorAll('#adRes .adrow').length === 10 && document.querySelector('#adRes .admore'), null, { timeout: 10000 }); await shot(adm, 'a7-people');
    const n = await adm.evaluate(() => window.__reads.length);
    await adm.click('#adTabs [data-t="new"]'); await sleep(500); await adm.click('#adTabs [data-t="people"]'); await sleep(500);
    v = await look(); check(v.rows === 10 && v.reads.length === n, 'People: the 10 last active; going from tab to tab reads nothing again');
    for (let i = 0; i < 12; i++) await fetch(`http://127.0.0.1:8080/v1/projects/demo-flyntro/databases/(default)/documents/users/${PR}${i}`, { method: 'DELETE', headers: { authorization: 'Bearer owner' } });
    for (const p of [arta, bora, adm]) console.log(p.errs.join('\n')); for (const p of [arta, bora, adm]) check(!p.errs.filter(e => !/photos\.flyntro\.com|401|503|tile|flagcdn|bigdatacloud|open-meteo/.test(e)).length, 'no page errors: ' + p.errs.filter(e => !/photos\.flyntro\.com|401|503|tile|flagcdn|bigdatacloud|open-meteo/.test(e)).slice(0, 3).join(' | '));
  } catch (e) { console.error(e); fails++; }
  await browser.close(); srv.close();
  console.log(fails ? fails + ' FAILED' : 'ALL OK'); process.exit(fails ? 1 : 0);
})();
