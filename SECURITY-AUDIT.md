# Security audit 2026-12-17 (web + Android + flyntro.com + backend)

Owner's request (2026-12-17): check the web app, the Android app and flyntro.com and fix security problems.
If the session stops (5-hour usage limit), a scheduled task wakes it every 2 hours (`trig_01WLLGPXRw1kYUZW8Q4JpXos`); it continues with the first unchecked area below.
**Done 2026-12-17: every area checked, the scheduled task is disabled.**
When everything is checked: disable that scheduled task and tell the owner in Albanian.

## Areas
- [x] S1 firestore.rules (who can read/write what, live console = file)
- [x] S2 photos Worker (auth, CORS, admin routes, mail, push, limits, SQL)
- [x] S3 index.html: XSS (innerHTML with user data), URLs, postMessage, open redirects
- [x] S4 auth.html, download/404/legal pages, sw.js, manifest
- [x] S5 flyntro.com: HTTPS, headers (CSP, HSTS, X-Frame-Options, nosniff), Cloudflare settings, DNS, exposed files
- [x] S6 Android: manifest (exported, backup, cleartext), intents, WebView, stored data, logs, R8
- [x] S7 Repo: secrets in git history, workflows (permissions, pull_request_target)
- [x] P  Publish: tests, deploy rules/Worker if changed, bump, push both branches

## Found and fixed
- **Rules, profiles**: every text field of a profile and of the FLY queue copy has a type and a size (city/country ≤ 80, lat/lng in range); only the known profile fields can be written; the queue heartbeat may only change `at`; the whole `users` list (search/count) only for the administrator, so nobody can copy every profile.
- **Photo address**: `users.photo` may only be a Google account picture (`lh*.googleusercontent.com`), in the rules and in both apps (web `okPhoto`, Android `okPhoto` in `Person`): before, a modified app could set any address and learn the IP of everyone who saw the avatar (Android also downloaded it).
- **Rules, chats**: friend requests step by step (`frStep`: nobody can accept their own request), `dl`/`op` (delivered, photo opened) only for myself, my message list in the chat doc at most 130 items (nobody can make the doc huge).
- **XSS**: new test `tests/xss-e2e.cjs` puts HTML/script into every profile field, a message and a reply quote: nothing runs in the chat, list, menu, profile view, report window or Settings.
- `tests/flytest.mjs` works again (stubs for helpers added since 2026-12-15); 14/14.
- **Photos Worker** checked (token check, admin routes, mail limits, push, SQL with parameters): nothing to fix.
- **auth.html, sw.js, other pages** checked: texts escaped, notification click only opens an existing chat.
- **flyntro.com** (Cloudflare, 2026-12-17): HSTS (6 months, subdomains), nosniff, and a response header rule "Flyntro security headers": `X-Frame-Options: DENY` + CSP `frame-ancestors 'none'` (no other site can show Flyntro in a frame = no clickjacking), `Referrer-Policy`, `Permissions-Policy` (camera/location only for Flyntro itself, no microphone/payment). Checked: the site loads on a phone without errors. (The repo is public, so files like CLAUDE.md on the site show nothing new.)
- **Android** checked: no WebView, backup off, only the start screen is exported (a chat id from outside only opens an existing chat), R8 on, no logs of tokens, names never go into tagged text. Fixed: the outside photo (see above). Compiles.
- **Repo**: no secrets in the whole git history (the only "PRIVATE KEY" is a key the Worker test makes for itself); the 3 workflows only read the repo and never run on pull requests.
- **Published**: `firestore.rules` deployed 2026-12-17 (Firebase MCP; the live rules were the previous file before, checked after), Android 1.20.54 + web.
