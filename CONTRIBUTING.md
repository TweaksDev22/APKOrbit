# Contributing to APKOrbit

Thanks for your interest in APKOrbit — a glassy Android store for Google Play apps that works
through microG. This guide is everything you need to build it, test your change, and send it in.

For **bugs**, **ideas**, and **security issues**, see
[Reporting bugs and vulnerabilities](README.md#reporting-bugs-and-vulnerabilities) — please read
that section before opening anything, especially for security reports (use private reporting, not
a public issue).

## What you need

| Tool | Version |
|---|---|
| JDK | 21 |
| Android SDK | platform **37** to compile (the app targets 36), build-tools 36.0.0 |
| Android Gradle Plugin | 9.5 |
| Kotlin | 2.4 |
| Gradle | 9.6 (the wrapper is included — use `./gradlew`, don't install Gradle yourself) |

You don't need Android Studio; the command line is enough. If you do use it, open the project
folder and let it sync.

## Build and run

```bash
git clone https://github.com/TweaksDev22/APKOrbit.git
cd APKOrbit

./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
```

Install the debug APK on a phone that has **microG** set up (APKOrbit signs in and downloads
through it). The debug build uses the debug signing key, so it installs side by side with an
official release rather than updating it.

A release build needs the developer's private key, which is **not** in this repository, so your
local `assembleRelease` falls back to the debug key. That's expected — you never need the release
key to develop or test.

## Test before you push

Run the full suite the way CI does:

```bash
./gradlew testDebugUnitTest    # unit + Robolectric UI tests (no device needed)
./gradlew lintRelease          # Android lint
```

- Tests run on the JVM through **Robolectric**, so they need no emulator or phone.
- Some tests render real screens and save PNGs to `app/build/screenshots/` — handy for eyeballing
  a UI change.
- **Add a test with your change.** Put it next to the code it covers under
  `app/src/test/kotlin/...`. Pure logic gets a plain JUnit test; anything touching Android APIs
  uses `@RunWith(RobolectricTestRunner::class)`.
- Keep lint clean. If a warning is genuinely a false positive, suppress it narrowly (on the one
  line or method) with a short comment saying why — don't disable a check project-wide.

CI runs these same two commands on every push and pull request
([`.github/workflows/build.yml`](.github/workflows/build.yml)); a green check means your branch
built and all tests passed.

## Where things live

See [Project structure](README.md#project-structure) for the full map. In short:

| Area | Package |
|---|---|
| Google Play (browse, search, download) | `data/play/` |
| Installed apps, certificates, package events | `data/device/` |
| Local state (ignored updates, history, collections) | `data/local/` |
| Preferences and language | `data/settings/` |
| Download queue, installer, rollback | `install/` |
| Notifications and the periodic update worker | `notify/` |
| Backup, self-update, network, trackers, crash screen | `system/`, `security/` |
| Compose UI (themes, screens, components) | `ui/` |

Dependencies are wired by hand in `AppGraph` (`ui/Graph.kt` holds the Compose accessor;
`OrbitApp.kt` builds the graph) — there's no DI framework.

## Style and conventions

- **Kotlin**, Jetpack Compose with Material 3. Match the surrounding code; there's no separate
  formatter step beyond what lint checks.
- **Keep the main thread free at startup.** Work that touches disk or the network belongs off the
  first-frame path (launch it on `graph.scope`). Debug builds enable `StrictMode`, which logs
  main-thread disk and network access — watch logcat for violations while testing.
- **All five languages.** User-facing text is a string resource, added to **every** locale:
  `values/` (English), `values-ar/`, `values-fr/`, `values-tr/`, `values-es/`. Arabic is the
  default. Never hard-code a user-facing string.
- **Security and privacy first.** APKOrbit has no analytics, ads or servers of its own, and never
  sends anything without the user. Don't add a dependency or a network call that breaks that; see
  [Privacy](README.md#privacy).

## Sending a pull request

1. Branch off `main`.
2. Make the change, add or update tests, and run `./gradlew testDebugUnitTest lintRelease`.
3. Open a pull request and fill in the template. Describe what changed and how you tested it.
4. CI must be green. A maintainer reviews from there.

Small, focused pull requests are easiest to review and merge. If you're planning something large,
open an issue first so we can agree on the approach before you write the code.

## Releasing (maintainers)

Publishing a version is a maintainer task and needs the signing key. The steps are in
[Releasing a new version](README.md#releasing-a-new-version).
