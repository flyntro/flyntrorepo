# Task for the local session: fix the Data safety form, then send 1.2.0 for review

Prepared 2027-01-01. App: **Flyntro** (`com.flyntro.app`), Play Console, in the owner's Chrome (already signed in).
Talk to the owner in **Albanian**, short and plain.

## What happened
- Google refused version **1.2.0 (versionCode 1085)** on Jan 1: *Data safety section: Invalid Data safety form. Precise location not declared.*
- The version before it is still on Google Play. Nothing was removed.
- The fix is **only the form**. No new build, no change in the app. 1.2.0 already waits in Publishing overview as "Production" (1 change).
- Why the declaration is right: the app reads GPS, and the position it sends to find the city is rounded to about 2 km. Google calls every area under 3 square km "precise", and in the north the rounded area is smaller than that.

## Steps
1. Open Play Console > Flyntro > **Policy and programs > App content > Data safety > Manage**
   (or Policy status > the issue > Go to Data safety).
2. Before changing anything, open the preview or go through the pages and **write down what is filled in now**, above all the answers of **Approximate location**.
3. Press **Next** until **Data types**. Under **Location** tick **Precise location**. Keep **Approximate location** ticked.
4. In **Data usage and handling** open **Precise location** and fill in:

   | Question | Answer |
   |---|---|
   | Collected, shared, or both? | **Collected** only (not Shared) |
   | Processed ephemerally? | **No** |
   | Required or optional? | **Required** (users can't turn off this data collection) |
   | Why is it collected? | **App functionality** only |

   If Approximate location has other answers than these, do not change it: stop and show the owner both.
5. Change **nothing else**: Photos, Device or other IDs, Email, Name, User IDs, Messages and the rest stay as they are.
6. Press **Next** to the last page (Preview). Check that Location shows Approximate **and** Precise. **Show the owner this page and wait for the OK**, then press **Save**.
7. Open **Publishing overview**. Under "Changes not yet submitted for review" there must be **2 changes**: **Production** (1.2.0) and **Data safety** (it may be called App content).
   - Only Production there: the form was not saved. Go back to step 1. **Do not send.**
   - Only Data safety there: do not send, tell the owner.
   - If a third change is listed that nobody here made: do not send, tell the owner.
8. **Show the owner this page and wait for the OK.** Then press **Submit 2 changes for review** and confirm.
9. Check that both now stand under "Changes in review".

## Do not
- Do not choose Option 2 (remove the functionality) or Option 3 (**Unpublish**, it takes the app off Google Play).
- Do not submit an appeal (5 to 8 days, not needed).
- Do not press "Save for later" on Production: 1.2.0 would not be sent.
- Do not upload a build and do not start the GitHub workflow "Google Play release".
- Do not change the "Location permissions" declaration. Only read whether App content shows a problem or a new request there, and report it.

## Report back (in Albanian, the owner passes it to the cloud session)
- Data safety: Precise location added, yes or no, with the answers used, and what Approximate location says.
- Publishing overview: which changes are in review, and the time they were sent.
- The state of the "Location permissions" declaration.
- Anything that looked different from this file.
