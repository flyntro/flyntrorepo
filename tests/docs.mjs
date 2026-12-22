// Documents as the apps write them, for the rules tests (chat-rules, fakes, flights, admin).
import * as F from 'firebase/firestore';
const ST = () => F.serverTimestamp();
export const card = { name: 'T', age: 30, gender: 'f', city: 'Tirana', country: 'Albania', lat: 41.33, lng: 19.82, bio: '', photo: '', pics: [0, 0, 0, 0] };
export const choices = { pref: 'all', ageMin: 18, ageMax: 99, mode: 'all', countries: [] };
export const queueDoc = (o = {}) => Object.assign({}, card, { s2: choices, sid: 's1', t0: ST(), at: ST() }, o);   // queue/{uid}: someone who is searching
export const chatId = (a, b) => [a.uid, b.uid].sort().join('_');
export const chatRef = (x, a, b) => F.doc(x.db, 'chats', chatId(a, b));
export const ask = (from, to, aid = 'k1', st = 'ask') => ({ aid, from: from.uid, to: to.uid, sid: 's1', xs: 's2', st, at: ST(), u: ST(), p: card });
export const newChat = (a, b, aid) => F.setDoc(chatRef(a, a, b), { members: [a.uid, b.uid].sort(), fly: ask(a, b, aid), updatedAt: ST() });   // FLY: a asks b
export const askAgain = (a, b, aid, more = {}) => F.updateDoc(chatRef(a, a, b), Object.assign({ fly: ask(a, b, aid), updatedAt: ST() }, more));
export const yes = (b, a, more = {}) => F.updateDoc(chatRef(b, a, b), Object.assign({ 'fly.st': 'ok', 'fly.q': card, 'fly.u': ST(), updatedAt: ST() }, more));   // b says yes to a
export const say = (x, i, t) => ({ ['r.' + x.uid]: F.arrayUnion({ i, t, a: Date.now() }), lastText: t, lastFrom: x.uid, lastId: i, lastAt: ST(), updatedAt: ST(), ['seen.' + x.uid]: ST() });
export const leave = x => ({ ['h.' + x.uid]: ST(), un: { by: x.uid, at: ST() } });
