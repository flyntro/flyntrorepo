# Flyntro tests (not part of the app)

Tests for FLY (live pairing) and the real-time chat, run against the **Firebase emulators** (demo project `demo-flyntro`, no real data, no quota).
They use the real code from `index.html`, so they test what users run.

## Setup (once)
```
cd tests && npm install && cd ..
```
Java 17+ is needed for the Firestore emulator (the Android build uses it too).

## Start the emulators (repo root, keeps running)
```
npx --prefix tests firebase emulators:start --only firestore,auth --project demo-flyntro
```
They use `firestore.rules` from the repo (settings in `firebase.json` → `emulators`).

## Tests
| Command | What it checks |
|---|---|
| `node tests/flytest.mjs` | FLY protocol with many simulated web clients: pairs are mutual, nobody is paired twice, filters (gender, age, countries, "met in the last hour") on both sides, stop/pause/new session, no leftovers in `queue` (14 checks) |
| `node tests/flights.mjs` | 10 FLY flights without the blue tick: the count only goes up by one, only the owner reads it, the search (queue) is refused at 10 until `users.vf`, deleted only after the profile |
| `node tests/chat-rules.mjs` | Rules for chats and reports (83 checks): each person writes only their own messages (one new one per write, in the known shape and size), `seen`, `h` and "left the chat", the last message only as their own, the FLY handshake only step by step (ask from me, ok/no only from the person asked, ok within 2 minutes, x only from the asker, only the known fields in it), a new chat doc holds only `members` (sorted)/`fly`/`updatedAt`, reports and warnings only from trusted accounts, with 4 fields and only about someone FLY paired them with |
| `node tests/fakes.mjs` | Unconfirmed and throwaway emails cannot write a profile, search, read the searchers or chat; the first hour without a confirmed email; one device = one account, also while its account is paused; profile fields and times (39 checks) |
| `node tests/photos-e2e.cjs` | Two browsers: A adds 2 profile photos (photos.flyntro.com is faked in the browser, it checks the token), `users.pics` is saved, B sees the photo in the chat header and the gallery, removing a photo works |
| `node tests/admin.mjs` | Rules for moderation (35 checks): only the admin uid reads/handles reports, writes `mod`/`modlog`, edits other profiles, bans devices; a user reads only their own `mod` and may only set `ack`; a closed or paused account cannot write profile/queue/chats; a pause that ended does not block; what the photos server reads over REST with a person's own token (404 = nothing there, 403 = not allowed) |
| `node tests/admin-e2e.cjs` | Three browsers (Arta, Bora, admin `admin@test.dev` created with the admin uid): Bora reports Arta, the admin sees it in Settings → Administrator, warns (Arta sees the warning once), pauses (Arta gets the lock screen and cannot write), reopens, history and people search. `SHOTS=<folder>` |
| `node tests/chat-e2e.cjs` | Two real browsers (Playwright + Chromium, at 420x800): sign up, profile, FLY, landing, chat both ways, ✓/✓✓, unread, reload, chat list, 30 quick messages in order, one write per message; Report and block leaves the chat for the other person too (also for someone blocked on another device), "Online status" off takes the time out of the profile |
| `node tests/prefs-e2e.cjs` | Settings, filters and lists live in the account: they come back on another device, and changes of two devices that did not see each other are put together (nobody is lost from the blocked list) |
| `node tests/device-e2e.cjs` | A second account on a device that has one already is deleted at once; the lock screen names the owner; closed and paused devices |
| `node tests/xss-e2e.cjs` | HTML in every text another person controls (profile fields, messages, replies) shows as text and never runs |
| `node tests/unfriend-e2e.cjs` | Two browsers: back button left in Chats, press and hold menu, Unfriend only for friends, No/Yes, Delete chat = leave ("Arta left the chat" + no message box for the other), then the other deletes too, 24 h FLY cooldown on both. `SHOTS=<folder>` saves screenshots |
| `node tests/landing.cjs` | No emulators needed, about 10 s. The pages before the app (`landing/`): which device and language gets which page (computers, Android, iPhone, installed app, Googlebot), then all 23 pages at 8 sizes: everything fits, the headline is as big as it can be, links, pictures, languages and data in the head are right. `SHOTS=<folder>` saves pictures |
| `node tests/start-e2e.cjs` | One browser: slow location at start (the profile loads at once, the globe opens, FLY tapped early says "Finding your location…" and starts by itself), a location request that never answers (lock screen with a hint after 12 s, its button asks again), no position from the phone (the city comes from the internet connection), a busy city service (the city of the last time counts while the person is near it), Delete account long after signing in removes nothing and says "log in again", right after signing in it deletes the account. `SHOTS=<folder>` saves screenshots |
| `node tests/verify-e2e.cjs` | Blue tick: a user asks for a pose, sends a selfie (the photos Worker is faked), the admin sees selfie + pose + profile photos in the Verify tab, approves (the tick shows, the selfie is gone) or refuses with a reason; also the 1-hour email grace sheet (GOT IT locked 10 s). `SHOTS=<folder>` |
| `cd android && FLYNTRO_PEER=$PWD/../tests/webpeer.mjs ./gradlew testDebugUnitTest --tests '*FlyEmulatorTest*'` | The Android code (`Fly.kt`, `ChatDoc`) together with the web code (`webpeer.mjs`, run by node): Android asks the web, the web asks Android, both at once, pause/resume/stop; messages arrive both ways |
| `cd android && FLYNTRO_ADMIN_TEST=1 ./gradlew testDebugUnitTest --tests '*AdminEmulatorTest*'` | The real Android Admin page: New and People 10 at a time, Show more, no second reading (pictures `build/admin-new.png`, `admin-people.png`) |

## Screens and sheets of the Android app (no emulator, about 35 s)
`cd android && ./gradlew testDebugUnitTest --continue` draws the real screens with Robolectric. `Frames.kt` opens a page, lets time pass frame by frame (`run`),
touches it (`tap`, `drag`) and writes pictures to `android/app/build/*.png`. Never wait for "idle" in these tests: a page with an endless animation is never idle.
`SheetProbe` checks what a finger does (scroll, drag to close, Back, reply, jump to a quoted message), `LangShot` shows the tight places in all 23 languages.

## The real Android app on an emulator (build type `emu`, never shipped)
The release code (R8 on) talks to the Firebase emulators and to `tests/android-proxy.mjs`, which answers for BigDataCloud, Open-Meteo, time.now and the photos Worker.
1. `node tests/android-proxy.mjs --ca` (once: a test certificate, not in git), then `cd android && ./gradlew assembleEmu -x lintVitalEmu -x lintVitalReportEmu -x lintVitalAnalyzeEmu`.
2. Start the Firebase emulators (above) and `node tests/android-proxy.mjs` (port 8899).
3. Start an Android emulator. Without `/dev/kvm` (cloud sandbox): `emulator -avd <name> -accel off -no-window -gpu swiftshader_indirect`, an x86 image of Android 8.0
   without Google services (`system-images;android-26;default;x86`) starts in about 2 minutes and is quick enough; with `google_apis` it took about 10 minutes and was slow (2026-12-31).
   It has no WebView, so links that open the browser stop its test browser: that is the emulator, not the app.
4. `adb shell settings put global http_proxy 10.0.2.2:8899`, `adb install -r android/app/build/outputs/apk/emu/app-emu.apk`; touch and look with `adb shell input tap …` and
   `adb exec-out screencap -p`. A second person can be the web app in a browser on the same Firebase emulators.

`FlyEmulatorTest` is skipped unless `FLYNTRO_PEER` is set. It uses Robolectric; without internet access to Maven Central set
`ROBOLECTRIC_DEPS` to a folder with `android-all-instrumented-14-robolectric-10818077-i7.jar`.

`flytest.mjs` and `webpeer.mjs` run blocks cut out of `index.html` (FLY, chats, sending) with small stand-ins for what those
blocks use from the rest of the page: the language helpers (`T`, `lName`, `LOC`), `okPhoto`, `cutTxt`, the flight count (`flightsN = 0`
in `setMe`), `pushNotify`, `frEvent`, `leaveBlocked` and page elements (`dummyEl`). When those blocks start to use another name from outside, give both files a
stand-in for it, or the cross test silently stops pairing (2026-12-22: `webpeer.mjs` had no `flightsN`, so its FLY waited
for ever and `FlyEmulatorTest` timed out).

The browser tests (`*-e2e.cjs`) fake BigDataCloud and Open-Meteo (`geo-mock.cjs`): BigDataCloud bans an address that calls its free client API from a server, and Open-Meteo answers 429 when one address asks too often.
