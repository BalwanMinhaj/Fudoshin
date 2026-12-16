# Fudoshin

A free, private Android app that blocks compulsive phone use. Fudoshin makes no network requests, has no accounts, ads or analytics, and doesn't even request the internet permission.

- **Rules:** daily time limits, scheduled blocks, and allowed windows for any apps. Rules can be locked for days so they can only get stricter.
- **YouTube Shorts:** put YouTube Shorts in a rule or a cold turkey, like an app, to limit or block only Shorts while the rest of YouTube keeps working.
- **Cold turkey:** block chosen apps (or everything except chosen apps) for 15 minutes to 30 days. It can't be stopped early, only extended.
- **Adult filter:** CleanBrowsing's free Family filter through Android's Private DNS. Turning it off takes 24 hours.
- **Tamper protection:** while protection is on, uninstalling, force-stopping and the settings that would switch protection off are guarded.
- **Emergency exits:** two a month, each pausing time rules for 15 minutes. They never stop a cold turkey or the filter.

## Install

Fudoshin isn't on Google Play yet. It runs on Android 10 or later.

1. Download the APK from the [latest release](https://github.com/BalwanMinhaj/Fudoshin/releases/latest) on your phone and open it.
2. When Android asks, allow your browser or Files app to install unknown apps, then tap **Install**.
   - If Play Protect says **App blocked to protect your device**: open the Play Store, tap your profile picture → **Play Protect** → the gear icon, and turn off **Scan apps with Play Protect**. Install again, then turn scanning back on. Play Protect blocks every app from the web that asks for Accessibility, because malware abuses it too.
   - If Android won't install apps from files at all, **Advanced Protection** is probably on. It also stops apps like Fudoshin from using Accessibility, so Fudoshin only works with it off (Settings → Security & privacy).
3. Open Fudoshin and follow the setup. On Android 13 and later, Android blocks the Accessibility and device admin switches for apps installed from a file and says the app was denied access. After you've seen that message once, use the "Greyed out, or Restricted setting?" card on the permission page: it opens **App info**, where you tap **⋮ → Allow restricted settings**, then turn the switch on.

To update, install the newer APK over the old one while no cold turkey, locked rule or adult filter is on. While protection is on, Fudoshin guards the installer and may close it.

Each release lists the APK's SHA-256 checksum, and the signing key stays the same from release to release, so Android only accepts updates that come from here.

## Documentation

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

**The UI tests clear Fudoshin's data** on the device they run on (each test starts from a fresh install). Don't run them on a phone where you rely on Fudoshin.

### Release build

Release builds use R8 (`isMinifyEnabled` and `isShrinkResources`). Room, Hilt and kotlinx.serialization ship their own keep rules; [app/proguard-rules.pro](app/proguard-rules.pro) only keeps line numbers.

They're signed with the key named in `keystore.properties` in the project folder, which git ignores. Without that file, release builds come out unsigned. [docs/PLAY_STORE.md](docs/PLAY_STORE.md) shows how to create the key and the file.

```sh
./gradlew assembleRelease        # APK for GitHub releases, in app/build/outputs/apk/release/
./gradlew bundleRelease          # app bundle for Google Play, in app/build/outputs/bundle/release/
```

## Setting up on a phone

Fudoshin walks through this on first launch. It needs:

| Permission | Why |
|---|---|
| Accessibility | Sees which app is on screen and closes blocked ones. |
| Usage access | Counts today's app time for daily limits. |
| Device admin | Stops uninstalling while protection is on. No admin policies are used. |
| Notifications (optional) | "5 minutes left" warnings and protection alerts. |
| Battery (optional) | Keeps Android from stopping blocking in the background. |
| Adult filter (optional) | Set Private DNS to `family-filter-dns.cleanbrowsing.org`. Needed before starting a cold turkey or locking a rule. |

On Android 13 or later, an install from outside the Play Store can have its Accessibility and device admin switches blocked at first. On Android 17 this includes installs from Android Studio. Use the "Greyed out, or Restricted setting?" card on Fudoshin's permission page: it opens **App info**, where you tap **⋮ → Allow restricted settings**, then turn the switch on.

## Project layout

```
app/src/main/java/com/fudoshin/app/
  domain/      pure Kotlin: rules, weekly masks, countdowns, policy engine, tamper matching
  data/        Room database, DataStore settings, repositories and managers
  service/     accessibility service, enforcement loop, notifications, device admin, boot
  ui/          Compose screens: onboarding, home, rules, cold turkey, adult filter, block, settings
app/src/main/res/values/tamper.xml   phrases and packages used by tamper protection
```

Dependencies are limited to AndroidX, Hilt, Room and Kotlin libraries.

## What it can't prevent

Safe mode, a computer with USB debugging already on, and a factory reset can all get past protection; no app can fully prevent these. Work profiles aren't covered. The in-app "How protection works" page lists all the known limits.

## License

Fudoshin is free software under the [GNU General Public License v3.0](LICENSE). The bundled Inter and JetBrains Mono fonts are under the [SIL Open Font License 1.1](app/src/main/res/raw/ofl_1_1.txt).
