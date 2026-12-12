# App Check check for Flyntro (to do in Chrome, read-only)

**Goal:** find out why many App Check tokens are "invalid", so we know when it is safe to press **Enforce**.

**Rules for this check:**
- **Only look. Change nothing.** Do not press Enforce. Do not edit keys, thresholds or links. Do not delete anything.
- The owner decides later what to change.
- Use the owner's Google account. The Firebase project is `flyntro`; it also has a Google Cloud project `flyntro`.
- Never copy secrets (API keys, private keys, tokens) into the answer.

## What we already know
In the App Check metrics for the last 7 days:

| API | Verified | Invalid |
|---|---|---|
| Cloud Firestore | 81 % | 18 % |
| Authentication | 19 % | 81 % |

A test of the live web app (flyntro.com, headless Chromium, 2026-12-12) gave:
- The reCAPTCHA Enterprise token was created (site key `6LdCqD8uAAAAAFA8dBlt1eydkOmPnFguIDNkuKg2`).
- The exchange `content-firebaseappcheck.googleapis.com/v1/projects/flyntro/apps/1:491899364230:web:cd98fa79e3bb70069d0207:exchangeRecaptchaEnterpriseToken` returned **403 "App attestation failed."**
- After that, the Firebase SDK stops trying for 24 h and sends a placeholder token, which counts as "invalid".

We need to know whether this is a setup problem or only a low bot score for the headless browser.

## Checks

### 1. Google Cloud Console → reCAPTCHA
Open https://console.cloud.google.com/security/recaptcha?project=flyntro

Report:
- Is the key `6LdCqD8uAAAAAFA8dBlt1eydkOmPnFguIDNkuKg2` listed **in project flyntro**? If it is not there, which project is it in?
- Key type: Website, score-based or checkbox?
- **Domain list:** exact entries. Are `flyntro.com` and `www.flyntro.com` there? Is "domain verification" off or on?
- Is "Allow this key to work with AMP pages" or "Disable domain verification" set?
- Any warning or error shown on the key page, for example "integration incomplete" or "not receiving traffic"?
- The key's metrics page (last 7 days): number of requests and the **score distribution** (how many are 0.1, 0.3, 0.5, 0.7, 0.9).

### 2. reCAPTCHA Enterprise API enabled?
Open https://console.cloud.google.com/apis/library/recaptchaenterprise.googleapis.com?project=flyntro

Report whether it says **"API Enabled"** or **"Enable"**.

### 3. Firebase → App Check → Apps
Open https://console.firebase.google.com/project/flyntro/appcheck/apps

**a) Flyntro Web**
- The provider shown: reCAPTCHA Enterprise, reCAPTCHA v3 or Fraud Defense.
- The site key it uses. Is it the same as `6LdCqD8u…`?
- **Risk score threshold** (the number).
- Token time to live.

**b) Flyntro Android** (`com.flyntro.app`)
- Provider: Play Integrity.
- Token TTL.
- Is a SHA-256 fingerprint shown or required here? List any SHA-256 values shown; only the first 8 characters of each are needed.

### 4. Firebase → Project settings → Android app SHA-256 list
Open https://console.firebase.google.com/project/flyntro/settings/general

Under **Flyntro Android**, list the SHA-256 fingerprints (first 8 characters each). Expected:
- `804ec9dd`
- `9c68e9b2`
- `64953a34`
- `d8c33b9b`

Say if any are missing, or if there are extra ones.

### 5. Play Console → Play Integrity API link
Open Play Console → Flyntro → **Test and release → App integrity** (or "Setup → App integrity").

Report:
- Under **Play Integrity API**, is a Google Cloud project linked? Which one (project name/number)? The Firebase project number is **491899364230**.
- Any warnings shown there.
- If there is a "Responses / API usage" or "Integrity verdicts" section, report the share of `MEETS_DEVICE_INTEGRITY`, `MEETS_BASIC_INTEGRITY`, the app recognized (`PLAY_RECOGNIZED`) and `UNRECOGNIZED_VERSION`, if shown.

### 6. App Check metrics per app (if the console allows)
In Firebase → App Check → **APIs** → Cloud Firestore and Authentication → the metrics panel:
- Is there a filter or split by app (Web vs Android)?
- If yes, report Verified / Invalid for each app separately, for both APIs.

## Answer format
Reply with a short list, one line per check (1–6), with the exact values found. Mark anything unexpected with ⚠️. Add screenshots only if something is unclear.
