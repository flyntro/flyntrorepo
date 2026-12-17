# Security audit 2026-12-17 (web + Android + flyntro.com + backend)

Owner's request (2026-12-17): check the web app, the Android app and flyntro.com and fix security problems.
If the session stops (5-hour usage limit), a scheduled task wakes it every 2 hours (`trig_01WLLGPXRw1kYUZW8Q4JpXos`); it continues with the first unchecked area below.
When everything is checked: disable that scheduled task and tell the owner in Albanian.

## Areas
- [x] S1 firestore.rules (who can read/write what, live console = file)
- [ ] S2 photos Worker (auth, CORS, admin routes, mail, push, limits, SQL)
- [x] S3 index.html: XSS (innerHTML with user data), URLs, postMessage, open redirects
- [ ] S4 auth.html, download/404/legal pages, sw.js, manifest
- [ ] S5 flyntro.com: HTTPS, headers (CSP, HSTS, X-Frame-Options, nosniff), Cloudflare settings, DNS, exposed files
- [ ] S6 Android: manifest (exported, backup, cleartext), intents, WebView, stored data, logs, R8
- [ ] S7 Repo: secrets in git history, workflows (permissions, pull_request_target)
- [ ] P  Publish: tests, deploy rules/Worker if changed, bump, push both branches

## Found and fixed
- **Rules, profiles**: every text field of a profile and of the FLY queue copy has a type and a size (city/country ≤ 80, lat/lng in range); only the known profile fields can be written; the queue heartbeat may only change `at`; the whole `users` list (search/count) only for the administrator, so nobody can copy every profile.
- **Photo address**: `users.photo` may only be a Google account picture (`lh*.googleusercontent.com`), in the rules and in both apps (web `okPhoto`, Android `okPhoto` in `Person`): before, a modified app could set any address and learn the IP of everyone who saw the avatar (Android also downloaded it).
- **Rules, chats**: friend requests step by step (`frStep`: nobody can accept their own request), `dl`/`op` (delivered, photo opened) only for myself, my message list in the chat doc at most 130 items (nobody can make the doc huge).
- **XSS**: new test `tests/xss-e2e.cjs` puts HTML/script into every profile field, a message and a reply quote: nothing runs in the chat, list, menu, profile view, report window or Settings.
- `tests/flytest.mjs` works again (stubs for helpers added since 2026-12-15); 14/14.
