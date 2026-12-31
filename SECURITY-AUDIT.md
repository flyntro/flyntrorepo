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

# Second check 2026-12-23 (version 1.0.2, owner: the Android app 100 %, then the same in the web app)

- **Crash from outside (fixed)**: the ids of messages, photos and quotes in a chat document are written by the other person's app. The Android list used them as keys, so two equal
  or made-up ids closed the app every time that chat was opened. Now every id, text, number and place from outside is checked and shortened (`ChatDoc`, `toPerson`; the web the same).
- **Rules, chats (stricter)**: words can only be written when FLY paired the two people and nobody left; each person changes only their own entries; all times are server times; only
  known fields; nobody can find out whether two other people have a chat. FLY cards and search choices are checked for type and size. 1.0.1 apps keep working with these rules.
- **Who I met lately** was in the search document that everyone who searches can read; it stays on the device now.
- **Wrong chat (fixed)**: a typed text or a picked photo could go to another person when another chat was opened meanwhile (for example from a notification).
- **Log out / Delete account**: the database copy, photos, settings, notifications and the push token of the account leave the device. Delete account stops with a message when the
  photos server does not answer (before, the account was gone and the photos stayed).
- **Administrator page**: a slow answer about one person can no longer take the place of the person that is open (an action could have hit the wrong account).
- **Android**: no plain http, no other app can read the app's data (no backup, only the start screen is exported), R8 on, FLAG_SECURE for photos as before; the release has no test code
  (the test build type `emu` is separate and never uploaded).
- Tests: `tests/chat-rules.mjs`, `flights.mjs`, `fakes.mjs`, `admin.mjs`, `xss-e2e.cjs`, Android `ChecksTest` (made-up ids, cards and numbers).

# Third check 2026-12-31 (version 1.1.1, owner: "100 %, line by line, the app on Google Play, the web app and the page for computers")

Read completely: `firestore.rules`, `photos-worker/worker.js`, `auth-worker/worker.js`, `index.html`, `sw.js`, `auth.html`, `download.html`, `404.html`, the legal pages, the workflows and all of
`android/app/src/main`. Nobody's data was found open. Fixed:

- **Blocked is blocked (both apps)**: Report and block was only known to the phone: the blocked person could go on writing, and on the web a closed app still showed their notifications.
  Now blocking also leaves the chat (`leaveBlocked`: `h.<me>` + `un`, the rules then refuse every new message), on every device and also for people blocked before; the web's notifications
  skip blocked people (`pushMutedSync`), Android tells them no "delivered".
- **Settings on two devices (both apps)**: the device that saved last replaced the whole copy in the account, so somebody blocked on the phone could be open again. Now the changes of both are
  put together (`prefsMerge` / `PrefsCopy.merge`, saved in one transaction).
- **"Online status" off (both apps)**: the last "last active" time stayed in the public profile, and saving the profile wrote a new one. Now it is deleted when the setting is turned off and not
  written while it is off; a profile without it never shows Online, whatever that person does.
- **Rules**: reports and automatic warnings only about somebody I met (a chat of the two that FLY paired); a phone whose account is paused cannot be taken over by a new account; FLY cards hold only
  the known fields; a chat document is only made under its sorted id (no second chat of the same two); at most one new message per write; the search list only for confirmed accounts.
- **Photos Worker**: size of a picture read from its header (a small file can hold a gigantic picture that closes the app that opens it; Android also opens every picture at most 2048 px,
  `Photos.decode`); chat photos are given out in one step (`DELETE … RETURNING`: two requests at the same moment cannot both get it); cancelling the verification cannot wipe a decision; a database
  answer of "refused" counts as closed; mail limits per home network for IPv6, only fingerprints of addresses are kept, asking for unknown addresses no longer uses up the emails of the day;
  Delete account removes the photos also when the email was never confirmed.
- **Blue tick (admin, both apps)**: before Approve the photos are read again; if they changed while the page was open, nothing is approved.
- **Web**: a sign-in link with a one-time code (`/auth?...`) or a chat address is no longer kept in the offline copy (`sw.js` stores pages without the query); a tap on a notification looks for the
  app itself, not for an open Terms page; the automatic update and (Android) the Google Play update window wait while something is open, so nothing typed or chosen is lost.
- **My own mistake, found and removed**: `g.html`, a saved copy of Google's sign-in page from a test on 2026-12-30, had been published with the site for about 19 hours. It held nothing private and
  did nothing, but it had no place there: removed from the repo and the site, Cloudflare's copy deleted. `bump-version.sh` now refuses to publish when an unknown file is in the main folder.
- Checked and fine: no secrets in the git history, security headers, sign-in settings, workflows (never run on pull requests), notes/rules/tests not served by the site, no crashes or ANRs in Play.
- Live: web and photos Worker 2026-12-31. The **rules** part is written and tested, but goes live only with the owner's Firebase sign-in code (see CLAUDE.md, Firebase connector).
- Optional, owner's decision: DNSSEC for flyntro.com (needs a DS record at the registrar).
- Tests: `chat-rules.mjs` (83), `fakes.mjs`, `admin.mjs`, `chat-e2e`, `prefs-e2e`, `admin-e2e`, worker `test.mjs`, Android `PrefsTest`, `ChecksTest`; the real R8 app on an Android 8 emulator (list in `android/PROGRESS.md`, 1.1.1); published and new versions of both apps against the old and the new rules.
