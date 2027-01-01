# Flyntro

**Meet people worldwide.** Spin a 3D globe, choose who you want to meet and tap **FLY**: your jet takes off, lands in the city of a real person who is searching at the same moment, and a chat opens.

* Website and web app: https://flyntro.com
* Android app: https://play.google.com/store/apps/details?id=com.flyntro.app

Accounts, profiles and chats are real (Firebase). There are no demo profiles.

## Start here

| I want to… | Go to |
|---|---|
| Understand the project and its rules | [`CLAUDE.md`](CLAUDE.md) (architecture, decisions, status, checklist) |
| Change the web app | `index.html` (everything is in this one file) |
| Change the Android app | `android/` (Kotlin, Jetpack Compose, OpenGL), notes in [`android/PROGRESS.md`](android/PROGRESS.md) |
| Change a text people read | `i18n/strings.jsonl`, then `node i18n/build.mjs` (24 languages) |
| Change the page for computers and Android browsers | `landing/` (layout `page.html`, words `texts/<language>.txt`), then `node landing/build.mjs` (23 languages) |
| Change the legal texts | `terms.html`, `privacy.html` (**always update together with the app**, see `CLAUDE.md`) |
| Publish | `./bump-version.sh`, commit, push to `main` (GitHub Pages puts the website online in 1 to 2 minutes; nothing goes to Google Play by itself, see `CLAUDE.md`) |

## Files

```
index.html       the web app: HTML + CSS + JavaScript (globe, flight, chat, accounts)
sw.js            offline copy and notifications of the web app
download.html    the page computers and Android browsers see (Google Play badge, QR code), made by landing/build.mjs
de.html, sq.html …  the same page in the 22 other languages of the Google Play listing, made by landing/build.mjs
landing/         the sources of these pages: layout, words, the Earth
auth.html        new password, email confirmation
terms.html, privacy.html, child-safety.html, delete-account.html
lib/, fonts/     the 3D library, the map data and the fonts (own copies, licenses inside)
icons/, jet/     pictures, the 3D jet
i18n/            the languages
android/         the native Android app
photos-worker/   the photos, notifications and emails server (Cloudflare Worker)
firestore.rules  who may read and write what in the database
tests/           tests with the Firebase emulators and real browsers (tests/README.md)
play-store/      texts and pictures for Google Play
_config.yml      what is not put on the website
```

## Run locally

Accounts use the browser's crypto API, so use `http://localhost` (not `file://`):

```bash
python3 -m http.server 8000      # then open http://localhost:8000
```

## Accounts

* **Firebase project `flyntro`** (Spark free plan): Authentication (email/password + Google) and Cloud Firestore in Europe (eur3).
* After signing in, everyone fills in a profile (first name, age, gender, city, a few words). Only the city is stored, never the exact position.
* Security rules are in [`firestore.rules`](firestore.rules). Keep the file and the Firebase console identical.

## Credits

3D library: Three.js (MIT). Map: world-atlas / Natural Earth, topojson-client (ISC). Fonts: DM Sans, Manrope, Space Grotesk (SIL Open Font License). See `lib/LICENSES.txt` and `fonts/OFL.txt`. Flags from flagcdn.com.
