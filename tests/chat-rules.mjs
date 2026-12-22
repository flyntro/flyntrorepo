// Chat document rules (2026-12-11): each person changes only their own part of a chat, so nobody can write words in the other
// person's name, and the FLY handshake follows its steps (only the person asked can say yes, within 2 minutes of the ask).
// Usage (repo root, emulators running): node tests/chat-rules.mjs
import { initializeApp } from 'firebase/app';
import * as A from 'firebase/auth';
import * as F from 'firebase/firestore';
import { card, newChat, askAgain, yes, leave } from './docs.mjs';

const PROJECT = 'demo-flyntro'; let n = 0, fails = 0;
const check = (ok, msg) => { console.log((ok ? 'ok   ' : 'FAIL ') + msg); if (!ok) fails++; };
const verify = uid => fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:update?key=fake-key', { method: 'POST', headers: { 'content-type': 'application/json', authorization: 'Bearer owner' }, body: JSON.stringify({ localId: uid, emailVerified: true }) });
async function client(email) {
  const app = initializeApp({ apiKey: 'fake-key', projectId: PROJECT, authDomain: PROJECT + '.firebaseapp.com' }, 'cr' + n++);
  const auth = A.getAuth(app); A.connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true });
  const db = F.initializeFirestore(app, {}); F.connectFirestoreEmulator(db, '127.0.0.1', 8080);
  const c = await A.createUserWithEmailAndPassword(auth, email, 'password123'); await verify(c.user.uid); await c.user.getIdToken(true);
  return { uid: c.user.uid, db };
}
const can = async p => { try { await p; return true; } catch (e) { return false; } };
F.setLogLevel('silent');
const s = Date.now(), a = await client(`cra${s}@gmail.com`), b = await client(`crb${s}@gmail.com`), c = await client(`crc${s}@gmail.com`);
const pair = [a.uid, b.uid].sort(), id = pair.join('_'), ref = x => F.doc(x.db, 'chats', id), ST = () => F.serverTimestamp();
const ask = (x, to, aid, st = 'ask') => ({ aid, from: x.uid, to: to.uid, sid: 's1', xs: 's2', st, at: ST(), u: ST(), p: card });
const say = (x, i, t) => ({ ['r.' + x.uid]: F.arrayUnion({ i, t, a: Date.now() }), lastText: t, lastFrom: x.uid, lastId: i, lastAt: ST(), updatedAt: ST(), ['seen.' + x.uid]: ST() });

check(!(await can(F.setDoc(ref(a), { members: pair, fly: ask(a, b, 'k0', 'ok'), updatedAt: ST() }))), 'a chat cannot start as already paired');
check(!(await can(F.setDoc(ref(a), { members: pair, ['r']: { [b.uid]: [{ i: 'f', t: 'fake', a: 1 }] }, updatedAt: ST() }))), 'a chat cannot start with messages of the other person');
check(await can(F.setDoc(ref(a), { members: pair, fly: ask(a, b, 'k1'), updatedAt: ST() })), 'a chat starts with my FLY ask');
check(!(await can(F.updateDoc(ref(a), { 'fly.st': 'ok', 'fly.u': ST() }))), 'I cannot say yes to my own ask');
check(await can(F.updateDoc(ref(b), { 'fly.st': 'ok', 'fly.q': card, 'fly.u': ST(), updatedAt: ST() })), 'the person asked says yes');
check(await can(F.updateDoc(ref(a), say(a, 'm1', 'hello'))), 'I write my own messages');
check(await can(F.updateDoc(ref(b), say(b, 'm2', 'hi back'))), 'the other person writes theirs');
check(!(await can(F.updateDoc(ref(a), { ['r.' + b.uid]: F.arrayUnion({ i: 'm3', t: 'fake words', a: Date.now() }) }))), 'I cannot write a message in their name');
check(!(await can(F.updateDoc(ref(a), { ['r.' + b.uid]: [] }))), 'I cannot delete their messages');
check(!(await can(F.updateDoc(ref(a), { lastText: 'fake', lastFrom: b.uid }))), 'I cannot set the last message as theirs');
check(!(await can(F.updateDoc(ref(a), { lastText: 'changed' }))), 'I cannot change their last message');
check(!(await can(F.updateDoc(ref(a), { ['seen.' + b.uid]: ST() }))), 'I cannot set their "seen" time');
check(!(await can(F.updateDoc(ref(a), { ['h.' + b.uid]: ST() }))), 'I cannot delete the chat for them');
check(await can(F.updateDoc(ref(a), { ['seen.' + a.uid]: ST() })), 'I set my own "seen" time');
check(!(await can(F.updateDoc(ref(a), { un: { by: b.uid, at: ST() } }))), 'I cannot make them leave the chat');
check(await can(F.updateDoc(ref(b), { ['h.' + b.uid]: ST(), un: { by: b.uid, at: ST() } })), 'they leave the chat');
check(!(await can(F.updateDoc(ref(a), { fly: Object.assign(ask(b, a, 'k2'), { st: 'ok' }) }))), 'I cannot write a yes in their name to open the chat again');
check(!(await can(F.updateDoc(ref(a), { fly: ask(b, a, 'k3') }))), 'I cannot write an ask in their name');
check(await can(F.updateDoc(ref(a), { fly: ask(a, b, 'k4'), updatedAt: ST() })), 'I can ask again (FLY)');
check(await can(F.updateDoc(ref(a), { 'fly.st': 'x' })), 'and take my ask back');
check(!(await can(F.updateDoc(ref(b), { 'fly.st': 'ok', 'fly.u': ST() }))), 'a taken-back ask cannot be answered with yes');
check(!(await can(F.updateDoc(F.doc(c.db, 'chats', id), say(c, 'm9', 'hey')))), 'someone outside the chat cannot write');
check(!(await can(F.addDoc(F.collection(c.db, 'reports'), { from: c.uid, about: a.uid, reason: 'spam', at: ST(), extra: 1 }))), 'a report has only its 4 fields');
check(await can(F.addDoc(F.collection(c.db, 'reports'), { from: c.uid, about: a.uid, reason: 'spam', at: ST() })), 'a normal report goes through');
// first report = automatic warning: flag/{them}, made once, only "ack" by the person
const fl = x => F.doc(x.db, 'flag', a.uid);
check(!(await can(F.setDoc(F.doc(a.db, 'flag', a.uid), { at: ST() }))), 'I cannot flag myself');
check(!(await can(F.setDoc(fl(c), { at: ST(), x: 1 }))), 'a flag has only "at"');
check(await can(F.setDoc(fl(c), { at: ST() })), 'the first report flags them');
check(!(await can(F.setDoc(fl(b), { at: ST() }))), 'a second report does not flag again');
check(!(await can(F.getDoc(fl(c)))), 'the reporter cannot read the flag');
check(await can(F.getDoc(fl(a))), 'the person reads their own flag');
check(!(await can(F.updateDoc(fl(a), { at: ST() }))), 'the person cannot change the flag time');
check(await can(F.updateDoc(fl(a), { ack: ST() })), 'the person marks the warning as read');
// feedback from Settings
const fbd = (x, o = {}) => Object.assign({ from: x.uid, kind: 'bug', text: 'The map is slow', at: ST(), v: '1.2.3', plat: 'web', name: 'T' }, o);
check(await can(F.addDoc(F.collection(c.db, 'feedback'), fbd(c))), 'feedback goes through');
check(!(await can(F.addDoc(F.collection(c.db, 'feedback'), fbd(c, { from: a.uid })))), 'feedback only in my own name');
check(!(await can(F.addDoc(F.collection(c.db, 'feedback'), fbd(c, { kind: 'x' })))), 'feedback kind is one of 3');
check(!(await can(F.addDoc(F.collection(c.db, 'feedback'), fbd(c, { text: 'x'.repeat(1001) })))), 'feedback text max 1000');
check(!(await can(F.getDocs(F.collection(c.db, 'feedback')))), 'people cannot read feedback');
// 2026-12-22: words only between two people FLY paired, and only while nobody has left
{
  const d = await client(`crd${s}@gmail.com`), e = await client(`cre${s}@gmail.com`), up = (x, y, o) => can(F.updateDoc(F.doc(x.db, 'chats', [x.uid, y.uid].sort().join('_')), o)), sub = (x, y) => can(F.addDoc(F.collection(x.db, 'chats', [x.uid, y.uid].sort().join('_'), 'messages'), { from: x.uid, text: 'hi', at: ST() }));
  const cref = F.doc(d.db, 'chats', [d.uid, e.uid].sort().join('_'));
  check(!(await can(F.setDoc(cref, { members: [d.uid, e.uid].sort(), updatedAt: ST() }))), 'a chat starts only with a FLY ask');
  check(!(await can(F.setDoc(cref, { members: [d.uid, e.uid].sort(), fly: Object.assign(ask(d, e, 'q0'), { p: Object.assign({}, card, { lat: 'x' }) }), updatedAt: ST() }))), 'an ask with a broken card is refused');
  check(await can(F.getDoc(cref)), 'I can look whether we have a chat');
  check(!(await can(F.getDoc(F.doc(a.db, 'chats', [d.uid, e.uid].sort().join('_'))))), 'nobody can find out whether two other people have a chat');
  check(await can(newChat(d, e, 'q1')), 'someone asks');
  check(!(await up(d, e, say(d, 'n1', 'hello stranger'))) && !(await sub(d, e)), 'no words before the other person said yes');
  check(!(await up(d, e, { fr: { f: d.uid, st: 'ask', at: ST() } })), 'and no friend request');
  check(!(await up(d, e, { ['seen.' + d.uid]: 'x'.repeat(100000) })) && !(await up(d, e, { ['r.x']: ['x'] })) && !(await up(d, e, { more: 1 })), 'no other content either');
  check(!(await can(yes(e, d, { 'fly.q': { name: 'x' } }))), 'a yes with a broken card is refused');
  check(await can(yes(e, d)), 'they say yes');
  check(await up(d, e, say(d, 'n2', 'hello')) && await sub(d, e), 'now I can write');
  check(await up(e, d, { ['dl.' + e.uid]: 'n2' }) && await up(e, d, { ['op.' + e.uid]: ['a'.repeat(32)] }), 'delivered and opened: my own');
  check(await up(d, e, { fr: { f: d.uid, st: 'ask', at: ST() } }) && await up(e, d, { fr: { f: d.uid, st: 'ok', at: ST() } }), 'a friend request is answered');
  check(!(await up(d, e, { un: { by: d.uid, at: F.Timestamp.fromMillis(Date.now() + 1e9) } })), 'I cannot leave in the future');
  check(await up(e, d, leave(e)), 'they leave');
  check(!(await up(d, e, say(d, 'n3', 'come back'))) && !(await sub(d, e)) && !(await up(e, d, say(e, 'n4', 'x'))), 'nobody writes after that');
  check(!(await up(d, e, { un: F.deleteField() })), 'I cannot undo it');
  check(await up(d, e, { ['h.' + d.uid]: ST() }), 'I can delete the chat for me');
  check(await can(askAgain(d, e, 'q2')) && !(await up(d, e, { un: F.deleteField() })), 'FLY asks again: still closed');
  check(await can(yes(e, d, { un: F.deleteField() })), 'their yes opens the chat again');
  check(await up(d, e, say(d, 'n5', 'hello again')), 'and I can write');
  check(await can(askAgain(e, d, 'q3')) && await up(e, d, { 'fly.st': 'x' }) && await up(e, d, say(e, 'n6', 'hi')), 'a later ask that ends without a yes does not close it');
  check(!(await up(d, e, { 'fly.st': 'ok', 'fly.q': card, 'fly.u': ST() })), 'an ask that was taken back cannot be answered');
  // an older app answers yes without taking "left" away: the newer yes still opens the chat, and a newer app takes it away later
  await up(d, e, leave(d)); await can(askAgain(d, e, 'q4')); await can(yes(e, d));
  check(await up(d, e, say(d, 'n7', 'hi')), 'a yes of an older app opens the chat too');
  check(await can(askAgain(d, e, 'q5', { un: F.deleteField() })) && await up(e, d, say(e, 'n8', 'hi')), 'the old "left" goes away with the next ask');
}
console.log(fails ? fails + ' FAILED' : 'ALL OK'); process.exit(fails ? 1 : 0);
