// Flyntro photos: up to 4 profile photos per user, stored in Cloudflare D1, served on https://photos.flyntro.com
// Only signed-in Flyntro users with a confirmed (non-throwaway) email can see or upload photos: every request carries a Firebase ID token.
// (A new account may also use it during its first hour before the email is confirmed: grace/{uid} in Firestore, the same rule as the database.)
// Deployed through the Cloudflare API (see README.md in this folder). Binding: DB = D1 database "flyntro-photos".
//   GET    /v1/p/{uid}/{slot}?v={ver}   one photo (image/webp or image/jpeg)
//   PUT    /v1/p/{slot}                 upload my photo in slot 0-3 (body = the image, max 400 KB) -> {ver}
//   DELETE /v1/p/{slot}                 remove my photo in that slot
//   POST   /v1/p/order {order}          new order of my photos: order[newSlot] = oldSlot (a permutation of 0-3; versions move with the photos)
//   DELETE /v1/me                       remove all my photos and chat photos (account deletion)
//   PUT    /v1/s/{toUid}?secs=N         a chat photo for one person (view once, shown N seconds). Allowed only after 5 messages from each
//                                       person in that chat (checked by reading the chat document from Firestore with the sender's own token) -> {id}
//   GET    /v1/s/{id}                   only the receiver; the photo is DELETED from the server in the same request (view once)
//   DELETE /v1/s/{id}                   sender or receiver removes a chat photo that was not opened yet
// Chat photos that are never opened are deleted after 7 days (cron trigger, hourly).
// Moderation: the administrator (ADMIN, the same uid as in firestore.rules) uses the Admin page of the app:
//   GET    /v1/admin/{uid}              that person's photos, also hidden ones -> {photos: [{slot, ver, hidden, size}]}
//   GET    /v1/p/{uid}/{slot}?all=1     a photo even when it is hidden (administrator only)
//   GET    /v1/admin/{uid}/mail         the email of that account, read live from Firebase Authentication, stored nowhere -> {email, ok, off}
//   PUT    /v1/admin/{uid}/hide|show    hide or show again all photos of that person
//   DELETE /v1/admin/{uid}              delete all photos and chat photos of that person
// Profile verification (blue tick): GET|POST|PUT|DELETE /v1/v (my status / a new random pose / the selfie / cancel);
//   administrator: GET /v1/vadm, GET /v1/vadm/{uid} (selfie), PUT /v1/vadm/{uid}/ok|no (the selfie is deleted then).
// People whose account is closed or paused (Firestore mod/{uid}, read with their own token) cannot upload.
// Or by hand (Cloudflare dashboard -> D1 -> flyntro-photos -> Console): UPDATE photos SET hidden = 1 WHERE uid = '<uid>';
const ADMIN = 'YfAjaQigwqR7ME1eQBSKUQdfmGQ2';
const PROJECT = 'flyntro', SLOTS = 4, MAX = 400 * 1024, MAX_SIDE = 2400, PER_DAY = 40;   // (the apps send at most 1080 px; a small file can hold a gigantic picture that fills the memory of the phone that opens it)
const SNAP_SECS = [3, 5, 10, 15, 30], SNAP_NEED = 5, SNAP_TTL = 7 * 86400000, SNAP_PER_DAY = 60;
const TEMP = new RegExp('^.*@([a-z0-9-]+[.])*(mailinator[.]com|guerrillamail[.]com|guerrillamail[.]net|guerrillamail[.]org|guerrillamailblock[.]com|sharklasers[.]com|grr[.]la|10minutemail[.]com|10minutemail[.]net|temp-mail[.]org|temp-mail[.]io|tempmail[.]com|tempmail[.]net|tempmail[.]dev|tempmailo[.]com|tmpmail[.]org|tmpmail[.]net|throwawaymail[.]com|yopmail[.]com|yopmail[.]net|yopmail[.]fr|getnada[.]com|nada[.]email|trashmail[.]com|trashmail[.]de|dispostable[.]com|maildrop[.]cc|mailnesia[.]com|mohmal[.]com|emailondeck[.]com|fakeinbox[.]com|tempail[.]com|mintemail[.]com|mailcatch[.]com|spamgourmet[.]com|1secmail[.]com|1secmail[.]org|1secmail[.]net|minuteinbox[.]com|burnermail[.]io|moakt[.]com|tempr[.]email|discard[.]email|mail[.]tm|inboxkitten[.]com|emailfake[.]com|crazymailing[.]com|mytemp[.]email|dropmail[.]me|tempinbox[.]com|spambox[.]us|getairmail[.]com|mailpoof[.]com|tempmailaddress[.]com|fakemail[.]net|emailtemporanea[.]com|luxusmail[.]org|internxt[.]com|byom[.]de|mail7[.]io|33mail[.]com|anonaddy[.]me|mailsac[.]com)$');
const ORIGIN = /^(https:\/\/(www\.)?flyntro\.com|http:\/\/(localhost|127\.0\.0\.1)(:\d+)?)$/;
const JWK_URL = 'https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com';
let keys = null, keysUntil = 0;

function cors(req) {
  const o = req.headers.get('origin') || '';
  return ORIGIN.test(o) ? { 'access-control-allow-origin': o, 'access-control-allow-methods': 'GET, PUT, POST, DELETE, OPTIONS', 'access-control-allow-headers': 'authorization, content-type, x-firebase-appcheck', 'access-control-max-age': '86400', vary: 'origin' } : {};
}
/** the body of a request, or null when it is longer than `max` bytes. Read piece by piece and stopped as soon as it is too much:
    a request that does not say its length cannot fill the memory */
async function readBody(req, max) {
  if (+(req.headers.get('content-length') || 0) > max) return null;
  if (!req.body) return new Uint8Array(0);
  const rd = req.body.getReader(), parts = []; let n = 0;
  for (;;) {
    const { done, value } = await rd.read(); if (done) break;
    n += value.length; if (n > max) { rd.cancel().catch(() => {}); return null; }
    parts.push(value);
  }
  return cat(...parts);
}
/** the JSON object of a request (at most 8 KB), or null when it is missing, longer or broken */
async function readJson(req) {
  try { const b = await readBody(req, 8192), o = b && JSON.parse(new TextDecoder().decode(b)); return o && typeof o === 'object' ? o : null; } catch (e) { return null; }
}
/** the photo in a request: {buf, type}, or {no: the answer that refuses it} */
async function readPhoto(req) {
  const buf = await readBody(req, MAX); if (!buf) return { no: json(req, 413, { error: 'Photo is too big' }) };
  const i = imageInfo(buf); if (!i) return { no: json(req, 415, { error: 'Only JPEG or WebP photos' }) };
  if (i.w > MAX_SIDE || i.h > MAX_SIDE) return { no: json(req, 413, { error: 'Photo is too big' }) };
  return { buf, type: i.type };
}
/** the id of a person in an address (Firebase makes them of letters and digits) */
const isUid = x => /^[A-Za-z0-9_-]{1,128}$/.test(x || '');
const isSlot = x => /^[0-3]$/.test(x || '');
const json = (req, status, obj) => new Response(JSON.stringify(obj), { status, headers: { 'content-type': 'application/json', 'cache-control': 'no-store', ...cors(req) } });
const b64u = s => Uint8Array.from(atob(s.replace(/-/g, '+').replace(/_/g, '/') + '==='.slice((s.length + 3) % 4)), c => c.charCodeAt(0));

async function googleKeys() {
  if (keys && Date.now() < keysUntil) return keys;
  const r = await fetch(JWK_URL, { cf: { cacheTtl: 3600 } });
  const j = await r.json(); const m = /max-age=(\d+)/.exec(r.headers.get('cache-control') || '');
  const nk = {}; for (const k of j.keys) nk[k.kid] = await crypto.subtle.importKey('jwk', k, { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' }, false, ['verify']);
  keys = nk; keysUntil = Date.now() + Math.min(6 * 3600, m ? +m[1] : 3600) * 1000; return nk;   // (filled first, then swapped in: a request running at the same time never sees half a key list)
}
/** the checked sign-in token of this request ({c: claims, t: token}), or null; the email may still be unconfirmed */
async function idClaims(req) {
  const h = req.headers.get('authorization') || ''; const t = h.startsWith('Bearer ') ? h.slice(7) : '';
  const p = t.split('.'); if (p.length !== 3) return null;
  try {
    const head = JSON.parse(new TextDecoder().decode(b64u(p[0]))), c = JSON.parse(new TextDecoder().decode(b64u(p[1])));
    if (head.alg !== 'RS256') return null;
    let k = (await googleKeys())[head.kid];
    if (!k) { keysUntil = 0; k = (await googleKeys())[head.kid]; } if (!k) return null;
    if (!await crypto.subtle.verify('RSASSA-PKCS1-v1_5', k, b64u(p[2]), new TextEncoder().encode(p[0] + '.' + p[1]))) return null;
    const now = Date.now() / 1000;
    if (c.aud !== PROJECT || c.iss !== 'https://securetoken.google.com/' + PROJECT || !(c.exp > now) || !(c.iat < now + 300) || !c.sub || typeof c.sub !== 'string' || c.sub.length > 128) return null;
    return { c, t };
  } catch (e) { return null; }
}
/** the Firebase user of this request, or null */
async function user(req) {
  const x = await idClaims(req); if (!x) return null; const { c, t } = x;
  if (TEMP.test(String(c.email || '').toLowerCase())) return null;   // same rule as the database: a real email,
  if (c.email_verified === true) return { uid: c.sub, verified: true };
  try { return await inGrace(req, c.sub, t) ? { uid: c.sub, verified: false } : null; } catch (e) { return null; }   // confirmed, or still inside the first hour (grace/{uid} in Firestore)
}
/** headers for reading the database as this person: their token, and their App Check token when the app sent one */
function fsHead(req, token) { const h = { authorization: 'Bearer ' + token }, ac = req.headers.get('x-firebase-appcheck'); if (ac) h['x-firebase-appcheck'] = ac; return h; }
const GRACE_MS = 3600000, graceEnd = new Map();
/** true while a new account whose email is not confirmed yet is inside its first hour (grace/{uid}.t, read with the person's own token) */
async function inGrace(req, uid, token) {
  let end = graceEnd.get(uid);
  if (end === undefined) {
    try {
      const r = await fetch(`https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/(default)/documents/grace/${uid}`, { headers: fsHead(req, token) });
      const f = r.ok ? ((await r.json()).fields || {}) : {};
      end = f.t && f.t.timestampValue ? Date.parse(f.t.timestampValue) + GRACE_MS : 0;
    } catch (e) { return false; }
    if (graceEnd.size > 2000) graceEnd.clear();
    if (end) graceEnd.set(uid, end);   // (no hour yet: asked again next time)
  }
  return Date.now() < end;
}
/** {type, w, h} of a WebP or JPEG picture, read from its header, or null for anything else (also for a moving picture) */
function imageInfo(b) {
  const at = (i, t) => { for (let k = 0; k < t.length; k++) if (b[i + k] !== t.charCodeAt(k)) return false; return true; };
  const out = (type, w, h) => w > 0 && h > 0 ? { type, w, h } : null;
  if (b.length > 30 && at(0, 'RIFF') && at(8, 'WEBP')) {
    if (at(12, 'VP8 ')) return b[23] === 0x9d && b[24] === 1 && b[25] === 0x2a ? out('image/webp', (b[26] | b[27] << 8) & 0x3fff, (b[28] | b[29] << 8) & 0x3fff) : null;
    if (at(12, 'VP8L')) return b[20] === 0x2f ? out('image/webp', 1 + ((b[21] | b[22] << 8) & 0x3fff), 1 + ((b[22] >> 6 | b[23] << 2 | b[24] << 10) & 0x3fff)) : null;
    if (at(12, 'VP8X')) return b[20] & 2 ? null : out('image/webp', 1 + (b[24] | b[25] << 8 | b[26] << 16), 1 + (b[27] | b[28] << 8 | b[29] << 16));
    return null;
  }
  if (b.length > 3 && b[0] === 0xff && b[1] === 0xd8 && b[2] === 0xff) {
    for (let i = 2; i + 9 < b.length;) {   // from marker to marker until the one with the size (SOF)
      if (b[i] !== 0xff) return null;
      const m = b[i + 1]; if (m === 0xff) { i++; continue; }
      if (m >= 0xc0 && m <= 0xcf && m !== 0xc4 && m !== 0xc8 && m !== 0xcc) return out('image/jpeg', b[i + 7] << 8 | b[i + 8], b[i + 5] << 8 | b[i + 6]);
      if (m === 0xda || m === 0xd9) return null;
      const n = b[i + 2] << 8 | b[i + 3]; if (n < 2) return null;
      i += 2 + n;
    }
  }
  return null;
}
/** how many messages each of the two people wrote in their chat (null = no such chat, or I am not in it). Read with MY token, so the database rules decide. */
async function chatCounts(req, token, me, other) {
  const id = [me, other].sort().join('_');
  const h = fsHead(req, token);
  const r = await fetch(`https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/(default)/documents/chats/${id}?mask.fieldPaths=members&mask.fieldPaths=r`, { headers: h });
  if (!r.ok) return null;
  const f = (await r.json()).fields || {};
  const members = ((f.members && f.members.arrayValue && f.members.arrayValue.values) || []).map(v => v.stringValue);
  if (!members.includes(me) || !members.includes(other)) return null;
  const rm = (f.r && f.r.mapValue && f.r.mapValue.fields) || {};
  const n = u => ((rm[u] && rm[u].arrayValue && rm[u].arrayValue.values) || []).length;
  return { mine: n(me), theirs: n(other) };
}
/** the answer for someone whose account the administrator closed or paused (mod/{uid} in Firestore, read with the person's own token), else null.
    When the database refuses the token itself the answer is no as well (a closed account could spoil its own token on purpose);
    only a database that is down or over its limit is not held against anybody */
async function closed(req, token, me) {
  const h = fsHead(req, token);
  try {
    const r = await fetch(`https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/(default)/documents/mod/${me}?mask.fieldPaths=ban&mask.fieldPaths=until`, { headers: h });
    if (r.status === 401 || r.status === 403) return json(req, 401, { error: 'sign in to Flyntro to see photos' });
    if (!r.ok) return null;
    const f = (await r.json()).fields || {};
    if (!(f.ban && f.ban.booleanValue === true) || (f.until && f.until.timestampValue && Date.parse(f.until.timestampValue) < Date.now())) return null;
    return json(req, 403, { error: 'Your account is closed' });
  } catch (e) { return null; }
}
/* ---------- Push notifications (new message alerts while Flyntro is closed) ----------
   Web: Web Push (VAPID key made by this Worker and kept in D1, payload encrypted with aes128gcm, RFC 8291).
   Android: Firebase Cloud Messaging HTTP v1 (needs the Worker secret FCM_SA = a Firebase service account key; without it Android is skipped).
   Tables (made here on first use): pushsub(id, uid, kind 'w'|'a', data, created), pushpref(uid, pv, name, nat), pushlog(k, at), cfg(k, v).
   The message text goes into a notification only when the sender AND the receiver both turned on "Show message text" (pv). */
const PUSH_DEVICES = 10, PUSH_PER_DAY = 1500, NAME_TTL = 86400000;
const PUSH_HOST = /(^|\.)(fcm\.googleapis\.com|push\.services\.mozilla\.com|notify\.windows\.com|push\.apple\.com)$/;
const enc = new TextEncoder();
const b64e = b => btoa(String.fromCharCode(...new Uint8Array(b))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
const cat = (...a) => { const o = new Uint8Array(a.reduce((n, x) => n + x.length, 0)); let i = 0; for (const x of a) { o.set(x, i); i += x.length; } return o; };
const hmac = async (key, data) => new Uint8Array(await crypto.subtle.sign('HMAC', await crypto.subtle.importKey('raw', key, { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']), data));
const sha = async s => b64e(await crypto.subtle.digest('SHA-256', enc.encode(s))).slice(0, 32);
let tablesOk = false;
async function pushTables(env) {
  if (tablesOk) return;
  await env.DB.batch([
    env.DB.prepare('CREATE TABLE IF NOT EXISTS pushsub (id TEXT PRIMARY KEY, uid TEXT NOT NULL, kind TEXT NOT NULL, data TEXT NOT NULL, created INTEGER NOT NULL)'),
    env.DB.prepare('CREATE INDEX IF NOT EXISTS pushsub_uid ON pushsub (uid)'),
    env.DB.prepare('CREATE TABLE IF NOT EXISTS pushpref (uid TEXT PRIMARY KEY, pv INTEGER NOT NULL DEFAULT 0, name TEXT, nat INTEGER NOT NULL DEFAULT 0)'),
    env.DB.prepare('CREATE TABLE IF NOT EXISTS pushlog (k TEXT PRIMARY KEY, at INTEGER NOT NULL)'),
    env.DB.prepare('CREATE TABLE IF NOT EXISTS cfg (k TEXT PRIMARY KEY, v TEXT NOT NULL)')
  ]);
  tablesOk = true;
}
let vapid = null;
/** this Worker's own VAPID key pair (made once, kept in D1; the private half never leaves the Worker) */
async function vapidKeys(env) {
  if (vapid) return vapid;
  let row = await env.DB.prepare("SELECT v FROM cfg WHERE k = 'vapid'").first();
  if (!row) {
    const kp = await crypto.subtle.generateKey({ name: 'ECDSA', namedCurve: 'P-256' }, true, ['sign', 'verify']);
    const v = JSON.stringify({ jwk: await crypto.subtle.exportKey('jwk', kp.privateKey), pub: b64e(await crypto.subtle.exportKey('raw', kp.publicKey)) });
    await env.DB.prepare("INSERT OR IGNORE INTO cfg (k, v) VALUES ('vapid', ?1)").bind(v).run();
    row = await env.DB.prepare("SELECT v FROM cfg WHERE k = 'vapid'").first();   // (two first calls at once: both use the one that was stored)
  }
  const v = JSON.parse(row.v);
  vapid = { pub: v.pub, key: await crypto.subtle.importKey('jwk', v.jwk, { name: 'ECDSA', namedCurve: 'P-256' }, false, ['sign']) };
  return vapid;
}
/** RFC 8291 + RFC 8188: the body a push service delivers to the browser (only that browser can read it) */
async function webPushBody(sub, text) {
  const ua = b64u(sub.keys.p256dh), auth = b64u(sub.keys.auth);
  const eph = await crypto.subtle.generateKey({ name: 'ECDH', namedCurve: 'P-256' }, true, ['deriveBits']);
  const as = new Uint8Array(await crypto.subtle.exportKey('raw', eph.publicKey));
  const uaKey = await crypto.subtle.importKey('raw', ua, { name: 'ECDH', namedCurve: 'P-256' }, false, []);
  const ecdh = new Uint8Array(await crypto.subtle.deriveBits({ name: 'ECDH', public: uaKey }, eph.privateKey, 256));
  const ikm = await hmac(await hmac(auth, ecdh), cat(enc.encode('WebPush: info\0'), ua, as, new Uint8Array([1])));
  const salt = crypto.getRandomValues(new Uint8Array(16)), prk = await hmac(salt, ikm);
  const cek = (await hmac(prk, enc.encode('Content-Encoding: aes128gcm\0\x01'))).slice(0, 16);
  const nonce = (await hmac(prk, enc.encode('Content-Encoding: nonce\0\x01'))).slice(0, 12);
  const key = await crypto.subtle.importKey('raw', cek, 'AES-GCM', false, ['encrypt']);
  const ct = new Uint8Array(await crypto.subtle.encrypt({ name: 'AES-GCM', iv: nonce }, key, cat(enc.encode(text), new Uint8Array([2]))));
  return cat(salt, new Uint8Array([0, 0, 16, 0, 65]), as, ct);
}
/** 'ok', 'gone' (the device unsubscribed: forget it) or 'err' */
async function sendWeb(env, sub, text) {
  const u = new URL(sub.endpoint), now = Math.floor(Date.now() / 1000), v = await vapidKeys(env);
  const h = b64e(enc.encode(JSON.stringify({ typ: 'JWT', alg: 'ES256' }))), p = b64e(enc.encode(JSON.stringify({ aud: u.origin, exp: now + 12 * 3600, sub: 'https://flyntro.com' })));
  const sig = b64e(await crypto.subtle.sign({ name: 'ECDSA', hash: 'SHA-256' }, v.key, enc.encode(h + '.' + p)));
  const r = await fetch(sub.endpoint, { method: 'POST', body: await webPushBody(sub, text), headers: { authorization: `vapid t=${h}.${p}.${sig}, k=${v.pub}`, 'content-encoding': 'aes128gcm', 'content-type': 'application/octet-stream', ttl: '86400', urgency: 'high' } });
  return r.ok ? 'ok' : (r.status === 404 || r.status === 410) ? 'gone' : 'err';
}
const gTok = {};
/** a Google OAuth access token of the Firebase service account (secret FCM_SA) for the given scope */
async function fcmAccess(env, scope = 'https://www.googleapis.com/auth/firebase.messaging') {
  const hit = gTok[scope]; if (hit && Date.now() < hit.until) return hit.tok;
  const sa = JSON.parse(env.FCM_SA), now = Math.floor(Date.now() / 1000);
  const pem = sa.private_key.replace(/-----[^-]+-----/g, '').replace(/\s+/g, '');
  const key = await crypto.subtle.importKey('pkcs8', Uint8Array.from(atob(pem), c => c.charCodeAt(0)), { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' }, false, ['sign']);
  const h = b64e(enc.encode(JSON.stringify({ alg: 'RS256', typ: 'JWT' }))), p = b64e(enc.encode(JSON.stringify({ iss: sa.client_email, scope, aud: 'https://oauth2.googleapis.com/token', iat: now, exp: now + 3600 })));
  const jwt = h + '.' + p + '.' + b64e(await crypto.subtle.sign('RSASSA-PKCS1-v1_5', key, enc.encode(h + '.' + p)));
  const r = await fetch('https://oauth2.googleapis.com/token', { method: 'POST', headers: { 'content-type': 'application/x-www-form-urlencoded' }, body: 'grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=' + jwt });
  const j = await r.json(); if (!j.access_token) throw new Error('fcm auth');
  gTok[scope] = { tok: j.access_token, until: Date.now() + (Math.min(3600, j.expires_in || 3600) - 300) * 1000 }; return j.access_token;
}
async function sendFcm(env, token, data) {
  if (!env.FCM_SA) return 'err';
  const r = await fetch(`https://fcm.googleapis.com/v1/projects/${PROJECT}/messages:send`, { method: 'POST', headers: { authorization: 'Bearer ' + await fcmAccess(env), 'content-type': 'application/json' },
    body: JSON.stringify({ message: { token, data, android: { priority: 'HIGH', ttl: '86400s', collapse_key: 'c-' + data.f } } }) });
  if (r.ok) return 'ok';
  const t = await r.text();
  return (r.status === 404 || /UNREGISTERED|registration token is not a valid/i.test(t)) ? 'gone' : 'err';
}
/** Firestore document fields, read with the person's own token (so the database rules decide what they may read) */
async function fsGet(req, token, path, fields) {
  const h = fsHead(req, token);
  const r = await fetch(`https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/(default)/documents/${path}?` + fields.map(f => 'mask.fieldPaths=' + encodeURIComponent(f)).join('&'), { headers: h });
  return r.ok ? ((await r.json()).fields || {}) : null;
}
const fStr = v => (v && typeof v.stringValue === 'string') ? v.stringValue : '';
async function pushRoute(req, env, ctx, me, token, seg) {
  await pushTables(env);
  if (req.method === 'GET' && seg[2] === 'key' && seg.length === 3) return json(req, 200, { key: (await vapidKeys(env)).pub });
  if (req.method === 'PUT' && seg.length === 2) {   // {pv, kind 'w'|'a', sub | token, off}
    const b = await readJson(req); if (!b) return json(req, 400, { error: 'bad request' });
    const ops = [];
    if (typeof b.pv === 'boolean') ops.push(env.DB.prepare('INSERT INTO pushpref (uid, pv) VALUES (?1, ?2) ON CONFLICT (uid) DO UPDATE SET pv = ?2').bind(me, b.pv ? 1 : 0));
    let data = null;
    if (b.kind === 'w' && b.sub && typeof b.sub.endpoint === 'string' && b.sub.keys) {
      let host = ''; try { const u = new URL(b.sub.endpoint); host = u.protocol === 'https:' ? u.hostname : ''; } catch (e) {}
      const k = b.sub.keys;
      if (!PUSH_HOST.test(host) || b.sub.endpoint.length > 1000 || typeof k.p256dh !== 'string' || typeof k.auth !== 'string' || k.p256dh.length > 120 || k.auth.length > 40) return json(req, 400, { error: 'bad subscription' });
      data = JSON.stringify({ endpoint: b.sub.endpoint, keys: { p256dh: k.p256dh, auth: k.auth } });
    } else if (b.kind === 'a' && typeof b.token === 'string' && b.token.length > 20 && b.token.length < 600) data = b.token;
    else if (b.kind) return json(req, 400, { error: 'bad device' });
    if (data) {
      const id = await sha(b.kind + (b.kind === 'w' ? JSON.parse(data).endpoint : data));
      if (b.off) ops.push(env.DB.prepare('DELETE FROM pushsub WHERE id = ?1 AND uid = ?2').bind(id, me));
      else ops.push(env.DB.prepare('INSERT OR REPLACE INTO pushsub (id, uid, kind, data, created) VALUES (?1, ?2, ?3, ?4, ?5)').bind(id, me, b.kind, data, Date.now()),   // (a device that belonged to another account now belongs to me)
        env.DB.prepare('DELETE FROM pushsub WHERE uid = ?1 AND id NOT IN (SELECT id FROM pushsub WHERE uid = ?1 ORDER BY created DESC LIMIT ?2)').bind(me, PUSH_DEVICES));
    }
    if (ops.length) await env.DB.batch(ops);
    return json(req, 200, { ok: true });
  }
  return json(req, 404, { error: 'not found' });
}
/** POST /v1/n/{to} {id}: I just sent message `id` to `to`; tell their devices */
async function notify(req, env, ctx, me, token, to) {
  await pushTables(env);
  const b = await readJson(req) || {};
  const id = typeof b.id === 'string' ? b.id : '';
  if (!isUid(to) || to === me || !id || id.length > 64) return json(req, 400, { error: 'bad request' });
  const subs = (await env.DB.prepare('SELECT id, kind, data FROM pushsub WHERE uid = ?1').bind(to).all()).results;
  if (!subs.length) return json(req, 200, { ok: true, n: 0 });   // (nothing to send: no Firestore read)
  const day = 'n' + new Date().toISOString().slice(0, 10);
  const used = await env.DB.prepare('SELECT n FROM ups WHERE uid = ?1 AND day = ?2').bind(me, day).first();
  if (used && used.n >= PUSH_PER_DAY) return json(req, 429, { error: 'too many' });
  // the message must really be mine and the newest (or one of my newest) in our chat, and the chat still open for both
  const f = await fsGet(req, token, 'chats/' + [me, to].sort().join('_'), ['members', 'lastFrom', 'lastId', 'lastText', 'un', 'fly.st', 'fly.u', 'fly.at', 'r.`' + me + '`']);
  const members = ((f && f.members && f.members.arrayValue && f.members.arrayValue.values) || []).map(v => v.stringValue);
  if (!f || !members.includes(me) || !members.includes(to)) return json(req, 403, { error: 'not your chat' });
  const tv = v => Date.parse((v && v.timestampValue) || '') || 0, mf = v => (v && v.mapValue && v.mapValue.fields) || {};
  const fl = mf(f.fly), flyAt = fStr(fl.st) === 'ok' ? tv(fl.u) || tv(fl.at) : 0;
  if (f.un && !(flyAt > tv(mf(f.un).at))) return json(req, 200, { ok: true, n: 0 });   // one of us left the chat (same as chatEnded in the app)
  let text = null;
  if (fStr(f.lastFrom) === me && fStr(f.lastId) === id) text = fStr(f.lastText);
  else {
    const mine = (f.r && f.r.mapValue && f.r.mapValue.fields && f.r.mapValue.fields[me] && f.r.mapValue.fields[me].arrayValue && f.r.mapValue.fields[me].arrayValue.values) || [];
    for (const v of mine.slice(-5)) { const m = (v.mapValue && v.mapValue.fields) || {}; if (fStr(m.i) === id) text = fStr(m.t).slice(0, 100); }
  }
  if (text === null) return json(req, 403, { error: 'no such message' });
  const fresh = await env.DB.prepare('INSERT OR IGNORE INTO pushlog (k, at) VALUES (?1, ?2)').bind(to + '|' + me + '|' + id, Date.now()).run();
  if (!fresh.meta || !fresh.meta.changes) return json(req, 200, { ok: true, n: 0 });   // (already sent)
  const prefs = (await env.DB.prepare('SELECT uid, pv, name, nat FROM pushpref WHERE uid IN (?1, ?2)').bind(me, to).all()).results;
  const mp = prefs.find(p => p.uid === me) || {}, tp = prefs.find(p => p.uid === to) || {};
  let name = mp.name || '';
  if (!name || !(mp.nat > Date.now() - NAME_TTL)) {   // my first name, from my profile (at most once a day)
    const u = await fsGet(req, token, 'users/' + me, ['name']);
    name = (u && fStr(u.name).trim().slice(0, 40)) || name || 'Someone';
    ctx.waitUntil(env.DB.prepare('INSERT INTO pushpref (uid, name, nat) VALUES (?1, ?2, ?3) ON CONFLICT (uid) DO UPDATE SET name = ?2, nat = ?3').bind(me, name, Date.now()).run());
  }
  const both = mp.pv === 1 && tp.pv === 1;
  const data = { t: 'm', f: me, n: name, x: both ? text : '' };
  const gone = [];
  const res = await Promise.all(subs.map(async s => {
    try { const r = s.kind === 'w' ? await sendWeb(env, JSON.parse(s.data), JSON.stringify(data)) : await sendFcm(env, s.data, data); if (r === 'gone') gone.push(s.id); return r; } catch (e) { return 'err'; }
  }));
  const ops = [env.DB.prepare('INSERT INTO ups (uid, day, n) VALUES (?1, ?2, 1) ON CONFLICT (uid, day) DO UPDATE SET n = n + 1').bind(me, day)];
  for (const g of gone) ops.push(env.DB.prepare('DELETE FROM pushsub WHERE id = ?1').bind(g));
  ctx.waitUntil(env.DB.batch(ops));
  return json(req, 200, { ok: true, n: res.filter(r => r === 'ok').length });
}
/* ---------- Profile verification (the blue tick) ----------
   The person asks for a pose (one of POSES, picked here at random), takes a selfie doing it within 15 minutes, and it waits for the administrator.
   The administrator compares it with the profile photos and decides; the selfie is deleted then (approved or not).
   The tick itself is users/{uid}.vf in Firestore, written by the administrator's app (the database rules let only the administrator set it).
   Table verif(uid, pose, posed, status 'pose'|'pending'|'ok'|'no'|'re', at, type, data, why).
   're' (owner, 2026-12-11): a verified person changed their profile photos, so the administrator looks again (no new selfie unless refused). */
const POSES = 20, POSE_MS = 15 * 60000, VERIF_PER_DAY = 10;
let verifOk = false;
async function verifTable(env) {
  if (verifOk) return;
  await env.DB.prepare('CREATE TABLE IF NOT EXISTS verif (uid TEXT PRIMARY KEY, pose INTEGER NOT NULL, posed INTEGER NOT NULL, status TEXT NOT NULL, at INTEGER NOT NULL DEFAULT 0, type TEXT, data BLOB, why TEXT)').run();
  verifOk = true;
}
const verifInfo = r => r ? { status: r.status, pose: r.pose, posed: r.posed, at: r.at, why: r.why || '', left: r.status === 'pose' ? Math.max(0, r.posed + POSE_MS - Date.now()) : 0 } : { status: 'none' };
async function verifRoute(req, env, me, mailOk, token) {
  await verifTable(env);
  const row = await env.DB.prepare('SELECT uid, pose, posed, status, at, why FROM verif WHERE uid = ?1').bind(me).first();
  if (req.method === 'GET') return json(req, 200, verifInfo(row));
  if (req.method === 'DELETE') {   // cancel (a decision, or photos in review after the tick, cannot be wiped away)
    if (row && (row.status === 'ok' || row.status === 're')) return json(req, 200, verifInfo(row));
    await env.DB.prepare('DELETE FROM verif WHERE uid = ?1 AND status NOT IN (\'ok\', \'re\')').bind(me).run(); return json(req, 200, { status: 'none' });
  }
  if (!mailOk) return json(req, 403, { error: 'Confirm your email first' });
  const no = await closed(req, token, me); if (no) return no;
  if (req.method === 'POST') {   // a new pose
    if (row && row.status === 'pending') return json(req, 409, { error: 'Your selfie is already waiting for review', ...verifInfo(row) });
    if (row && row.status === 're') return json(req, 409, { error: 'Your new photos are in review', ...verifInfo(row) });
    if (row && row.status === 'pose' && Date.now() < row.posed + POSE_MS) return json(req, 200, verifInfo(row));   // no new pose while the one given is still valid (owner, 2026-12-11)
    const pics = await env.DB.prepare('SELECT COUNT(*) AS n FROM photos WHERE uid = ?1 AND hidden = 0').bind(me).first();
    if (!pics || !pics.n) return json(req, 400, { error: 'Add a profile photo first' });
    const day = 'v' + new Date().toISOString().slice(0, 10);
    const used = await env.DB.prepare('SELECT n FROM ups WHERE uid = ?1 AND day = ?2').bind(me, day).first();
    if (used && used.n >= VERIF_PER_DAY) return json(req, 429, { error: 'Too many tries today. Try again tomorrow.' });
    let pose = crypto.getRandomValues(new Uint32Array(1))[0] % POSES;
    if (row && row.pose === pose) pose = (pose + 1 + crypto.getRandomValues(new Uint32Array(1))[0] % (POSES - 1)) % POSES;   // never the same pose twice in a row
    const now = Date.now();
    await env.DB.batch([
      env.DB.prepare('INSERT OR REPLACE INTO verif (uid, pose, posed, status, at, type, data, why) VALUES (?1, ?2, ?3, \'pose\', ?3, NULL, NULL, NULL)').bind(me, pose, now),
      env.DB.prepare('INSERT INTO ups (uid, day, n) VALUES (?1, ?2, 1) ON CONFLICT (uid, day) DO UPDATE SET n = n + 1').bind(me, day)
    ]);
    return json(req, 200, verifInfo({ pose, posed: now, status: 'pose', at: now }));
  }
  if (req.method === 'PUT') {   // the selfie
    if (!row || row.status !== 'pose') return json(req, 409, { error: 'Ask for a pose first' });
    if (Date.now() > row.posed + POSE_MS) return json(req, 409, { error: 'The 15 minutes for this pose are over. Ask for a new pose.' });
    const ph = await readPhoto(req); if (ph.no) return ph.no;
    const now = Date.now();
    await env.DB.prepare('UPDATE verif SET status = \'pending\', at = ?2, type = ?3, data = ?4, why = NULL WHERE uid = ?1').bind(me, now, ph.type, ph.buf).run();
    return json(req, 200, verifInfo({ pose: row.pose, posed: row.posed, status: 'pending', at: now }));
  }
  return json(req, 404, { error: 'not found' });
}
/** the administrator: GET /v1/vadm (waiting selfies), GET /v1/vadm/{uid} (the selfie), PUT /v1/vadm/{uid}/ok|no {why} (decided: the selfie is deleted) */
async function verifAdmin(req, env, seg) {
  await verifTable(env);
  if (req.method === 'GET' && seg.length === 2) return json(req, 200, { list: (await env.DB.prepare('SELECT uid, pose, posed, at, status FROM verif WHERE status IN (\'pending\', \'re\') ORDER BY at LIMIT 100').all()).results });
  const uid = seg[2]; if (!isUid(uid)) return json(req, 400, { error: 'bad user' });
  if (req.method === 'GET' && seg.length === 3) {
    const r = await env.DB.prepare('SELECT type, data FROM verif WHERE uid = ?1 AND data IS NOT NULL').bind(uid).first();
    if (!r) return json(req, 404, { error: 'no selfie' });
    return new Response(new Uint8Array(r.data), { headers: { 'content-type': r.type, 'cache-control': 'no-store', ...cors(req) } });
  }
  if (req.method === 'PUT' && seg.length === 4 && (seg[3] === 'ok' || seg[3] === 'no')) {
    const why = String((await readJson(req) || {}).why || '').slice(0, 200);
    const r = await env.DB.prepare('UPDATE verif SET status = ?2, at = ?3, type = NULL, data = NULL, why = ?4 WHERE uid = ?1').bind(uid, seg[3], Date.now(), why || null).run();
    return json(req, 200, { ok: true, n: r.meta ? r.meta.changes : 0 });
  }
  return json(req, 404, { error: 'not found' });
}
const cleanSnaps = env => env.DB.prepare('DELETE FROM snaps WHERE created < ?1').bind(Date.now() - SNAP_TTL).run();
const cacheKey = (uid, slot, ver) => new Request(`https://photos.flyntro.com/_c/${encodeURIComponent(uid)}/${slot}/${ver}`);

/* ---------- Account emails (owner, 2026-12-16): password reset + email confirmation, designed, in every app language (sr-Latn = sr in Latin letters), sent through Resend ----------
   POST /v1/mail {k: 'reset', email, lang}            no sign-in (forgot password)
   POST /v1/mail {k: 'verify', lang} + Authorization   the signed-in person's own email
   The link comes from Firebase (Identity Toolkit accounts:sendOobCode with returnOobLink, service account FCM_SA, so Firebase sends nothing itself)
   and points to our page https://flyntro.com/auth. Limits (D1 maillog): an email 3/hour, an IP 10/hour, an account 5/hour, 95 a day in all
   (Resend free plan: 100 a day). Answers {ok: true} (also for an unknown email, so nobody can test which emails have accounts),
   429 when a limit is hit, 503 {fallback: true} when it cannot send (no key, daily limit, Resend or Google down): the app then asks Firebase to send its plain email. */
const MAIL_FROM = 'Flyntro <noreply@flyntro.com>', MAIL_DAY = 95;
const NB = '\u00a0';
const MAIL_TX = {
  en: { fb: 'Button not working? Copy this link into your browser:', foot: 'Flyntro · Meet people worldwide.',
    reset: { s: 'Reset your Flyntro password', pre: 'Choose a new password for your Flyntro account.', h: 'Reset your password', p: 'We got a request to reset the password of your Flyntro account {email}. Use the button below to choose a new one.', b: 'RESET PASSWORD', n: 'The link works only once. If you did not ask for this, you can ignore this email: your password stays the same.' },
    verify: { s: 'Confirm your email for Flyntro', pre: 'One tap and your Flyntro account is ready.', h: 'Confirm your email', p: 'Welcome to Flyntro! Use the button below to confirm that {email} is your email address.', b: 'CONFIRM EMAIL', n: 'If you did not create a Flyntro account, you can ignore this email.' } },
  sq: { fb: 'Butoni nuk funksionon? Kopjoje këtë lidhje në shfletues:', foot: 'Flyntro · Njihu me njerëz nga e gjithë bota.',
    reset: { s: 'Rivendos fjalëkalimin e Flyntro', pre: 'Zgjidh një fjalëkalim të ri për llogarinë tënde në Flyntro.', h: 'Rivendos fjalëkalimin', p: 'Morëm një kërkesë për të rivendosur fjalëkalimin e llogarisë sate në Flyntro {email}. Përdor butonin më poshtë për të zgjedhur një të ri.', b: 'RIVENDOS FJALËKALIMIN', n: 'Lidhja funksionon vetëm një herë. Nëse nuk e ke kërkuar këtë, mund ta injorosh këtë email: fjalëkalimi yt mbetet i njëjtë.' },
    verify: { s: 'Konfirmo email-in tënd për Flyntro', pre: 'Një prekje dhe llogaria jote në Flyntro është gati.', h: 'Konfirmo email-in', p: 'Mirë se erdhe në Flyntro! Përdor butonin më poshtë për të konfirmuar që {email} është adresa jote e email-it.', b: 'KONFIRMO EMAIL-IN', n: 'Nëse nuk ke krijuar llogari në Flyntro, mund ta injorosh këtë email.' } },
  de: { fb: 'Der Button funktioniert nicht? Kopiere diesen Link in deinen Browser:', foot: 'Flyntro · Lerne Menschen auf der ganzen Welt kennen.',
    reset: { s: 'Setze dein Flyntro-Passwort zurück', pre: 'Wähle ein neues Passwort für dein Flyntro-Konto.', h: 'Passwort zurücksetzen', p: 'Wir haben eine Anfrage erhalten, das Passwort deines Flyntro-Kontos {email} zurückzusetzen. Wähle über den Button unten ein neues.', b: 'PASSWORT ZURÜCKSETZEN', n: 'Der Link funktioniert nur einmal. Wenn du das nicht angefordert hast, kannst du diese E-Mail ignorieren: Dein Passwort bleibt unverändert.' },
    verify: { s: 'Bestätige deine E-Mail-Adresse für Flyntro', pre: 'Ein Tipp und dein Flyntro-Konto ist bereit.', h: 'Bestätige deine E-Mail-Adresse', p: 'Willkommen bei Flyntro! Bestätige über den Button unten, dass {email} deine E-Mail-Adresse ist.', b: 'E-MAIL BESTÄTIGEN', n: 'Wenn du kein Flyntro-Konto erstellt hast, kannst du diese E-Mail ignorieren.' } },
  es: { fb: '¿El botón no funciona? Copia este enlace en tu navegador:', foot: 'Flyntro · Conoce gente de todo el mundo.',
    reset: { s: 'Restablece tu contraseña de Flyntro', pre: 'Elige una contraseña nueva para tu cuenta de Flyntro.', h: 'Restablece tu contraseña', p: 'Hemos recibido una solicitud para restablecer la contraseña de tu cuenta de Flyntro {email}. Usa el botón de abajo para elegir una nueva.', b: 'RESTABLECER CONTRASEÑA', n: 'El enlace solo funciona una vez. Si no lo has pedido tú, puedes ignorar este correo: tu contraseña no cambia.' },
    verify: { s: 'Confirma tu correo para Flyntro', pre: 'Un toque y tu cuenta de Flyntro estará lista.', h: 'Confirma tu correo', p: '¡Te damos la bienvenida a Flyntro! Usa el botón de abajo para confirmar que {email} es tu dirección de correo.', b: 'CONFIRMAR CORREO', n: 'Si no has creado una cuenta de Flyntro, puedes ignorar este correo.' } },
  'es-MX': { fb: '¿El botón no funciona? Copia este enlace en tu navegador:', foot: 'Flyntro · Conoce gente de todo el mundo.',
    reset: { s: 'Restablece tu contraseña de Flyntro', pre: 'Elige una contraseña nueva para tu cuenta de Flyntro.', h: 'Restablece tu contraseña', p: 'Recibimos una solicitud para restablecer la contraseña de tu cuenta de Flyntro {email}. Usa el botón de abajo para elegir una nueva.', b: 'RESTABLECER CONTRASEÑA', n: 'El enlace solo funciona una vez. Si no lo pediste tú, puedes ignorar este correo: tu contraseña no cambia.' },
    verify: { s: 'Confirma tu correo para Flyntro', pre: 'Un toque y tu cuenta de Flyntro estará lista.', h: 'Confirma tu correo', p: '¡Te damos la bienvenida a Flyntro! Usa el botón de abajo para confirmar que {email} es tu dirección de correo.', b: 'CONFIRMAR CORREO', n: 'Si no creaste una cuenta de Flyntro, puedes ignorar este correo.' } },
  fr: { fb: 'Le bouton ne fonctionne pas' + NB + '? Copiez ce lien dans votre navigateur' + NB + ':', foot: 'Flyntro · Découvrez des gens du monde entier.',
    reset: { s: 'Réinitialisez votre mot de passe Flyntro', pre: 'Choisissez un nouveau mot de passe pour votre compte Flyntro.', h: 'Réinitialisez votre mot de passe', p: 'Nous avons reçu une demande de réinitialisation du mot de passe de votre compte Flyntro {email}. Utilisez le bouton ci-dessous pour en choisir un nouveau.', b: 'RÉINITIALISER LE MOT DE PASSE', n: 'Le lien ne fonctionne qu’une seule fois. Si vous n’êtes pas à l’origine de cette demande, ignorez cet e-mail' + NB + ': votre mot de passe reste inchangé.' },
    verify: { s: 'Confirmez votre e-mail pour Flyntro', pre: 'Un geste et votre compte Flyntro est prêt.', h: 'Confirmez votre e-mail', p: 'Bienvenue sur Flyntro' + NB + '! Utilisez le bouton ci-dessous pour confirmer que {email} est bien votre adresse e-mail.', b: 'CONFIRMER L’E-MAIL', n: 'Si vous n’avez pas créé de compte Flyntro, ignorez cet e-mail.' } },
  it: { fb: 'Il pulsante non funziona? Copia questo link nel browser:', foot: 'Flyntro · Conosci persone da tutto il mondo.',
    reset: { s: 'Reimposta la tua password di Flyntro', pre: 'Scegli una nuova password per il tuo account Flyntro.', h: 'Reimposta la password', p: 'Abbiamo ricevuto una richiesta di reimpostare la password del tuo account Flyntro {email}. Usa il pulsante qui sotto per sceglierne una nuova.', b: 'REIMPOSTA PASSWORD', n: 'Il link funziona una sola volta. Se non l’hai richiesto tu, puoi ignorare questa email: la tua password resta la stessa.' },
    verify: { s: 'Conferma la tua email per Flyntro', pre: 'Un tocco e il tuo account Flyntro è pronto.', h: 'Conferma la tua email', p: 'Ti diamo il benvenuto su Flyntro! Usa il pulsante qui sotto per confermare che {email} è il tuo indirizzo email.', b: 'CONFERMA EMAIL', n: 'Se non hai creato un account Flyntro, puoi ignorare questa email.' } },
  tr: { fb: 'Düğme çalışmıyor mu? Bu bağlantıyı tarayıcınıza kopyalayın:', foot: 'Flyntro · Dünyanın her yerinden insanlarla tanışın.',
    reset: { s: 'Flyntro şifrenizi sıfırlayın', pre: 'Flyntro hesabınız için yeni bir şifre seçin.', h: 'Şifrenizi sıfırlayın', p: '{email} Flyntro hesabınızın şifresini sıfırlamak için bir istek aldık. Yeni bir şifre seçmek için aşağıdaki düğmeyi kullanın.', b: 'ŞİFREYİ SIFIRLA', n: 'Bağlantı yalnızca bir kez çalışır. Bunu siz istemediyseniz bu e-postayı yok sayabilirsiniz: şifreniz değişmez.' },
    verify: { s: 'Flyntro için e-postanızı doğrulayın', pre: 'Tek dokunuşla Flyntro hesabınız hazır.', h: 'E-postanızı doğrulayın', p: 'Flyntro’ya hoş geldiniz! {email} adresinin size ait olduğunu doğrulamak için aşağıdaki düğmeyi kullanın.', b: 'E-POSTAYI DOĞRULA', n: 'Flyntro hesabı oluşturmadıysanız bu e-postayı yok sayabilirsiniz.' } },
  sr: { fb: 'Дугме не ради? Копирај овај линк у прегледач:', foot: 'Flyntro · Упознај људе широм света.',
    reset: { s: 'Ресетуј лозинку за Flyntro', pre: 'Изабери нову лозинку за свој Flyntro налог.', h: 'Ресетуј лозинку', p: 'Добили смо захтев за ресетовање лозинке за твој Flyntro налог {email}. Помоћу дугмета испод изабери нову.', b: 'РЕСЕТУЈ ЛОЗИНКУ', n: 'Линк ради само једном. Ако захтев није дошао од тебе, можеш да занемариш овај имејл: лозинка ти остаје иста.' },
    verify: { s: 'Потврди имејл за Flyntro', pre: 'Један додир и твој Flyntro налог је спреман.', h: 'Потврди имејл', p: 'Драго нам је што си ту! Помоћу дугмета испод потврди да је {email} твоја имејл адреса.', b: 'ПОТВРДИ ИМЕЈЛ', n: 'Ако овај Flyntro налог није твој, можеш да занемариш овај имејл.' } },
  'sr-Latn': { fb: 'Dugme ne radi? Kopiraj ovaj link u pregledač:', foot: 'Flyntro · Upoznaj ljude širom sveta.',
    reset: { s: 'Resetuj lozinku za Flyntro', pre: 'Izaberi novu lozinku za svoj Flyntro nalog.', h: 'Resetuj lozinku', p: 'Dobili smo zahtev za resetovanje lozinke za tvoj Flyntro nalog {email}. Pomoću dugmeta ispod izaberi novu.', b: 'RESETUJ LOZINKU', n: 'Link radi samo jednom. Ako zahtev nije došao od tebe, možeš da zanemariš ovaj imejl: lozinka ti ostaje ista.' },
    verify: { s: 'Potvrdi imejl za Flyntro', pre: 'Jedan dodir i tvoj Flyntro nalog je spreman.', h: 'Potvrdi imejl', p: 'Drago nam je što si tu! Pomoću dugmeta ispod potvrdi da je {email} tvoja imejl adresa.', b: 'POTVRDI IMEJL', n: 'Ako ovaj Flyntro nalog nije tvoj, možeš da zanemariš ovaj imejl.' } },
  ru: { fb: 'Кнопка не работает? Скопируйте эту ссылку в браузер:', foot: 'Flyntro · Знакомьтесь с людьми со всего мира.',
    reset: { s: 'Сброс пароля для Flyntro', pre: 'Выберите новый пароль для аккаунта Flyntro.', h: 'Сброс пароля', p: 'Мы получили запрос на сброс пароля для вашего аккаунта Flyntro {email}. Нажмите кнопку ниже, чтобы выбрать новый.', b: 'СБРОСИТЬ ПАРОЛЬ', n: 'Ссылка действует только один раз. Если вы не запрашивали сброс пароля, просто проигнорируйте это письмо: ваш пароль останется прежним.' },
    verify: { s: 'Подтвердите почту для Flyntro', pre: 'Одно нажатие — и ваш аккаунт Flyntro готов.', h: 'Подтвердите почту', p: 'Добро пожаловать во Flyntro! Нажмите кнопку ниже, чтобы подтвердить, что {email} — ваш адрес электронной почты.', b: 'ПОДТВЕРДИТЬ ПОЧТУ', n: 'Если вы не создавали аккаунт Flyntro, просто проигнорируйте это письмо.' } },
  pl: { fb: 'Przycisk nie działa? Skopiuj ten link do przeglądarki:', foot: 'Flyntro · Poznawaj ludzi z całego świata.',
    reset: { s: 'Zresetuj hasło do Flyntro', pre: 'Wybierz nowe hasło do swojego konta Flyntro.', h: 'Zresetuj hasło', p: 'Otrzymaliśmy prośbę o zresetowanie hasła do Twojego konta Flyntro {email}. Użyj przycisku poniżej, aby wybrać nowe.', b: 'ZRESETUJ HASŁO', n: 'Link działa tylko raz. Jeśli prośba nie pochodzi od Ciebie, możesz zignorować ten e-mail: Twoje hasło pozostanie bez zmian.' },
    verify: { s: 'Potwierdź adres e-mail do konta Flyntro', pre: 'Jedno dotknięcie i Twoje konto Flyntro będzie gotowe.', h: 'Potwierdź adres e-mail', p: 'Witamy we Flyntro! Użyj przycisku poniżej, aby potwierdzić, że {email} to Twój adres e-mail.', b: 'POTWIERDŹ ADRES E-MAIL', n: 'Jeśli konto Flyntro nie należy do Ciebie, możesz zignorować ten e-mail.' } },
  el: { fb: 'Δεν λειτουργεί το κουμπί; Αντίγραψε αυτόν τον σύνδεσμο στο πρόγραμμα περιήγησης:', foot: 'Flyntro · Γνώρισε ανθρώπους από όλο τον κόσμο.',
    reset: { s: 'Επαναφορά κωδικού πρόσβασης για το Flyntro', pre: 'Επίλεξε νέο κωδικό πρόσβασης για τον λογαριασμό σου στο Flyntro.', h: 'Επαναφορά κωδικού πρόσβασης', p: 'Λάβαμε αίτημα επαναφοράς του κωδικού πρόσβασης για τον λογαριασμό σου στο Flyntro {email}. Πάτησε το παρακάτω κουμπί για να επιλέξεις νέο.', b: 'ΕΠΑΝΑΦΟΡΑ ΚΩΔΙΚΟΥ', n: 'Ο σύνδεσμος λειτουργεί μόνο μία φορά. Αν δεν το ζήτησες εσύ, μπορείς να αγνοήσεις αυτό το email: ο κωδικός σου μένει ο ίδιος.' },
    verify: { s: 'Επιβεβαίωσε το email σου για το Flyntro', pre: 'Ένα πάτημα και ο λογαριασμός σου στο Flyntro είναι έτοιμος.', h: 'Επιβεβαίωσε το email σου', p: 'Καλώς ήρθες στο Flyntro! Πάτησε το παρακάτω κουμπί για να επιβεβαιώσεις ότι το {email} είναι η διεύθυνση email σου.', b: 'ΕΠΙΒΕΒΑΙΩΣΗ EMAIL', n: 'Αν δεν δημιούργησες λογαριασμό στο Flyntro, μπορείς να αγνοήσεις αυτό το email.' } },
  fi: { fb: 'Eikö painike toimi? Kopioi tämä linkki selaimeesi:', foot: 'Flyntro · Tutustu ihmisiin ympäri maailmaa.',
    reset: { s: 'Palauta Flyntro-salasanasi', pre: 'Valitse uusi salasana Flyntro-tilillesi.', h: 'Palauta salasanasi', p: 'Flyntro-tilillesi {email} on pyydetty uutta salasanaa. Valitse uusi salasana alla olevalla painikkeella.', b: 'PALAUTA SALASANA', n: 'Linkki toimii vain kerran. Jos et pyytänyt salasanan palautusta, voit jättää tämän viestin huomiotta: salasanasi pysyy ennallaan.' },
    verify: { s: 'Vahvista sähköpostiosoitteesi Flyntrossa', pre: 'Yksi napautus ja Flyntro-tilisi on valmis.', h: 'Vahvista sähköpostiosoitteesi', p: 'Tervetuloa Flyntroon! Vahvista alla olevalla painikkeella, että {email} on sähköpostiosoitteesi.', b: 'VAHVISTA SÄHKÖPOSTIOSOITE', n: 'Jos et luonut Flyntro-tiliä, voit jättää tämän viestin huomiotta.' } },
  ja: { fb: 'ボタンが使えない場合は、このリンクをコピーしてブラウザに貼り付けてください：', foot: 'Flyntro · 世界中の人と知り合おう。',
    reset: { s: 'Flyntroのパスワード再設定', pre: 'Flyntroアカウントの新しいパスワードを設定してください。', h: 'パスワードの再設定', p: 'Flyntroアカウント（{email}）のパスワード再設定のリクエストを受け付けました。下のボタンから新しいパスワードを設定してください。', b: 'パスワードを再設定', n: 'このリンクは1回しか使えません。お心当たりがない場合は、このメールを無視してください。パスワードは変更されません。' },
    verify: { s: 'Flyntroのメールアドレス確認', pre: 'ワンタップでFlyntroアカウントの準備が完了します。', h: 'メールアドレスの確認', p: 'Flyntroへようこそ！下のボタンを押して、{email}がご自身のメールアドレスであることを確認してください。', b: 'メールアドレスを確認', n: 'Flyntroのアカウントを作成した覚えがない場合は、このメールを無視してください。' } },
  'zh-Hans': { fb: '按钮无法使用？请将此链接复制到浏览器中打开：', foot: 'Flyntro · 认识世界各地的人。',
    reset: { s: '重置你的 Flyntro 密码', pre: '为你的 Flyntro 账号设置新密码。', h: '重置密码', p: '我们收到了重置你的 Flyntro 账号 {email} 密码的请求。请点击下方按钮设置新密码。', b: '重置密码', n: '此链接只能使用一次。如果这不是你本人的操作，可以忽略此邮件，你的密码不会改变。' },
    verify: { s: '验证你的 Flyntro 邮箱', pre: '只需轻点一下，你的 Flyntro 账号就准备好了。', h: '验证你的邮箱', p: '欢迎来到 Flyntro！请点击下方按钮，确认 {email} 是你的邮箱地址。', b: '验证邮箱', n: '如果你没有创建过 Flyntro 账号，可以忽略此邮件。' } },
  'zh-Hant': { fb: '按鈕無法使用？請將這個連結複製到瀏覽器中開啟：', foot: 'Flyntro · 認識世界各地的人。',
    reset: { s: '重設你的 Flyntro 密碼', pre: '為你的 Flyntro 帳號設定新密碼。', h: '重設密碼', p: '我們收到重設 Flyntro 帳號 {email} 密碼的要求。請點選下方按鈕設定新密碼。', b: '重設密碼', n: '這個連結只能使用一次。如果這不是你本人提出的要求，可以忽略這封電子郵件，你的密碼不會變更。' },
    verify: { s: '驗證你的 Flyntro 電子郵件', pre: '只要輕觸一下，你的 Flyntro 帳號就準備好了。', h: '驗證你的電子郵件', p: '歡迎來到 Flyntro！請點選下方按鈕，確認 {email} 是你的電子郵件地址。', b: '驗證電子郵件', n: '如果你沒有建立過 Flyntro 帳號，可以忽略這封電子郵件。' } },
  'pt-BR': { fb: 'O botão não funciona? Copie e cole este link no navegador:', foot: 'Flyntro · Conheça pessoas do mundo todo.',
    reset: { s: 'Redefina sua senha do Flyntro', pre: 'Escolha uma nova senha para sua conta do Flyntro.', h: 'Redefina sua senha', p: 'Recebemos um pedido para redefinir a senha da sua conta do Flyntro {email}. Use o botão abaixo para escolher uma nova.', b: 'REDEFINIR SENHA', n: 'O link só funciona uma vez. Se você não fez esse pedido, pode ignorar este e-mail: sua senha continua a mesma.' },
    verify: { s: 'Confirme seu e-mail no Flyntro', pre: 'Um toque e sua conta do Flyntro está pronta.', h: 'Confirme seu e-mail', p: 'Boas-vindas ao Flyntro! Use o botão abaixo para confirmar que {email} é o seu endereço de e-mail.', b: 'CONFIRMAR E-MAIL', n: 'Se você não criou uma conta no Flyntro, pode ignorar este e-mail.' } },
  'pt-PT': { fb: 'O botão não funciona? Copia e cola este link no navegador:', foot: 'Flyntro · Conhece pessoas de todo o mundo.',
    reset: { s: 'Repõe a tua palavra-passe do Flyntro', pre: 'Escolhe uma nova palavra-passe para a tua conta do Flyntro.', h: 'Repõe a tua palavra-passe', p: 'Recebemos um pedido para repor a palavra-passe da tua conta do Flyntro {email}. Usa o botão abaixo para escolheres uma nova.', b: 'REPOR PALAVRA-PASSE', n: 'O link só funciona uma vez. Se não fizeste este pedido, podes ignorar este email: a tua palavra-passe continua a mesma.' },
    verify: { s: 'Confirma o teu email no Flyntro', pre: 'Um toque e a tua conta do Flyntro fica pronta.', h: 'Confirma o teu email', p: 'Damos-te as boas-vindas ao Flyntro! Usa o botão abaixo para confirmares que {email} é o teu endereço de email.', b: 'CONFIRMAR EMAIL', n: 'Se não criaste uma conta no Flyntro, podes ignorar este email.' } },
  id: { fb: 'Tombol tidak berfungsi? Salin tautan ini ke browser kamu:', foot: 'Flyntro · Berkenalan dengan orang dari seluruh dunia.',
    reset: { s: 'Atur ulang kata sandi Flyntro kamu', pre: 'Pilih kata sandi baru untuk akun Flyntro kamu.', h: 'Atur ulang kata sandi', p: 'Kami menerima permintaan untuk mengatur ulang kata sandi akun Flyntro kamu {email}. Gunakan tombol di bawah untuk memilih kata sandi baru.', b: 'ATUR ULANG KATA SANDI', n: 'Tautan ini hanya berlaku satu kali. Jika kamu tidak memintanya, abaikan saja email ini: kata sandi kamu tetap sama.' },
    verify: { s: 'Konfirmasi email kamu untuk Flyntro', pre: 'Sekali ketuk, akun Flyntro kamu siap digunakan.', h: 'Konfirmasi email kamu', p: 'Selamat datang di Flyntro! Gunakan tombol di bawah untuk mengonfirmasi bahwa {email} adalah alamat email kamu.', b: 'KONFIRMASI EMAIL', n: 'Jika kamu tidak membuat akun Flyntro, abaikan saja email ini.' } },
  nl: { fb: 'Werkt de knop niet? Kopieer deze link naar je browser:', foot: 'Flyntro · Ontmoet mensen over de hele wereld.',
    reset: { s: 'Stel je Flyntro-wachtwoord opnieuw in', pre: 'Kies een nieuw wachtwoord voor je Flyntro-account.', h: 'Stel je wachtwoord opnieuw in', p: 'We hebben een verzoek ontvangen om het wachtwoord van je Flyntro-account {email} opnieuw in te stellen. Kies met de knop hieronder een nieuw wachtwoord.', b: 'WACHTWOORD OPNIEUW INSTELLEN', n: 'De link werkt maar één keer. Heb je dit niet aangevraagd? Dan kun je deze e-mail negeren: je wachtwoord blijft hetzelfde.' },
    verify: { s: 'Bevestig je e-mailadres voor Flyntro', pre: 'Eén tik en je Flyntro-account is klaar.', h: 'Bevestig je e-mailadres', p: 'Welkom bij Flyntro! Bevestig met de knop hieronder dat {email} jouw e-mailadres is.', b: 'E-MAILADRES BEVESTIGEN', n: 'Heb je geen Flyntro-account aangemaakt? Dan kun je deze e-mail negeren.' } },
  da: { fb: 'Virker knappen ikke? Kopiér dette link ind i din browser:', foot: 'Flyntro · Mød mennesker fra hele verden.',
    reset: { s: 'Nulstil din adgangskode til Flyntro', pre: 'Vælg en ny adgangskode til din Flyntro-konto.', h: 'Nulstil din adgangskode', p: 'Vi har modtaget en anmodning om at nulstille adgangskoden til din Flyntro-konto {email}. Brug knappen nedenfor til at vælge en ny.', b: 'NULSTIL ADGANGSKODE', n: 'Linket virker kun én gang. Hvis du ikke har bedt om det, kan du se bort fra denne e-mail: din adgangskode forbliver den samme.' },
    verify: { s: 'Bekræft din e-mail til Flyntro', pre: 'Ét tryk, og din Flyntro-konto er klar.', h: 'Bekræft din e-mail', p: 'Velkommen til Flyntro! Brug knappen nedenfor til at bekræfte, at {email} er din e-mailadresse.', b: 'BEKRÆFT E-MAIL', n: 'Hvis du ikke har oprettet en Flyntro-konto, kan du se bort fra denne e-mail.' } },
  sv: { fb: 'Fungerar inte knappen? Kopiera den här länken till din webbläsare:', foot: 'Flyntro · Träffa människor från hela världen.',
    reset: { s: 'Återställ ditt lösenord för Flyntro', pre: 'Välj ett nytt lösenord för ditt Flyntro-konto.', h: 'Återställ ditt lösenord', p: 'Vi har fått en begäran om att återställa lösenordet för ditt Flyntro-konto {email}. Använd knappen nedan för att välja ett nytt.', b: 'ÅTERSTÄLL LÖSENORD', n: 'Länken fungerar bara en gång. Om du inte har bett om detta kan du strunta i det här mejlet: ditt lösenord förblir detsamma.' },
    verify: { s: 'Bekräfta din e-postadress för Flyntro', pre: 'Ett tryck så är ditt Flyntro-konto klart.', h: 'Bekräfta din e-postadress', p: 'Välkommen till Flyntro! Använd knappen nedan för att bekräfta att {email} är din e-postadress.', b: 'BEKRÄFTA E-POSTADRESS', n: 'Om du inte har skapat ett Flyntro-konto kan du strunta i det här mejlet.' } },
  nb: { fb: 'Fungerer ikke knappen? Kopier denne lenken inn i nettleseren din:', foot: 'Flyntro · Møt mennesker fra hele verden.',
    reset: { s: 'Tilbakestill passordet ditt for Flyntro', pre: 'Velg et nytt passord for Flyntro-kontoen din.', h: 'Tilbakestill passordet ditt', p: 'Vi har mottatt en forespørsel om å tilbakestille passordet for Flyntro-kontoen din {email}. Bruk knappen nedenfor for å velge et nytt.', b: 'TILBAKESTILL PASSORD', n: 'Lenken fungerer bare én gang. Hvis du ikke har bedt om dette, kan du se bort fra denne e-posten: passordet ditt forblir det samme.' },
    verify: { s: 'Bekreft e-postadressen din for Flyntro', pre: 'Ett trykk, så er Flyntro-kontoen din klar.', h: 'Bekreft e-postadressen din', p: 'Velkommen til Flyntro! Bruk knappen nedenfor for å bekrefte at {email} er e-postadressen din.', b: 'BEKREFT E-POSTADRESSEN', n: 'Hvis du ikke har opprettet en Flyntro-konto, kan du se bort fra denne e-posten.' } },
};
const esc = s => String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]);
// a word with a hyphen is never broken at the hyphen in the title and the button ("palavra-" / "passe", "e-" / "postadress");
// in Spanish, Portuguese, Polish and Serbian nowhere (they repeat the hyphen on the next line, which mail apps cannot do; i18n/build.mjs HYREP)
const keepHy = s => esc(s).replace(/\S*-\S*/g, x => `<span style="white-space:nowrap">${x}</span>`);
const HYREP = /^(es|pt|pl|sr)\b/;
/** the email in one language: {subject, html, text} */
function mailBody(kind, lang, email, link) {
  const L = MAIL_TX[lang] || MAIL_TX.en, t = L[kind], F = "font-family:Roboto,'Segoe UI',Helvetica,Arial,sans-serif;", H = "font-family:Manrope,Roboto,'Segoe UI',Helvetica,Arial,sans-serif;";
  const tx = MAIL_TX[lang] && HYREP.test(lang) ? keepHy : esc;   // the body texts
  const p = tx(t.p).replace('{email}', () => `<span class="fw" style="color:#ffffff;font-weight:700">${esc(email)}</span>`), a = esc(link);
  const html = `<!doctype html><html lang="${lang}"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="color-scheme" content="dark"><meta name="supported-color-schemes" content="dark"><title>${esc(t.s)}</title><style>:root{color-scheme:dark;supported-color-schemes:dark}[data-ogsc] .fw{color:#ffffff!important}[data-ogsc] .fb{color:#c9d8ec!important}[data-ogsc] .fn{color:#8ea4c2!important}[data-ogsc] .fl{color:#5fe3ff!important}[data-ogsb] .bp{background-color:#030810!important}[data-ogsb] .bc{background-color:#0a1830!important}[data-ogsb] .bb{background-color:#3a8bff!important}</style></head><body class="bp" style="margin:0;padding:0;background-color:#030810;background-image:url(https://flyntro.com/icons/mail-dark.png)">`
    + `<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="#030810" background="https://flyntro.com/icons/mail-page.png" class="bp" style="background-color:#030810;background-image:url(https://flyntro.com/icons/mail-page.png);background-repeat:repeat-x;background-position:top left"><tr><td align="center" style="padding:30px 14px 36px">`
    + `<div style="display:none;max-height:0;overflow:hidden;opacity:0;color:transparent;font-size:1px;line-height:1px">${esc(t.pre)}</div>`
    + `<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="max-width:480px">`
    + `<tr><td align="center" style="padding:4px 0 26px"><img src="https://flyntro.com/icons/mail-logo.png" width="200" height="42" alt="FLYNTRO" style="display:block;border:0;outline:none;width:200px;height:42px;color:#ffffff;font:800 22px Arial,sans-serif;letter-spacing:4px"></td></tr>`
    + `<tr><td bgcolor="#0a1830" background="https://flyntro.com/icons/mail-card.png" class="bc" style="background-color:#0a1830;background-image:url(https://flyntro.com/icons/mail-card.png);border:1px solid #1d3a66;border-radius:22px;padding:30px 26px 28px">`
    + `<h1 class="fw" style="margin:0 0 12px;${H}font-size:26px;line-height:1.2;font-weight:800;color:#ffffff">${keepHy(t.h)}</h1>`
    + `<p class="fb" style="margin:0 0 24px;${F}font-size:15px;line-height:1.55;color:#c9d8ec">${p}</p>`
    + `<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0"><tr><td align="center" bgcolor="#3a8bff" background="https://flyntro.com/icons/mail-btn.png" class="bb" style="border-radius:99px;background-color:#3a8bff;background-image:url(https://flyntro.com/icons/mail-btn.png);background-size:100% 100%;background-repeat:no-repeat"><a href="${a}" target="_blank" class="fw" style="display:block;padding:16px 18px;${H}font-size:15px;line-height:18px;font-weight:800;letter-spacing:1.5px;color:#ffffff;text-decoration:none;border-radius:99px">${keepHy(t.b)}</a></td></tr></table>`
    + `<p class="fn" style="margin:24px 0 0;${F}font-size:13px;line-height:1.5;color:#8ea4c2">${tx(t.n)}</p></td></tr>`
    + `<tr><td style="padding:22px 10px 0;${F}font-size:12px;line-height:1.5;color:#6f86a6">${tx(L.fb)}<br><a href="${a}" target="_blank" class="fl" style="color:#5fe3ff;word-break:break-all;text-decoration:none">${a}</a></td></tr>`
    + `<tr><td align="center" style="padding:28px 10px 0;${F}font-size:12px;line-height:1.6;color:#5d7393">${tx(L.foot)}<br><a href="https://flyntro.com" target="_blank" style="color:#8ea4c2;text-decoration:none">flyntro.com</a></td></tr>`
    + `</table></td></tr></table></body></html>`;
  const text = `${t.h}\n\n${t.p.replace('{email}', () => email)}\n\n${link}\n\n${t.n}\n\n${L.foot}\nflyntro.com`;
  return { subject: t.s, html, text };
}
async function mailTables(env) {
  await env.DB.prepare('CREATE TABLE IF NOT EXISTS maillog (k TEXT NOT NULL, t INTEGER NOT NULL)').run();
  await env.DB.prepare('CREATE INDEX IF NOT EXISTS maillog_k ON maillog (k, t)').run();
}
/** the limit [key, max, window ms] that is reached (nothing is counted then), or '': the try is counted for all of them but the daily one,
    which counts only the emails that really go out (before, requests for unknown addresses could use up the day of everybody) */
async function mailLimit(env, lim) {
  const now = Date.now();
  for (const [k, max, win] of lim) { const r = await env.DB.prepare('SELECT COUNT(*) AS n FROM maillog WHERE k = ?1 AND t > ?2').bind(k, now - win).first(); if ((r && r.n) >= max) return k; }
  await env.DB.batch(lim.filter(([k]) => k !== 'all').map(([k]) => mailCount(env, k)));
  return '';
}
const mailCount = (env, k) => env.DB.prepare('INSERT INTO maillog (k, t) VALUES (?1, ?2)').bind(k, Date.now());
/** the connection a request comes from: an IPv4 address, or the network part (/64) of an IPv6 one (a single home has billions of addresses) */
function netOf(ip) {
  if (!ip.includes(':')) return ip;
  const [a, b] = ip.split('::').map(x => x ? x.split(':') : []), g = b ? [...a, ...Array(Math.max(0, 8 - a.length - b.length)).fill('0'), ...b] : a;
  return g.slice(0, 4).map(x => (parseInt(x, 16) || 0).toString(16)).join(':');
}
/** the one-time link from Firebase (it sends nothing itself), as a link to https://flyntro.com/auth; '' for an unknown email */
async function oobLink(env, type, email, lang) {
  const r = await fetch(`https://identitytoolkit.googleapis.com/v1/projects/${PROJECT}/accounts:sendOobCode`, { method: 'POST',
    headers: { authorization: 'Bearer ' + await fcmAccess(env, 'https://www.googleapis.com/auth/identitytoolkit'), 'content-type': 'application/json' },
    body: JSON.stringify({ requestType: type, email, returnOobLink: true }) });
  const j = await r.json().catch(() => ({}));
  if (!r.ok) { if (/EMAIL_NOT_FOUND|USER_NOT_FOUND|USER_DISABLED/.test(JSON.stringify(j))) return ''; throw new Error('oob ' + r.status); }
  const code = new URL(j.oobLink).searchParams.get('oobCode'); if (!code) throw new Error('oob code');
  return `https://flyntro.com/auth?mode=${type === 'PASSWORD_RESET' ? 'resetPassword' : 'verifyEmail'}&oobCode=${encodeURIComponent(code)}&lang=${lang}`;
}
async function mailRoute(req, env) {
  if (req.method !== 'POST') return json(req, 405, { error: 'POST only' });
  const b = await readJson(req);
  const kind = b && b.k === 'verify' ? 'verify' : b && b.k === 'reset' ? 'reset' : '';
  const lang = b && typeof b.lang === 'string' && Object.hasOwn(MAIL_TX, b.lang) ? b.lang : 'en';   // exact app codes (zh-Hans, pt-BR, sr-Latn…)
  if (!kind) return json(req, 400, { error: 'bad request' });
  if (!env.RESEND_KEY || !env.FCM_SA) return json(req, 503, { fallback: true });
  await mailTables(env);
  const ip = 'i:' + await sha(netOf(req.headers.get('cf-connecting-ip') || '?'));   // (only fingerprints of addresses are kept, for 2 days)
  let email, lim;
  if (kind === 'reset') {
    email = String(b.email || '').trim().toLowerCase();
    if (email.length > 254 || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return json(req, 400, { error: 'bad email' });
    lim = [['e:' + await sha(email), 3, 3600000], [ip, 10, 3600000], ['all', MAIL_DAY, 86400000]];
  } else {
    const x = await idClaims(req); if (!x) return json(req, 401, { error: 'sign in first' });
    email = String(x.c.email || '').toLowerCase();
    if (!email || TEMP.test(email)) return json(req, 400, { error: 'bad email' });
    if (x.c.email_verified === true) return json(req, 200, { ok: true, already: true });
    lim = [['u:' + x.c.sub, 5, 3600000], [ip, 10, 3600000], ['all', MAIL_DAY, 86400000]];
  }
  const hit = await mailLimit(env, lim);
  if (hit === 'all') return json(req, 503, { fallback: true });
  if (hit) return json(req, 429, { error: 'too many' });
  try {
    const link = await oobLink(env, kind === 'reset' ? 'PASSWORD_RESET' : 'VERIFY_EMAIL', email, lang);
    if (!link) { await new Promise(r => setTimeout(r, 250 + Math.random() * 450)); return json(req, 200, { ok: true }); }   // (no such account: the same answer, and about as late as when an email is sent)
    const m = mailBody(kind, lang, email, link);
    await mailCount(env, 'all').run();
    const r = await fetch('https://api.resend.com/emails', { method: 'POST', headers: { authorization: 'Bearer ' + env.RESEND_KEY, 'content-type': 'application/json' },
      body: JSON.stringify({ from: MAIL_FROM, to: [email], subject: m.subject, html: m.html, text: m.text, tags: [{ name: 'kind', value: kind }] }) });
    if (!r.ok) return json(req, 503, { fallback: true });
    return json(req, 200, { ok: true });
  } catch (e) { return json(req, 503, { fallback: true }); }
}

async function route(req, env, ctx) {
    if (req.method === 'OPTIONS') return new Response(null, { status: 204, headers: cors(req) });
    const url = new URL(req.url), seg = url.pathname.split('/').filter(Boolean);
    if (seg[0] !== 'v1') return json(req, 404, { error: 'not found' });
    if (seg[1] === 'mail' && seg.length === 2) return mailRoute(req, env);   // (before the sign-in check: "forgot password" has no sign-in)
    // Delete account (DELETE /v1/me) is open to everyone with a real sign-in, also when the email was never confirmed: their photos must go too
    const bye = req.method === 'DELETE' && seg[1] === 'me' && seg.length === 2, x = bye && await idClaims(req);
    const u = bye ? x && { uid: x.c.sub } : await user(req), token = (req.headers.get('authorization') || '').slice(7), me = u && u.uid;
    if (!me) return json(req, 401, { error: 'sign in to Flyntro to see photos' });

    if (seg[1] === 'admin' && (seg.length === 3 || seg.length === 4)) {
      if (me !== ADMIN) return json(req, 403, { error: 'administrator only' });
      const uid = seg[2]; if (!isUid(uid)) return json(req, 400, { error: 'bad user' });
      if (req.method === 'GET' && seg[3] === 'mail') {
        if (!env.FCM_SA) return json(req, 503, { error: 'no service account' });
        const l = await fetch(`https://identitytoolkit.googleapis.com/v1/projects/${PROJECT}/accounts:lookup`, { method: 'POST',
          headers: { authorization: 'Bearer ' + await fcmAccess(env, 'https://www.googleapis.com/auth/identitytoolkit'), 'content-type': 'application/json' }, body: JSON.stringify({ localId: [uid] }) });
        if (!l.ok) return json(req, 502, { error: 'accounts ' + l.status });
        const a = ((await l.json()).users || [])[0];
        return json(req, 200, { email: (a && a.email) || '', ok: !!(a && a.emailVerified), off: !!(a && a.disabled) });
      }
      const rows = (await env.DB.prepare('SELECT slot, ver, hidden, size FROM photos WHERE uid = ?1 ORDER BY slot').bind(uid).all()).results;
      const purge = () => ctx.waitUntil(Promise.all(rows.map(r => caches.default.delete(cacheKey(uid, r.slot, r.ver)))));
      if (req.method === 'GET' && seg.length === 3) return json(req, 200, { photos: rows });
      if (req.method === 'PUT' && seg.length === 4 && (seg[3] === 'hide' || seg[3] === 'show')) {
        await env.DB.prepare('UPDATE photos SET hidden = ?2 WHERE uid = ?1').bind(uid, seg[3] === 'hide' ? 1 : 0).run(); purge();
        return json(req, 200, { ok: true, n: rows.length });
      }
      if (req.method === 'DELETE' && seg.length === 3) {
        await verifTable(env);
        await env.DB.batch([env.DB.prepare('DELETE FROM photos WHERE uid = ?1').bind(uid), env.DB.prepare('DELETE FROM snaps WHERE from_uid = ?1').bind(uid), env.DB.prepare('DELETE FROM verif WHERE uid = ?1').bind(uid)]); purge();
        return json(req, 200, { ok: true, n: rows.length });
      }
      return json(req, 404, { error: 'not found' });
    }
    if (req.method === 'GET' && seg[1] === 'p' && seg.length === 4) {
      const uid = seg[2], slot = +seg[3], v = url.searchParams.get('v') || '', all = url.searchParams.get('all') === '1' && me === ADMIN;
      if (!isSlot(seg[3]) || !isUid(uid)) return json(req, 400, { error: 'bad photo' });
      const meta = await env.DB.prepare('SELECT ver, hidden FROM photos WHERE uid = ?1 AND slot = ?2').bind(uid, slot).first();   // (small: no image data; a hidden photo is never served, not even from the cache)
      if (!meta || (meta.hidden && !all)) return json(req, 404, { error: 'no photo' });
      const cache = caches.default;
      if (v && !meta.hidden && String(meta.ver) === v) { const hit = await cache.match(cacheKey(uid, slot, v)); if (hit) { const r = new Response(hit.body, hit); r.headers.set('cache-control', 'private, max-age=31536000, immutable'); for (const [a, b] of Object.entries(cors(req))) r.headers.set(a, b); return r; } }
      const row = await env.DB.prepare('SELECT ver, type, data FROM photos WHERE uid = ?1 AND slot = ?2').bind(uid, slot).first();
      if (!row) return json(req, 404, { error: 'no photo' });
      const exact = v && String(row.ver) === v && !meta.hidden;
      const body = new Uint8Array(row.data);
      const hdr = { 'content-type': row.type, 'cache-control': exact ? 'private, max-age=31536000, immutable' : all ? 'no-store' : 'private, max-age=60', 'x-photo-ver': String(row.ver), 'access-control-expose-headers': 'x-photo-ver' };
      if (exact) ctx.waitUntil(cache.put(cacheKey(uid, slot, row.ver), new Response(body, { headers: { ...hdr, 'cache-control': 'public, max-age=86400' } })));
      return new Response(body, { headers: { ...hdr, ...cors(req) } });
    }
    if (req.method === 'POST' && seg[1] === 'p' && seg[2] === 'order' && seg.length === 3) {   // press and hold a photo to move it (owner, 2026-12-12)
      const b = await readJson(req), o = b && b.order;
      if (!Array.isArray(o) || o.length !== SLOTS || o.map(Number).sort().join() !== '0,1,2,3') return json(req, 400, { error: 'bad order' });
      const no = await closed(req, token, me); if (no) return no;
      const rows = (await env.DB.prepare('SELECT slot, ver FROM photos WHERE uid = ?1').bind(me).all()).results;
      await env.DB.batch([env.DB.prepare('UPDATE photos SET slot = slot + 100 WHERE uid = ?1').bind(me),
        ...o.map((old, nw) => env.DB.prepare('UPDATE photos SET slot = ?2 WHERE uid = ?1 AND slot = ?3').bind(me, nw, +old + 100))]);
      ctx.waitUntil(Promise.all(rows.map(r => caches.default.delete(cacheKey(me, r.slot, r.ver)))));
      const pics = [0, 0, 0, 0]; for (const r of rows) pics[o.map(Number).indexOf(r.slot)] = r.ver;
      return json(req, 200, { pics });
    }
    if (req.method === 'PUT' && seg[1] === 'p' && seg.length === 3) {
      const slot = +seg[2]; if (!isSlot(seg[2])) return json(req, 400, { error: 'bad slot' });
      const no = await closed(req, token, me); if (no) return no;
      const day = new Date().toISOString().slice(0, 10);
      const used = await env.DB.prepare('SELECT n FROM ups WHERE uid = ?1 AND day = ?2').bind(me, day).first();
      if (used && used.n >= PER_DAY) return json(req, 429, { error: 'Too many photo uploads today. Try again tomorrow.' });
      const ph = await readPhoto(req); if (ph.no) return ph.no;
      const old = await env.DB.prepare('SELECT ver FROM photos WHERE uid = ?1 AND slot = ?2').bind(me, slot).first();
      const ver = Date.now();
      await verifTable(env);
      await env.DB.batch([
        env.DB.prepare('UPDATE verif SET status = \'re\', at = ?2 WHERE uid = ?1 AND status = \'ok\'').bind(me, ver),   // a verified person changed a photo: look again
        env.DB.prepare('INSERT OR REPLACE INTO photos (uid, slot, ver, type, size, hidden, data) VALUES (?1, ?2, ?3, ?4, ?5, 0, ?6)').bind(me, slot, ver, ph.type, ph.buf.length, ph.buf),
        env.DB.prepare('INSERT INTO ups (uid, day, n) VALUES (?1, ?2, 1) ON CONFLICT (uid, day) DO UPDATE SET n = n + 1').bind(me, day)
      ]);
      if (old) ctx.waitUntil(caches.default.delete(cacheKey(me, slot, old.ver)));
      return json(req, 200, { ver });
    }
    if (seg[1] === 's' && seg.length === 3) {
      if (req.method === 'PUT') {
        const to = seg[2], secs = +url.searchParams.get('secs');
        if (!isUid(to) || to === me || !SNAP_SECS.includes(secs)) return json(req, 400, { error: 'bad photo' });
        const day = 's' + new Date().toISOString().slice(0, 10);
        const used = await env.DB.prepare('SELECT n FROM ups WHERE uid = ?1 AND day = ?2').bind(me, day).first();
        if (used && used.n >= SNAP_PER_DAY) return json(req, 429, { error: 'Too many photos today. Try again tomorrow.' });
        const no = await closed(req, token, me); if (no) return no;
        const c = await chatCounts(req, token, me, to);
        if (!c) return json(req, 403, { error: 'You can only send photos in your chats' });
        if (c.mine < SNAP_NEED || c.theirs < SNAP_NEED) return json(req, 403, { error: `Photos unlock after ${SNAP_NEED} messages from each of you` });
        const ph = await readPhoto(req); if (ph.no) return ph.no;
        const id = crypto.randomUUID().replace(/-/g, '');
        await env.DB.batch([
          env.DB.prepare('INSERT INTO snaps (id, from_uid, to_uid, secs, type, created, data) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)').bind(id, me, to, secs, ph.type, Date.now(), ph.buf),
          env.DB.prepare('INSERT INTO ups (uid, day, n) VALUES (?1, ?2, 1) ON CONFLICT (uid, day) DO UPDATE SET n = n + 1').bind(me, day)
        ]);
        ctx.waitUntil(cleanSnaps(env));
        return json(req, 200, { id, secs });
      }
      const id = seg[2]; if (!/^[0-9a-f]{32}$/.test(id)) return json(req, 400, { error: 'bad photo' });
      if (req.method === 'GET') {
        // view once: reading it and taking it off the server is one step (two requests at the same moment cannot both get it)
        const row = (await env.DB.prepare('DELETE FROM snaps WHERE id = ?1 AND to_uid = ?2 RETURNING secs, type, created, data').bind(id, me).all()).results[0];
        if (!row) return json(req, 404, { error: 'This photo was already opened or has expired' });
        if (row.created < Date.now() - SNAP_TTL) return json(req, 404, { error: 'This photo has expired' });
        return new Response(new Uint8Array(row.data), { headers: { 'content-type': row.type, 'cache-control': 'no-store', 'x-snap-secs': String(row.secs), 'access-control-expose-headers': 'x-snap-secs', ...cors(req) } });
      }
      if (req.method === 'DELETE') {
        await env.DB.prepare('DELETE FROM snaps WHERE id = ?1 AND (from_uid = ?2 OR to_uid = ?2)').bind(id, me).run();
        return json(req, 200, { ok: true });
      }
    }
    if (seg[1] === 'v' && seg.length === 2) return verifRoute(req, env, me, u.verified, token);
    if (seg[1] === 'vadm' && seg.length >= 2 && seg.length <= 4) { if (me !== ADMIN) return json(req, 403, { error: 'administrator only' }); return verifAdmin(req, env, seg); }
    if (seg[1] === 'push') return pushRoute(req, env, ctx, me, token, seg);
    if (req.method === 'POST' && seg[1] === 'n' && seg.length === 3) return notify(req, env, ctx, me, token, seg[2]);
    if (req.method === 'DELETE' && ((seg[1] === 'p' && seg.length === 3) || (seg[1] === 'me' && seg.length === 2))) {
      const all = seg[1] === 'me', slot = +seg[2];
      if (!all && !isSlot(seg[2])) return json(req, 400, { error: 'bad slot' });
      const rows = (await (all ? env.DB.prepare('SELECT slot, ver FROM photos WHERE uid = ?1').bind(me) : env.DB.prepare('SELECT slot, ver FROM photos WHERE uid = ?1 AND slot = ?2').bind(me, slot)).all()).results;
      await (all ? env.DB.prepare('DELETE FROM photos WHERE uid = ?1').bind(me) : env.DB.prepare('DELETE FROM photos WHERE uid = ?1 AND slot = ?2').bind(me, slot)).run();
      if (!all && rows.length) { await verifTable(env); await env.DB.prepare('UPDATE verif SET status = \'re\', at = ?2 WHERE uid = ?1 AND status = \'ok\'').bind(me, Date.now()).run(); }   // a verified person removed a photo: look again
      if (all) { await pushTables(env); await verifTable(env); await env.DB.batch(['DELETE FROM snaps WHERE from_uid = ?1 OR to_uid = ?1', 'DELETE FROM pushsub WHERE uid = ?1', 'DELETE FROM pushpref WHERE uid = ?1', 'DELETE FROM verif WHERE uid = ?1'].map(q => env.DB.prepare(q).bind(me))); }
      ctx.waitUntil(Promise.all(rows.map(r => caches.default.delete(cacheKey(me, r.slot, r.ver)))));
      return json(req, 200, { ok: true });
    }
    return json(req, 404, { error: 'not found' });
}
export default {
  async fetch(req, env, ctx) {
    try { return await route(req, env, ctx); }
    catch (e) { console.error(req.method, new URL(req.url).pathname.split('/').slice(1, 3).join('/'), e && e.message); return json(req, 500, {}); }   // (an answer the app understands, instead of a broken connection)
  },
  // hourly (cron trigger): chat photos that were never opened, poses never used, and old counters
  async scheduled(ev, env, ctx) {
    const ago = d => Date.now() - d * 86400000, del = (sql, x) => env.DB.prepare(sql).bind(x).run();
    for (const job of [
      () => cleanSnaps(env),
      async () => { await pushTables(env); await del('DELETE FROM pushlog WHERE at < ?1', ago(2)); },
      async () => { await mailTables(env); await del('DELETE FROM maillog WHERE t < ?1', ago(2)); },
      async () => { await verifTable(env); await del('DELETE FROM verif WHERE status = \'pose\' AND posed < ?1', ago(1)); },
      () => del('DELETE FROM ups WHERE substr(day, -10) < ?1', new Date(ago(3)).toISOString().slice(0, 10))   // (every kind: photos "2026-…", chat photos "s2026-…", pushes "n2026-…", poses "v2026-…")
    ]) try { await job(); } catch (e) { console.error('cron', e && e.message); }
  }
};
