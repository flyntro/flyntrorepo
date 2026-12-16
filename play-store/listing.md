# Flyntro – Google Play Console (everything to fill in)

Package: `com.flyntro.app` · bundle: `flyntro-1.13.6.aab` (versionCode 27, target SDK 37) · build: `cd android && ./gradlew bundlePlay`
Website: https://flyntro.com · Privacy Policy: https://flyntro.com/privacy.html · Terms: https://flyntro.com/terms.html
Account deletion page: https://flyntro.com/delete-account.html · Contact email: mendurb@gmail.com

## Store listing (English – United States)
**App name (max 30):** Flyntro: Meet People Worldwide

**Short description (max 80):**
Meet people worldwide: fly across the globe, chat and make friends.

**Full description (max 4000):**
Flyntro turns meeting people into a journey. Tap FLY and your private jet takes off across a real 3D globe and lands in the city of someone new – a person from another country who is looking to chat right now.

How it works
• Choose who you would like to meet: women, men or everyone, an age range and the countries you want (or want to skip).
• Tap FLY. The jet takes off, climbs over the real Earth, with real day and night, and flies to a person who is searching at the same moment.
• Land, say hello and chat in real time. See when your message is delivered and seen.
• Want someone else? Fly again to meet another person.

Made for friendship, languages and cultures
• Practice a language with a native speaker.
• Learn about food, music, holidays and everyday life in other countries.
• Make friends in places you may visit one day.

A surprise every flight
You do not see who you are flying to until you land – only the city. Real people, real time, no endless scrolling.

See the world as you fly
• A beautiful 3D globe with real day and night, country names, city names and a contrail behind your jet.
• Local time of the city you land in, with summer and winter time handled for you.
• Choose a 12-hour or 24-hour clock in Settings.

Safe and respectful
• Flyntro is for people aged 18 and older.
• Report and block anyone with one tap – blocked people are never shown to you again.
• We only use the city you are in, never your exact position. You can delete your account and profile at any time in the app.
• Never send money, passwords or codes to anyone you meet.

Free to use. No ads.
Questions or feedback: mendurb@gmail.com

## Graphics (in the zip)
| Item | File |
|---|---|
| App icon 512×512 | `icon-512.png` |
| Feature graphic 1024×500 | `feature-graphic-1024x500.png` |
| Phone screenshots (1080×1920, 8) | `phone-1-login.png` … `phone-8-settings.png` (new logo, 2026-12-10; made with Playwright against the emulators, profile photos from Unsplash) |
Tablet screenshots (7"/10") are optional; add them if you want the app promoted on tablets.

## App content
* **Category:** Social · **Tags:** Social, Communication, Travel · **Store listing contact:** email mendurb@gmail.com, website https://flyntro.com
* **Target audience:** 18 and over only (not for children). **Ads:** No ads. **App access:** login required → give the reviewers a test account (see "App access" below).
* **Content rating (IARC questionnaire):** category *Social / Communication*. Answer **No** to violence, sexual content, profanity, drugs, gambling. Answer **Yes** to "users can interact or exchange content" and "shares the user's location with other users" (city only). Expected result: Teen / 12+ or Mature 17+ depending on region; this is normal for chat apps.
* **Financial / health / government / news / COVID apps:** none of them. **Data deletion:** account deletion in the app (Account → Delete account) and at https://flyntro.com/delete-account.html
* **Permissions explained:** location (precise and approximate) – GPS first, the network location when there is no GPS fix; only used to find your city, foreground only, the exact position never leaves the phone (rounded to about 2 km) and is never stored; internet and network state – to talk to the servers. (The Play build has no "install packages" permission and no self-updater.)

### App access (for the reviewers)
There is no TEST button or demo profile any more (2026-12-16). Create **two** test accounts in the app (e.g. `play.review1@…` and `play.review2@…`), and put both in Play Console > App content > App access. Explain: "Log in with account 1 on one device and account 2 on another (or the website flyntro.com on a phone), allow location on both, tap FLY on both at the same time: they are connected and a chat opens."

## Data safety form
Data is encrypted in transit: **Yes**. Users can request data deletion: **Yes** (in app + URL above). Data is **not sold**. Data is **not shared** with third parties (Google Firebase and Cloudflare act as service providers/processors for us).
| Data type | Collected | Why | Optional? |
|---|---|---|---|
| Email address | Yes | Account management | Required |
| Name (first name) | Yes | App functionality, shown to others | Required |
| User IDs | Yes | Account management | Required |
| Other info: age, gender | Yes | App functionality (who you can meet), shown to others | Required |
| Approximate location (city and its rounded coordinates) | Yes | App functionality | Required |
| Precise location | **No.** The app reads GPS (precise) on the phone, but the position is rounded on the device to about 2 km before it is sent anywhere and never stored, so precise location is not collected (do not tick) | – | – |
| Photos (up to 4 profile photos the user adds; view-once photos sent in chats, deleted when opened or after 7 days; profile picture from Google sign-in) | Yes, optional | App functionality, Account management | Optional |
| Messages (in-app chat) | Yes | App functionality | Required for chat |
| Other user-generated content (bio, reports) | Yes | App functionality, safety | Optional |
| Device or other IDs (SHA-256 hash of the Android ID) | Yes | Fraud prevention, security (one account per device) | Required |
Nothing else: no contacts, no files, no audio, no health, no financial data, no analytics, no advertising ID (only the hashed device ID above), no crash-report SDK.

## Release
1. Play Console → Create app → name above, default language English (United States), App, Free, accept the declarations.
2. Set up the app: privacy policy URL, app access, ads (No), content rating, target audience (18+), data safety, government/financial (No), account deletion URL.
3. Main store listing: texts above + graphics from the zip.
4. Production (or Internal testing first) → Create release → **Play App Signing: keep it on and, when asked, upload the existing upload key / let Play use the key you registered** → upload `flyntro-1.13.6.aab` → release notes: "First release." → Review and roll out.
5. Every next upload needs a **higher versionCode** (raise it in `android/app/build.gradle.kts`, then `./gradlew bundlePlay`).
New personal developer accounts must run a **closed test with 12+ testers for 14 days** before production is allowed.

## Release notes ("What's new")
`play-store/whatsnew/whatsnew-en-US` (max 500 characters, US English) is uploaded with every release by `.github/workflows/play-release.yml`. **Rewrite it for every version** before tagging.
