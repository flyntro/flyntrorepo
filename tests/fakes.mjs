// Fake-account rules: unconfirmed emails and throwaway email services cannot write profiles, search or chat.
// Usage (repo root, emulators running): node tests/fakes.mjs
import { initializeApp } from 'firebase/app';
import * as A from 'firebase/auth';
import * as F from 'firebase/firestore';

const PROJECT = 'demo-flyntro';
const claimDevQ = async (db, uid, id = 'w-' + [...crypto.getRandomValues(new Uint8Array(16))].map(x => x.toString(16).padStart(2, '0')).join('')) => { const b = F.writeBatch(db); b.set(F.doc(db, 'devices', id), { uid, at: F.serverTimestamp() }); b.set(F.doc(db, 'priv', uid), { dev: id }); await b.commit(); return id; };   // one account per device (the rules require it to search)

let n = 0, fails = 0;
const check = (ok, msg) => { console.log((ok ? 'ok   ' : 'FAIL ') + msg); if (!ok) fails++; };
const verify = async uid => { const r = await fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:update?key=fake-key', { method: 'POST', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify({ localId: uid, emailVerified: true }) }); if (!r.ok) throw Error('verify ' + r.status); };
async function client(email, confirmed, opts = {}) {
  const app = initializeApp({ apiKey: 'fake-key', projectId: PROJECT, authDomain: PROJECT + '.firebaseapp.com' }, 'f' + n++);
  const auth = A.getAuth(app); A.connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true });
  const db = F.initializeFirestore(app, {}); F.connectFirestoreEmulator(db, '127.0.0.1', 8080);
  const c = await A.createUserWithEmailAndPassword(auth, email, 'password123');
  if (confirmed) { await verify(c.user.uid); await c.user.getIdToken(true); }
  if (opts.dev !== false) { try { await claimDevQ(db, c.user.uid); } catch (e) {} }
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

// ---------- one account per device ----------
const hex = () => [...crypto.getRandomValues(new Uint8Array(16))].map(x => x.toString(16).padStart(2, '0')).join('');
const claim = (c, id) => can(F.runTransaction(c.db, async tx => { await tx.get(F.doc(c.db, 'devices', id)); tx.set(F.doc(c.db, 'devices', id), { uid: c.uid, at: F.serverTimestamp() }); tx.set(F.doc(c.db, 'priv', c.uid), { dev: id }); }));
const search = c => can(F.setDoc(F.doc(c.db, 'queue', c.uid), Object.assign({ at: F.serverTimestamp() }, card)));
const phone = 'a-' + hex() + hex();
const p1 = await client(`p1${stamp}@gmail.com`, true, { dev: false }), p2 = await client(`p2${stamp}@gmail.com`, true, { dev: false });
check(!(await search(p1)), 'an account without a device cannot search');
check(await claim(p1, phone), 'the first account takes a new device');
await F.setDoc(F.doc(p1.db, 'users', p1.uid), card);
check(await search(p1), 'the owner of the device can search');
check(!(await claim(p2, phone)), 'a second account cannot take the same device');
check(!(await can(F.setDoc(F.doc(p2.db, 'priv', p2.uid), { dev: phone }))), 'a second account cannot point to a device it does not own');
check(!(await search(p2)), 'so the second account cannot search');
check(!(await claim(p2, 'x-' + hex())), 'a device id must have the right format');
await F.deleteDoc(F.doc(p1.db, 'queue', p1.uid)); await F.deleteDoc(F.doc(p1.db, 'users', p1.uid));
check(await claim(p2, phone), 'after the first account is deleted, a new account can use the device');
check(await search(p2), 'and search');
check(!(await search(p1)), 'the deleted account cannot search there any more');
const bad = 'a-' + hex() + hex();
const p3 = await client(`p3${stamp}@gmail.com`, true, { dev: false }), p4 = await client(`p4${stamp}@gmail.com`, true, { dev: false });
check(await claim(p3, bad), 'p3 takes a device');
await F.setDoc(F.doc(p3.db, 'users', p3.uid), card);
const r2 = await fetch(`http://127.0.0.1:8080/v1/projects/${PROJECT}/databases/(default)/documents/devices/${bad}?updateMask.fieldPaths=banned`, { method: 'PATCH', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify({ fields: { banned: { booleanValue: true } } }) });
check(r2.ok, 'the owner bans the device in the console');
check(!(await search(p3)), 'a banned device cannot search');
await F.deleteDoc(F.doc(p3.db, 'users', p3.uid));
check(!(await claim(p4, bad)), 'a banned device stays banned even after its account is deleted');
console.log(fails ? `${fails} FAILED` : 'all fake-account checks passed');
process.exit(fails ? 1 : 0);
