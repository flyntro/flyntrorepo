# Flyntro photos (Cloudflare Worker + D1)

Up to 4 profile photos per user, served on `https://photos.flyntro.com`. Only signed-in Flyntro users with a confirmed, real email can see or upload photos: every request carries the user's Firebase ID token, which `worker.js` checks against Google's public keys (project `flyntro`).

- Worker: `flyntro-photos` (owner's Cloudflare account, custom domain `photos.flyntro.com` on the `flyntro.com` zone). Binding `DB` = D1 database `flyntro-photos` (id `873d37c2-ec2d-4262-86c4-bc6948821c8d`, Western Europe). **Never touch the `stoku-*` Workers or the `stoku.site` zone.**
- Tables: `photos(uid, slot 0-3, ver, type, size, hidden, data BLOB)`, `ups(uid, day, n)` (max 40 uploads per user per day).
- Deploy: upload `worker.js` with the Cloudflare API (`PUT /accounts/{account}/workers/scripts/flyntro-photos`, multipart, metadata `{main_module: "worker.js", compatibility_date: "2026-11-01", bindings: [{type: "d1", name: "DB", id: "<db id>"}], keep_bindings: ["secret_text"]}` – `keep_bindings` keeps the secret `FCM_SA`). The Cloudflare MCP connector can do it.
- Free plan limits: Workers 100,000 requests/day, D1 5 GB, 5 M rows read/day, 100 k rows written/day. Photos are about 80–200 KB (longest side 1080 px, WebP), so 5 GB holds tens of thousands of photos.
- Moderation (Cloudflare dashboard → Storage & Databases → D1 → `flyntro-photos` → Console):
  - hide: `UPDATE photos SET hidden = 1 WHERE uid = '<uid>';`
  - delete: `DELETE FROM photos WHERE uid = '<uid>';`
  - easier: the app's **Admin page** (Settings → Administrator, only for the owner's uid `ADMIN` in `worker.js` = `isAdmin()` in `firestore.rules`): `GET /v1/admin/{uid}` (list, also hidden), `GET /v1/p/{uid}/{slot}?all=1` (see a hidden photo), `PUT /v1/admin/{uid}/hide|show`, `DELETE /v1/admin/{uid}` (photos + chat photos). Closed/paused accounts (`mod/{uid}` in Firestore, read with their own token) cannot upload.
- **Notifications** (2026-12-11): `GET /v1/push/key`, `PUT /v1/push`, `POST /v1/n/{to}`; tables `pushsub`, `pushpref`, `pushlog`, `cfg` (created by the Worker itself). Web Push uses the Worker's own VAPID key (made once, kept in `cfg`). Android uses FCM HTTP v1 with the **secret `FCM_SA`** (Firebase service account JSON, set in the Cloudflare dashboard: Worker → Settings → Variables and Secrets; never in git). Without `FCM_SA` Android devices are skipped. Deploy with `keep_bindings: ["secret_text"]` so the secret stays.
- Test: `cd photos-worker && npm i --no-save miniflare@3 && node test.mjs` (only signed-in confirmed users, forged/expired tokens, max 4 slots, size/type limits, delete, moderation, admin endpoints, closed accounts cannot upload, CORS, daily limit).
