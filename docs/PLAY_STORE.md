# Publishing Fudoshin on Google Play

What's ready in this repo:

- Release builds sign with your upload key once `keystore.properties` exists (step 2). Without it they come out unsigned.
- `docs/play/icon-512.png` and `docs/play/feature-graphic-1024x500.png` for the store listing, drawn from the held-ring shape by `docs/play/make_graphics.py`.
- `docs/play/privacy-policy.html`, the privacy policy as a web page (same text as `docs/PRIVACY.md`; keep the two in step).
- The listing text and the answers for every Play Console form, below.

Still to do yourself: the developer account, the upload key, phone screenshots, the accessibility video and the closed test.

## 1. Decide first: the Settings guards

Checked against Google Play's policies on 14 December 2026. Google's rules for the Accessibility API say it can't be used to "prevent the ability for users to disable or uninstall any app or service". The only exceptions are a parent or guardian using a parental-control app, and an administrator using enterprise management software. The same rules also forbid using it to change user settings without permission, or to work around Android's built-in security and privacy controls. Separately, the Mobile Unwanted Software policy says apps shouldn't interfere with the usability of the device, and uninstalling should be simple and clear.

While protection is on, Fudoshin's tamper protection closes:

- Fudoshin's own app info, uninstall, force stop, device admin, Accessibility, usage access, battery and notification pages, in Settings, the Play Store, Files, Digital Wellbeing and phone makers' security apps;
- the Private DNS page and browsers' secure-DNS settings (this is what makes the adult filter's 24-hour turn-off hold);
- the date & time page and developer options.

All of it is one feature, and all of it falls under these rules. The first group stops the user uninstalling or disabling Fudoshin, the DNS pages are Android privacy controls, and the date and developer pages stop the user changing their own settings. The user turned protection on themselves, but the rules have no exception for a lock you put on yourself. A rejection at the accessibility review is likely. Closed-test releases are reviewed too. Other blockers on Play do have uninstall protection, so enforcement isn't consistent, but repeated rejections count against a new developer account.

The options:

1. **Submit as it is** and see what review says. If it's rejected, remove the guards and resubmit.
2. **A Play build without the Settings guards.** The accessibility service only blocks the apps and sites the user picked. Limits, schedules, cold turkey, locked rules and the adult filter all stay, but someone determined can undo them in Settings: turn off Private DNS, change the clock, turn off the Accessibility service or uninstall. The device admin can stay. It's Android's own "turn off device admin before uninstalling" step, not the accessibility service, and no policy names it; drop it too for the safest build. This changes spec §2.6 [DECIDED]. A second build flavor can keep the full version for your own website.
3. **Keep the full version off Play**, sharing the APK from your own site. Nothing changes in the app, but you lose Play's reach and automatic updates. Android adds a "restricted setting" step before Accessibility can be turned on for apps from outside Play; the app already explains it.

If you choose 2, the listing's "Protection that holds" paragraph, the accessibility paragraph and the privacy policy's device admin line change with it.

**The battery exemption.** Fudoshin asks Android directly to stop optimizing its battery use (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`). Play allows that only when battery saving would break the app's core function. The Android docs' list of accepted cases (safety apps, task automation, some device companions and calling apps) doesn't include blockers, and Android keeps an enabled accessibility service running anyway. The safer way is to drop the permission and open Android's battery-optimization list instead, where the user picks Fudoshin themselves.

**Checked and fine:**

- Target API 37. Play's minimum for new apps and updates is 36 since 31 August 2026.
- 16 KB memory pages, required for updates from 1 February 2027. The bundle's only native libraries are two AndroidX ones, and both are 16 KB aligned.
- Package visibility uses targeted `<queries>`, not `QUERY_ALL_PACKAGES`.
- No foreground services, so no foreground service declaration.
- Data safety: processing that stays on the phone doesn't count as collected, so "No data collected" is right.
- Privacy policy: in the app (the Privacy screen) and on a web page. The web page still has to be made public.
- Accessibility paperwork: the in-app disclosure with consent, the listing paragraph, the declaration and the video (section 6).
- Accessibility automation: Fudoshin's fixed rules ("when this app opens, block it") are the kind Google allows.
- Listing: the title is under 30 characters with no emojis or ranking words, and the adult filter is described plainly, with no sexual terms.

## 2. The upload key (once)

Play App Signing is on by default: Google keeps the key that signs the app on users' phones, and you sign uploads with your own *upload key*. If you lose the upload key, Play Console can reset it, so it isn't a disaster, but back it up anyway.

Create it outside this folder (it asks for a password and your name; keep both in your password manager):

```powershell
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v -keystore "$env:USERPROFILE\fudoshin-upload.jks" -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

Then create `keystore.properties` next to `settings.gradle.kts` (git already ignores it). Use forward slashes in the path. Both passwords are the one you just chose:

```
storeFile=C:/Users/<you>/fudoshin-upload.jks
storePassword=<your password>
keyAlias=upload
keyPassword=<your password>
```

Or skip the file and use Android Studio's **Build > Generate Signed App Bundle or APK**, which can also create the key.

## 3. Build the bundle

Play only takes app bundles (`.aab`), not APKs.

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew :app:bundleRelease
```

The bundle is `app/build/outputs/bundle/release/app-release.aab` (about 6 MB). R8's mapping file is packed inside it, so Play's crash reports stay readable.

Every upload needs a higher `versionCode` in `app/build.gradle.kts` (1, 2, 3…). `versionName` is what users see; it's `0.1.0` now, so consider `1.0.0` for the production release.

## 4. Create the app in Play Console

At play.google.com/console: **Create app**. Name: Fudoshin. Default language: English (United States). App, Free. Tick the declarations.

New personal developer accounts must run a closed test (step 9) before they can publish to everyone.

## 5. Store listing

**App name** (21 of 30 characters):

```
Fudoshin: App Blocker
```

**Short description** (77 of 80):

```
Limit apps, block them on a schedule or go cold turkey. Plus an adult filter.
```

**Full description** (2,850 of 4,000). Play's policy requires the listing to say how the app uses the Accessibility service; the paragraph about it is part of this text, so keep it.

```
Fudoshin helps you keep the promises you make to yourself about your phone. Set the rules once, and Fudoshin holds them, even on the days you'd rather it didn't.

DAILY LIMITS
Give an app, or a group of apps, a time budget for the day. You get a heads-up at 5 minutes left. At zero, they stay blocked until midnight.

SCHEDULES AND ALLOWED WINDOWS
Block apps at set times, like 22:00–07:00 on weekdays, or only allow them inside a window, like 18:00–19:00.

COLD TURKEY
Block the apps you choose, or everything except the ones you allow, for minutes, hours or days. Once it starts it can't be stopped or shortened, only extended. The block screen counts it down to the second.

LOCKED RULES
Lock a rule for a number of days. While it's locked you can make it stricter, never looser.

ADULT FILTER
Blocks adult websites in every browser and app, and turns on SafeSearch for Google, Bing and YouTube. It uses CleanBrowsing's free Family filter through Android's own Private DNS setting, with no VPN. Turning it off takes 24 hours.

EMERGENCY EXITS
Two a month. Each one pauses your time rules for 15 minutes. They never unlock a cold turkey or the adult filter.

PROTECTION THAT HOLDS
While a cold turkey, a locked rule or the adult filter is on, Fudoshin guards its own settings: it can't be uninstalled or force-stopped, and its permissions can't be turned off. Countdowns keep their own clock, so changing the time doesn't shorten them.

PRIVATE BY DESIGN
No account, no ads, no analytics. Fudoshin has no internet access, so nothing you do leaves your phone.

HOW FUDOSHIN USES THE ACCESSIBILITY SERVICE
Fudoshin uses Android's Accessibility service to see which app is on screen, so it can block the apps you chose to limit. While protection is on, it also reads the text of Settings screens and of browsers' own controls, such as menus and the address bar, to spot the screens it guards: its own app info, uninstall and Accessibility pages, the Private DNS setting, browsers' secure DNS settings and Developer options, plus the date and time settings during a cold turkey or a locked rule. Web pages and other apps aren't read, and nothing it sees is stored or sent. Fudoshin explains this on its own screen and asks before you turn it on.

OTHER PERMISSIONS
• Device admin: only so Fudoshin can't be uninstalled while protection is on. It uses no admin powers: it can't lock, wipe or monitor your phone.
• Usage access: to measure how long you've used each app today, for daily limits.
• Notifications, battery and start at boot: for warnings, to keep blocking reliable in the background, and to carry countdowns across restarts.

HONEST ABOUT THE LIMITS
No app can stop someone determined. Safe mode, a factory reset or a computer with USB debugging already on can still remove Fudoshin. The app tells you exactly what it can and can't prevent.
```

**App category:** Productivity. **Tags:** pick the closest to app blocker, focus and digital wellbeing.

**Contact details:** a support email address (Play shows it on the listing; the privacy policy points to it). A website is optional.

**Graphics:**

| Asset | File | Play's requirement |
|---|---|---|
| App icon | `docs/play/icon-512.png` | 512 × 512 PNG. Play adds the rounded corners. |
| Feature graphic | `docs/play/feature-graphic-1024x500.png` | 1024 × 500, no transparency |
| Phone screenshots | take them on your phone | 2 to 8, PNG or JPEG, each side 320 to 3,840 px, long side at most twice the short side |

Screenshots straight from the Pixel 10 Pro are about 2.2 times taller than wide, which is over Play's 2:1 limit, so they need cropping (cutting the status and navigation bars is usually enough) or fitting to 1080 × 1920. A good set: Home with a cold turkey running, Home with daily limits, Rules, the block screen, the adult filter, and How protection works.

If the logo changes, redraw both with `python docs/play/make_graphics.py` (needs Pillow).

## 6. App content (Policy > App content)

**Privacy policy:** the page from `docs/play/privacy-policy.html` is published privately at https://claude.ai/artifact/NLWBNCWGtVodYhBzQVBWrj. Share it publicly from its Share menu, then paste the link here. A free Google Sites page or GitHub Pages works too, if you'd rather host it yourself.

**Ads:** No, the app doesn't contain ads.

**App access:** All functionality is available without any access restrictions (there's no login).

**Content rating:** start the questionnaire, category "All other app types". Answer No to every content question: no violence, sexuality, language, drugs, gambling, user-to-user communication, sharing of location or purchases. The app *blocks* adult sites but shows no adult content. Expect a rating of Everyone / PEGI 3.

**Target audience and content:** 18 and over. Then "Could your app unintentionally appeal to children?" No. This keeps it outside the extra rules for apps aimed at children.

**Data safety:** "Does your app collect or share any of the required user data types?" **No.** That's accurate: the app has no internet permission, and nothing it reads leaves the phone. The DNS lookups the adult filter sends to CleanBrowsing come from Android's own Private DNS setting, not from the app.

**Government app, financial features, health, news:** No / none to each.

**Accessibility API** (Play asks because the app has an accessibility service):

- Is it an accessibility tool for people with disabilities? **No** (the app doesn't set `isAccessibilityTool`, and shouldn't).
- Why does the app use it? **App functionality.** Suggested wording: "Fudoshin blocks apps the user has chosen to limit. The Accessibility service tells it which app is in the foreground, so a blocked app can be closed and the block screen shown. While the user's protection period is on, it also reads the text of Settings screens and browsers' own controls to recognise the screens it guards. Everything is processed on the device; the app has no internet permission."
- Does it collect or share personal data through it? **No** (it reads on the phone only; nothing is stored or sent).
- **Video link:** an unlisted YouTube video of the flow below.

**The accessibility video.** Record the phone's screen with Android's screen recorder, in one take if you can, slowly enough to read:

1. Open Fudoshin from the home screen.
2. Go through Welcome and How it works to the permissions checklist.
3. Tap Accessibility. Scroll slowly so all the text on the explanation screen is visible.
4. Tap **Not now**: you're back at the checklist with Accessibility still off. Tap it again to show the explanation comes back.
5. Tap **Agree & continue**, turn on Fudoshin in Android's Accessibility settings and allow it.
6. Back in Fudoshin, make a rule that blocks an app right now (or start a 5-minute cold turkey), then open that app: the block screen appears.

## 7. Countries

All countries **except Japan**: "不動心" is a registered trademark for software there.

## 8. Before the first upload

- Decide on the Settings guards and the battery exemption (step 1).
- Fill in the support email.
- Share the privacy policy page publicly and paste its link.

## 9. Closed test, then production

1. **Testing > Closed testing:** create a track, add at least 12 testers (an email list or a Google Group), upload the `.aab` and roll it out. Testers accept the invite link and install from Play.
2. At least **12 testers must stay opted in for 14 days in a row**. If too many leave, the clock can restart, so invite a few extra.
3. After 14 days, **apply for production access** from the Dashboard. Play asks how the test went and what you changed.
4. Once approved, create a production release with the same bundle (or a newer one). Review usually takes a few days, and apps with an accessibility service often take longer.
