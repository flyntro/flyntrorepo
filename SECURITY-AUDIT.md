# Security audit 2026-12-17 (web + Android + flyntro.com + backend)

Owner's request (2026-12-17): check the web app, the Android app and flyntro.com and fix security problems.
If the session stops (5-hour usage limit), a scheduled task wakes it every 2 hours (`trig_01WLLGPXRw1kYUZW8Q4JpXos`); it continues with the first unchecked area below.
When everything is checked: disable that scheduled task and tell the owner in Albanian.

## Areas
- [ ] S1 firestore.rules (who can read/write what, live console = file)
- [ ] S2 photos Worker (auth, CORS, admin routes, mail, push, limits, SQL)
- [ ] S3 index.html: XSS (innerHTML with user data), URLs, postMessage, open redirects
- [ ] S4 auth.html, download/404/legal pages, sw.js, manifest
- [ ] S5 flyntro.com: HTTPS, headers (CSP, HSTS, X-Frame-Options, nosniff), Cloudflare settings, DNS, exposed files
- [ ] S6 Android: manifest (exported, backup, cleartext), intents, WebView, stored data, logs, R8
- [ ] S7 Repo: secrets in git history, workflows (permissions, pull_request_target)
- [ ] P  Publish: tests, deploy rules/Worker if changed, bump, push both branches

## Found and fixed
