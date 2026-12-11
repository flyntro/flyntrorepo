# Flyntro – task for a local Claude Code session (owner's computer)

> Për pronarin: hape Claude Code në kompjuterin tënd, në folderin e repo-s `flyntrorepo`, dhe jepja këtë skedar. Do të të kërkojë të hysh (login) në Google Cloud dhe Cloudflare nëse s'je.

Reply to the owner in **Albanian**, short and practical (see `CLAUDE.md`).

## Goal
Make **Android push notifications** work. The code is already live (web + Android 1.20.25 on Play alpha, Worker `flyntro-photos` deployed 2026-12-11). The only missing piece is the Worker secret **`FCM_SA`** = a Firebase service account key (JSON) that the Worker uses to send through Firebase Cloud Messaging. Without it the Worker skips Android silently (web push already works).

## Hard rules
- **Never print, cat, paste, log or commit the key file.** It goes straight from a temp file into the Cloudflare secret, then the file is deleted.
- Never touch the Cloudflare zone `stoku.site` or any `stoku-*` Worker.
- Do **not** deploy or change `worker.js` (the live Worker is a tested build). Only add the secret.
- Do not commit anything for this task (nothing in the repo changes).

## Steps

### 1. Check the tools
```bash
gcloud --version && gcloud auth list          # must be the owner's Google account (the one that owns Firebase project "flyntro")
npx wrangler --version && npx wrangler whoami  # must be the owner's Cloudflare account (the one with zone flyntro.com)
```
If not signed in: `gcloud auth login` / `npx wrangler login` (the owner clicks the browser link).

### 2. Make sure the FCM API is on
```bash
gcloud services enable fcm.googleapis.com --project flyntro
```

### 3. Find the Firebase Admin service account
```bash
gcloud iam service-accounts list --project flyntro --filter="email~firebase-adminsdk" --format="value(email)"
```
Use that email below as `SA`.

### 4. Create a key into a temp file and put it straight into the Worker secret
```bash
TMP=$(mktemp) && chmod 600 "$TMP"
gcloud iam service-accounts keys create "$TMP" --iam-account="$SA" --project flyntro
npx wrangler secret put FCM_SA --name flyntro-photos < "$TMP"
rm -f "$TMP"   # (on macOS/Linux: delete it right away; never open it)
```
- If key creation is refused (organization policy `iam.disableServiceAccountKeyCreation`), stop and tell the owner; do not change org policies.
- Fallback by hand (owner does it): Firebase console → Project settings → Service accounts → **Generate new private key** → Cloudflare dashboard → Workers → **flyntro-photos** → Settings → Variables and Secrets → Add → type **Secret**, name `FCM_SA`, value = the whole JSON → Save → delete the downloaded file.

### 5. Check
```bash
npx wrangler secret list --name flyntro-photos   # must list FCM_SA (value is never shown)
curl -s -o /dev/null -w "%{http_code}\n" https://photos.flyntro.com/v1/push/key   # 401 = Worker is up (needs sign-in)
```

### 6. Test on a phone (owner)
1. Install Flyntro **1.20.25** from Google Play (closed testing / alpha), sign in, allow notifications when asked (first FLY or first message), or Settings → Notifications → **Notifications** on.
2. Close the app (swipe it away).
3. From another account (flyntro.com on another phone) send a message in an existing chat.
4. Expected: notification **"Flyntro – *Name* sent you a message"**; tap → the chat opens.
5. Turn on **Show message text** on **both** accounts → the next notification shows the message text. With only one turned on → still "sent you a message".

If no notification arrives: ask the owner for a screenshot of Settings → Notifications on the phone and check that Android's notification permission for Flyntro is on. The Worker forgets devices that FCM reports as gone; signing out and in again registers the phone again.

## Also tell the owner (manual, Play Console)
**Play Console → App content → Data safety**: the app now stores a push token per device (Firebase Cloud Messaging) on our server to send message notifications. Update the form: data type **"Device or other IDs"** – collected, purpose **App functionality**, not shared, deletable (account deletion removes it). Privacy policy (`privacy.html`) already says this.
