<div align="center">

<img src="docs/images/icons.png" width="420" alt="APKOrbit launcher icons, one per theme">

# APKOrbit

**English · [العربية](README.ar.md)**

**A glassy Android app store for Google Play apps, powered by microG**

[![Latest release](https://img.shields.io/github/v/release/TweaksDev22/APKOrbit?label=release)](https://github.com/TweaksDev22/APKOrbit/releases/latest)
[![Build](https://github.com/TweaksDev22/APKOrbit/actions/workflows/build.yml/badge.svg)](https://github.com/TweaksDev22/APKOrbit/actions/workflows/build.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4)

Developed by **[TweaksDev22](https://github.com/TweaksDev22)** · © 2026 TweaksDev22

[⬇️ Download](https://github.com/TweaksDev22/APKOrbit/releases/latest) ·
[🐞 Report a bug](https://github.com/TweaksDev22/APKOrbit/issues/new/choose) ·
[🔒 Report a vulnerability](https://github.com/TweaksDev22/APKOrbit/security/advisories/new)

</div>

---

## Contents

- [Overview](#overview)
- [Screenshots](#screenshots)
- [Features](#features)
- [Requirements](#requirements)
- [Installation](#installation)
- [How sign-in works](#how-sign-in-works)
- [Payments](#payments)
- [Updates and security checks](#updates-and-security-checks)
- [Privacy](#privacy)
- [Building from source](#building-from-source)
- [Project structure](#project-structure)
- [Releasing a new version](#releasing-a-new-version)
- [Reporting bugs and vulnerabilities](#reporting-bugs-and-vulnerabilities)
- [FAQ](#faq)
- [License and credits](#license-and-credits)

## Overview

**APKOrbit** is an independent Android store that lets you browse, install, update and manage
Google Play apps without the official Play Store. Your Google account comes from
**[microG](https://microg.org)**, not Google Play Services.

It was built first for **EasyAbroad (卓易通)**, the Android environment on HarmonyOS, and runs on
any Android 8.0+ device with microG installed.

Highlights:

- **microG-only sign-in.** Approve once in microG; APKOrbit never sees a password.
- **Fast and resilient downloads.** Parallel segments, delta updates, pause and resume, and they
  keep running in the background.
- **Safe updates.** Signature matching, a prompt for new sensitive permissions, SHA-256
  verification and one-tap rollback.
- **A design of its own.** Frosted glass, 6 themes, a launcher icon that matches the theme, and
  5 languages.

## Screenshots

| Sign-in | Settings | Download bar | Widget |
|---|---|---|---|
| <img src="docs/images/sign-in.png" width="200" alt="Sign-in screen"> | <img src="docs/images/settings.png" width="200" alt="Settings screen"> | <img src="docs/images/progress.png" width="200" alt="Download progress bars"> | <img src="docs/images/widget.png" width="200" alt="Home-screen widget"> |

## Features

### Account and payments
- **Sign-in through microG only**, with multiple accounts: add, switch and sign out.
- **In-app purchases** go through microG Companion with Google's own payment sheet (card or
  Google Play balance). Apps APKOrbit installs are registered with the Play Store as their
  installer when Android allows it, so they behave like Play apps.
- **Paid apps:** buy once on the Google Play website with the same account, then install and
  update from APKOrbit.

### Discover
- **Home and charts:** for-you sections, trending, top free, top paid, top grossing, and a
  category grid.
- **Recommendations:** "Because you installed …" sections based on your apps.
- **New this week:** a shelf of apps that launched in the last few days, picked from the trending and top charts by their Play launch date (falls back to the last month when the week is quiet).
- **Update count on the icon:** the number of waiting updates shows on the APKOrbit icon (Huawei/Honor launchers directly; others through the updates notification). Can be turned off in Settings.
- **Follow developers:** tap *Follow* on a developer's page and get a notification when they release a new app. Followed developers show up as chips on Discover.
- **Search** with suggestions, voice search and paging.
- **App pages:**
  - A full-screen screenshot viewer with swipe, pinch and double-tap zoom.
  - Ratings histogram, reviews with developer replies, and writing, editing or deleting your
    own review.
  - Google Play's Data safety report, permissions, similar apps, the developer page, and
    joining or leaving beta programs.
- **Wishlist** with price-drop and now-free alerts.
- **Collections:** your own app lists, shareable as `apkorbit://` links that open in APKOrbit
  on another phone.

### Install and update
- **Download queue:** two downloads at a time, the rest in order. Pause, resume (it continues
  where it stopped), move to the top, or cancel.
- **Survives lost connections:** when the internet drops, a download waits instead of failing
  and continues where it stopped once you're back online. The queue is saved, so closing the
  app or restarting the phone doesn't lose it.
- **Parallel segmented downloads:** files of 12 MB or more come down over 4 connections, and
  each segment's progress is saved for resume.
- **Delta updates:** Play's `GZIPPED_BSDIFF` patches (`ENDSLEY/BSDIFF43`) are applied to the
  installed APK, then the result is SHA-256 verified. Any failure falls back to a full download.
- **Security checks before every update:** see
  [Updates and security checks](#updates-and-security-checks).
- **Rollback** to the version before the last update. Saved versions can be turned off, and
  their space freed, in Settings.
- **Tracker scanner:** each installed app's page lists the known advertising, analytics and
  crash-reporting libraries inside it, found on the device from its code. Optionally, APKOrbit
  stops before installing an app or update that adds trackers.
- **Ignore an update**, or stop updates for an app; ignored updates can be restored.
- **Smallest updates first** for "Update all".
- **Background auto-updates**, with an optional Wi-Fi-only mode. They use a foreground service
  and a single themed notification, and ask Android to lift battery limits.
- **Split APKs** (single APK, APKS and XAPK), backup and APK sharing (single-file apps are
  shared straight from where Android keeps them, with no copy), install from file, uninstall,
  and a download history.
- **"My apps":** updates, apps installed from APKOrbit, everything on the device, your Play
  library and your wishlist, with automatic refresh and pull-to-refresh.

### Look and feel
- **Frosted-glass interface** that looks the same on every Android version (no blur needed).
- **6 themes:** Orbit, Dark (pure black), Aurora, Ocean, Sunset and Daylight (light). The
  launcher icon and notification icon match the theme.
- **5 languages:** Arabic, English, French, Turkish and Spanish. Text direction follows the
  language (right-to-left for Arabic).
- **Animated splash, springy press feedback** and smooth screen transitions.
- **Text size and compact layout** settings, light haptics and APKOrbit's own chime when an
  install finishes.
- **Home-screen widget** with the update count and "Update all", plus launcher shortcuts
  (Search, Updates, Update all, Downloads).
- **Data saving:** images are requested at their display size and fetched smaller on mobile
  data, with a 256 MB image cache.

### Every screen size
- **Phones:** the floating bar at the bottom. With very large text it shows icons only, so
  nothing gets cut off.
- **Phones held sideways, small tablets and unfolded phones:** the bar moves to a side rail,
  and lists switch to two columns when they have the room.
- **Tablets:** the list on one side and the app's page on the other.
- **Foldables:** the two panes split exactly at the hinge, so nothing sits on the fold.
- App pages, settings and reviews keep a comfortable reading width on big screens.

### Speed
- **Faster first launch and scrolling:** baseline profiles are installed with the app, even
  outside Google Play.
- **Pages open instantly:** an app's page starts loading as soon as you touch it, and a page
  is never fetched twice at once.

### Smart helpers
- **First-run guide** after sign-in (theme, notifications, background, payments), and a
  **"What's new"** sheet after each update.
- **Offline mode:** the last saved lists and app pages are shown when there's no connection.
- **Storage check** before a download starts, suggesting the biggest apps to remove.
- **Review summary:** the words happy and unhappy reviewers repeat most.
- **"Notify me when available"** for apps that aren't out yet or not available yet.
- **Import** apps installed by other stores (Aurora, AppGallery, …) so APKOrbit looks after them.
- **Uninstall several apps at once**, installed app info, and a shortcut to the app's Android
  settings.
- **Clear temporary files** and a **Quick Settings tile** for "Update all".

### Built-in maintenance
- **Self-update:** APKOrbit checks this repository's releases and updates itself.
- **Report a problem:** opens a GitHub issue with your app version and device details already
  filled in.
- **Crash screen:** if APKOrbit stops unexpectedly, the next launch shows the error once, with
  buttons to copy it or open a ready-to-submit GitHub issue (version, device and trace filled in).
  Then the app starts normally.

## Requirements

| | |
|---|---|
| Android | 8.0 (API 26) or newer |
| microG | **GmsCore** (Google accounts) and **Companion** (in-app billing) |
| Google account | Added in microG |
| Tested with | EasyAbroad (卓易通) on HarmonyOS |

## Installation

1. Install **microG GmsCore** and **microG Companion**.
2. Download the latest `APKOrbit-x.y.z.apk` from
   [Releases](https://github.com/TweaksDev22/APKOrbit/releases/latest) and install it.
3. Open APKOrbit, pick your Google account (or add one in microG), and accept microG's one-time
   prompt to let APKOrbit act as the Play Store.
4. Recommended:
   - In APKOrbit, go to **Settings → Updates and downloads → Run in the background without
     limits** and turn it on.
   - For in-app purchases, go to **microG settings → Play Store services**, turn on **Handle
     billing requests**, and turn on **License verification** if apps ask for it.

Later versions install over the previous one. APKOrbit also tells you when a new version is out.

## How sign-in works

1. You pick a Google account that lives in microG, through Android's account chooser.
2. APKOrbit asks AccountManager for a token for the `googleplay` scope **on behalf of the Play
   Store**. It passes `overridePackage` and `overrideCertificate`, which is microG's supported
   way for a trusted app to act as another.
3. microG shows its approval screen once per account. After that, tokens are issued silently.
4. APKOrbit uses Aurora OSS's [gplayapi](https://gitlab.com/AuroraOSS/gplayapi) to check the
   device in and mint a Play session, then keeps only that session.
5. When the session expires, or the app language changes, a fresh token is requested from
   microG in the background.

Your Google password is never typed into or stored by APKOrbit.

## Payments

| Type | How it works |
|---|---|
| In-app purchases | The app talks to "Google Play" Billing, which **microG Companion** answers. Companion shows Google's payment sheet (card or Play balance). Turn on *Handle billing requests* in microG. |
| Paid apps | Buy on play.google.com with the same Google account, then install from APKOrbit. Play delivers it because the account owns it. |
| Google Play Points | Not supported, because microG's payment sheet does not support them. |

## Updates and security checks

Every download and update goes through these checks:

- **Integrity:** every file is checked against the SHA-256 (or SHA-1) that Google Play sends.
- **Signature:** an update must be signed with the same certificate as the installed app.
  Otherwise it is refused.
- **Trackers (optional):** with "Ask before installing trackers" on, a download with tracking
  libraries the installed version didn't have waits for your OK.
- **New sensitive permissions:** if an update asks for new *dangerous* permissions (location,
  camera, SMS, …), it pauses and lists them until you allow or decline. In the background you
  get a notification.
- **Encrypted account:** your Play session is encrypted with a key kept in the Android
  Keystore, so a copy of the app's files is useless on its own.
- **Tapjacking protection:** install, approve and remove buttons refuse taps that pass through
  another app drawn over the screen. On Android 12 and later, such overlays are hidden while
  APKOrbit is open.
- **APKOrbit's own updates:** before installing, the downloaded APK must match the SHA-256 in
  the release notes and be signed with the same key as the installed app.
- **Rollback:** the previous version's APKs are kept, one per app. Android cannot install an
  older version over a newer one, so a rollback uninstalls first, and the app's data is lost.
  APKOrbit warns you before it does this.

## Privacy

- **No analytics, ads or tracking**, and no servers of its own. APKOrbit talks only to Google
  Play (to browse and download) and to GitHub (to check
  for its own updates).
- **Account tokens and settings** stay in APKOrbit's private storage on your device.
- **Bug and crash reports** are filed by you on GitHub; nothing is sent automatically.

## Building from source

```bash
git clone https://github.com/TweaksDev22/APKOrbit.git
cd APKOrbit
./gradlew testDebugUnitTest   # unit and Robolectric UI tests
./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
```

| Tool | Version |
|---|---|
| JDK | 21 |
| Android SDK | platform 37 to compile (targets 36), build-tools 36.0.0 |
| Android Gradle Plugin | 9.5 |
| Kotlin | 2.4 |
| Gradle | 9.6 (wrapper included) |

> **Signing:** official builds are signed with the developer's key (`signing/apkorbit.keystore`),
> which is **not** in this repository. Without it, builds use the debug key and cannot be
> installed over official releases. The release certificate's SHA-256 is
> `b970ee08ef2d84b39155db83503ad2466ac8511df00ab6f7433249f1b2f4d7f5`.

Continuous integration runs the tests and a debug build on every push and pull request. See
[`.github/workflows/build.yml`](.github/workflows/build.yml).

## Project structure

```
app/src/main/kotlin/com/apkorbit/store/
├── microg/        microG account chooser, Play tokens (as the Play Store), consent
├── data/play/     Google Play via gplayapi 4: home, charts, search, details, delivery,
│                  reviews, Data safety, wishlist, betas, in-memory cache
├── data/local/    ignored updates, download history, collections, widget data
├── data/device/   installed apps, package events, certificates, delta bases
├── data/settings/ preferences, language and Play locale
├── install/       queue, segmented downloader, BsPatch, PackageInstaller,
│                  rollback, foreground service
├── notify/        notifications and the periodic worker (WorkManager)
├── system/        backup and share, self-update, network state, haptics and chime,
│                  themed icon
├── widget/        "updates" home-screen widget
└── ui/            Compose: themes and glass, screens, components
```

Main libraries: [gplayapi](https://gitlab.com/AuroraOSS/gplayapi), Jetpack Compose (Material 3),
Navigation, WorkManager, OkHttp, Coil 3 and kotlinx.serialization. Tests use Robolectric and
MockWebServer.

## Releasing a new version

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`, then build and sign with
   `./gradlew assembleRelease`.
2. Put the APK in `dist/APKOrbit-X.Y.Z.apk` and write `dist/notes-X.Y.Z.md`, then commit and
   push.
3. Go to **Actions → Release → Run workflow**, enter `X.Y.Z`, and run it. Pushing a `vX.Y.Z`
   tag also works.
4. The workflow publishes the GitHub release with the APK, and every user's APKOrbit offers the
   update.

## Reporting bugs and vulnerabilities

- **Bugs and ideas:** open an [issue](https://github.com/TweaksDev22/APKOrbit/issues/new/choose),
  or in the app go to **Settings → About APKOrbit → Report a problem**, which fills in your
  version and device for you.
- **Want to help build it?** See [CONTRIBUTING.md](CONTRIBUTING.md) for how to build, test and
  send a change.
- **Security vulnerabilities:** please **do not** open a public issue. Use
  [private vulnerability reporting](https://github.com/TweaksDev22/APKOrbit/security/advisories/new),
  as described in [SECURITY.md](SECURITY.md).
- Dependabot watches the libraries and CI actions weekly.

## FAQ

**Do I need Google Play Services?**
No. APKOrbit needs microG, not Google Play Services.

**Can I install apps from another country's store?**
No. Google ties downloads to your account's country. APKOrbit always uses your device's region.

**Why does microG ask me to "allow APKOrbit to act as Google Play Store"?**
Google only issues Play tokens to the Play Store's own signature. The prompt is microG's
supported way to let a trusted store use that identity, and you see it once per account.

**Downloads stop when I leave the app.**
Turn on **Run in the background without limits** in Settings. On EasyAbroad, also allow
APKOrbit to run in the background in its own settings.

## License and credits

Licensed under the **GNU General Public License v3.0**. See [LICENSE](LICENSE).

- [gplayapi](https://gitlab.com/AuroraOSS/gplayapi) by Aurora OSS (GPL-3.0): access to Google Play.
- [microG](https://microg.org): Google accounts, tokens and billing without Google Play Services.

APKOrbit is not affiliated with, endorsed by, or sponsored by Google LLC. Google Play is a
trademark of Google LLC. Using Google Play's services outside the official client may conflict
with Google's Terms of Service, so use APKOrbit at your own risk.
