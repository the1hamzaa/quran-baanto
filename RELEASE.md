# Releasing Quran Baanto to Google Play

## Easiest: build on GitHub (no Android Studio needed)

### A. Add your secrets (one time)

1. On your laptop, open **PowerShell**, then run this (change the path to wherever your `.jks` is). It copies the key file to your clipboard as text:
   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("C:\Users\YOURNAME\keys\quran-baanto-upload.jks")) | Set-Clipboard
   ```
2. On GitHub, open the repo → **Settings → Secrets and variables → Actions → New repository secret**, and add each of these:

   | Name | Value |
   |---|---|
   | `UPLOAD_KEYSTORE_BASE64` | paste the clipboard from step 1 |
   | `STORE_PASSWORD` | your keystore password |
   | `KEY_PASSWORD` | the same password (for this key type) |
   | `KEY_ALIAS` | `upload` |
   | `ADMOB_APP_ID` | from AdMob → Apps → App settings (`ca-app-pub-…~…`) |
   | `ADMOB_ROOM_REWARDED_AD_UNIT_ID` | your rewarded ad unit (`ca-app-pub-…/…`) |
   | `ADMOB_FREEZE_REWARDED_AD_UNIT_ID` | your second rewarded ad unit (or the same one) |

   Secrets are encrypted. GitHub hides them in logs, and nobody (including you) can read them back after saving.

### B. Build

Repo → **Actions → Release (signed AAB) → Run workflow**. After about 10 minutes, open the run and download the `.aab` from **Artifacts** (unzip it first). That's the file you upload to Play.

The run checks things in order and stops with a plain message if something is wrong, for example "Wrong STORE_PASSWORD" or "Missing repository secret". It also prints your upload key's SHA-1 fingerprint, in case Firebase asks for it.

Before every new release, raise `versionCode` (and `versionName`) in `app/build.gradle.kts`.

### Need a new key and don't have Android Studio?
Install Java with `winget install EclipseAdoptium.Temurin.21.JDK` in PowerShell, open a **new** PowerShell window, then run `keytool -genkey -v -keystore $HOME\keys\quran-baanto-upload.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload` (make the `keys` folder first with `mkdir $HOME\keys`).

---

## Alternative: build on your own computer (needs Android Studio or the Android SDK)

## 1. Create the upload key (one time only)

The upload key proves to Google that a new version really came from you. **If you lose it or its password you can't publish updates** until Google resets it, which takes days. Keep the `.jks` file and the passwords in two safe places, for example a password manager plus a USB drive or private cloud folder. Never put it in the project folder or on GitHub.

On Windows (PowerShell). `keytool` ships inside Android Studio:

```powershell
mkdir $HOME\keys
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkey -v `
  -keystore $HOME\keys\quran-baanto-upload.jks `
  -keyalg RSA -keysize 2048 -validity 10000 -alias upload
```

It asks for a keystore password, your name/organisation/country (any honest values), and a key password. You can make the key password the same as the keystore password.

> If ChatGPT already helped you make a `.jks` and you still know its passwords and alias, you can use that one instead. If you're not sure about the passwords, make a fresh one. Nothing has been uploaded to Play yet, so nothing is tied to the old key.

## 2. Tell Gradle where the key is

Create a file called `keystore.properties` in the project root, next to `settings.gradle.kts`. It is already in `.gitignore`, so git won't commit it:

```properties
KEYSTORE_PATH=C:/Users/YOURNAME/keys/quran-baanto-upload.jks
STORE_PASSWORD=your-keystore-password
KEY_ALIAS=upload
KEY_PASSWORD=your-key-password
```

(Use forward slashes `/` in the path.) Environment variables with the same names also work and take priority.

## 3. Put your real AdMob IDs in `.env`

Copy `.env.example` to `.env` and replace the three `ca-app-pub-3940256099942544…` values with your real IDs from the AdMob console (App ID, plus the rewarded ad unit IDs). The release build **refuses to run** while test IDs are still there, because test ads earn nothing.

## 4. Build the signed bundle

```powershell
.\gradlew.bat :app:bundleRelease
```

Output: `app\build\outputs\bundle\release\app-release.aab`. That's the file you upload to Play.

If the build stops with "Release build blocked", the message says exactly what's missing.

Before each new upload, raise `versionCode` (and `versionName`) in `app/build.gradle.kts`. Play rejects a code it has already seen.

## 5. Play App Signing

When you create the first release in Play Console, accept **Play App Signing** (the default). Google keeps the real app-signing key, and your `.jks` is only the *upload* key, so if you ever lose it, Google can reset it.

---

## Play Console: App content answers

### Privacy policy
URL: `https://the1hamzaa.github.io/quran-baanto/privacy-policy.html`. Turn this on in GitHub: repo **Settings → Pages → Source: Deploy from a branch → main / `/docs`**. 

### Ads
Contains ads: **Yes**.

### Advertising ID
Does your app use advertising ID? **Yes**. Purposes: **Advertising or marketing**, **Analytics**, **Fraud prevention, security, and compliance**.

### Target audience
Choose **13+** (or 18+). If you include under-13 age groups, the app falls under the Families policy, which brings extra rules for AdMob.

### App access
All functionality is available without special access (there's no login).

### Data safety

General questions:
- Does your app collect or share any of the required user data types? **Yes**
- Is all user data encrypted in transit? **Yes**
- Do you provide a way for users to request that their data is deleted? **Yes**. In-app: Settings → Delete Cloud Profile & Reset Anonymous ID. Web: the email address in the privacy policy.

Data types:

| Category → type | Collected | Shared | Optional? | Purposes |
|---|---|---|---|---|
| Personal info → **Name** (display name, names entered in rooms) | Yes | No | Optional | App functionality |
| Device or other IDs (Firebase anonymous ID, Advertising ID) | Yes | Yes (Google, for ads) | Required | App functionality, Advertising, Analytics, Fraud prevention |
| Location → **Approximate location** (AdMob, from IP address) | Yes | Yes | Required | Advertising, Analytics, Fraud prevention |
| App activity → **App interactions** (AdMob) | Yes | Yes | Required | Advertising, Analytics |
| App info and performance → **Crash logs, Diagnostics** (AdMob) | Yes | Yes | Required | Analytics, Fraud prevention |

"Required" is used for the AdMob rows because the app preloads ads at launch, so this data is collected even if the user never watches an ad. Data processed by Firebase/AdMob on your behalf counts as "collected". "Shared" is for data sent to Google for its own advertising purposes.

---

## Ad consent for Europe (EEA, UK, Switzerland)

The app shows Google's consent form where the law requires it, but **you have to create the message once** in AdMob: **Privacy & messaging → European regulations → Create message**, select this app, and publish it. Until you do, choose not to distribute in the EEA, UK and Switzerland in Play Console. Outside those regions, nothing extra is shown.

## The 12-tester rule (new personal accounts)

New personal developer accounts must run a **closed test with at least 12 testers opted in for 14 days in a row** before production is unlocked. Testers have to opt in through the Play testing link and install from Play.

1. Create the app → **Testing → Closed testing** → create a track → upload the `.aab`.
2. Add 12–15+ Gmail addresses (family, friends, debate/council people), or use a Google Group.
3. Send them the opt-in link. They tap **Become a tester** and install from Play.
4. Keep them installed for 14+ days. Push one or two updates during that time (it helps the review).
5. **Apply for production** and answer the questions about your test.

## Note for v1 users

v1 was sideloaded from the landing page and signed with a different key. If v1 used the same package name (`quran.baanto`), those users must **uninstall v1 before installing from Play**, or Android will refuse with "App not installed". Say this on the landing page.

## Telling people to update

The app reads `app-version.json` from `main` (on launch and whenever it comes back to the front, at most every 6 hours):

- `latestVersionCode` / `latestVersionName`: a full release updates these automatically. Anyone on an older version gets a "Quran Baanto X is out" prompt. They can tap Later, and it won't ask again until the next version.
- `minSupportedVersionCode`: change this by hand. Anyone below it gets a full screen they can't get past until they update. Only raise it when old versions would break something for everyone, e.g. after changing the Firestore rules or data format.

Test builds (`test_build` ticked) never touch this file.
