// Fake-account rules: unconfirmed emails and throwaway email services cannot write profiles, search or chat.
// Usage (repo root, emulators running): node tests/fakes.mjs
import { initializeApp } from 'firebase/app';
import * as A from 'firebase/auth';
import * as F from 'firebase/firestore';

const PROJECT = 'demo-flyntro';
let n = 0, fails = 0;
const check = (ok, msg) => { console.log((ok ? 'ok   ' : 'FAIL ') + msg); if (!ok) fails++; };
const verify = async uid => { const r = await fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:update?key=fake-key', { method: 'POST', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify({ localId: uid, emailVerified: true }) }); if (!r.ok) throw Error('verify ' + r.status); };
async function client(email, confirmed) {
  const app = initializeApp({ apiKey: 'fake-key', projectId: PROJECT, authDomain: PROJECT + '.firebaseapp.com' }, 'f' + n++);
  const auth = A.getAuth(app); A.connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true });
  const db = F.initializeFirestore(app, {}); F.connectFirestoreEmulator(db, '127.0.0.1', 8080);
  const c = await A.createUserWithEmailAndPassword(auth, email, 'password123');
  if (confirmed) { await verify(c.user.uid); await c.user.getIdToken(true); }
  return { uid: c.user.uid, db };
}
const card = { name: 'T', age: 30, gender: 'f', city: 'Tirana', country: 'Albania', lat: 41.33, lng: 19.82, bio: '', photo: '' };
const can = async p => { try { await p; return true; } catch (e) { return false; } };
async function tryAll(c) {
  return {
    profile: await can(F.setDoc(F.doc(c.db, 'users', c.uid), card)),
    queue: await can(F.setDoc(F.doc(c.db, 'queue', c.uid), Object.assign({ at: F.serverTimestamp() }, card)))
  };
}
const stamp = Date.now();
const good = await client(`real${stamp}@gmail.com`, true);
const g = await tryAll(good);
check(g.profile && g.queue, 'a confirmed real email can save a profile and search');
const raw = await client(`new${stamp}@gmail.com`, false);
const r = await tryAll(raw);
check(!r.profile && !r.queue, 'an unconfirmed email can do neither');
for (const dom of ['mailinator.com', 'x.yopmail.com', '10MinuteMail.com']) {
  const t = await client(`temp${stamp}${n}@${dom}`, true);
  const x = await tryAll(t);
  check(!x.profile && !x.queue, `a confirmed throwaway email (${dom}) can do neither`);
}
const other = [good.uid, raw.uid].sort();
check(!(await can(F.setDoc(F.doc(raw.db, 'chats', other.join('_')), { members: other }))), 'an unconfirmed email cannot start a chat');
check(await can(F.setDoc(F.doc(good.db, 'chats', other.join('_')), { members: other })), 'a confirmed email can start a chat');
console.log(fails ? `${fails} FAILED` : 'all fake-account checks passed');
process.exit(fails ? 1 : 0);
