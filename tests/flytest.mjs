// FLY v2 protocol test: many simulated app clients (the real code from index.html) against the Firestore + Auth emulators.
import { initializeApp } from 'firebase/app';
import * as A from 'firebase/auth';
import * as F from 'firebase/firestore';
import fs from 'node:fs';

const html = fs.readFileSync(process.argv[2] || new URL('../index.html', import.meta.url), 'utf8');
const main = html.match(/<script type="module">([\s\S]*?)<\/script>/g).pop().replace(/^<script type="module">/, '').replace(/<\/script>$/, '');
const cut = (a, b) => { const i = main.indexOf(a); const j = main.indexOf(b, i); if (i < 0 || j < 0) throw Error('marker ' + a); return main.slice(i, j); };
let flyBlock = cut('/* ---------- FLY: pair with people who are searching at the same moment', 'function flyTo(t) {');
for (const [a, b] of [['QUEUE_FRESH_MS = 130000', 'QUEUE_FRESH_MS = env.fresh || 130000'], ['QUEUE_BEAT_MS = 60000', 'QUEUE_BEAT_MS = env.beat || 60000'], ['RETRY_MS = 25000', 'RETRY_MS = env.retry || 25000']]) { if (!flyBlock.includes(a)) throw Error(a); flyBlock = flyBlock.replace(a, b); }   // (shorter waits for the tests)
const rtBlock = cut('function toPerson(uid, d) {', 'function presence() {');
const okPhotoSrc = (main.match(/^const okPhoto = .*$/m) || [''])[0]; if (!okPhotoSrc) throw Error('okPhoto not found');   // (a profile photo = only a Google account picture)

const sleep = ms => new Promise(r => setTimeout(r, ms));
const PROJECT = 'demo-flyntro';
async function wipe() { await fetch(`http://127.0.0.1:8080/emulator/v1/projects/${PROJECT}/databases/(default)/documents`, { method: 'DELETE' }); }

const verifyEmail = async uid => { const r = await fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:update?key=fake-key', { method: 'POST', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify({ localId: uid, emailVerified: true }) }); if (!r.ok) throw Error('verify email ' + r.status); };   // the rules only let confirmed emails write
let nClient = 0; const clients = [];   // (everyone of the running scenario: stopped at its end, a searcher now looks at the queue again by itself)
const flights = [];   // {from, to, t}
const claimDev = async (db, uid, id = 'w-' + [...crypto.getRandomValues(new Uint8Array(16))].map(x => x.toString(16).padStart(2, '0')).join('')) => { const b = F.writeBatch(db); b.set(F.doc(db, 'devices', id), { uid, at: F.serverTimestamp() }); b.set(F.doc(db, 'priv', uid), { dev: id }); await b.commit(); return id; };   // one account per device (the rules require it to search)
const dummyEl = () => {   // a stand-in for any page element: every unknown method does nothing and returns another stand-in
  const base = { classList: { add() {}, remove() {}, toggle() {}, contains() { return false; } }, innerHTML: '', textContent: '', style: { setProperty() {} }, dataset: {}, children: [] };
  return new Proxy(base, { get: (t, k) => k in t ? t[k] : (k === Symbol.toPrimitive || k === 'then') ? undefined : () => dummyEl(), set: (t, k, v) => { t[k] = v; return true; } });
};

async function makeClient(name, opts = {}) {
  const app = initializeApp({ apiKey: 'fake-key', projectId: PROJECT, authDomain: PROJECT + '.firebaseapp.com' }, 'c' + (nClient++) + name);
  const auth = A.getAuth(app); A.connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true });
  const db = F.initializeFirestore(app, {}); F.connectFirestoreEmulator(db, '127.0.0.1', 8080);
  const cred = await A.createUserWithEmailAndPassword(auth, name.toLowerCase() + '.' + Date.now() + Math.random().toString(36).slice(2, 6) + '@test.dev', 'password123');
  const uid = cred.user.uid; await verifyEmail(uid); await cred.user.getIdToken(true); await claimDev(db, uid);
  const store = new Map(), docL = [], winL = [];
  const env = {
    fresh: opts.fresh, beat: opts.beat, retry: opts.retry,
    fb: Object.assign({ auth, db }, A, F),
    SESSION: { uid, name },
    LS: { get(k, d) { return store.has(k) ? JSON.parse(store.get(k)) : d; }, set(k, v) { store.set(k, JSON.stringify(v)); }, del(k) { store.delete(k); } },
    save: { pref: opts.pref || 'all', filters: Object.assign({ ageMin: 18, ageMax: 99, mode: 'all', countries: [] }, opts.filters || {}), blocked: opts.blocked || [], read: {}, chats: {}, muted: [], pinned: [], munread: [] },
    $: () => dummyEl(), sheetEl: dummyEl(),
    toast: (ic, m) => { if (opts.log) console.log(`  [${name}] toast: ${m}`); },
    setStatus: () => {},
    S: { mode: 'idle' },
    document: { hidden: false, addEventListener: (ev, fn) => docL.push([ev, fn]) },
    addEventListener: (ev, fn) => winL.push([ev, fn]),
    flew: t => { flights.push({ from: name, fromUid: uid, to: t.name, toUid: t.uid, t: Date.now() }); if (opts.log) console.log(`  [${name}] flies to ${t.name}`); }
  };
  const src = `
    let me = null; const realById = new Map(), realChats = new Map(); let clockOffset = 0; let chatView = null; let active = null;
    const { fb, SESSION, LS, save, $, sheetEl, toast, setStatus, S, document, addEventListener } = env;
    const picsOf = d => { const a = Array.isArray(d && d.pics) ? d.pics : []; return [0, 1, 2, 3].map(i => (typeof a[i] === 'number' && a[i] > 0) ? a[i] : 0); };
    const tms0 = v => v && v.toMillis ? v.toMillis() : 0, hidAt = d => tms0(d && d.h && d.h[SESSION.uid]), flyAt = d => d && d.fly && d.fly.st === 'ok' ? tms0(d.fly.u || d.fly.at) : 0;
    const chatEnded = d => !!(d && d.un && !(flyAt(d) > tms0(d.un.at))), closeChatSheet = () => {}, chatRowsNow = () => {}, chatShown = () => true;   // (Delete chat / Unfriend helpers that live outside the extracted blocks)
    const FIREBASE_CONFIG = {}; let myLoc = { city: 'Test' }, rtGo = null, gateOpen = false; const chatsLiveUpdate = () => {}, PREF = { online: () => true, receipts: () => true, alerts: () => true, vibrate: () => true };   // (start-flow state that FLY waits for: signed in, location found)
    const frEvent = () => {}, leaveBlocked = () => {}; const window = {}; const requestAnimationFrame = f => setTimeout(f, 16); const navigator = { vibrate() {} };
    const icon = () => ''; const canon = n => n; const lName = () => ''; const T = (s, a) => s.split('##')[0]; const LOC = 'en-US'; const pickPerson = () => null; const persist = () => {}; const showUnread = () => {};
    const toHex = buf => [...new Uint8Array(buf)].map(b => b.toString(16).padStart(2, '0')).join('');
    const people = []; const addMarker = p => {}; const SKIN = ['a', 'b']; const HAIR = ['c', 'd']; const ll2v = () => ({});
    const PRESENCE_EVERY = 1; const presence = () => {}; const chatFromDoc = () => {}; const chatHeader = () => {}; const stopRealChat = () => {};
    let unsubChats = null, unsubMsgs = null, presenceT = null, rtStarted = false;
    ${okPhotoSrc}
    ${flyBlock}
    function flyTo(t) { env.flew(t); S.mode = 'flying'; }
    ${rtBlock}
    return { fly, stopSearch, restartSearch, look: () => { if (finding && finding.fs) lookAgain(finding.fs, 0); }, get finding() { return finding; }, setMe: d => { me = Object.assign({ uid: SESSION.uid }, d); flightsN = 0; },
      listenChats, realChats, stopChats: () => { if (unsubChats) unsubChats(); unsubChats = null; } };`;
  const c = new Function('env', src)(env);
  c.name = name; c.uid = uid; c.env = env; c.db = db; c.app = app;
  c.setMe({ name, age: opts.age || 30, gender: opts.gender || 'm', city: opts.city || 'Pristina', country: opts.country || 'Kosovo', lat: 42.66, lng: 21.17, bio: '', photo: '' });
  c.listenChats(true);
  c.hide = () => { env.document.hidden = true; docL.filter(x => x[0] === 'visibilitychange').forEach(x => x[1]()); };
  c.show = () => { env.document.hidden = false; docL.filter(x => x[0] === 'visibilitychange').forEach(x => x[1]()); };
  // a "crash": the app is gone without cleaning up (its queue document stays, nobody answers its asks)
  c.crash = () => { const f = c.finding; if (f && f.fs) { clearInterval(f.fs.hb); f.fs.alive = false; f.fs.ended = true; if (f.fs.wake) f.fs.wake(); } c.stopChats(); };
  clients.push(c); return c;
}

async function queueDocs(db) { const s = await F.getDocs(F.collection(db, 'queue')); return s.docs.map(d => d.id); }
async function until(fn, ms = 30000) { const t0 = Date.now(); while (Date.now() - t0 < ms) { if (await fn()) return true; await sleep(100); } return false; }

function checkPairs(clients, label) {
  const byUid = new Map(clients.map(c => [c.uid, c]));
  const mine = flights.filter(f => byUid.has(f.fromUid));
  const out = new Map(); let ok = true;
  for (const f of mine) { if (out.has(f.fromUid)) { console.log(`  FAIL ${label}: ${f.from} flew twice`); ok = false; } out.set(f.fromUid, f.toUid); }
  for (const [a, b] of out) if (out.get(b) !== a) { console.log(`  FAIL ${label}: one-sided ${byUid.get(a).name} -> ${byUid.get(b) ? byUid.get(b).name : b}`); ok = false; }
  return { ok, out };
}

const results = [];
const ONLY = process.env.ONLY ? new RegExp(process.env.ONLY, 'i') : null;   // ONLY='no connection|filters' runs just those
async function scenario(name, fn) {
  if (ONLY && !ONLY.test(name)) return;
  flights.length = 0; await wipe();
  const t0 = Date.now();
  try { const r = await fn(); results.push([name, r !== false]); console.log(`${r !== false ? 'PASS' : 'FAIL'} ${name} (${((Date.now() - t0) / 1000).toFixed(1)} s)`); }
  catch (e) { results.push([name, false]); console.log(`FAIL ${name}: ${e && e.stack || e}`); }
  clients.splice(0).forEach(c => { c.stopSearch(); c.stopChats(); });
}

await scenario('two people search at the same time', async () => {
  const a = await makeClient('Ana', { gender: 'f' }), b = await makeClient('Ben');
  a.fly(false); b.fly(false);
  const ok = await until(() => flights.length >= 2, 20000);
  const { ok: mutual } = checkPairs([a, b], 'two');
  const q = await queueDocs(a.db);
  if (q.length) console.log('  queue left:', q);
  return ok && mutual && !q.length;
});

await scenario('one waits, the other comes 3 s later', async () => {
  const a = await makeClient('Cora', { gender: 'f' }); a.fly(false);
  await sleep(3000);
  const b = await makeClient('Dan'); b.fly(false);
  const ok = await until(() => flights.length >= 2, 20000);
  return ok && checkPairs([a, b], 'late').ok;
});

await scenario('ten people start within 2 seconds: five pairs, all mutual', async () => {
  const cs = [];
  for (let i = 0; i < 10; i++) cs.push(await makeClient('P' + i, { gender: i % 2 ? 'f' : 'm' }));
  await Promise.all(cs.map(async (c, i) => { await sleep(Math.random() * 2000); c.fly(false); }));
  const ok = await until(() => flights.length >= 10, 40000);
  const r = checkPairs(cs, 'ten');
  console.log(`  flights: ${flights.length}`);
  return ok && r.ok;
});

await scenario('odd number (5): two pairs, the fifth keeps searching, then pairs with a newcomer', async () => {
  const cs = [];
  for (let i = 0; i < 5; i++) cs.push(await makeClient('Q' + i));
  cs.forEach(c => c.fly(false));
  await until(() => flights.length >= 4, 30000); await sleep(3000);
  const r1 = checkPairs(cs, 'five');
  const left = cs.filter(c => !flights.some(f => f.fromUid === c.uid));
  if (flights.length !== 4 || left.length !== 1) { console.log('  flights', flights.length); return false; }
  const q = await queueDocs(cs[0].db);
  if (q.length !== 1 || q[0] !== left[0].uid) { console.log('  queue should hold only the one left:', q); return false; }
  const n = await makeClient('Newcomer'); n.fly(false);
  const ok = await until(() => flights.length >= 6, 20000);
  return r1.ok && ok && checkPairs(cs.concat([n]), 'five+1').ok;
});

await scenario('filters: she wants women only, he is a man (never paired); then a woman comes', async () => {
  const a = await makeClient('Eva', { gender: 'f', pref: 'f' }), b = await makeClient('Finn', { gender: 'm' });
  a.fly(false); b.fly(false);
  await sleep(6000);
  if (flights.length) { console.log('  should not pair', flights); return false; }
  const c = await makeClient('Gia', { gender: 'f', pref: 'f' }); c.fly(false);   // she also wants women only, so Eva is her only fit (Finn keeps searching)
  const ok = await until(() => flights.length >= 2, 20000);
  const r = checkPairs([a, b, c], 'filters');
  const evaWithGia = r.out.get(a.uid) === c.uid, finnAlone = !r.out.has(b.uid);
  if (!evaWithGia || !finnAlone) console.log('  pairs:', [...r.out].map(([x, y]) => [x, y].map(u => [a, b, c].find(k => k.uid === u).name).join(' -> ')));
  return ok && r.ok && evaWithGia && finnAlone;
});

await scenario('age and country filters both ways', async () => {
  const a = await makeClient('Hana', { age: 25, filters: { ageMin: 18, ageMax: 30 } });
  const b = await makeClient('Ivo', { age: 45 });                                   // too old for Hana
  const c = await makeClient('Jon', { age: 28, country: 'Albania', filters: { mode: 'except', countries: ['Kosovo'] } });   // does not want Kosovo
  const d = await makeClient('Kai', { age: 29, country: 'Albania', filters: { mode: 'only', countries: ['Albania'] } });  // only Albania
  [a, b, c, d].forEach(x => x.fly(false));
  await until(() => flights.length >= 2, 15000); await sleep(4000);
  const r = checkPairs([a, b, c, d], 'agecountry');
  // Hana(25, Kosovo) can only go with nobody: Ivo too old, Jon does not want Kosovo, Kai only Albania. Jon and Kai fit each other.
  const ok = flights.length === 2 && r.out.get(c.uid) === d.uid;
  if (!ok) console.log('  flights', flights.map(f => f.from + '->' + f.to));
  return r.ok && ok;
});

await scenario('blocked person is never paired', async () => {
  const b = await makeClient('Leo');
  const a = await makeClient('Mia', { gender: 'f', blocked: [] });
  a.env.save.blocked.push('u_' + b.uid);
  b.fly(false); await sleep(800); a.fly(false);   // Mia is newer: she scans and skips Leo
  await sleep(5000);
  if (flights.length) { console.log('  paired!', flights); return false; }
  const c = await makeClient('Nia', { gender: 'f' });
  // the newcomer asks the longest waiting first (Leo): Leo and Nia pair; Mia keeps searching
  c.fly(false);
  await until(() => flights.length >= 2, 15000); await sleep(2000);
  const r = checkPairs([a, b, c], 'blocked');
  const mia = r.out.get(a.uid);
  return r.ok && mia !== b.uid && flights.length === 2;
});

await scenario('blocked person who asks me gets a no (I joined first)', async () => {
  const a = await makeClient('Ola', { gender: 'f' });
  const b = await makeClient('Pio');
  a.env.save.blocked.push('u_' + b.uid);
  a.fly(false); await sleep(1500); b.fly(false);   // Pio is newer: he asks Ola, she must say no
  await sleep(6000);
  if (flights.length) { console.log('  paired!', flights); return false; }
  const fly = (await F.getDoc(F.doc(a.db, 'chats', [a.uid, b.uid].sort().join('_')))).data().fly;
  if (fly.st !== 'no') { console.log('  fly state', fly.st); return false; }
  return true;
});

await scenario('a crashed searcher (queue doc left behind) does not block others', async () => {
  const dead = await makeClient('Dead'); dead.fly(false); await sleep(1500); dead.crash();
  const a = await makeClient('Quin'); a.fly(false);   // asks Dead first (longest waiting), waits 9 s, gives up
  await sleep(2500);
  const b = await makeClient('Rae'); b.fly(false);
  const ok = await until(() => flights.length >= 2, 30000);
  const r = checkPairs([a, b], 'crash');
  return ok && r.ok && r.out.get(a.uid) === b.uid && !flights.some(f => f.toUid === dead.uid);
});

await scenario('no answer in time: asked again a little later, then they pair', async () => {
  const a = await makeClient('Una', { gender: 'f' }); a.fly(false); await sleep(1200);
  a.stopChats();   // her phone has no connection for a moment: she does not see the ask (her queue document stays fresh)
  const b = await makeClient('Vito', { retry: 2500 }); b.fly(false);
  await sleep(10500);   // he waited 9 s and closed his ask
  if (flights.length) { console.log('  paired without an answer', flights); return false; }
  a.listenChats(true);
  const ok = await until(() => flights.length >= 2, 15000);
  return ok && checkPairs([a, b], 'again').ok;
});

await scenario('nobody could see me for a while (no connection): I look at the queue again when I am back', async () => {
  const at = (uid, ms) => fetch(`http://127.0.0.1:8080/v1/projects/${PROJECT}/databases/(default)/documents/queue/${uid}?updateMask.fieldPaths=at`, { method: 'PATCH', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify({ fields: { at: { timestampValue: new Date(ms).toISOString() } } }) });
  const a = await makeClient('Wim', { gender: 'm', beat: 6000, fresh: 5000 }); a.fly(false); await sleep(2500);   // (his signs of life every 6 s; "too late" after 5 s)
  await at(a.uid, Date.now() - 200000);   // the server has not heard from him for more than three minutes
  const b = await makeClient('Yara', { gender: 'f' }); b.fly(false);
  await sleep(1500);
  if (flights.length) { console.log('  paired with an old document', flights); return false; }
  const ok = await until(() => flights.length >= 2, 15000);   // his next sign of life goes through: he looks again and asks her
  return ok && checkPairs([a, b], 'back').ok;
});

await scenario('my queue document is gone (stopped on my other device): I join again by myself', async () => {
  const a = await makeClient('Kaja', { gender: 'f', beat: 2500 }); a.fly(false); await sleep(1000);
  await F.deleteDoc(F.doc(a.db, 'queue', a.uid)); await sleep(2600);
  const b = await makeClient('Luan', { gender: 'm' }); b.fly(false);
  const ok = await until(() => flights.length >= 2, 15000);
  return ok && checkPairs([a, b], 'rejoin').ok;
});

await scenario('a no counts for the whole search: not asked again and again', async () => {
  const a = await makeClient('Zoe', { gender: 'f' }), b = await makeClient('Abel');
  a.env.save.blocked.push('u_' + b.uid);
  a.fly(false); await sleep(1200); b.fly(false); await sleep(2500);
  const ref = F.doc(a.db, 'chats', [a.uid, b.uid].sort().join('_')), aid = (await F.getDoc(ref)).data().fly.aid;
  b.look(); await sleep(1500); b.look(); await sleep(1500);
  const f = (await F.getDoc(ref)).data().fly;
  if (f.aid !== aid || f.st !== 'no') console.log('  asked again', aid, f.aid, f.st);
  return !flights.length && f.aid === aid && f.st === 'no';
});

await scenario('app in the background pauses the search, coming back resumes it', async () => {
  const a = await makeClient('Sol'); a.fly(false); await sleep(1500);
  a.hide(); await sleep(1500);
  let q = await queueDocs(a.db);
  if (q.includes(a.uid)) { console.log('  queue doc still there while hidden'); return false; }
  const b = await makeClient('Tea'); b.fly(false); await sleep(3000);
  if (flights.length) { console.log('  paired while hidden', flights); return false; }
  a.show();   // a new session: Sol scans, finds Tea, asks
  const ok = await until(() => flights.length >= 2, 20000);
  return ok && checkPairs([a, b], 'bg').ok;
});

await scenario('stop button: leaves the queue', async () => {
  const a = await makeClient('Uma'); a.fly(false); await sleep(1500);
  a.fly(false);   // tap again = stop
  await sleep(1000);
  const q = await queueDocs(a.db);
  return !q.includes(a.uid) && !a.finding;
});

await scenario('changing filters while searching restarts the search with the new choices', async () => {
  const a = await makeClient('Vin', { gender: 'm', pref: 'f' }); a.fly(false);
  const b = await makeClient('Wes', { gender: 'm' }); b.fly(false);
  await sleep(4000);
  if (flights.length) { console.log('  paired too early', flights); return false; }
  a.env.save.pref = 'all'; a.restartSearch();
  const ok = await until(() => flights.length >= 2, 20000);
  return ok && checkPairs([a, b], 'restart').ok;
});

await scenario('rejoin within 20 s (old queue doc) still works', async () => {
  const a = await makeClient('Xia'); a.fly(false); await sleep(1200);
  a.crash();   // the doc stays, refreshed less than 20 s ago
  a.env.S.mode = 'idle';
  // a fresh client object for the same account is not possible here; instead the same client starts again
  a.fly(false); a.fly(false);   // stop + start: joinQueue must handle the 20 s rule
  await sleep(2500);
  const q = await queueDocs(a.db);
  const d = (await F.getDoc(F.doc(a.db, 'queue', a.uid))).data();
  return q.includes(a.uid) && !!d && !!d.sid;
});

await scenario('twenty people, random starts over 6 s and random stops: no one-sided pairs', async () => {
  const cs = [];
  for (let i = 0; i < 20; i++) cs.push(await makeClient('R' + i, { gender: i % 2 ? 'f' : 'm', age: 20 + (i % 15) }));
  await Promise.all(cs.map(async (c, i) => {
    await sleep(Math.random() * 6000); c.fly(false);
    if (i % 7 === 3) { await sleep(500 + Math.random() * 2000); if (c.finding) { c.fly(false); await sleep(300); c.fly(false); } }   // stop and start again
    if (i % 9 === 4) { await sleep(800); c.hide(); await sleep(1500); c.show(); }
  }));
  await until(() => flights.length >= 20, 60000);
  await sleep(3000);
  const r = checkPairs(cs, 'twenty');
  const left = cs.filter(c => !flights.some(f => f.fromUid === c.uid)).map(c => c.name);
  console.log(`  flights: ${flights.length}, still searching: ${left.join(', ') || 'nobody'}`);
  return r.ok && left.length <= 1;
});

console.log('\n' + results.filter(r => r[1]).length + '/' + results.length + ' passed');
process.exit(results.every(r => r[1]) ? 0 : 1);
