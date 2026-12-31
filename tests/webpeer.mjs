// One web app client (the real FLY + chat code from index.html) for the cross test with the Android code (FlyEmulatorTest).
// Usage: node webpeer.mjs <name> <gender f|m> <startDelayMs> [deafMs: for that long it does not see the asks of others]
// Prints: UID <uid>, PAIRED <uid>, GOT <text>, SENT, and finally DONE (or FAIL <reason>).
import { initializeApp } from 'firebase/app';
import * as A from 'firebase/auth';
import * as F from 'firebase/firestore';
import fs from 'node:fs';

const [name = 'Wera', gender = 'f', delayMs = '0', deafMs = '0'] = process.argv.slice(2);
const html = fs.readFileSync(new URL('../index.html', import.meta.url), 'utf8');
const main = html.match(/<script type="module">([\s\S]*?)<\/script>/g).pop().replace(/^<script type="module">/, '').replace(/<\/script>$/, '');
const cut = (a, b) => { const i = main.indexOf(a); const j = main.indexOf(b, i); if (i < 0 || j < 0) throw Error('marker ' + a); return main.slice(i, j); };
const flyBlock = cut('/* ---------- FLY: pair with people who are searching at the same moment', 'function flyTo(t) {');
const rtBlock = cut('function toPerson(uid, d) {', 'function presence() {');
const okPhotoSrc = (main.match(/^const okPhoto = .*$/m) || [''])[0]; if (!okPhotoSrc) throw Error('okPhoto not found');   // (a profile photo = only a Google account picture)
const cutSrc = (main.match(/^const cutTxt = .*$/m) || [''])[0]; if (!cutSrc) throw Error('cutTxt not found');   // (the first n letters, never half an emoji)
const endBlock = cut('const hidAt = d =>', 'async function openRealChat(p, isNew) {');   // (hidAt, flyAt, chatEnded, docOnly)
const sendBlock = cut('async function sendReal(p, text, extra) {', '/* ----- chat photos: view once');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const out = s => console.log(s);
const PROJECT = 'demo-flyntro';
const claimDev = async (db, uid, id = 'w-' + [...crypto.getRandomValues(new Uint8Array(16))].map(x => x.toString(16).padStart(2, '0')).join('')) => { const b = F.writeBatch(db); b.set(F.doc(db, 'devices', id), { uid, at: F.serverTimestamp() }); b.set(F.doc(db, 'priv', uid), { dev: id }); await b.commit(); return id; };   // one account per device (the rules require it to search)
const dummyEl = () => {   // a stand-in for any page element: every unknown method does nothing and returns another stand-in (same as flytest.mjs)
  const base = { classList: { add() {}, remove() {}, toggle() {}, contains() { return false; } }, innerHTML: '', textContent: '', style: { setProperty() {} }, dataset: {}, children: [] };
  return new Proxy(base, { get: (t, k) => k in t ? t[k] : (k === Symbol.toPrimitive || k === 'then') ? undefined : () => dummyEl(), set: (t, k, v) => { t[k] = v; return true; } });
};

const app = initializeApp({ apiKey: 'fake-key', projectId: PROJECT, authDomain: PROJECT + '.firebaseapp.com' }, 'peer');
const auth = A.getAuth(app); A.connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true });
const db = F.initializeFirestore(app, {}); F.connectFirestoreEmulator(db, '127.0.0.1', 8080);
const verifyEmail = async uid => { const r = await fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:update?key=fake-key', { method: 'POST', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify({ localId: uid, emailVerified: true }) }); if (!r.ok) throw Error('verify email ' + r.status); };   // the rules only let confirmed emails write
const cred = await A.createUserWithEmailAndPassword(auth, name.toLowerCase() + '.' + Date.now() + '@test.dev', 'password123');
const uid = cred.user.uid; await verifyEmail(uid); await cred.user.getIdToken(true); await claimDev(db, uid);
await F.setDoc(F.doc(db, 'users', uid), { name, age: 31, gender, city: 'London', country: 'United Kingdom', lat: 51.51, lng: -0.13, bio: 'web peer', photo: '', lastSeen: F.serverTimestamp() });
let paired = null;
const store = new Map();
const env = {
  fb: Object.assign({ auth, db }, A, F), SESSION: { uid, name },
  LS: { get(k, d) { return store.has(k) ? JSON.parse(store.get(k)) : d; }, set(k, v) { store.set(k, JSON.stringify(v)); }, del(k) { store.delete(k); } },
  save: { pref: 'all', filters: { ageMin: 18, ageMax: 99, mode: 'all', countries: [] }, blocked: [], read: {}, chats: {}, muted: [], pinned: [], munread: [] },
  $: () => dummyEl(), sheetEl: dummyEl(), toast: (ic, m) => out('TOAST ' + m), setStatus: () => {}, S: { mode: 'idle' },
  document: { hidden: false, addEventListener: () => {} }, addEventListener: () => {},
  flew: t => { paired = t.uid; out('PAIRED ' + t.uid); }
};
const src = `
  let me = null; const realById = new Map(), realChats = new Map(); let clockOffset = 0; let chatView = null; let active = null;
  const { fb, SESSION, LS, save, $, sheetEl, toast, setStatus, S, document, addEventListener } = env;
  const picsOf = d => { const a = Array.isArray(d && d.pics) ? d.pics : []; return [0, 1, 2, 3].map(i => (typeof a[i] === 'number' && a[i] > 0) ? a[i] : 0); };
  const closeChatSheet = () => {}, chatRowsNow = () => {};   // (hidAt, flyAt and chatEnded come with endBlock)
  const FIREBASE_CONFIG = {}; let myLoc = { city: 'Test' }, rtGo = null, gateOpen = false; const chatsLiveUpdate = () => {}, PREF = { online: () => true, receipts: () => true, alerts: () => true, vibrate: () => true };   // (start-flow state that FLY waits for: signed in, location found)
  const icon = () => ''; const canon = n => n; const pickPerson = () => null; const persist = () => {}; const showUnread = () => {};
  const frEvent = () => {}, leaveBlocked = () => {}; const window = {}; const requestAnimationFrame = f => setTimeout(f, 16); const navigator = { vibrate() {} };
  const pushNotify = () => {};   // (sendReal asks the photos Worker to notify the other person; no Worker here)
  const lName = () => ''; const T = (s, a) => s.split('##')[0]; const LOC = 'en-US';   // (the language helpers of index.html: English here, like flytest.mjs)
  const toHex = buf => [...new Uint8Array(buf)].map(b => b.toString(16).padStart(2, '0')).join('');
  const people = []; const addMarker = p => {}; const SKIN = ['a', 'b']; const HAIR = ['c', 'd']; const ll2v = () => ({});
  const PRESENCE_EVERY = 1; const presence = () => {}; const chatFromDoc = () => {}; const chatHeader = () => {}; const stopRealChat = () => {};
  const R_KEEP = 100, R_TRIM = 120;
  let unsubChats = null, unsubMsgs = null, presenceT = null, rtStarted = false;
  ${okPhotoSrc}
  ${flyBlock}
  function flyTo(t) { env.flew(t); S.mode = 'flying'; }
  ${rtBlock}
  ${cutSrc}
  ${endBlock}
  ${sendBlock}
  return { fly, setMe: d => { me = Object.assign({ uid: SESSION.uid }, d); flightsN = 0; }, listenChats, realChats, sendReal };`;   // (flightsN: FLY waits until the flight count is known, like flytest.mjs)
const c = new Function('env', src)(env);
c.setMe({ name, age: 31, gender, city: 'London', country: 'United Kingdom', lat: 51.51, lng: -0.13, bio: 'web peer', photo: '' });
if (+deafMs) setTimeout(() => c.listenChats(true), +deafMs); else c.listenChats(true);
out('UID ' + uid);
await sleep(+delayMs);
c.fly(false);
const t0 = Date.now();
while (!paired && Date.now() - t0 < 60000) await sleep(100);
if (!paired) { out('FAIL not paired'); process.exit(1); }
// wait for the message from the Android side (in r.<their uid> of the chat document)
const id = [uid, paired].sort().join('_');
let got = null; const t1 = Date.now();
while (!got && Date.now() - t1 < 60000) {
  const ch = c.realChats.get(id), d = ch && ch.d, arr = d && d.r && d.r[paired];
  if (Array.isArray(arr) && arr.length) got = arr[arr.length - 1].t;
  await sleep(100);
}
if (!got) { out('FAIL no message from android'); process.exit(1); }
out('GOT ' + got);
const ok = await c.sendReal({ uid: paired, name: 'Android' }, 'hello from web');
out(ok ? 'SENT' : 'FAIL send');
await sleep(4000);
const s = await F.getDocFromServer(F.doc(db, 'chats', id)); const d = s.data();
const sub = await F.getDocsFromServer(F.collection(db, 'chats', id, 'messages'));
out('DOC rs=' + d.rs + ' fly=' + (d.fly && d.fly.st) + ' rMine=' + JSON.stringify((d.r || {})[uid]) + ' rTheirs=' + JSON.stringify((d.r || {})[paired]) + ' sub=' + sub.size + ' lastText=' + d.lastText);
const q = await F.getDocsFromServer(F.collection(db, 'queue'));
out('QUEUE ' + q.size);
out('DONE');
process.exit(0);
