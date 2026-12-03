# Flyntro – project memory (for Claude Code and humans)

Read this first in every new session. Keep it up to date: when you finish a piece of work, update **Status**, **Decisions** or **TODO** below in the same commit.

## Who and how
- The owner speaks **Albanian** – reply in Albanian, short and practical. The app itself is **US English** (miles, English texts).
- Owner works mostly from a phone; they send screenshots. Check changes at phone size (about 420x800).

## Rules (must follow)
1. **Legal pages stay current.** Any change touching accounts, stored data, permissions, third-party services (CDNs, APIs, analytics, ads, databases), age rules, moderation or user content → update `terms.html` and `privacy.html` **in the same commit**, then set the same new date in both "Last updated" lines and in `LEGAL_VERSION` (in `index.html`).
2. **Account creation requires both boxes:** 18+ and agreement to Terms of Service + Privacy Policy.
3. **Publishing:** first run `./bump-version.sh` (new version number in `index.html`, `sw.js`, `version.json`; this makes every open or cached copy update itself, see Auto-update below), then commit and push to **both** `claude/new-session-9obd4f` and `main`. GitHub Pages serves `main` (`/ (root)`). Command:
   `git push -q origin claude/new-session-9obd4f && git push -q origin HEAD:main`
4. Commit messages end with the attribution lines given by the session reminder.
5. Never put secrets (API keys, passwords) in the repo. A Firebase **web** config is public by design, but protect data with Firestore security rules.
6. Don't open pull requests unless asked.

7. **Not a dating app.** Never use dating words in the UI, legal pages, store listing or code comments shown to users: no "match", "matched", "date", "dating", "single", "crush", "love"; no heart icons. Use "meet", "find", "people", "friends", "travel", "explore". Position the app as meeting people around the world (friendship, language and culture exchange).

## Standing permission (owner, 2026-12-03)
The owner said: always push finished work to `main` automatically ("Automatikisht i qon te main qka je tu bo"). No need to ask "po, publikoje" again: after building and checking, run `./bump-version.sh`, commit, and push to both branches. For Android also copy the signed APK to `download/flyntro.apk` and raise `versionCode` in `download/android-version.json`, or phones never see the update.

## Auto-update
The page checks `version.json` (no-store) at start and when the app returns to the foreground. If the version differs from `window.APP_VERSION`, it clears caches, unregisters the service worker and reloads ("Updating to the newest version…" on the loading screen; once per version per tab, so no loops). `sw.js` fetches same-origin files with `cache: 'no-cache'`. **Forgetting `./bump-version.sh` means users keep the old copy until their browser cache expires.**

## Architecture (all in `index.html`)
Single file: HTML, CSS, then one `<script type="module">` (Three.js from CDN, topojson from jsDelivr).

| Area | Where to look (search for) |
|---|---|
| CSS tokens, layout | `:root{--line…}`, `.sheet` (chat), `.overlay`/`.intro` (start screen), `.rmodal` (report) |
| Icons | `const IC = {…}` and `icon(name)` |
| Start flow | overlay: login/sign-up if signed out, loader if signed in; `enterApp()` (end of script) opens the globe when the map is ready |
| Accounts | `FIREBASE_CONFIG`, `LEGAL_VERSION`, `Auth` (email/password + `google()`), `authUI()`, `fbInit()` (Auth + Firestore from gstatic) |
| Real people + chat (Firestore) | end of script: `realtimeInit()`, `setMe`, `startRealtime` (users + chats listeners), `upsertReal`, `openRealChat`, `sendReal`, `reportReal`, profile form `openProfile()` (`#profile`); state `me`, `realById`, `realChats`, `ONLINE_MS` |
| Install (PWA) | `manifest.webmanifest`, `sw.js` (network first, same-origin only), `icons/`, `#aInstall` (beforeinstallprompt) |
| Saved data | `SKEY` (per account), `save = {pref, countries, friends, flights, chats, blocked, reports}`, `persist()` |
| People | demo: `const P = [[gender,name,age,city,country,lat,lng,skin,hair,bio],…]` (`demo: true`); real users are pushed into `people` (`real: true`, `uid`); markers via `addMarker`/`removeMarker` |
| Meeting filters | `save.filters` (ageMin/ageMax/mode all|only|except/countries), `passes()`, `pickPerson()` (returns null if nobody fits), `openFilters()` (modal `#fmodal`) |
| Chat | `openChat`, `renderChat`, `flagImg` (flags from flagcdn.com), `#reportBtn` / `#rDo` (report and block) |
| Globe + shader | `earthMat.onBeforeCompile` (ocean colors, **day/night + sun glint + atmosphere**), land = pure black |
| Time and sun | `syncClock()` (time.now → Cloudflare trace → page Date header), `sunDirection()`, `updateSun()`, sun sprite far in space |
| Map labels | `makeLayer`, `refreshLayer`, `updateLabels`, `uiFree`. **Country names: one calm size for all** (owner chose idea 2 of 5 on 2026-12-03: DM Sans 600 10px, 1.8px tracking, #dceaf8 at 82 %), shown only where the name fits inside its country (`bw` projected ≥ 0.85 × label width, so more appear as you zoom in), bigger countries first, dropped (not shrunk) on collision, never under the top chips, the dock (`body.docked`) or the screen edge. Names are **fixed to the middle of their country** (`lab`; Russia measured on a 0-360 scale) and never move relative to the map. City names avoid them. Android: `gl/Labels.kt` + `gl/LabelSprites.kt` (same rules, drawn inside OpenGL) |
| Jet model | **Mid-size business jet (Hawker 800XP type), owner's choice**, measured from a telephoto side-view photo + published dimensions. Source of truth: `android/app/src/main/java/com/flyntro/app/gl/Hawker.kt` (fuselage outline table, wing, winglets, fin with dorsal, tailplane, engines; windows/door/cheatlines painted by the shader from side-view shapes). The web loads the same mesh: `jet/flyntro-jet.bin` + `jet/flyntro-jet.json` (exported by the `HawkerExport` unit test: `cd android && ./gradlew testDebugUnitTest --tests '*HawkerExport*'`, then copy `app/build/scene/flyntro-jet.*` to `jet/`), drawn with `JET_VS`/`JET_FS` in index.html (keep in sync with `JET_FS` in `GlobeRenderer.kt`). `buildJet()` is only the fallback if the files fail to load. `JET_SCALE` |
| Flight + camera | `startFlight`, `updateFlight`, `camSpec(z)` (near ground: side + above; high: pulled back, north up) |

## Decisions so far
- Backend: **Firebase project `flyntro`** (owner's Google account mendurb@gmail.com), **Spark free plan**. Auth: Email/Password + Google. Firestore `(default)` in **eur3 (Europe)**, Standard edition, production mode. Authorized domains: localhost, flyntro.firebaseapp.com, flyntro.web.app, **flyntro.github.io**.
- Firestore data: `users/{uid}` (public profile: name, age int 18–99, gender f|m, city, country, lat/lng of the city, bio ≤160, photo, lastSeen, accepted), `chats/{uidA_uidB}` (members sorted, lastText, lastFrom, updatedAt) with `messages` (from, text ≤500, at), `reports` (from, about, reason). Rules live in `firestore.rules` – **keep the file and the console identical** (console → Firestore → Rules → Publish).
- Finding people: real people first (online = lastSeen < 5 min, then active in the last 30 days), demo profiles only through the TEST button (FLY never shows demos; if nobody real fits it says so) (clearly labeled). Only the chosen **city** is stored, never GPS.
- Old device-only (PBKDF2) accounts no longer work with Firebase on; a stale session is logged out on load.
- Time sources must allow browser requests (CORS). `timeapi.io` and `worldtimeapi.org` are blocked, so `time.now` is first.
- Labels scale down when zoomed out and fade near the globe edge so they stay inside the globe.
- The shallow-water outline along coasts was removed on purpose (owner didn't like it).
- Chat is full screen on phones (<900px), side panel on desktop.
- Report and block is **one** button (flag icon in the chat header). Blocked people are never met again and their chat is deleted.

## Status (last updated 2026-12-01, Firebase)
Firebase is live: email/password + Google sign-in, profile form (first name, age, gender, city, bio, 18+ and Terms boxes on first save), real people on the globe, real-time chat, unread dots, server-side reports, delete account removes the profile too, installable web app (PWA).

Earlier:
Done: globe, flight and cameras, real-time day/night with sun, jet model fixes, smaller jet, full-screen chat, flags in chat, report+block, Terms + Privacy pages, login / create account (18+ and Terms+Privacy), delete account, README + CLAUDE.md, match filters (age range slider + include/exclude countries) in the bottom dock. No "Get started" screen: signed-in users see an opaque loading screen, then the globe opens by itself (map is fetched in parallel with Three.js; preconnect/modulepreload in `<head>`). Account button (top right) opens the account panel (log out, delete account, Terms, Privacy). Chat panel is opaque and has no legal links.

- Countries: `COUNTRY_LIST` (all 237 countries/territories, ISO codes → flags from flagcdn). Filters list all of them with a search box. `canon()` maps atlas names to our names.
- City in the profile is typed, not picked from a fixed list: Open-Meteo geocoding suggestions (+ local `CITY_DATA`), or "Use my location" (BigDataCloud reverse geocode). Only city, country and rounded city coordinates are stored. Both services are listed in `privacy.html`.
- Camera moves along the globe (`sphereLerp`), never through it, and is clamped above the surface.
- Contact email: mendurb@gmail.com (Terms + Privacy).

- FLY = live pairing through a small **`queue/{uid}` collection** (not through `users`): tapping FLY writes my public profile + choices (`search`: pref, age range, mode, countries, `avoid`) and `at` (server time); I listen to `queue` only while searching; `at` is refreshed every 60 s (rules: not more often than every 20 s); fresh = under 130 s; removed on stop/pair. Everyone runs the same deterministic pairing (`findPartner`: shared hash order that changes every 15 s, greedy, both sides must fit each other's choices) so two people pick each other. No timeout: the button says "Searching… tap to stop". TEST (demo) and "Fly to someone new" in a demo chat pick instantly; in a real chat it closes the chat and starts a live search. **Rules must be published** (`firestore.rules` -> Firebase console -> Firestore -> Rules) or FLY shows "database rules need an update". If the person is within ~760 km, or in the same country within ~2200 km, the jet flies the long way around the globe and lands in that city (`S.loop`).
- Chat: real chats are rendered incrementally (no re-draw, no flicker, keeps your scroll place unless near the bottom), pending messages are dimmed, a failed message returns to the input, opening a chat no longer rewrites the chat document. Viewport meta has `interactive-widget=resizes-content` so the keyboard doesn't hide the input.

- **Location is mandatory**: after sign-in `requireLocation()` locks the app (`#locGate`) until GPS is allowed; city is found only from the device (BigDataCloud reverse geocode + Open-Meteo for the city centre), the profile city is read-only and re-synced on launch/foreground (`syncLocation`). Exact GPS is never stored; profile keeps city, country and city-centre coordinates rounded to 2 decimals.
- Pairing is random but shared: everyone sorts the searchers by `hash32(uid + 15-second slot)`, greedy pairs; each search carries `avoid` (uids met in the last hour, kept in localStorage) and both sides must accept each other.

- Camera: **north is always the top of the screen** (`nw: 1` and screen-up = the world axis `(0,1,0)`, blended to local north only near the poles) The jet stays locked in the middle; one finger moves the camera around it (sideways = orbit, up/down = tilt) while the poles stay locked. It never turns by itself. **Automatic zoom only** (`autoScale`: close on the ground, farther in the air, smooth); **While the jet flies the person cannot move the view** (owner, 2026-12-03: `viewOn()` is false, the old `uv` / `applyUserView` code is unused); only the automatic zoom works (owner wants it FAR, 2026-12-03): zoom factor 0.75 on the ground, eased out while climbing up to 1.3–2.4 (long flights farther) so a whole country is in view, the jet model grows up to 2x with the zoom so it stays ~30 px wide, zoom speed ≤ 0.3/s (`wantScale` in `step`; Android `World.step`, test `AutoZoom`). Spinning the globe (explore) still works when the jet is parked. No city overview on landing.
- Contrail: a camera-facing ribbon (`updateTrail`), constant ~2-3 px wide, head glued to the jet's tail, points spaced by distance (`TRAIL_STEP`); from touchdown until the jet stops it shortens in step with the landing roll (`S.total - S.s`) and is gone exactly at the destination.

- Flight altitude: gentle S-curve (cosine) for the climb and the descent (`altAt`), climb over ~40% and descent over ~50% of the cruise distance, cruise height `hMax` up to 0.085 earth radii. No sudden rise or drop.

- Loading: the opaque loading screen only opens (`enterApp`) when the land texture is on the globe (`paintEarth` returns a promise resolved after the worker result is applied), borders are drawn, the exact time is synced (max 2 s wait, so day/night is right) and two frames were rendered. No blue-then-land pop-in.

- Start view: `requireLocation()` starts at once (`locEarly`, in parallel with the map); the loading screen waits for it (max 6 s) and `placeAt()` puts the jet, the chip and the globe camera on the person's own place, so the first thing they see is their own continent.

- The login screen uses the same opaque overlay as the loading screen (nothing of the globe, dock or "Loading…" shows behind it).

## Firebase connector
The Firebase MCP plugin can publish the rules itself: `firebase_login` (owner opens the link, checks the session id, pastes the code) -> `firebase_update_environment` (project_dir = repo, active_project = `flyntro`) -> `firebase_deploy` with `only: "firestore"` (uses `firebase.json`, which points to `firestore.rules`) -> `firebase_get_security_rules` to verify. Rules were last published on 2026-12-02 (includes `queue`). The login does not survive a new session.

## Quota plan (Firestore Spark: 50k reads, 20k writes, 20k deletes per day)
Done to stay inside it: (1) the globe shows only people online now (active in the last 15 min, max 40), fetched **once** with `getDocs` when the app opens and again after 10 min, no live listener on all users (`loadOnline`); (2) Firestore persistent cache on the device (`persistentLocalCache`) so reopening reads only what changed; (3) presence write only every 6 min and only while the app is visible (`presence`); (4) FLY uses the separate `queue` collection (heartbeat 60 s, listener only while searching); (5) chats load the newest 40 messages, "Load earlier messages" on tap; chat existence is not re-read when known; unread comes from the chat doc; (6) no write when nothing changed (location sync only on change; seen receipts at most one small write per burst); (7) optional App Check (`APP_CHECK_KEY`, needs a reCAPTCHA v3 key + registering it in the console, then enforce) and rate limits in the rules (queue refresh >= 20 s); (8) monitoring: Firebase console -> Firestore -> Usage (check daily), Google Cloud billing budget alert at 50-70 % if Blaze is ever enabled. Optional: a TTL policy on `queue` (field `at` is not a TTL field; add `expireAt` if wanted).
Read receipts: `chats/{id}.seen.{uid}` (server time the person last viewed the chat); the sender sees one tick (sent) / two ticks (seen) from the chats listener, no extra reads.

- **Logo (owner chose #39 "Boarding pass")**: a ticket outline with FLYNTRO (Manrope 800, wide tracking), a dashed stub and the top-view jet. In the app: `.tkt` on the login/loading screen, a ticket mark in the top-left chip; icons in `icons/` (`icon-192/512`, `maskable-192/512`, `apple-touch-icon`, `favicon-32`, source `icons/icon.svg`) are the ticket mark in navy on the cyan→blue gradient. The other 39 concepts were only pictures (not in the repo).

- Edge to edge: `manifest.webmanifest` uses `display: fullscreen` (fallback standalone) and `theme_color` / `theme-color` = `#030810`, so the web page fills the whole screen (no status-bar or navigation-bar strip). An already installed app must be removed and added again to pick up the new manifest. Because Android often ignores the manifest for an existing install, the app also calls `requestFullscreen` on the first tap when it runs as an installed app (unless turned off), and the account panel has a Full screen / Exit full screen button (`aFull`, remembered in `flyntro_nofs`). The top-left logo (`.tkt-s`) is 42 px high, the same as the round buttons on the right.

- **Who you fly to is a surprise** (owner, 2026-12-03): during the flight there is no name tag, no yellow dot, no name in toasts or status text, and the destination city's normal map label stays hidden (`S.hideDest`, `setDest`, `destAllowed`) until the chat has been closed; after touchdown the city name fades in above the jet (`targetLabel`, `#landLabel`; Android `LandingDraw`), and the person is only shown when the chat opens.

- **Globe has no people dots** (owner, 2026-12-03): no pink / blue dots or rings for real or demo people (`highlight()` hides all markers; the online list is no longer loaded). **No chips at the top while the jet flies** (`body.flying .status`; Android `inFlight`). Both shown again when parked.

## Android app (native, `android/`)
Kotlin + Jetpack Compose + OpenGL ES 3.0, package `com.flyntro.app`, same Firebase project and data as the web app. Targets Android 17 (compileSdk 37.1, targetSdk 37), runs on Android 8.0+. In-app updates (Updater.kt). Version history and build steps in `android/PROGRESS.md`. Plan, code map and release steps: `android/PROGRESS.md`. APK: https://flyntro.github.io/flyntrorepo/download/flyntro.apk (+ `download/android-version.json` for the in-app update notice). Signing key is NOT in git (owner has it). Any web feature change should also be made in the Android app.

## TODO (next)
- Moderation: review `reports` in the Firebase console; maybe a simple admin view. Ban = delete the user's profile and disable the account in Firebase Auth.
- Delete a user's messages on account deletion (needs Cloud Functions = Blaze plan, or a manual cleanup).
- Camera: owner found the takeoff/landing angle "bad" at times; the current setting is farther and higher. Ask what they want if they complain again.
- Test the native Android app on a real phone; Play Store listing (data safety form, content rating, account deletion URL).
- Optional: "unblock" list, night-side city lights.

## How to test (no test suite)
Playwright + Chromium are installed in the cloud sandbox. Serve the folder with a tiny Node/Python HTTP server, open `http://localhost:PORT/` at 420x800, click `#start` ("GET STARTED"), then `#flyBtn`, wait for `#sheet.open`. Syntax check: extract the last `<script>` and run `node --check`. Remember `file://` breaks the Web Crypto and fetch calls.
