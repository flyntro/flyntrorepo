// Local test of worker.js (Miniflare, fake Google keys, local D1). Run: cd photos-worker && npm i --no-save miniflare@3 && node test.mjs
import { Miniflare } from 'miniflare';
import { webcrypto as C } from 'node:crypto';
import fs from 'node:fs';
const kp = await C.subtle.generateKey({ name: 'RSASSA-PKCS1-v1_5', modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: 'SHA-256' }, true, ['sign', 'verify']);
const jwk = { ...(await C.subtle.exportKey('jwk', kp.publicKey)), kid: 'k1', alg: 'RS256', use: 'sig' };
const b64 = b => Buffer.from(b).toString('base64url');
async function tok(sub, extra = {}) {
  const now = Math.floor(Date.now() / 1000);
  const h = b64(JSON.stringify({ alg: 'RS256', kid: 'k1' })), p = b64(JSON.stringify({ aud: 'flyntro', iss: 'https://securetoken.google.com/flyntro', sub, iat: now, exp: now + 3600, email: sub + '@gmail.com', email_verified: true, ...extra }));
  return h + '.' + p + '.' + b64(await C.subtle.sign('RSASSA-PKCS1-v1_5', kp.privateKey, new TextEncoder().encode(h + '.' + p)));
}
// a fake Firebase service account (for Android pushes through FCM)
const saKp = await C.subtle.generateKey({ name: 'RSASSA-PKCS1-v1_5', modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: 'SHA-256' }, true, ['sign', 'verify']);
const saPem = '-----BEGIN PRIVATE KEY-----\n' + Buffer.from(await C.subtle.exportKey('pkcs8', saKp.privateKey)).toString('base64').replace(/(.{64})/g, '$1\n') + '\n-----END PRIVATE KEY-----\n';
const sent = [];   // what reached the fake push services
const mails = [], oobs = [];   // what reached the fake Resend / Identity Toolkit
const chatX = {};  // extra fields of the fake alice_bob chat document
const acSeen = [];
const mf = new Miniflare({ modules: true, script: fs.readFileSync(new URL('./worker.js', import.meta.url), 'utf8'), d1Databases: ['DB'], compatibilityDate: '2024-09-01',
  bindings: { RESEND_KEY: 're_test', FCM_SA: JSON.stringify({ client_email: 'push@flyntro.iam.gserviceaccount.com', private_key: saPem }) },
  outboundService: async req => {
    if (req.url === 'https://oauth2.googleapis.com/token') return new Response(JSON.stringify({ access_token: 'at-1', expires_in: 3600 }));
    if (req.url.includes('identitytoolkit.googleapis.com')) { const j = await req.json(); if (req.url.endsWith('accounts:lookup')) return new Response(JSON.stringify(j.localId[0] === 'alice' ? { users: [{ localId: 'alice', email: 'alice@gmail.com', emailVerified: true, passwordHash: 'x' }] } : { kind: 'x' })); oobs.push(j); return j.email === 'nobody@gmail.com' ? new Response('{"error":{"message":"EMAIL_NOT_FOUND"}}', { status: 400 }) : new Response(JSON.stringify({ email: j.email, oobLink: 'https://flyntro.firebaseapp.com/__/auth/action?mode=x&oobCode=CODE123&apiKey=k&lang=en' })); }
    if (req.url === 'https://api.resend.com/emails') { const j = await req.json(); mails.push({ ...j, auth: req.headers.get('authorization') }); return new Response('{"id":"m1"}'); }
    if (req.url.startsWith('https://fcm.googleapis.com/v1/')) { const j = await req.json(); sent.push({ fcm: j.message, auth: req.headers.get('authorization') }); return j.message.token === 'gone-token-000000000000000' ? new Response('{"error":{"status":"NOT_FOUND","details":[{"errorCode":"UNREGISTERED"}]}}', { status: 404 }) : new Response('{}'); }
    if (req.url.startsWith('https://fcm.googleapis.com/fcm/send/')) { sent.push({ web: req.url, body: new Uint8Array(await req.arrayBuffer()), auth: req.headers.get('authorization'), ce: req.headers.get('content-encoding') }); return new Response(null, { status: req.url.endsWith('/gone') ? 410 : 201 }); }
    if (req.url.includes('/documents/users/')) return new Response(JSON.stringify({ fields: { name: { stringValue: req.url.includes('/users/alice') ? 'Alice' : 'Bob' } } }));
    if (req.url.includes('firestore.googleapis.com')) acSeen.push(req.url.split('/documents/')[1].split('/')[0] + ':' + (req.headers.get('x-firebase-appcheck') || '-'));
    if (req.url.includes('/documents/grace/')) {   // fake first hours: gina started 10 minutes ago, olly 2 hours ago
      const who = req.url.split('/documents/grace/')[1].split('?')[0], ago = { gina: 600000, olly: 7200000 }[who];
      return ago ? new Response(JSON.stringify({ fields: { t: { timestampValue: new Date(Date.now() - ago).toISOString() } } })) : new Response('{}', { status: 404 });
    }
    if (req.url.includes('/documents/mod/')) {   // fake moderation documents: mallory is closed, paula's pause has ended
      const who = req.url.split('/documents/mod/')[1].split('?')[0];
      if (who === 'spoiler') return new Response('{"error":{"status":"UNAUTHENTICATED"}}', { status: 401 });
      if (who === 'mallory') return new Response(JSON.stringify({ fields: { ban: { booleanValue: true } } }));
      if (who === 'paula') return new Response(JSON.stringify({ fields: { ban: { booleanValue: true }, until: { timestampValue: '2020-01-01T00:00:00Z' } } }));
      return new Response('{}', { status: 404 });
    }
    if (req.url.includes('firestore.googleapis.com')) {   // fake chat documents: alice_bob has `chatN` messages from each
      if (!req.url.includes('/chats/alice_bob?')) return new Response('{}', { status: 404 });
      const msgs = n => ({ arrayValue: { values: Array.from({ length: n }, () => ({ mapValue: {} })) } });
      return new Response(JSON.stringify({ fields: { members: { arrayValue: { values: [{ stringValue: 'alice' }, { stringValue: 'bob' }] } }, r: { mapValue: { fields: { alice: msgs(chatN.alice), bob: msgs(chatN.bob) } } }, ...chatX } }));
    }
    return new Response(JSON.stringify({ keys: [jwk] }), { headers: { 'content-type': 'application/json', 'cache-control': 'max-age=100' } });
  } });
const chatN = { alice: 0, bob: 0 };
const db = await mf.getD1Database('DB');
await db.exec("CREATE TABLE photos (uid TEXT NOT NULL, slot INTEGER NOT NULL, ver INTEGER NOT NULL, type TEXT NOT NULL, size INTEGER NOT NULL, hidden INTEGER NOT NULL DEFAULT 0, data BLOB NOT NULL, PRIMARY KEY (uid, slot));");
await db.exec("CREATE TABLE snaps (id TEXT PRIMARY KEY, from_uid TEXT NOT NULL, to_uid TEXT NOT NULL, secs INTEGER NOT NULL, type TEXT NOT NULL, created INTEGER NOT NULL, data BLOB NOT NULL);");
await db.exec("CREATE TABLE ups (uid TEXT NOT NULL, day TEXT NOT NULL, n INTEGER NOT NULL, PRIMARY KEY (uid, day));");
let fails = 0; const ok = (c, m) => { console.log((c ? 'ok   ' : 'FAIL ') + m); if (!c) fails++; };
const U = 'https://photos.flyntro.com';
const A = await tok('alice'), B = await tok('bob');
// pictures as far as the server looks at them: a real header with the size, then nothing
const le = (n, k) => Array.from({ length: k }, (_, i) => n >> 8 * i & 255), as = t => [...t].map(c => c.charCodeAt(0));
const file = (n, head) => { const b = new Uint8Array(n); b.set(head); return b; };
const webpOf = (w, h, n = 5000) => file(n, [...as('RIFF'), ...le(n - 8, 4), ...as('WEBPVP8 '), ...le(n - 20, 4), 0x30, 1, 0, 0x9d, 1, 0x2a, ...le(w, 2), ...le(h, 2)]);
const webpL = (w, h) => file(200, [...as('RIFF'), ...le(192, 4), ...as('WEBPVP8L'), ...le(180, 4), 0x2f, ...le((w - 1) | (h - 1) << 14, 4)]);
const webpX = (w, h, flags = 0) => file(200, [...as('RIFF'), ...le(192, 4), ...as('WEBPVP8X'), ...le(10, 4), flags, 0, 0, 0, ...le(w - 1, 3), ...le(h - 1, 3)]);
const jpgOf = (w, h, n = 3000) => file(n, [0xff, 0xd8, 0xff, 0xe1, 0, 20, ...as('Exif'), 0, 0, 0xff, 0xc0, 0, 8, 0xff, 0xff, 0xff, 0xff, 0, 0, 0, 0, 0xff, 0xff, 0xc4, 0, 4, 1, 2, 0xff, 0xc2, 0, 17, 8, h >> 8, h & 255, w >> 8, w & 255, 3]);   // (with a small picture inside its EXIF part, like the photos of a phone)
const webp = webpOf(1080, 810);
let r = await mf.dispatchFetch(U + '/v1/p/0', { method: 'PUT', body: webp, headers: { authorization: 'Bearer ' + A, 'content-type': 'image/webp' } });
const ver = (await r.json()).ver; ok(r.status === 200 && ver > 0, 'alice uploads a photo');
r = await mf.dispatchFetch(U + `/v1/p/alice/0?v=${ver}`, { headers: { authorization: 'Bearer ' + B } });
const got = new Uint8Array(await r.arrayBuffer()); ok(r.status === 200 && got.length === 5000 && got[8] === 0x57 && r.headers.get('content-type') === 'image/webp', 'bob (signed in) sees it');
r = await mf.dispatchFetch(U + `/v1/p/alice/0?v=${ver}`); ok(r.status === 401, 'nobody without an account sees it');
r = await mf.dispatchFetch(U + `/v1/p/alice/0`, { headers: { authorization: 'Bearer ' + await tok('eve', { email_verified: false }) } }); ok(r.status === 401, 'unconfirmed email cannot see it');
r = await mf.dispatchFetch(U + `/v1/p/alice/0`, { headers: { authorization: 'Bearer ' + await tok('tmp', { email: 'x@mailinator.com' }) } }); ok(r.status === 401, 'throwaway email cannot see it');
r = await mf.dispatchFetch(U + `/v1/p/alice/0`, { headers: { authorization: 'Bearer ' + await tok('old', { exp: 1 }) } }); ok(r.status === 401, 'expired token refused');
r = await mf.dispatchFetch(U + `/v1/p/alice/0`, { headers: { authorization: 'Bearer ' + await tok('x', { aud: 'other' }) } }); ok(r.status === 401, 'token of another project refused');
const bad = A.split('.'); bad[1] = b64(JSON.stringify({ ...JSON.parse(Buffer.from(bad[1], 'base64url')), sub: 'bob' }));
r = await mf.dispatchFetch(U + '/v1/p/0', { method: 'PUT', body: webp, headers: { authorization: 'Bearer ' + bad.join('.') } }); ok(r.status === 401, 'forged token refused');
r = await mf.dispatchFetch(U + '/v1/p/4', { method: 'PUT', body: webp, headers: { authorization: 'Bearer ' + A } }); ok(r.status === 400, 'only slots 0-3 (max 4 photos)');
r = await mf.dispatchFetch(U + '/v1/p/1', { method: 'PUT', body: new Uint8Array(500 * 1024).fill(1), headers: { authorization: 'Bearer ' + A } }); ok(r.status === 413, 'too big refused');
r = await mf.dispatchFetch(U + '/v1/p/1', { method: 'PUT', body: new TextEncoder().encode('<svg>hello</svg> not an image at all'), headers: { authorization: 'Bearer ' + A } }); ok(r.status === 415, 'non-image refused');
const jpg = jpgOf(810, 1080);
const up1 = (body, slot = 1, who = A) => mf.dispatchFetch(U + '/v1/p/' + slot, { method: 'PUT', body, duplex: 'half', headers: { authorization: 'Bearer ' + who } });
for (const [what, b, want] of [['a small WebP that unpacks to a gigantic picture', webpOf(16000, 16000), 413], ['the same as JPEG', jpgOf(30000, 30000), 413], ['a WebP without a size', file(5000, [...as('RIFF'), 0, 0, 0, 0, ...as('WEBP')]), 415],
  ['a JPEG without a size', file(3000, [0xff, 0xd8, 0xff]), 415], ['a moving WebP', webpX(500, 500, 2), 415], ['a gigantic lossless WebP', webpL(9000, 100), 413], ['a gigantic WebP with extras', webpX(100, 9000), 413]]) { r = await up1(b); ok(r.status === want, 'refused: ' + what); }
r = await up1(webpL(1080, 700)); const s1 = r.status; r = await up1(webpX(700, 1080, 16)); ok(s1 === 200 && r.status === 200, 'lossless WebP and WebP with transparency are fine');
r = await up1(new ReadableStream({ pull(c) { c.enqueue(new Uint8Array(64 * 1024).fill(1)); this.n = (this.n || 0) + 1; if (this.n > 60) c.close(); } })); ok(r.status === 413, 'a body that does not say how long it is: stopped, refused');
for (const sl of ['1.5', '0.1', '01', '-0', '4', '1e0']) { r = await up1(jpg, sl); if (r.status !== 400) break; } ok(r.status === 400 && (await db.prepare("SELECT COUNT(*) AS n FROM photos WHERE uid = 'alice'").first()).n === 2, 'only whole slots 0-3 (never more than 4 photos)');
r = await mf.dispatchFetch(U + '/v1/p/1', { method: 'PUT', body: jpg, headers: { authorization: 'Bearer ' + A } }); ok(r.status === 200, 'jpeg accepted in slot 1');
r = await mf.dispatchFetch(U + '/v1/p/order', { method: 'POST', body: JSON.stringify({ order: [1, 0, 2, 3] }), headers: { authorization: 'Bearer ' + A, 'content-type': 'application/json' } });
{ const j = await r.json(); ok(r.status === 200 && j.pics[0] > 0 && j.pics[1] === ver, 'order: the jpeg moves to slot 0, the webp to slot 1'); }
r = await mf.dispatchFetch(U + `/v1/p/alice/1?v=${ver}`, { headers: { authorization: 'Bearer ' + B } }); ok(r.status === 200 && r.headers.get('content-type') === 'image/webp', 'moved photo served from its new slot');
r = await mf.dispatchFetch(U + '/v1/p/order', { method: 'POST', body: JSON.stringify({ order: [0, 0, 2, 3] }), headers: { authorization: 'Bearer ' + A } }); ok(r.status === 400, 'order must be a permutation');
r = await mf.dispatchFetch(U + '/v1/p/order', { method: 'POST', body: JSON.stringify({ order: [1, 0, 2, 3] }), headers: { authorization: 'Bearer ' + A } }); ok(r.status === 200, 'order back');
r = await mf.dispatchFetch(U + '/v1/p/1', { method: 'DELETE', headers: { authorization: 'Bearer ' + A } }); ok(r.status === 200, 'alice removes slot 1');
r = await mf.dispatchFetch(U + '/v1/p/alice/1', { headers: { authorization: 'Bearer ' + B } }); ok(r.status === 404, 'removed photo is gone');
await db.prepare("UPDATE photos SET hidden = 1 WHERE uid = 'alice'").run();
r = await mf.dispatchFetch(U + '/v1/p/alice/0', { headers: { authorization: 'Bearer ' + B } }); ok(r.status === 404, 'hidden (moderated) photo is not shown');
await db.prepare("UPDATE photos SET hidden = 0").run();
r = await mf.dispatchFetch(U + '/v1/me', { method: 'DELETE', headers: { authorization: 'Bearer ' + A } }); ok(r.status === 200, 'delete account removes all');
ok(!(await db.prepare("SELECT 1 FROM photos WHERE uid='alice'").first()), 'no alice photos left');
r = await mf.dispatchFetch(U + '/v1/p/0', { method: 'OPTIONS', headers: { origin: 'https://evil.example' } }); ok(!r.headers.get('access-control-allow-origin'), 'other websites get no CORS');
r = await mf.dispatchFetch(U + '/v1/p/0', { method: 'OPTIONS', headers: { origin: 'https://flyntro.com' } }); ok(r.headers.get('access-control-allow-origin') === 'https://flyntro.com', 'flyntro.com gets CORS');
for (let i = 0; i < 45; i++) r = await mf.dispatchFetch(U + '/v1/p/2', { method: 'PUT', body: jpg, headers: { authorization: 'Bearer ' + B } });
ok(r.status === 429, 'daily upload limit');
// chat photos (view once)
const snap = (who, to, secs, body = jpg) => mf.dispatchFetch(U + `/v1/s/${to}?secs=${secs}`, { method: 'PUT', body, headers: { authorization: 'Bearer ' + who } });
chatN.alice = 5; chatN.bob = 4;
r = await snap(A, 'bob', 5); ok(r.status === 403, 'chat photo locked before 5 messages each (5 + 4)');
chatN.bob = 5;
r = await snap(A, 'carol', 5); ok(r.status === 403, 'no chat photo to someone you have no chat with');
r = await snap(A, 'bob', 7); ok(r.status === 400, 'only 3/5/10/15/30 seconds');
r = await snap(A, 'bob', 10); const sid = (await r.json()).id; ok(r.status === 200 && /^[0-9a-f]{32}$/.test(sid), 'chat photo sent after 5 + 5 messages');
r = await mf.dispatchFetch(U + '/v1/s/' + sid); ok(r.status === 401, 'chat photo: nobody without an account');
r = await mf.dispatchFetch(U + '/v1/s/' + sid, { headers: { authorization: 'Bearer ' + A } }); ok(r.status === 404, 'the sender cannot open it');
r = await mf.dispatchFetch(U + '/v1/s/' + sid, { headers: { authorization: 'Bearer ' + B } }); ok(r.status === 200 && r.headers.get('x-snap-secs') === '10' && (await r.arrayBuffer()).byteLength === 3000, 'bob opens it once (10 s)');
ok(!(await db.prepare('SELECT 1 FROM snaps WHERE id = ?1').bind(sid).first()), 'deleted from the server when opened');
r = await mf.dispatchFetch(U + '/v1/s/' + sid, { headers: { authorization: 'Bearer ' + B } }); ok(r.status === 404, 'cannot be opened a second time');
r = await snap(A, 'bob', 5); const sidR = (await r.json()).id;
{ const rs = await Promise.all([0, 1, 2, 3].map(() => mf.dispatchFetch(U + '/v1/s/' + sidR, { headers: { authorization: 'Bearer ' + B } }))); ok(rs.filter(x => x.status === 200).length === 1, 'four requests at the same moment: only one gets the photo'); }
r = await snap(A, 'bob', 3); const sid2 = (await r.json()).id;
await db.prepare('UPDATE snaps SET created = 1 WHERE id = ?1').bind(sid2).run();
r = await mf.dispatchFetch(U + '/v1/s/' + sid2, { headers: { authorization: 'Bearer ' + B } }); ok(r.status === 404, 'unopened photo expires after 7 days');
r = await snap(B, 'alice', 3); const sid3 = (await r.json()).id;
r = await mf.dispatchFetch(U + '/v1/s/' + sid3, { method: 'DELETE', headers: { authorization: 'Bearer ' + B } }); ok(r.status === 200 && !(await db.prepare('SELECT 1 FROM snaps WHERE id = ?1').bind(sid3).first()), 'sender can take back an unopened photo');
await snap(B, 'alice', 3);
r = await mf.dispatchFetch(U + '/v1/me', { method: 'DELETE', headers: { authorization: 'Bearer ' + B } }); ok(!(await db.prepare("SELECT 1 FROM snaps WHERE from_uid = 'bob' OR to_uid = 'bob'").first()), 'delete account removes chat photos too');
// administrator (moderation)
const ADM = await tok('YfAjaQigwqR7ME1eQBSKUQdfmGQ2');
r = await mf.dispatchFetch(U + '/v1/p/0', { method: 'PUT', body: jpg, headers: { authorization: 'Bearer ' + A } }); const v2 = (await r.json()).ver;
await mf.dispatchFetch(U + `/v1/p/alice/0?v=${v2}`, { headers: { authorization: 'Bearer ' + B } });   // (now in the cache)
r = await mf.dispatchFetch(U + '/v1/admin/alice', { headers: { authorization: 'Bearer ' + B } }); ok(r.status === 403, 'only the administrator uses /admin');
r = await mf.dispatchFetch(U + '/v1/admin/alice', { headers: { authorization: 'Bearer ' + ADM } }); const lst = await r.json(); ok(r.status === 200 && lst.photos.length === 1 && lst.photos[0].slot === 0, 'administrator lists the photos of a person');
r = await mf.dispatchFetch(U + '/v1/admin/alice/mail', { headers: { authorization: 'Bearer ' + B } }); ok(r.status === 403, 'only the administrator reads an email');
r = await mf.dispatchFetch(U + '/v1/admin/alice/mail'); ok(r.status === 401, 'an email: nobody without an account');
r = await mf.dispatchFetch(U + '/v1/admin/alice/mail', { headers: { authorization: 'Bearer ' + ADM } }); ok(r.status === 200 && JSON.stringify(await r.json()) === '{"email":"alice@gmail.com","ok":true,"off":false}', 'administrator reads the email of an account, and nothing else');
r = await mf.dispatchFetch(U + '/v1/admin/gone/mail', { headers: { authorization: 'Bearer ' + ADM } }); ok(r.status === 200 && (await r.json()).email === '', 'an account that is gone has no email');
r = await mf.dispatchFetch(U + '/v1/admin/alice/hide', { method: 'PUT', headers: { authorization: 'Bearer ' + ADM } }); ok(r.status === 200, 'administrator hides them');
r = await mf.dispatchFetch(U + `/v1/p/alice/0?v=${v2}`, { headers: { authorization: 'Bearer ' + B } }); ok(r.status === 404, 'a hidden photo is not served, not even from the cache');
r = await mf.dispatchFetch(U + `/v1/p/alice/0?all=1`, { headers: { authorization: 'Bearer ' + B } }); ok(r.status === 404, 'all=1 does nothing for others');
r = await mf.dispatchFetch(U + `/v1/p/alice/0?all=1`, { headers: { authorization: 'Bearer ' + ADM } }); ok(r.status === 200, 'administrator still sees a hidden photo');
r = await mf.dispatchFetch(U + '/v1/admin/alice/show', { method: 'PUT', headers: { authorization: 'Bearer ' + ADM } });
r = await mf.dispatchFetch(U + `/v1/p/alice/0?v=${v2}`, { headers: { authorization: 'Bearer ' + B } }); ok(r.status === 200, 'shown again');
r = await mf.dispatchFetch(U + '/v1/admin/alice', { method: 'DELETE', headers: { authorization: 'Bearer ' + ADM } }); ok(r.status === 200 && !(await db.prepare("SELECT 1 FROM photos WHERE uid='alice'").first()), 'administrator deletes them');
r = await mf.dispatchFetch(U + '/v1/p/0', { method: 'PUT', body: jpg, headers: { authorization: 'Bearer ' + await tok('mallory') } }); ok(r.status === 403, 'a closed account cannot upload');
r = await mf.dispatchFetch(U + '/v1/p/0', { method: 'PUT', body: jpg, headers: { authorization: 'Bearer ' + await tok('paula') } }); ok(r.status === 200, 'an ended pause can upload again');
r = await mf.dispatchFetch(U + '/v1/p/0', { method: 'PUT', body: jpg, headers: { authorization: 'Bearer ' + await tok('spoiler') } }); ok(r.status === 401, 'the database refuses the token: no upload (a closed account cannot get around the check)');
r = await mf.dispatchFetch(U + '/v1/me', { method: 'DELETE', headers: { authorization: 'Bearer ' + await tok('mallory') } }); ok(r.status === 200, 'a closed account can still delete everything');
// push notifications
const P = (who, body) => mf.dispatchFetch(U + '/v1/push', { method: 'PUT', body: JSON.stringify(body), headers: { authorization: 'Bearer ' + who } });
const N = (who, to, id) => mf.dispatchFetch(U + '/v1/n/' + to, { method: 'POST', body: JSON.stringify({ id }), headers: { authorization: 'Bearer ' + who } });
r = await mf.dispatchFetch(U + '/v1/push/key'); ok(r.status === 401, 'push: nothing without an account');
r = await mf.dispatchFetch(U + '/v1/push/key', { headers: { authorization: 'Bearer ' + B } }); const vkey = (await r.json()).key; ok(r.status === 200 && b64(Buffer.from(vkey, 'base64url')).length > 80 && Buffer.from(vkey, 'base64url').length === 65, 'push: VAPID public key');
r = await mf.dispatchFetch(U + '/v1/push/key', { headers: { authorization: 'Bearer ' + A } }); ok((await r.json()).key === vkey, 'push: the same key every time');
const ua = await C.subtle.generateKey({ name: 'ECDH', namedCurve: 'P-256' }, true, ['deriveBits']), uaPub = new Uint8Array(await C.subtle.exportKey('raw', ua.publicKey)), uaAuth = C.getRandomValues(new Uint8Array(16));
const wsub = { endpoint: 'https://fcm.googleapis.com/fcm/send/bob-chrome', keys: { p256dh: b64(uaPub), auth: b64(uaAuth) } };
r = await P(B, { pv: false, kind: 'w', sub: { ...wsub, endpoint: 'https://evil.example/x' } }); ok(r.status === 400, 'push: only real push services');
r = await P(B, { pv: false, kind: 'w', sub: wsub }); ok(r.status === 200, 'push: bob subscribes (web)');
r = await P(B, { kind: 'a', token: 'bob-android-token-0000000000' }); ok(r.status === 200, 'push: bob subscribes (android)');
r = await P(B, { kind: 'a', token: 'gone-token-000000000000000' });
chatX.lastFrom = { stringValue: 'alice' }; chatX.lastId = { stringValue: 'm1' }; chatX.lastText = { stringValue: 'Hi Bob, how is Tirana?' };
r = await N(A, 'bob', 'm9'); ok(r.status === 403, 'push: only for my newest message');
r = await N(B, 'alice', 'm1'); ok(r.status === 403 || (await r.json()).n === 0, 'push: bob cannot send alice\'s message as his');
r = await N(A, 'carol', 'm1'); ok(r.status === 200 || r.status === 403, 'push: someone without devices costs nothing');
sent.length = 0;
r = await N(A, 'bob', 'm1'); let nj = await r.json(); ok(r.status === 200 && nj.n === 2, 'push: sent to bob\'s 2 devices');
async function openWeb(m) {   // decrypt like the browser does (RFC 8291)
  const b = m.body, salt = b.slice(0, 16), as = b.slice(21, 86), ct = b.slice(86);
  const hm = async (k, d) => new Uint8Array(await C.subtle.sign('HMAC', await C.subtle.importKey('raw', k, { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']), d));
  const ecdh = new Uint8Array(await C.subtle.deriveBits({ name: 'ECDH', public: await C.subtle.importKey('raw', as, { name: 'ECDH', namedCurve: 'P-256' }, false, []) }, ua.privateKey, 256));
  const ikm = await hm(await hm(uaAuth, ecdh), Buffer.concat([Buffer.from('WebPush: info\0'), uaPub, as, Buffer.from([1])]));
  const prk = await hm(salt, ikm), cek = (await hm(prk, Buffer.from('Content-Encoding: aes128gcm\0\x01'))).slice(0, 16), nonce = (await hm(prk, Buffer.from('Content-Encoding: nonce\0\x01'))).slice(0, 12);
  const pt = new Uint8Array(await C.subtle.decrypt({ name: 'AES-GCM', iv: nonce }, await C.subtle.importKey('raw', cek, 'AES-GCM', false, ['decrypt']), ct));
  return JSON.parse(Buffer.from(pt.slice(0, -1)).toString());
}
async function vapidOk(m) {
  const t = /t=([^,]+), k=(.+)$/.exec(m.auth), [h, p, s] = t[1].split('.');
  const k = await C.subtle.importKey('raw', Buffer.from(t[2], 'base64url'), { name: 'ECDSA', namedCurve: 'P-256' }, false, ['verify']);
  return t[2] === vkey && JSON.parse(Buffer.from(p, 'base64url')).aud === 'https://fcm.googleapis.com' && await C.subtle.verify({ name: 'ECDSA', hash: 'SHA-256' }, k, Buffer.from(s, 'base64url'), Buffer.from(h + '.' + p));
}
let w = sent.find(m => m.web), a = sent.find(m => m.fcm && m.fcm.token.startsWith('bob'));
ok(w && w.ce === 'aes128gcm' && await vapidOk(w), 'push: web push signed with the VAPID key');
let pl = await openWeb(w); ok(pl.n === 'Alice' && pl.f === 'alice' && pl.x === '', 'push (web): only "Alice sent you a message", no text by default');
ok(a && a.auth === 'Bearer at-1' && a.fcm.data.n === 'Alice' && a.fcm.data.x === '' && a.fcm.android.priority === 'HIGH', 'push (android): FCM, no text by default');
ok(!(await db.prepare("SELECT 1 FROM pushsub WHERE data = 'gone-token-000000000000000'").first()), 'push: a device that is gone is forgotten');
sent.length = 0; r = await N(A, 'bob', 'm1'); ok((await r.json()).n === 0 && !sent.length, 'push: the same message is never sent twice');
await P(B, { pv: true });
chatX.lastId = { stringValue: 'm2' }; sent.length = 0; await N(A, 'bob', 'm2');
ok((await openWeb(sent.find(m => m.web))).x === '', 'push: only bob turned on "Show message text": still no text');
await P(A, { pv: true });
chatX.lastId = { stringValue: 'm3' }; sent.length = 0; await N(A, 'bob', 'm3');
ok((await openWeb(sent.find(m => m.web))).x === 'Hi Bob, how is Tirana?' && sent.find(m => m.fcm).fcm.data.x === 'Hi Bob, how is Tirana?', 'push: both turned it on: the text is shown');
chatX.un = { mapValue: { fields: { by: { stringValue: 'bob' }, at: { timestampValue: '2026-12-01T00:00:00Z' } } } }; chatX.lastId = { stringValue: 'm4' }; sent.length = 0;
r = await N(A, 'bob', 'm4'); ok((await r.json()).n === 0 && !sent.length, 'push: nothing after one of them left the chat');
delete chatX.un;
await P(B, { kind: 'a', token: 'bob-android-token-0000000000', off: true });
chatX.lastId = { stringValue: 'm5' }; sent.length = 0; await N(A, 'bob', 'm5'); ok(sent.length === 1 && sent[0].web, 'push: a device that turned notifications off gets nothing');
await P(B, { kind: 'w', sub: { ...wsub, endpoint: 'https://fcm.googleapis.com/fcm/send/gone' } });
chatX.lastId = { stringValue: 'm6' }; await N(A, 'bob', 'm6'); ok(!(await db.prepare("SELECT 1 FROM pushsub WHERE data LIKE '%/gone%'").first()), 'push: an unsubscribed browser (410) is forgotten');
await mf.dispatchFetch(U + '/v1/me', { method: 'DELETE', headers: { authorization: 'Bearer ' + B } });
ok(!(await db.prepare("SELECT 1 FROM pushsub WHERE uid = 'bob'").first()) && !(await db.prepare("SELECT 1 FROM pushpref WHERE uid = 'bob'").first()), 'push: delete account removes the devices');
r = await mf.dispatchFetch(U + '/v1/n/bob', { method: 'OPTIONS', headers: { origin: 'https://flyntro.com', 'access-control-request-method': 'POST' } }); ok(/POST/.test(r.headers.get('access-control-allow-methods')), 'push: POST allowed by CORS');
// the first hour of a new account (email not confirmed yet)
await db.prepare("INSERT INTO photos (uid, slot, ver, type, size, hidden, data) VALUES ('carol', 0, 1, 'image/jpeg', 3, 0, x'ffd8ff')").run();
r = await mf.dispatchFetch(U + '/v1/p/carol/0', { headers: { authorization: 'Bearer ' + await tok('gina', { email_verified: false }), 'x-firebase-appcheck': 'ac-gina' } }); ok(acSeen.includes('grace:ac-gina'), 'the App Check token goes along to the database'); ok(r.status === 200, 'grace: inside the first hour an unconfirmed email works');
r = await mf.dispatchFetch(U + '/v1/p/carol/0', { headers: { authorization: 'Bearer ' + await tok('olly', { email_verified: false }) } }); ok(r.status === 401, 'grace: after the hour it is refused');
await db.prepare("INSERT INTO photos (uid, slot, ver, type, size, hidden, data) VALUES ('olly', 0, 5, 'image/webp', 3, 0, x'010203')").run();
r = await mf.dispatchFetch(U + '/v1/me', { method: 'DELETE', headers: { authorization: 'Bearer ' + await tok('olly', { email_verified: false }) } }); ok(r.status === 200 && !(await db.prepare("SELECT 1 FROM photos WHERE uid = 'olly'").first()), 'delete account works also when the email was never confirmed');
r = await mf.dispatchFetch(U + '/v1/me', { method: 'DELETE' }); ok(r.status === 401, 'delete account needs a sign-in');
// profile verification (blue tick)
const C1 = await tok('carol'), V = (who, method, body) => mf.dispatchFetch(U + '/v1/v', { method, body, headers: { authorization: 'Bearer ' + who } });
r = await V(await tok('gina', { email_verified: false }), 'POST'); ok(r.status === 403, 'verify: not before the email is confirmed');
r = await V(A, 'POST'); ok(r.status === 400, 'verify: needs a profile photo first');
r = await V(C1, 'GET'); ok((await r.json()).status === 'none', 'verify: nothing asked yet');
r = await V(C1, 'PUT', jpg); ok(r.status === 409, 'verify: no selfie without a pose');
r = await V(C1, 'POST'); let vj = await r.json(); ok(r.status === 200 && vj.status === 'pose' && vj.pose >= 0 && vj.pose < 20 && vj.left > 800000, 'verify: a random pose (of 20) for 15 minutes');
r = await V(C1, 'POST'); let vj2 = await r.json(); ok(vj2.pose === vj.pose && vj2.posed === vj.posed, 'verify: no other pose while the one given is still valid');
await db.prepare("UPDATE verif SET posed = posed - 16 * 60000 WHERE uid = 'carol'").run();
r = await V(C1, 'PUT', jpg); ok(r.status === 409, 'verify: no selfie after the 15 minutes');
r = await V(C1, 'POST'); vj2 = await r.json(); ok(vj2.pose !== vj.pose && vj2.left > 800000, 'verify: a new pose after the 15 minutes, never the same one again');
r = await V(C1, 'PUT', new TextEncoder().encode('not an image at all, just text')); ok(r.status === 415, 'verify: only photos');
r = await V(C1, 'PUT', jpg); vj = await r.json(); ok(r.status === 200 && vj.status === 'pending', 'verify: selfie sent, waiting for review');
r = await V(C1, 'POST'); ok(r.status === 409, 'verify: no new pose while waiting');
const VA = (who, path, method = 'GET', body) => mf.dispatchFetch(U + '/v1/vadm' + path, { method, body, headers: { authorization: 'Bearer ' + who } });
r = await VA(B, ''); ok(r.status === 403, 'verify: only the administrator sees the list');
const AD = await tok('YfAjaQigwqR7ME1eQBSKUQdfmGQ2');
r = await VA(AD, ''); let vl = (await r.json()).list; ok(vl.length === 1 && vl[0].uid === 'carol' && vl[0].pose === vj2.pose, 'verify: the administrator sees who waits and the pose');
r = await VA(AD, '/carol'); ok(r.status === 200 && (await r.arrayBuffer()).byteLength === 3000, 'verify: the administrator sees the selfie');
r = await VA(B, '/carol'); ok(r.status === 403, 'verify: nobody else sees the selfie');
r = await mf.dispatchFetch(U + '/v1/p/carol/0?all=1', { headers: { authorization: 'Bearer ' + AD } }); ok(r.status === 200, 'verify: and the profile photos next to it');
r = await VA(AD, '/carol/ok', 'PUT', '{}'); ok(r.status === 200, 'verify: approved');
ok(!(await db.prepare("SELECT 1 FROM verif WHERE uid = 'carol' AND data IS NOT NULL").first()), 'verify: the selfie is deleted after the decision');
r = await V(C1, 'GET'); ok((await r.json()).status === 'ok', 'verify: carol sees she is approved');
r = await VA(AD, '/carol'); ok(r.status === 404, 'verify: the selfie cannot be opened any more');
r = await mf.dispatchFetch(U + '/v1/p/0', { method: 'PUT', body: jpg, headers: { authorization: 'Bearer ' + C1, 'content-type': 'image/jpeg' } }); ok(r.status === 200, 'verify: carol changes a profile photo');
r = await V(C1, 'GET'); ok((await r.json()).status === 're', 'verify: a new photo after the tick = in review again');
r = await VA(AD, ''); vl = (await r.json()).list; ok(vl.some(x => x.uid === 'carol' && x.status === 're'), 'verify: the administrator sees the changed photos in the list');
r = await V(C1, 'POST'); ok(r.status === 409, 'verify: no new selfie asked while the photos are in review');
r = await VA(AD, '/carol/ok', 'PUT', '{}'); r = await V(C1, 'GET'); ok((await r.json()).status === 'ok', 'verify: the administrator approves the new photos');
r = await V(C1, 'DELETE'); ok((await r.json()).status === 'ok', 'verify: a decision cannot be wiped away');
await mf.dispatchFetch(U + '/v1/p/0', { method: 'DELETE', headers: { authorization: 'Bearer ' + C1 } });
await V(C1, 'DELETE'); r = await V(C1, 'GET'); ok((await r.json()).status === 're', 'verify: removing a photo after the tick = in review again');
await V(C1, 'POST'); await V(C1, 'PUT', jpg); await VA(AD, '/carol/no', 'PUT', JSON.stringify({ why: 'Not the same person' }));
r = await V(C1, 'GET'); vj = await r.json(); ok(vj.status === 'no' && vj.why === 'Not the same person', 'verify: refused with the reason, may try again');
r = await V(C1, 'DELETE'); ok((await r.json()).status === 'none' && !(await db.prepare("SELECT 1 FROM verif WHERE uid = 'carol'").first()), 'verify: a request of my own can be cancelled');
await mf.dispatchFetch(U + '/v1/me', { method: 'DELETE', headers: { authorization: 'Bearer ' + C1 } });
ok(!(await db.prepare("SELECT 1 FROM verif WHERE uid = 'carol'").first()), 'verify: delete account removes it');

// counters and leftovers (cron)
const dayOf = d => new Date(Date.now() - d * 86400000).toISOString().slice(0, 10);
await db.exec('DELETE FROM ups'); await db.batch(['', 's', 'n', 'v'].flatMap(k => [0, 5].map(d => db.prepare('INSERT INTO ups (uid, day, n) VALUES (\'cron\', ?1, 1)').bind(k + dayOf(d)))));
{ const wk = await mf.getWorker(); await wk.scheduled({ cron: '17 * * * *' }); const l = (await db.prepare('SELECT day FROM ups ORDER BY day').all()).results.map(x => x.day); ok(l.length === 4 && l.every(x => x.endsWith(dayOf(0))), 'cron: old counters of every kind are removed, those of today stay'); }
// an error inside is an answer with CORS, not a broken connection
await db.exec('ALTER TABLE photos RENAME TO photos_x'); r = await mf.dispatchFetch(U + '/v1/p/alice/0', { headers: { authorization: 'Bearer ' + A, origin: 'https://flyntro.com' } }); ok(r.status === 500 && r.headers.get('access-control-allow-origin') === 'https://flyntro.com' && JSON.stringify(await r.json()) === '{}', 'an error inside is still an answer the app can read');
await db.exec('ALTER TABLE photos_x RENAME TO photos');
r = await mf.dispatchFetch(U + '/v1/p/a%2Fb/0', { headers: { authorization: 'Bearer ' + A } }); ok(r.status === 400, 'only real user ids in an address');

// account emails (Resend)
const lastMailTo = async e => { await db.prepare("DELETE FROM maillog WHERE k LIKE 'i:%'").run(); await M({ k: 'reset', email: e, lang: 'en' }); return mails.at(-1); };
const M = (body, t) => mf.dispatchFetch(U + '/v1/mail', { method: 'POST', body: JSON.stringify(body), headers: { 'content-type': 'application/json', 'cf-connecting-ip': '1.2.3.4', ...(t ? { authorization: 'Bearer ' + t } : {}) } });
r = await M({ k: 'reset', email: 'Dan@Gmail.com', lang: 'de' }); ok(r.status === 200 && mails.length === 1, 'mail: reset without sign-in is sent');
let ml = mails[0]; ok(ml.from === 'Flyntro <noreply@flyntro.com>' && ml.to[0] === 'dan@gmail.com' && ml.auth === 'Bearer re_test', 'mail: from Flyntro, to the lower-case address, with the key');
ok(ml.subject === 'Setze dein Flyntro-Passwort zurück' && ml.html.includes('PASSWORT ZURÜCKSETZEN') && ml.html.includes('lang="de"'), 'mail: in German');
ok(ml.html.includes('https://flyntro.com/auth?mode=resetPassword&amp;oobCode=CODE123&amp;lang=de') && ml.text.includes('https://flyntro.com/auth?mode=resetPassword&oobCode=CODE123&lang=de'), 'mail: the link goes to flyntro.com/auth');
ok(oobs[0].requestType === 'PASSWORD_RESET' && oobs[0].returnOobLink === true, 'mail: Firebase only makes the link');
const all0 = async () => (await db.prepare("SELECT COUNT(*) AS n FROM maillog WHERE k = 'all'").first()).n;
{ const n0 = await all0(), t0 = Date.now(); r = await M({ k: 'reset', email: 'nobody@gmail.com', lang: 'en' }); ok(r.status === 200 && mails.length === 1 && Date.now() - t0 >= 240, 'mail: unknown email = same answer, about as late, nothing sent'); ok(n0 === 1 && await all0() === 1, 'mail: only emails that go out count for the day'); }
ok(!(await db.prepare("SELECT 1 FROM maillog WHERE k LIKE '%gmail%' OR k LIKE '%1.2.3.4%'").first()), 'mail: no address is kept in the counters');
r = await mf.dispatchFetch(U + '/v1/mail', { method: 'POST', body: JSON.stringify({ k: 'reset', email: 'dan@gmail.com', x: 'y'.repeat(9000) }) }); ok(r.status === 400, 'mail: a request that is too long is refused');
r = await M({ k: 'reset', email: '<x>@a', lang: 'en' }); ok(r.status === 400, 'mail: bad address refused');
await M({ k: 'reset', email: 'dan@gmail.com', lang: 'xx' }); ok(mails[1].subject === 'Reset your Flyntro password', 'mail: unknown language = English');
await M({ k: 'reset', email: 'dan@gmail.com', lang: 'en' }); r = await M({ k: 'reset', email: 'dan@gmail.com', lang: 'en' }); ok(r.status === 429 && mails.length === 3, 'mail: 3 an hour per address');
r = await M({ k: 'verify', lang: 'sq' }); ok(r.status === 401, 'mail: verify needs a sign-in');
r = await M({ k: 'verify', lang: 'sq' }, await tok('nina', { email_verified: false })); ok(r.status === 200 && mails.at(-1).to[0] === 'nina@gmail.com' && mails.at(-1).subject === 'Konfirmo email-in tënd për Flyntro' && mails.at(-1).html.includes('mode=verifyEmail'), 'mail: confirmation email in Albanian');
r = await M({ k: 'verify', lang: 'en' }, await tok('vera')); ok((await r.json()).already === true, 'mail: already confirmed, nothing sent');
for (let i = 0; i < 8; i++) await M({ k: 'reset', email: 'p' + i + '@gmail.com', lang: 'en' });
r = await M({ k: 'reset', email: 'q@gmail.com', lang: 'en' }); ok(r.status === 429, 'mail: 10 an hour per connection');
{ const M6 = (ip, e) => mf.dispatchFetch(U + '/v1/mail', { method: 'POST', body: JSON.stringify({ k: 'reset', email: e, lang: 'en' }), headers: { 'cf-connecting-ip': ip } }), st = [];
  for (let i = 0; i < 11; i++) st.push((await M6('2a02:8388:1:2:' + (i + 1).toString(16) + '::' + i, 'v6' + i + '@gmail.com')).status);
  st.push((await M6('2a02:8388:1:3::1', 'v6x@gmail.com')).status);
  ok(st.slice(0, 10).every(x => x === 200) && st[10] === 429 && st[11] === 200, 'mail: an IPv6 home counts as one connection, the next one as another'); }
{ const m = (await import('node:vm')).runInNewContext('(' + /function netOf[\s\S]+?\n}/.exec(fs.readFileSync(new URL('./worker.js', import.meta.url), 'utf8'))[0] + ')'); ok(m('1.2.3.4') === '1.2.3.4' && m('2a02:0db8::1') === '2a02:db8:0:0' && m('::1') === '0:0:0:0' && m('2a02:8388:1:2:3:4:5:6') === '2a02:8388:1:2', 'mail: network part of an address'); }
r = await lastMailTo("a$&b$'@gmail.com"); ok(r.html.includes("a$&amp;b$&#39;@gmail.com") && r.text.includes("a$&b$'@gmail.com"), 'mail: an address with $ signs is shown as it is');
// every app language by its exact code (both emails, nothing missing), and no names from Object.prototype
const LANGS = ['sq', 'de', 'es', 'es-MX', 'fr', 'it', 'tr', 'sr', 'sr-Latn', 'ru', 'pl', 'el', 'fi', 'ja', 'zh-Hans', 'zh-Hant', 'pt-BR', 'pt-PT', 'id', 'nl', 'da', 'sv', 'nb'];
const lbad = [];
for (const [i, lang] of LANGS.entries()) {
  await db.prepare("DELETE FROM maillog WHERE k LIKE 'i:%'").run();
  for (const k of ['reset', 'verify']) {
    const n = mails.length;
    r = k === 'reset' ? await M({ k, email: 'lang' + i + '@gmail.com', lang }) : await M({ k, lang }, await tok('lang' + i, { email_verified: false }));
    const m = mails[n];
    if (r.status !== 200 || !m || /undefined|\{email\}/.test(m.subject + m.html + m.text) || !m.html.includes(`<html lang="${lang}">`) || !m.text.includes('&lang=' + lang)
      || m.subject === (k === 'reset' ? 'Reset your Flyntro password' : 'Confirm your email for Flyntro')) lbad.push(lang + ' ' + k);
  }
}
ok(!lbad.length, 'mail: every app language has both emails (' + (lbad.join(', ') || LANGS.length + ' languages') + ')');
const lastMail = async (lang, e) => { await db.prepare("DELETE FROM maillog WHERE k LIKE 'i:%'").run(); await M({ k: 'reset', email: e + '@gmail.com', lang }); return mails.at(-1); };
ok((await lastMail('zh-Hans', 'zh')).subject === '重置你的 Flyntro 密码', 'mail: Simplified Chinese');
ml = await lastMail('sr-Latn', 'srl'); ok(ml.subject === 'Resetuj lozinku za Flyntro' && ml.html.includes('RESETUJ LOZINKU'), 'mail: Serbian in Latin letters');
ok((await lastMail('es', 'es1')).text.includes('Hemos recibido') && (await lastMail('es-MX', 'mx1')).text.includes('Recibimos una solicitud'), 'mail: Spain and Mexican Spanish');
ml = await lastMail('constructor', 'proto'); ok(ml.subject === 'Reset your Flyntro password' && ml.html.includes('<html lang="en">'), 'mail: a name from Object.prototype = English');
await db.prepare("DELETE FROM maillog WHERE k LIKE 'i:%'").run(); await db.batch(Array.from({ length: 95 }, () => db.prepare("INSERT INTO maillog (k, t) VALUES ('all', ?1)").bind(Date.now())));
r = await M({ k: 'reset', email: 'z@gmail.com', lang: 'en' }); ok(r.status === 503 && (await r.json()).fallback === true, 'mail: daily limit = the app falls back to Firebase');
await mf.dispose(); console.log(fails ? fails + ' FAILED' : 'ALL OK'); process.exit(fails ? 1 : 0);
