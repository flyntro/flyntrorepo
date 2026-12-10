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
const mf = new Miniflare({ modules: true, script: fs.readFileSync(new URL('./worker.js', import.meta.url), 'utf8'), d1Databases: ['DB'], compatibilityDate: '2024-09-01',
  outboundService: req => {
    if (req.url.includes('/documents/mod/')) {   // fake moderation documents: mallory is closed, paula's pause has ended
      const who = req.url.split('/documents/mod/')[1].split('?')[0];
      if (who === 'mallory') return new Response(JSON.stringify({ fields: { ban: { booleanValue: true } } }));
      if (who === 'paula') return new Response(JSON.stringify({ fields: { ban: { booleanValue: true }, until: { timestampValue: '2020-01-01T00:00:00Z' } } }));
      return new Response('{}', { status: 404 });
    }
    if (req.url.includes('firestore.googleapis.com')) {   // fake chat documents: alice_bob has `chatN` messages from each
      if (!req.url.includes('/chats/alice_bob?')) return new Response('{}', { status: 404 });
      const msgs = n => ({ arrayValue: { values: Array.from({ length: n }, () => ({ mapValue: {} })) } });
      return new Response(JSON.stringify({ fields: { members: { arrayValue: { values: [{ stringValue: 'alice' }, { stringValue: 'bob' }] } }, r: { mapValue: { fields: { alice: msgs(chatN.alice), bob: msgs(chatN.bob) } } } } }));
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
const webp = new Uint8Array(5000); webp.set([0x52,0x49,0x46,0x46,0,0,0,0,0x57,0x45,0x42,0x50]);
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
const jpg = new Uint8Array(3000); jpg.set([0xff, 0xd8, 0xff]);
r = await mf.dispatchFetch(U + '/v1/p/1', { method: 'PUT', body: jpg, headers: { authorization: 'Bearer ' + A } }); ok(r.status === 200, 'jpeg accepted in slot 1');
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
r = await mf.dispatchFetch(U + '/v1/admin/alice/hide', { method: 'PUT', headers: { authorization: 'Bearer ' + ADM } }); ok(r.status === 200, 'administrator hides them');
r = await mf.dispatchFetch(U + `/v1/p/alice/0?v=${v2}`, { headers: { authorization: 'Bearer ' + B } }); ok(r.status === 404, 'a hidden photo is not served, not even from the cache');
r = await mf.dispatchFetch(U + `/v1/p/alice/0?all=1`, { headers: { authorization: 'Bearer ' + B } }); ok(r.status === 404, 'all=1 does nothing for others');
r = await mf.dispatchFetch(U + `/v1/p/alice/0?all=1`, { headers: { authorization: 'Bearer ' + ADM } }); ok(r.status === 200, 'administrator still sees a hidden photo');
r = await mf.dispatchFetch(U + '/v1/admin/alice/show', { method: 'PUT', headers: { authorization: 'Bearer ' + ADM } });
r = await mf.dispatchFetch(U + `/v1/p/alice/0?v=${v2}`, { headers: { authorization: 'Bearer ' + B } }); ok(r.status === 200, 'shown again');
r = await mf.dispatchFetch(U + '/v1/admin/alice', { method: 'DELETE', headers: { authorization: 'Bearer ' + ADM } }); ok(r.status === 200 && !(await db.prepare("SELECT 1 FROM photos WHERE uid='alice'").first()), 'administrator deletes them');
r = await mf.dispatchFetch(U + '/v1/p/0', { method: 'PUT', body: jpg, headers: { authorization: 'Bearer ' + await tok('mallory') } }); ok(r.status === 403, 'a closed account cannot upload');
r = await mf.dispatchFetch(U + '/v1/p/0', { method: 'PUT', body: jpg, headers: { authorization: 'Bearer ' + await tok('paula') } }); ok(r.status === 200, 'an ended pause can upload again');
await mf.dispose(); console.log(fails ? fails + ' FAILED' : 'ALL OK'); process.exit(fails ? 1 : 0);
