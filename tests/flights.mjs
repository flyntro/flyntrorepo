// FLY flights (2026-12-11): 10 flights without the blue tick, then the rules refuse a search (queue) until users.vf = true.
// flights/{uid}.n only goes up by one; the person can delete it only after the profile (Delete account).
// Usage (repo root, emulators running): node tests/flights.mjs
import { initializeApp } from 'firebase/app';
import * as A from 'firebase/auth';
import * as F from 'firebase/firestore';
import { card, queueDoc } from './docs.mjs';

const PROJECT = 'demo-flyntro'; let n = 0, fails = 0;
const check = (ok, msg) => { console.log((ok ? 'ok   ' : 'FAIL ') + msg); if (!ok) fails++; };
const verify = uid => fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:update?key=fake-key', { method: 'POST', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify({ localId: uid, emailVerified: true }) });
async function client(email) {
  const app = initializeApp({ apiKey: 'fake-key', projectId: PROJECT, authDomain: PROJECT + '.firebaseapp.com' }, 'fl' + n++);
  const auth = A.getAuth(app); A.connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true });
  const db = F.initializeFirestore(app, {}); F.connectFirestoreEmulator(db, '127.0.0.1', 8080);
  const c = await A.createUserWithEmailAndPassword(auth, email, 'password123'); await verify(c.user.uid); await c.user.getIdToken(true);
  return { uid: c.user.uid, db };
}
const can = async p => { try { await p; return true; } catch (e) { return false; } };
F.setLogLevel('silent');
const a = await client(`fla${Date.now()}@gmail.com`), b = await client(`flb${Date.now()}@gmail.com`);
await F.setDoc(F.doc(a.db, 'users', a.uid), card);
const dev = 'w-' + [...crypto.getRandomValues(new Uint8Array(16))].map(x => x.toString(16).padStart(2, '0')).join('');
{ const w = F.writeBatch(a.db); w.set(F.doc(a.db, 'devices', dev), { uid: a.uid, at: F.serverTimestamp() }); w.set(F.doc(a.db, 'priv', a.uid), { dev }); await w.commit(); }
const fl = x => F.doc(x.db, 'flights', a.uid), q = () => F.doc(a.db, 'queue', a.uid);
const search = async () => { const ok = await can(F.setDoc(q(), queueDoc())); if (ok) await F.deleteDoc(q()); return ok; };
const fly = () => F.setDoc(fl(a), { n: F.increment(1), at: F.serverTimestamp() }, { merge: true });   // what the apps write after a FLY flight

check(await search(), 'no flights yet: searching works');
check(!(await can(F.setDoc(fl(a), { n: 5, at: F.serverTimestamp() }))), 'the count cannot start above 1');
check(await can(fly()), 'the first flight is counted');
check(!(await can(F.setDoc(fl(a), { n: 0, at: F.serverTimestamp() }))), 'the count cannot go down');
check(!(await can(F.updateDoc(fl(a), { n: 3, at: F.serverTimestamp() }))), 'the count cannot jump');
check(!(await can(F.deleteDoc(fl(a)))), 'the count cannot be deleted while the profile is there');
check(!(await can(F.setDoc(F.doc(b.db, 'flights', a.uid), { n: F.increment(1), at: F.serverTimestamp() }, { merge: true }))), 'nobody else can change it');
check(!(await can(F.getDoc(F.doc(b.db, 'flights', a.uid)))), 'nobody else can read it');
for (let i = 2; i <= 9; i++) await fly();
check((await F.getDoc(fl(a))).data().n === 9 && await search(), '9 flights: searching still works');
await fly();
check(!(await search()), '10 flights without the blue tick: the search is refused');
await fetch(`http://127.0.0.1:8080/v1/projects/${PROJECT}/databases/(default)/documents/users/${a.uid}?updateMask.fieldPaths=vf`, { method: 'PATCH', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify({ fields: { vf: { booleanValue: true } } }) });
check(await search(), 'verified (blue tick): searching works again');
// blue tick + new photos (2026-12-11): changing photos must drop vf and set vr = server time; vf/vr cannot be set by the person
const ud = () => F.doc(a.db, 'users', a.uid);
await fetch(`http://127.0.0.1:8080/v1/projects/${PROJECT}/databases/(default)/documents/users/${a.uid}?updateMask.fieldPaths=pics`, { method: 'PATCH', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify({ fields: { pics: { arrayValue: { values: [{ integerValue: '5' }, { integerValue: '6' }, { integerValue: '0' }, { integerValue: '0' }] } } } }) });
check(await can(F.updateDoc(ud(), { pics: [6, 5, 0, 0] })), 'verified: the same photos in a new order keep the tick');
check((await F.getDoc(ud())).data().vf === true, 'still verified after the new order');
// more about me (2026-12-12): optional fields with size limits
check(await can(F.updateDoc(ud(), { from: 'Kosovo', work: 'Teacher', next: 'Japan', talk: 'Old movies', langs: ['sq', 'en'], ints: ['travel'], here: ['friends'] })), 'more about me: accepted');
check(!(await can(F.updateDoc(ud(), { langs: ['a', 'b', 'c', 'd', 'e', 'f'] }))), 'more than 5 languages refused');
check(!(await can(F.updateDoc(ud(), { ints: [1, 2, 3, 4, 5, 6, 7] }))), 'more than 6 interests refused');
check(!(await can(F.updateDoc(ud(), { here: ['a', 'b', 'c', 'd'] }))), 'more than 3 reasons refused');
check(!(await can(F.updateDoc(ud(), { talk: 'x'.repeat(81) }))), 'talk longer than 80 refused');
check(!(await can(F.updateDoc(ud(), { langs: ['x'.repeat(5000)] }))), 'a language that is a long text refused');
check(!(await can(F.updateDoc(ud(), { here: [{ a: 1 }] }))), 'a reason that is not a text refused');
// a search holds only known fields and sizes: every searcher reads it (2026-12-22)
const sq = async o => { const ok = await can(F.setDoc(q(), queueDoc(o))); if (ok) await F.deleteDoc(q()); return ok; }, s2 = o => ({ s2: Object.assign({ pref: 'all', ageMin: 18, ageMax: 99, mode: 'only', countries: ['Kosovo', 'Japan'] }, o) });
check(await sq(s2({})) && await sq(s2({ avoid: [b.uid] })), 'choices: accepted (also with the "avoid" list of older apps)');
check(!(await sq(s2({ countries: ['x'.repeat(7000)] }))), 'choices: a huge list of countries refused');
check(!(await sq(s2({ more: 1 }))), 'choices: an unknown field refused');
check(!(await sq(s2({ pref: 'x' }))) && !(await sq({ s2: 5 })), 'choices: wrong values refused');
check(!(await sq({ sid: 'x'.repeat(41) })) && !(await sq({ pics: ['x', 0, 0, 0] })) && !(await sq({ photo: 'https://example.com/a.png' })), 'a long session id, wrong photos or an outside picture refused');
check(!(await can(F.updateDoc(ud(), { work: 5 }))), 'work must be text');
check(!(await can(F.updateDoc(ud(), { pics: [3, 0, 0, 0] }))), 'verified: new photos without giving the tick back are refused');
check(!(await can(F.updateDoc(ud(), { pics: [3, 0, 0, 0], vf: false }))), 'new photos need vr = server time');
check(!(await can(F.updateDoc(ud(), { vr: F.serverTimestamp() }))), 'vr only together with new photos');
check(await can(F.updateDoc(ud(), { pics: [3, 0, 0, 0], vf: false, vr: F.serverTimestamp() })), 'new photos: the tick goes into review');
check(!(await can(F.updateDoc(ud(), { vf: true }))), 'the person cannot give the tick back');
check(!(await can(F.updateDoc(ud(), { vr: F.deleteField() }))), 'the person cannot end the review');
check(await can(F.updateDoc(ud(), { pics: [4, 0, 0, 0] })), 'in review: more photo changes are fine');
check(await search(), 'tick in review: searching still works');
await F.deleteDoc(F.doc(a.db, 'users', a.uid));
check(await can(F.deleteDoc(fl(a))), 'Delete account: the count goes after the profile');
console.log(fails ? fails + ' FAILED' : 'ALL OK'); process.exit(fails ? 1 : 0);
