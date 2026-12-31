// Administrator rules: only the administrator reads reports and writes warnings / closes accounts; a closed or paused account cannot write anything.
// Usage (repo root, emulators running): node tests/admin.mjs
import { initializeApp } from 'firebase/app';
import * as A from 'firebase/auth';
import * as F from 'firebase/firestore';
import { card as card0, queueDoc, chatId, newChat, yes, say } from './docs.mjs';

const PROJECT = 'demo-flyntro', ADMIN = 'YfAjaQigwqR7ME1eQBSKUQdfmGQ2';
let n = 0, fails = 0;
const check = (ok, msg) => { console.log((ok ? 'ok   ' : 'FAIL ') + msg); if (!ok) fails++; };
const can = async p => { try { await p; return true; } catch (e) { return false; } };
const hex = () => [...crypto.getRandomValues(new Uint8Array(16))].map(x => x.toString(16).padStart(2, '0')).join('');
const emu = (path, body) => fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/' + path + '?key=fake-key', { method: 'POST', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify(body) });
const b64 = o => Buffer.from(JSON.stringify(o)).toString('base64url');
async function client(uid) {   // the Auth emulator takes unsigned custom tokens, so the administrator's own uid can be used
  const app = initializeApp({ apiKey: 'fake-key', projectId: PROJECT, authDomain: PROJECT + '.firebaseapp.com' }, 'a' + n++);
  const auth = A.getAuth(app); A.connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true });
  const db = F.initializeFirestore(app, {}); F.connectFirestoreEmulator(db, '127.0.0.1', 8080);
  const now = Math.floor(Date.now() / 1000);
  const tok = b64({ alg: 'none', typ: 'JWT' }) + '.' + b64({ aud: 'https://identitytoolkit.googleapis.com/google.identity.identitytoolkit.v1.IdentityToolkit', iat: now, exp: now + 3600, iss: 'x@x', sub: 'x@x', uid }) + '.';
  const c = await A.signInWithCustomToken(auth, tok);
  await emu('accounts:update', { localId: c.user.uid, email: uid.toLowerCase() + '@gmail.com', emailVerified: true });
  await c.user.getIdToken(true);
  const dev = 'w-' + hex(); const b = F.writeBatch(db); b.set(F.doc(db, 'devices', dev), { uid: c.user.uid, at: F.serverTimestamp() }); b.set(F.doc(db, 'priv', c.user.uid), { dev }); await b.commit();
  return { uid: c.user.uid, db, dev, tok: () => c.user.getIdToken() };
}
const card = Object.assign({}, card0, { bio: 'hello' });
const stamp = Date.now();
const admin = await client(ADMIN), bad = await client('bad' + stamp), other = await client('oth' + stamp);
check(admin.uid === ADMIN, 'the administrator signs in with the owner uid');
await F.setDoc(F.doc(bad.db, 'users', bad.uid), card);
await F.setDoc(F.doc(other.db, 'users', other.uid), card);
const chat = chatId(bad, other);
await newChat(bad, other); await yes(other, bad);   // (FLY paired them)
const rep = await F.addDoc(F.collection(other.db, 'reports'), { from: other.uid, about: bad.uid, reason: 'harassment', at: F.serverTimestamp() });

// reports
check(!(await can(F.getDocs(F.collection(other.db, 'reports')))), 'a normal user cannot read reports');
const rs = await F.getDocs(F.query(F.collection(admin.db, 'reports'), F.where('about', '==', bad.uid)));
check(rs.size === 1, 'the administrator reads the reports about someone');
check(await can(F.updateDoc(F.doc(admin.db, 'reports', rep.id), { done: true })), 'the administrator marks a report as handled');
check(!(await can(F.updateDoc(F.doc(other.db, 'reports', rep.id), { done: false }))), 'a normal user cannot change a report');
check(await can(F.getCountFromServer(F.collection(admin.db, 'users'))), 'the administrator counts the people');

// warnings
check(!(await can(F.setDoc(F.doc(other.db, 'mod', bad.uid), { warn: { t: 'x', n: 1 } }))), 'a normal user cannot warn anybody');
check(!(await can(F.setDoc(F.doc(bad.db, 'mod', bad.uid), { ban: false }))), 'nobody can write their own moderation document');
check(await can(F.setDoc(F.doc(admin.db, 'mod', bad.uid), { warn: { t: 'Be respectful', at: F.serverTimestamp(), n: 1 } }, { merge: true })), 'the administrator sends a warning');
const mine = await F.getDoc(F.doc(bad.db, 'mod', bad.uid));
check(mine.exists() && mine.data().warn.t === 'Be respectful', 'the person reads their own warning');
check(!(await can(F.getDoc(F.doc(other.db, 'mod', bad.uid)))), 'others cannot read it');
check(await can(F.updateDoc(F.doc(bad.db, 'mod', bad.uid), { ack: F.serverTimestamp() })), 'the person marks it as read');
check(!(await can(F.updateDoc(F.doc(bad.db, 'mod', bad.uid), { ack: F.serverTimestamp(), warn: F.deleteField() }))), 'but cannot remove the warning');
check(await can(F.addDoc(F.collection(admin.db, 'modlog'), { by: ADMIN, uid: bad.uid, act: 'warn', at: F.serverTimestamp() })), 'the administrator writes the history');
check(!(await can(F.getDocs(F.collection(bad.db, 'modlog')))), 'nobody else reads the history');
check(await can(F.updateDoc(F.doc(admin.db, 'users', bad.uid), { bio: '' })), 'the administrator clears a bio');
check(!(await can(F.updateDoc(F.doc(other.db, 'users', bad.uid), { bio: 'hacked' }))), 'a normal user cannot change another profile');

// the photos server reads these with the person's own token (photos-worker: closed, inGrace, mayRead): "nothing there" is 404 and never 401 / 403, which means "refused" there
const rest = async (c, path) => (await fetch(`http://127.0.0.1:8080/v1/projects/${PROJECT}/databases/(default)/documents/${path}`, { headers: { authorization: 'Bearer ' + await c.tok() } })).status;
check(await rest(other, 'mod/' + other.uid) === 404 && await rest(other, 'grace/' + other.uid) === 404, 'photos server: no moderation note and no grace hour = 404');
check(await rest(bad, 'mod/' + bad.uid) === 200 && await rest(bad, 'chats/' + chat) === 200 && await rest(other, 'chats/' + chat) === 200, 'photos server: the own moderation note and the own chat can be read');
check(await rest(other, 'mod/' + bad.uid) === 403, 'photos server: never the note of someone else');

// pause and close
const msg = c => can(F.updateDoc(F.doc(c.db, 'chats', chat), say(c, 'm' + Date.now(), 'hi')));   // (as the apps write it: the last message is always the writer's own)
check(await msg(bad), 'before: the person can write in their chat');
await F.setDoc(F.doc(admin.db, 'mod', bad.uid), { ban: true, why: 'test', until: F.Timestamp.fromMillis(Date.now() + 864e5) }, { merge: true });
check(!(await msg(bad)), 'paused: cannot write in a chat');
check(!(await can(F.addDoc(F.collection(bad.db, 'chats', chat, 'messages'), { from: bad.uid, text: 'hi', at: F.serverTimestamp() }))), 'paused: cannot write old-style messages');
check(!(await can(F.setDoc(F.doc(bad.db, 'queue', bad.uid), queueDoc()))), 'paused: cannot search (FLY)');
check(!(await can(F.setDoc(F.doc(bad.db, 'users', bad.uid), card))), 'paused: cannot change the profile');
check(await msg(other), 'the other person still can');
await F.setDoc(F.doc(admin.db, 'mod', bad.uid), { until: F.Timestamp.fromMillis(Date.now() - 1000) }, { merge: true });
check(await msg(bad), 'when the pause has ended: can write again');
await F.setDoc(F.doc(admin.db, 'mod', bad.uid), { ban: true, until: F.deleteField() }, { merge: true });
check(!(await msg(bad)), 'closed for good: cannot write');
const pv = await F.getDoc(F.doc(admin.db, 'priv', bad.uid));
check(pv.data().dev === bad.dev, 'the administrator finds the device of the account');
check(await can(F.updateDoc(F.doc(admin.db, 'devices', bad.dev), { banned: true })), 'the administrator bans the device');
check(!(await can(F.updateDoc(F.doc(other.db, 'devices', other.dev), { banned: true, uid: other.uid, at: F.serverTimestamp() }))), 'a normal user cannot ban a device');
check(await can(F.deleteDoc(F.doc(admin.db, 'queue', bad.uid))), 'the administrator removes someone from the search');
await F.setDoc(F.doc(admin.db, 'mod', bad.uid), { ban: false }, { merge: true });
await F.updateDoc(F.doc(admin.db, 'devices', bad.dev), { banned: F.deleteField() });
check(await msg(bad), 'reopened: can write again');
check(await can(F.setDoc(F.doc(bad.db, 'queue', bad.uid), queueDoc())), 'reopened: can search again');
await F.deleteDoc(F.doc(bad.db, 'queue', bad.uid));
check(await can(F.deleteDoc(F.doc(admin.db, 'users', bad.uid))), 'the administrator can delete a profile');
console.log(fails ? fails + ' FAILED' : 'ALL OK'); process.exit(fails ? 1 : 0);
