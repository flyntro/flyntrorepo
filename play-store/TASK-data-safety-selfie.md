# Task for the local Chrome session: Play Console → Data safety (verification selfie)

Owner (Albanian): "Kryeje këtë në Play Console me Chrome." Reply to the owner in Albanian, short.

App: **Flyntro**, package `com.flyntro.app`, Google Play Console (owner's account, already signed in in Chrome).

## Why
Since 2026-12-11 the app has a **blue tick (verified profile)**: the user may take a **selfie doing a random pose**.
The selfie goes to our own server (Cloudflare Worker `photos.flyntro.com`), is seen **only by the admin** to compare
with the profile photos, and is **deleted right after the review** (approve or refuse). It is optional.
`privacy.html` (https://flyntro.com/privacy.html) already says this. Only the Play Data safety form is missing it.

## Steps
1. Play Console → Flyntro → **Policy and programs → App content → Data safety** → **Manage** / **Edit**.
2. Go to **Data types**. **Photos and videos → Photos** is already ticked (profile photos). Keep it ticked.
   Do not untick anything else (Approximate location, Device or other IDs stay as they are).
3. Open the details of **Photos** and set/check:
   - **Collected**: Yes. **Shared**: No (it goes only to our own server, no third party).
   - **Processed ephemerally?** **No** (the selfie is stored until the admin reviews it).
   - **Required or optional?** **Optional** (users can choose).
   - **Why is it collected?** keep **App functionality** and **Account management**, and **add Fraud prevention, security, and compliance**
     (the selfie proves the person is the one in the photos, against fake profiles).
4. Check the earlier pages are still right: data **encrypted in transit = Yes**; users **can request deletion = Yes**
   (Settings → Delete account, and https://flyntro.com/delete-account.html if that page is listed).
5. **Next → Save**. Then **Publishing overview → Send changes for review** (if it asks).
6. While on **Publishing overview**: check that the new **store graphics** (icon, feature graphic, 8 screenshots, uploaded 2026-12-11)
   and **Alpha 1.20.25+** are in review or approved. Report what it shows.

## Rules
- Do not change anything else (store listing text, prices, countries, testers, App Check, anything in Firebase/Cloudflare).
- Never paste secrets anywhere. Never press "Enforce" in App Check.
- If Play Console asks something not covered here, stop and ask the owner.
- When done: in the repo, remove the Play Console line from the **TODO** in `CLAUDE.md`
  ("Play Console data safety: add that a selfie may be collected…"), commit with the session's attribution lines,
  and push: `git push -q origin claude/new-session-9obd4f && git push -q origin HEAD:main`
  (pull first: `git pull -q origin main`). No `./bump-version.sh` needed (no web change).
