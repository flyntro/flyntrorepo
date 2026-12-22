# Flyntro: apply for production on Google Play

> Shqip, për pronarin: ky skedar është për sesionin lokal të Claude, që aplikon për production me shtesën e Chrome.
> Aty janë përgjigjet e formularit "Apply for production" dhe hapat. Asgjë nuk dërgohet pa e pa ti më parë.

Prepared 2026-12-22. App: **Flyntro** (`com.flyntro.app`), version **1.0.0** (versionCode 1078, on Closed testing / alpha).

## Instructions for the local Claude session (Chrome extension)

1. Open https://play.google.com/console, then the app **Flyntro**, then **Dashboard**.
2. Check the requirement box "Apply for production":
   - at least **12 testers opted in** to the closed test for **14 days in a row** (testers came from twelvetesters.com + the group `flyntro-testers@googlegroups.com`);
   - if the 14 days are not done yet, **stop**: tell the owner how many days and testers Play shows. Do not apply.
3. Before applying, check that nothing under **Dashboard > "Finish setting up your app"** or **Policy > App content** is red or unfinished:
   - Privacy policy: `https://flyntro.com/privacy`
   - App access: login needed; two test accounts with instructions (see below); ask the owner for the login details, never invent them
   - Ads: **No ads**
   - Content rating: done (questionnaire)
   - Target audience: **18 and over only**
   - Data safety: Approximate location, Photos, Device or other IDs, Email, Name, User IDs, Other info (age, gender), Messages; encrypted in transit; deletion possible
   - Account deletion URL: `https://flyntro.com/delete-account`
   - Government apps: No; Financial features: No; Health: No; News: No
   - Store listing: icon, feature graphic, 8 phone screenshots, short and full description (texts in `play-store/listing.md`)
4. Click **Apply for production** and fill the form with the answers below. Paste them exactly. If a box has a smaller limit, shorten without changing the facts.
5. **Before pressing Submit, show the owner the filled form and wait for their OK.** Then submit.
6. After Google approves (it can take up to 7 days; Play sends an email):
   - Production > **Create new release** > **Add from library** > choose versionCode 1078 (1.0.0), or **Promote release** from Closed testing;
   - Release notes: copy `play-store/whatsnew/whatsnew-en-US`;
   - Countries: all (or what the owner says);
   - Show the owner the release page, and only after their OK: **Start rollout to Production**.
   - (Alternative: the cloud session can start the GitHub workflow "Google Play release" with `track: production`.)

Rules for every text: US English, no dating words (match, date, dating, single, crush, love), no arrows "→".

## Form answers

### Part 1: About your closed test

**How easy was it to recruit testers for your app?**
Choose: *Neither easy nor difficult* (we used twelvetesters.com plus a public Google Group).

**Describe the engagement you received from testers during your closed test.**
> Testers installed Flyntro from the closed test, created accounts with email or Google, allowed location, used FLY to get connected live with other testers around the world and chatted with them. Several used profile photos, the blue tick selfie check and the language setting. Play vitals showed 0 crashes and 0 ANRs.

**Provide a summary of the feedback that you received from testers. Include how you collected the feedback.**
> We collected feedback through twelvetesters.com, our tester group and the in-app "Report a problem or send feedback" form. Testers said the app looks great, especially visually. Two problems were reported: Google sign-in showed "no credentials available" for some people, and some could not confirm their email.

### Part 2: About your app

**Who is the intended audience of your app?**
> Adults (18+) who want to meet people from other countries for friendship, language practice and culture exchange. Flyntro is not for children: sign-up needs an 18+ confirmation and agreement to our Terms and Privacy Policy.

**Describe how your app provides value to users.**
> Flyntro shows a live 3D globe. Tap FLY and a jet takes you to a real person who is searching at the same moment somewhere in the world, then a chat opens. People make friends, practice languages and learn about other cultures. Verified profiles, reports, blocking and moderation keep it safe. The app speaks 24 languages.

**How many installs do you expect your app to have in your first year?**
Choose: *1,000 to 10,000* (unless the owner says otherwise).

### Part 3: Your production readiness

**What changes did you make to your app based on what you learned during your closed test?**
> We fixed Google sign-in ("no credentials available") by registering every Play signing key. For email confirmation we explained why throwaway and generated addresses are refused, added a 1-hour grace period, our own clearer emails in 24 languages and a fresh check after confirming. We also added 24 languages, in-app updates and stricter security rules.

**How did you decide that your app is ready for production?**
> All issues found by testers are fixed and confirmed by them ("Google sign-in solved, it works"). Play vitals report 0 crashes and 0 ANRs, our automated tests for pairing, chat, photos, verification, moderation and security all pass, and the privacy policy, account deletion page and content rating are complete.

## Background for the answers (facts, do not paste)

- Tester feedback received (owner, 2026-12-22):
  1. "Your app looks great, especially visually."
  2. "I still can't verify my email." Cause: Flyntro refuses throwaway / generated email services on purpose (against fake accounts; same list in the app, `data/Accounts.kt` and `firestore.rules`). The tester used such an address. Changes: grace hour (1 h without confirming), own emails through Resend in 24 languages, fresh sign-in token after confirming.
  3. "Issue sign in by Google solved. It works." Cause: some users got "no credentials available"; fixed by adding all Play app signing SHA-1 / SHA-256 to Firebase and using `GetSignInWithGoogleOption` (2026-12-08).
- Play vitals (run 2026-12-22): 0 crashes, 0 ANRs.
- Version history during the test: 1.15 (fake-account protection) to 1.20.56; renamed 1.0.0 for production (versionCode keeps growing, now 1078).
- Live pages: https://flyntro.com/privacy, /terms, /delete-account, /child-safety.
