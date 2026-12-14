# Unhooked

A free, private Android app that blocks compulsive phone use. Unhooked makes no network requests, has no accounts, ads or analytics, and doesn't even request the internet permission.

- **Rules:** daily time limits, scheduled blocks, and allowed windows for any apps. Rules can be locked for days so they can only get stricter.
- **Cold turkey:** block chosen apps (or everything except chosen apps) for 15 minutes to 30 days. It can't be stopped early, only extended.
- **Adult filter:** CleanBrowsing's free Family filter through Android's Private DNS. Turning it off takes 24 hours.
- **Tamper protection:** while protection is on, uninstalling, force-stopping and the settings that would switch protection off are guarded.
- **Emergency exits:** two a month, each pausing time rules for 15 minutes. They never stop a cold turkey or the filter.

The full specification is in [docs/SPEC.md](docs/SPEC.md); approved changes and implementation notes are in [docs/DECISIONS.md](docs/DECISIONS.md). The privacy policy is [docs/PRIVACY.md](docs/PRIVACY.md). A step-by-step phone test, including how to get out of protection while testing, is in [docs/TESTING.md](docs/TESTING.md).

## Requirements

- Android Studio with Android Gradle Plugin 9.5 support (it bundles the JDK the build uses).
- Android SDK platform 37 (Android Studio offers to install it on first sync).
- A phone or emulator running Android 10 (API 29) or later.

## Build and run

1. Open this folder in Android Studio and let Gradle sync.
2. Pick the `app` run configuration and a device, then press **Run**.

From a terminal (use the JDK bundled with Android Studio as `JAVA_HOME`):

```sh
./gradlew assembleDebug          # debug APK in app/build/outputs/apk/debug/
./gradlew testDebugUnitTest      # unit tests (domain logic: rules, countdowns, policy, tamper matching)
./gradlew lintDebug              # Android lint
./gradlew connectedDebugAndroidTest  # UI tests on a connected device
```

**The UI tests clear Unhooked's data** on the device they run on (each test starts from a fresh install). Don't run them on a phone where you rely on Unhooked.

### Release build

Release builds use R8 (`isMinifyEnabled` and `isShrinkResources`). Room, Hilt and kotlinx.serialization ship their own keep rules; [app/proguard-rules.pro](app/proguard-rules.pro) only keeps line numbers. To publish, add a signing config and run:

```sh
./gradlew bundleRelease          # app/build/outputs/bundle/release/
```

## Setting up on a phone

Unhooked walks through this on first launch. It needs:

| Permission | Why |
|---|---|
| Accessibility | Sees which app is on screen and closes blocked ones. |
| Usage access | Counts today's app time for daily limits. |
| Device admin | Stops uninstalling while protection is on. No admin policies are used. |
| Notifications (optional) | "5 minutes left" warnings and protection alerts. |
| Battery (optional) | Keeps Android from stopping blocking in the background. |
| Adult filter (optional) | Set Private DNS to `family-filter-dns.cleanbrowsing.org`. Needed before starting a cold turkey or locking a rule. |

If you install the APK from a file on Android 13 or later, Android blocks the Accessibility switch at first. Open **Settings → Apps → Unhooked → ⋮ → Allow restricted settings**, then turn it on. Installing from Android Studio or a store doesn't need this.

## Project layout

```
app/src/main/java/com/unhooked/app/
  domain/      pure Kotlin: rules, weekly masks, countdowns, policy engine, tamper matching
  data/        Room database, DataStore settings, repositories and managers
  service/     accessibility service, enforcement loop, notifications, device admin, boot
  ui/          Compose screens: onboarding, home, rules, cold turkey, adult filter, block, settings
app/src/main/res/values/tamper.xml   phrases and packages used by tamper protection
```

Dependencies are limited to AndroidX, Hilt, Room and Kotlin libraries.

## What it can't prevent

Safe mode, a computer with USB debugging already on, and a factory reset can all get past protection; no app can fully prevent these. Work profiles aren't covered. The in-app "How protection works" page lists all the known limits.
