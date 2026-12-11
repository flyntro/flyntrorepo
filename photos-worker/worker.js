// Flyntro photos: up to 4 profile photos per user, stored in Cloudflare D1, served on https://photos.flyntro.com
// Only signed-in Flyntro users with a confirmed (non-throwaway) email can see or upload photos: every request carries a Firebase ID token.
// Deployed through the Cloudflare API (see README.md in this folder). Binding: DB = D1 database "flyntro-photos".
//   GET    /v1/p/{uid}/{slot}?v={ver}   one photo (image/webp or image/jpeg)
//   PUT    /v1/p/{slot}                 upload my photo in slot 0-3 (body = the image, max 400 KB) -> {ver}
//   DELETE /v1/p/{slot}                 remove my photo in that slot
//   DELETE /v1/me                       remove all my photos and chat photos (account deletion)
//   PUT    /v1/s/{toUid}?secs=N         a chat photo for one person (view once, shown N seconds). Allowed only after 5 messages from each
//                                       person in that chat (checked by reading the chat document from Firestore with the sender's own token) -> {id}
//   GET    /v1/s/{id}                   only the receiver; the photo is DELETED from the server in the same request (view once)
//   DELETE /v1/s/{id}                   sender or receiver removes a chat photo that was not opened yet
// Chat photos that are never opened are deleted after 7 days (cron trigger, hourly).
// Moderation: the administrator (ADMIN, the same uid as in firestore.rules) uses the Admin page of the app:
//   GET    /v1/admin/{uid}              that person's photos, also hidden ones -> {photos: [{slot, ver, hidden, size}]}
//   GET    /v1/p/{uid}/{slot}?all=1     a photo even when it is hidden (administrator only)
//   PUT    /v1/admin/{uid}/hide|show    hide or show again all photos of that person
//   DELETE /v1/admin/{uid}              delete all photos and chat photos of that person
// People whose account is closed or paused (Firestore mod/{uid}, read with their own token) cannot upload.
// Or by hand (Cloudflare dashboard -> D1 -> flyntro-photos -> Console): UPDATE photos SET hidden = 1 WHERE uid = '<uid>';
const ADMIN = 'YfAjaQigwqR7ME1eQBSKUQdfmGQ2';
const PROJECT = 'flyntro', SLOTS = 4, MAX = 400 * 1024, PER_DAY = 40;
const SNAP_SECS = [3, 5, 10, 15, 30], SNAP_NEED = 5, SNAP_TTL = 7 * 86400000, SNAP_PER_DAY = 60;
const TEMP = new RegExp('^.*@([a-z0-9-]+[.])*(mailinator[.]com|guerrillamail[.]com|guerrillamail[.]net|guerrillamail[.]org|guerrillamailblock[.]com|sharklasers[.]com|grr[.]la|10minutemail[.]com|10minutemail[.]net|temp-mail[.]org|temp-mail[.]io|tempmail[.]com|tempmail[.]net|tempmail[.]dev|tempmailo[.]com|tmpmail[.]org|tmpmail[.]net|throwawaymail[.]com|yopmail[.]com|yopmail[.]net|yopmail[.]fr|getnada[.]com|nada[.]email|trashmail[.]com|trashmail[.]de|dispostable[.]com|maildrop[.]cc|mailnesia[.]com|mohmal[.]com|emailondeck[.]com|fakeinbox[.]com|tempail[.]com|mintemail[.]com|mailcatch[.]com|spamgourmet[.]com|1secmail[.]com|1secmail[.]org|1secmail[.]net|minuteinbox[.]com|burnermail[.]io|moakt[.]com|tempr[.]email|discard[.]email|mail[.]tm|inboxkitten[.]com|emailfake[.]com|crazymailing[.]com|mytemp[.]email|dropmail[.]me|tempinbox[.]com|spambox[.]us|getairmail[.]com|mailpoof[.]com|tempmailaddress[.]com|fakemail[.]net|emailtemporanea[.]com|luxusmail[.]org|internxt[.]com|byom[.]de|mail7[.]io|33mail[.]com|anonaddy[.]me|mailsac[.]com)$');
const ORIGIN = /^(https:\/\/(www\.)?flyntro\.com|http:\/\/(localhost|127\.0\.0\.1)(:\d+)?)$/;
const JWK_URL = 'https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com';
let keys = null, keysUntil = 0;

function cors(req) {
  const o = req.headers.get('origin') || '';
  return ORIGIN.test(o) ? { 'access-control-allow-origin': o, 'access-control-allow-methods': 'GET, PUT, DELETE, OPTIONS', 'access-control-allow-headers': 'authorization, content-type, x-firebase-appcheck', 'access-control-max-age': '86400', vary: 'origin' } : {};
}
/** true when the request says its body is bigger than a photo may be (checked before the body is read) */
const tooBig = req => +(req.headers.get('content-length') || 0) > MAX;
const json = (req, status, obj) => new Response(JSON.stringify(obj), { status, headers: { 'content-type': 'application/json', 'cache-control': 'no-store', ...cors(req) } });
const b64u = s => Uint8Array.from(atob(s.replace(/-/g, '+').replace(/_/g, '/') + '==='.slice((s.length + 3) % 4)), c => c.charCodeAt(0));

async function googleKeys() {
  if (keys && Date.now() < keysUntil) return keys;
  const r = await fetch(JWK_URL, { cf: { cacheTtl: 3600 } });
  const j = await r.json(); const m = /max-age=(\d+)/.exec(r.headers.get('cache-control') || '');
  const nk = {}; for (const k of j.keys) nk[k.kid] = await crypto.subtle.importKey('jwk', k, { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' }, false, ['verify']);
  keys = nk; keysUntil = Date.now() + Math.min(6 * 3600, m ? +m[1] : 3600) * 1000; return nk;   // (filled first, then swapped in: a request running at the same time never sees half a key list)
}
/** the Firebase user of this request, or null */
async function user(req) {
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
    if (c.email_verified !== true || TEMP.test(String(c.email || '').toLowerCase())) return null;   // same rule as the database: confirmed, real email
    return c.sub;
  } catch (e) { return null; }
}
function imageType(b) {
  if (b.length > 12 && b[0] === 0x52 && b[1] === 0x49 && b[2] === 0x46 && b[3] === 0x46 && b[8] === 0x57 && b[9] === 0x45 && b[10] === 0x42 && b[11] === 0x50) return 'image/webp';
  if (b.length > 3 && b[0] === 0xff && b[1] === 0xd8 && b[2] === 0xff) return 'image/jpeg';
  return null;
}
/** how many messages each of the two people wrote in their chat (null = no such chat, or I am not in it). Read with MY token, so the database rules decide. */
async function chatCounts(req, token, me, other) {
  const id = [me, other].sort().join('_');
  const h = { authorization: 'Bearer ' + token }; const ac = req.headers.get('x-firebase-appcheck'); if (ac) h['x-firebase-appcheck'] = ac;
  const r = await fetch(`https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/(default)/documents/chats/${id}?mask.fieldPaths=members&mask.fieldPaths=r`, { headers: h });
  if (!r.ok) return null;
  const f = (await r.json()).fields || {};
  const members = ((f.members && f.members.arrayValue && f.members.arrayValue.values) || []).map(v => v.stringValue);
  if (!members.includes(me) || !members.includes(other)) return null;
  const rm = (f.r && f.r.mapValue && f.r.mapValue.fields) || {};
  const n = u => ((rm[u] && rm[u].arrayValue && rm[u].arrayValue.values) || []).length;
  return { mine: n(me), theirs: n(other) };
}
/** true when the administrator closed or paused this account (mod/{uid} in Firestore, read with the person's own token) */
async function banned(req, token, me) {
  const h = { authorization: 'Bearer ' + token }; const ac = req.headers.get('x-firebase-appcheck'); if (ac) h['x-firebase-appcheck'] = ac;
  try {
    const r = await fetch(`https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/(default)/documents/mod/${me}?mask.fieldPaths=ban&mask.fieldPaths=until`, { headers: h });
    if (r.status === 404 || !r.ok) return false;
    const f = (await r.json()).fields || {};
    if (!(f.ban && f.ban.booleanValue === true)) return false;
    return !(f.until && f.until.timestampValue && Date.parse(f.until.timestampValue) < Date.now());
  } catch (e) { return false; }
}
const cleanSnaps = env => env.DB.prepare('DELETE FROM snaps WHERE created < ?1').bind(Date.now() - SNAP_TTL).run();
const cacheKey = (uid, slot, ver) => new Request(`https://photos.flyntro.com/_c/${encodeURIComponent(uid)}/${slot}/${ver}`);

export default {
  async fetch(req, env, ctx) {
    if (req.method === 'OPTIONS') return new Response(null, { status: 204, headers: cors(req) });
    const url = new URL(req.url), seg = url.pathname.split('/').filter(Boolean);
    if (seg[0] !== 'v1') return json(req, 404, { error: 'not found' });
    const me = await user(req), token = (req.headers.get('authorization') || '').slice(7);
    if (!me) return json(req, 401, { error: 'sign in to Flyntro to see photos' });

    if (seg[1] === 'admin' && (seg.length === 3 || seg.length === 4)) {
      if (me !== ADMIN) return json(req, 403, { error: 'administrator only' });
      const uid = seg[2]; if (!uid || uid.length > 128) return json(req, 400, { error: 'bad user' });
      const rows = (await env.DB.prepare('SELECT slot, ver, hidden, size FROM photos WHERE uid = ?1 ORDER BY slot').bind(uid).all()).results;
      const purge = () => ctx.waitUntil(Promise.all(rows.map(r => caches.default.delete(cacheKey(uid, r.slot, r.ver)))));
      if (req.method === 'GET' && seg.length === 3) return json(req, 200, { photos: rows });
      if (req.method === 'PUT' && seg.length === 4 && (seg[3] === 'hide' || seg[3] === 'show')) {
        await env.DB.prepare('UPDATE photos SET hidden = ?2 WHERE uid = ?1').bind(uid, seg[3] === 'hide' ? 1 : 0).run(); purge();
        return json(req, 200, { ok: true, n: rows.length });
      }
      if (req.method === 'DELETE' && seg.length === 3) {
        await env.DB.batch([env.DB.prepare('DELETE FROM photos WHERE uid = ?1').bind(uid), env.DB.prepare('DELETE FROM snaps WHERE from_uid = ?1').bind(uid)]); purge();
        return json(req, 200, { ok: true, n: rows.length });
      }
      return json(req, 404, { error: 'not found' });
    }
    if (req.method === 'GET' && seg[1] === 'p' && seg.length === 4) {
      const uid = seg[2], slot = +seg[3], v = url.searchParams.get('v') || '', all = url.searchParams.get('all') === '1' && me === ADMIN;
      if (!(slot >= 0 && slot < SLOTS) || !uid || uid.length > 128) return json(req, 400, { error: 'bad photo' });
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
    if (req.method === 'PUT' && seg[1] === 'p' && seg.length === 3) {
      const slot = +seg[2]; if (!(slot >= 0 && slot < SLOTS)) return json(req, 400, { error: 'bad slot' });
      if (await banned(req, token, me)) return json(req, 403, { error: 'Your account is closed' });
      const day = new Date().toISOString().slice(0, 10);
      const used = await env.DB.prepare('SELECT n FROM ups WHERE uid = ?1 AND day = ?2').bind(me, day).first();
      if (used && used.n >= PER_DAY) return json(req, 429, { error: 'Too many photo uploads today. Try again tomorrow.' });
      if (tooBig(req)) return json(req, 413, { error: 'Photo is too big' });
      const buf = new Uint8Array(await req.arrayBuffer());
      if (buf.length > MAX) return json(req, 413, { error: 'Photo is too big' });
      const type = imageType(buf); if (!type) return json(req, 415, { error: 'Only JPEG or WebP photos' });
      const old = await env.DB.prepare('SELECT ver FROM photos WHERE uid = ?1 AND slot = ?2').bind(me, slot).first();
      const ver = Date.now();
      await env.DB.batch([
        env.DB.prepare('INSERT OR REPLACE INTO photos (uid, slot, ver, type, size, hidden, data) VALUES (?1, ?2, ?3, ?4, ?5, 0, ?6)').bind(me, slot, ver, type, buf.length, buf),
        env.DB.prepare('INSERT INTO ups (uid, day, n) VALUES (?1, ?2, 1) ON CONFLICT (uid, day) DO UPDATE SET n = n + 1').bind(me, day),
        env.DB.prepare('DELETE FROM ups WHERE day < ?1').bind(new Date(Date.now() - 3 * 86400000).toISOString().slice(0, 10))
      ]);
      if (old) ctx.waitUntil(caches.default.delete(cacheKey(me, slot, old.ver)));
      return json(req, 200, { ver });
    }
    if (seg[1] === 's' && seg.length === 3) {
      if (req.method === 'PUT') {
        const to = seg[2], secs = +url.searchParams.get('secs');
        if (!to || to.length > 128 || to === me || !SNAP_SECS.includes(secs)) return json(req, 400, { error: 'bad photo' });
        const day = 's' + new Date().toISOString().slice(0, 10);
        const used = await env.DB.prepare('SELECT n FROM ups WHERE uid = ?1 AND day = ?2').bind(me, day).first();
        if (used && used.n >= SNAP_PER_DAY) return json(req, 429, { error: 'Too many photos today. Try again tomorrow.' });
        if (await banned(req, token, me)) return json(req, 403, { error: 'Your account is closed' });
        const c = await chatCounts(req, token, me, to);
        if (!c) return json(req, 403, { error: 'You can only send photos in your chats' });
        if (c.mine < SNAP_NEED || c.theirs < SNAP_NEED) return json(req, 403, { error: `Photos unlock after ${SNAP_NEED} messages from each of you` });
        if (tooBig(req)) return json(req, 413, { error: 'Photo is too big' });
        const buf = new Uint8Array(await req.arrayBuffer());
        if (buf.length > MAX) return json(req, 413, { error: 'Photo is too big' });
        const type = imageType(buf); if (!type) return json(req, 415, { error: 'Only JPEG or WebP photos' });
        const id = crypto.randomUUID().replace(/-/g, '');
        await env.DB.batch([
          env.DB.prepare('INSERT INTO snaps (id, from_uid, to_uid, secs, type, created, data) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)').bind(id, me, to, secs, type, Date.now(), buf),
          env.DB.prepare('INSERT INTO ups (uid, day, n) VALUES (?1, ?2, 1) ON CONFLICT (uid, day) DO UPDATE SET n = n + 1').bind(me, day)
        ]);
        ctx.waitUntil(cleanSnaps(env));
        return json(req, 200, { id, secs });
      }
      const id = seg[2]; if (!/^[0-9a-f]{32}$/.test(id)) return json(req, 400, { error: 'bad photo' });
      if (req.method === 'GET') {
        const row = await env.DB.prepare('SELECT to_uid, secs, type, created, data FROM snaps WHERE id = ?1').bind(id).first();
        if (!row || row.to_uid !== me) return json(req, 404, { error: 'This photo was already opened or has expired' });
        await env.DB.prepare('DELETE FROM snaps WHERE id = ?1').bind(id).run();   // view once: gone from the server now
        if (row.created < Date.now() - SNAP_TTL) return json(req, 404, { error: 'This photo has expired' });
        return new Response(new Uint8Array(row.data), { headers: { 'content-type': row.type, 'cache-control': 'no-store', 'x-snap-secs': String(row.secs), 'access-control-expose-headers': 'x-snap-secs', ...cors(req) } });
      }
      if (req.method === 'DELETE') {
        await env.DB.prepare('DELETE FROM snaps WHERE id = ?1 AND (from_uid = ?2 OR to_uid = ?2)').bind(id, me).run();
        return json(req, 200, { ok: true });
      }
    }
    if (req.method === 'DELETE' && ((seg[1] === 'p' && seg.length === 3) || (seg[1] === 'me' && seg.length === 2))) {
      const all = seg[1] === 'me', slot = +seg[2];
      if (!all && !(slot >= 0 && slot < SLOTS)) return json(req, 400, { error: 'bad slot' });
      const rows = (await (all ? env.DB.prepare('SELECT slot, ver FROM photos WHERE uid = ?1').bind(me) : env.DB.prepare('SELECT slot, ver FROM photos WHERE uid = ?1 AND slot = ?2').bind(me, slot)).all()).results;
      await (all ? env.DB.prepare('DELETE FROM photos WHERE uid = ?1').bind(me) : env.DB.prepare('DELETE FROM photos WHERE uid = ?1 AND slot = ?2').bind(me, slot)).run();
      if (all) await env.DB.prepare('DELETE FROM snaps WHERE from_uid = ?1 OR to_uid = ?1').bind(me).run();
      ctx.waitUntil(Promise.all(rows.map(r => caches.default.delete(cacheKey(me, r.slot, r.ver)))));
      return json(req, 200, { ok: true });
    }
    return json(req, 404, { error: 'not found' });
  },
  // hourly (cron trigger): chat photos that were never opened, and old upload counters
  async scheduled(ev, env, ctx) {
    await cleanSnaps(env);
    await env.DB.prepare('DELETE FROM ups WHERE day < ?1 OR (day LIKE ?2 AND day < ?3)').bind(new Date(Date.now() - 3 * 86400000).toISOString().slice(0, 10), 's%', 's' + new Date(Date.now() - 3 * 86400000).toISOString().slice(0, 10)).run();
  }
};
