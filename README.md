# Quran Baanto

Quran Baanto is a calm, offline-first Android application for organizing Qur'an Khatm and Amal distributions among families and groups, with an integrated Mushaf reader, optional real-time online rooms via Google Cloud Firestore, and a permissionary, non-intrusive server support ad model.

## Download

- **Website:** https://quran-baanto.netlify.app (what the app does, FAQs, install steps)
- **Download page:** https://quran-baanto.netlify.app/download/
- **Uptodown:** https://quran-baanto-562323.en.uptodown.com/android
- **Latest release:** [github.com/the1hamzaa/quran-baanto/releases/latest](https://github.com/the1hamzaa/quran-baanto/releases/latest)

Free, for Android 7.0 and newer. Made by [Hambasy Studios](https://hambasy.netlify.app).

---

## Core Features

- **Offline-First Architecture**: All Qur'an text, distribution plans, participant details, and reading bookmarks are stored and processed locally on device in the app's private storage (sandboxed from other apps and protected by Android's device encryption). Local data is excluded from cloud backups.
- **Fair Rotation Engine**: Automatically shifts monthly Khatm assignments so every participant cycles through different Paras without overlapping or circular splitting.
- **Online Rooms (Cloud Sync)**: Create or join live shared rooms with a room code (e.g. `QBM-7K2P9XQA`) or QR code, syncing claims across devices in real time with Google Cloud Firestore. Host and admin powers are enforced server-side by Firestore security rules.
- **Permissionary Server-Support Ads**:
  - Zero Ads on Qur'an Reader
  - Zero Ads on Home Screen
  - Zero Banner Ads on Distribution Screens
  - A voluntary 30-second sponsored message is suggested only when creating or joining an online room to help cover server bandwidth. Users can decline with zero penalty.
- **Security**: All network traffic over HTTPS/TLS with cleartext HTTP blocked, data excluded from backups/device transfer, rooms unlistable and keyed by a hash of their code, and role checks (host / admin / member) enforced in `firestore.rules`.
- **Instant Sharing**: Generate clean, formatted summaries organized by assigned Paras with Gregorian and Islamic (Hijri) dates for WhatsApp, Telegram, and SMS.
- **Adaptive Visuals**: Modern Material 3 interface with Dark/Light theme support, edge-to-edge layout, and responsive typography.

---

## Build Instructions

### Prerequisites
- JDK 21 (or JDK 17+)
- Android SDK Platform 36 and Build-Tools 36.0.0

### Local Build
```bash
# 1. Build Debug APK
./gradlew assembleDebug

# 2. Build Release Bundle (AAB for Google Play)
./gradlew bundleRelease

# 3. Run Unit Tests
./gradlew testDebugUnitTest
```

### Firestore rules

The security rules live in `firestore.rules` and are tested in `firestore-tests/` (runs in CI).

```bash
# Run the rules tests locally (needs Node 20+ and Java 17+)
cd firestore-tests && npm install && npm test

# Deploy the rules to the live project (after `npm i -g firebase-tools` and `firebase login`)
firebase deploy --only firestore:rules
```

**Important:** rule changes only take effect after you deploy them. Editing the file alone changes nothing on the live database.

### Releasing

See [RELEASE.md](RELEASE.md) for the upload key, the signed bundle, and the Play Console answers.

