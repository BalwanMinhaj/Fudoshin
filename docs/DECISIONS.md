# Decisions beyond the spec

Approved by the project owner on 2026-12-13. These refine or change `SPEC.md`. Where the two differ, this file wins.

## D1. The adult filter is guarded while it is on

The spec only guarded settings during a cold turkey or locked rule. That made the 24-hour turn-off delay easy to skip: turn off accessibility or uninstall, then change Private DNS.

Two levels of protection now exist:

| State | Defined as | What it guards |
|---|---|---|
| `strictProtectionActive` | a cold turkey **or** a locked rule is active (the spec's `protectionActive`) | everything in the filter guard, plus the date & time settings. The filter can't be turned off, and its 24h countdown can't start. |
| `filterGuardActive` | the adult filter is on **and** its 24h turn-off countdown hasn't finished | Fudoshin's own pages (app info, uninstall, force stop, device admin, its accessibility toggle), the Private DNS dialog, browser secure-DNS settings, and Developer options |

`tamperGuardActive = strictProtectionActive || filterGuardActive`. Device admin stays active while `tamperGuardActive` is true.

- The only way out of the filter guard is **Turn off filter**, then waiting 24 hours. When the countdown ends and no strict protection is active, the guard is released. The app then tells the user they can change Private DNS or uninstall.
- The filter setup screen says so plainly: "While the filter is on, uninstalling Fudoshin takes 24 hours."
- Spec §9, "uninstalling while protection is off is allowed", now means: while neither strict protection nor the filter guard is active.

## D2. "Stricter" means the new rule covers the old one

Comparing lengths isn't enough. Moving a 22:00–07:00 block to 08:00–18:00 makes it longer but frees up the night. An edit to a locked rule is accepted only if all of these hold:

- **Target apps:** the new set includes every old app.
- **Blocked time:** the rule's blocked time, as a set of minutes across the week, includes all of the old blocked time. This covers schedules, allowed windows, windows that cross midnight, and weekday changes in one check.
  - Schedule: a window starts on a selected day and runs to its end time, which may fall on the next day.
  - Allowed window: on a selected day, every minute outside that day's allowed window is blocked. A window that crosses midnight opens on the selected day and closes the next day.
- **Daily limit:** the new limit is less than or equal to the old one. Daily limits apply on the selected weekdays (all 7 by default), and the new days must include all the old days.
- **Lock:** the lock end can only move later.

## D3. Tamper protection: narrower matching, more coverage, stated honestly

- **Match only pages about Fudoshin**, using the page heading/title or a dialog that names Fudoshin. Don't block every Settings screen that merely lists it. This keeps the Accessibility list, which TalkBack users need, and the Apps list usable.
- **Guard Developer options**, including USB debugging and Wireless debugging, while `tamperGuardActive`.
- **Know the date & time page by its title too.** On Android 17 its "Automatic date and time" and "Automatic time zone" switches are marked accessibility-data-sensitive, so Android hides them from services that aren't accessibility tools, Fudoshin included. The page is also matched by its exact window title or page heading ("Date & time"), so the System page, which only lists it, stays usable.
- **Warn before starting** a cold turkey, a locked rule or the filter if USB debugging is already on.
- **"How protection works" states the known limits:** safe mode, ADB (if debugging was already on), and factory reset can get past protection. No app can fully prevent these. The page also covers networks that block DNS-over-TLS (port 853), which have no internet while the filter is on (mobile data still works), and that work profiles aren't supported.

## D4. Implementation notes (not product changes)

- Foreground detection checks **all interactive windows** (`flagRetrieveInteractiveWindows`), not only `rootInActiveWindow`, so both halves of a split screen and picture-in-picture are covered.
- The guard phrases live in string resources, backed by Settings view IDs or activity class names where those are reliable, so other languages and phone brands still work.
- The manifest declares **no `INTERNET` permission**, so anyone can verify that Fudoshin makes no network calls.
- It does declare `ACCESS_NETWORK_STATE`, which Android requires before an app can read whether Private DNS is on and which hostname it uses (§7.4). It only reads connection state and doesn't allow any network access.
- Accessibility setup opens the Accessibility list, not the service's own page: that page's intent action isn't in the public SDK. On Pixel and AOSP Settings, an extra makes the list scroll to and highlight Fudoshin.
- Material 3 Expressive APIs that are still experimental are opted into in one place (the Gradle compiler options).

### Data model refinements (spec §7.6, §8)

- **Countdowns** (rule locks, cold turkey, and the 24h filter turn-off delay) store the time remaining plus a tick stamp: trusted time, `elapsedRealtime`, and the boot count (`Settings.Global.BOOT_COUNT`).
  - Within one boot they count down by `elapsedRealtime`, even across process restarts, so clock changes have no effect.
  - After a reboot they subtract the trusted-time gap, clamped to 0…60 days, as the spec says.
- **The adult filter's turn-off delay** is stored as one of these countdowns, not as a `disableAt` timestamp. Moving the clock forward therefore can't skip it, even though date & time settings aren't guarded by the filter guard alone.
- **Daily-limit usage is derived, not stored twice:** a rule's used time is the sum of `usage_app` across its target apps for the local day. `usage_day` keeps only the per-rule "5 minutes left" warning flag.
- **Emergency exits:** logs dated in a later month also count against the current month. Moving the clock forward to get fresh exits and then back again doesn't refill them.
- **Usage updates** are an update-then-insert inside a transaction. SQLite on Android 10 predates the `UPSERT` clause.

### Rules, app picker and Today (Phase 4)

These fill gaps the spec leaves open. None changes a **[DECIDED]** item.

- **Locking asks for confirmation.** Saving with "Lock this rule" on shows a dialog with the end date, saying the rule can't be deleted, paused or loosened, and that Fudoshin can't be uninstalled until then.
- **Lock length:** 1–30 days per save. A locked rule's lock can be extended later, which counts as stricter.
- **Requiring the adult filter before locking** (§7.4, "a locked rule can't be started while the filter is OFF") comes in Phase 7, as §13 schedules it.
- **"Show system apps"** hides apps that came with the phone and were never updated. System apps the user opened in the past week (from Usage access) always show, so a preinstalled YouTube isn't hidden. The home screen, System UI, the keyboard, the dialer, and emergency and call screens are never listed, because they're never blocked.
- **Today card:** each app's time is the larger of Fudoshin's own count (from Phase 5) and Android's usage records. Either can miss time, and neither adds any.
- **Rule names** default to the apps' names ("Instagram, YouTube +2"). The user can type their own.
- **UI tests** run through AndroidX Test Orchestrator with `clearPackageData`, so each test starts from a fresh install. They wipe Fudoshin's data on the device they run on.

## More informative Rules (2026-12-14)

The owner asked for the Rules screens to say more. Added:

- **Live status on every rule card**, recomputed each minute: "Blocking now, until 07:00", "Allowed now. Blocks at 22:00.", "12 min left today" with a bar, "Limit reached. Blocked until 00:00.", "Not active today", "Paused".
- **Today's timeline** on schedule and allowed-window cards: a 24-hour bar with the blocked stretches and a marker for now. Screen readers hear the blocked times as text.
- **Lock time left** on locked cards ("Locked · 6 d 4 h left · until …").
- **"How rules work"**, a foldable card on the Rules tab (open on the empty screen).
- **In the editor**: an example under each rule type, the rule in plain words while configuring and before saving ("Instagram and YouTube are blocked from 22:00 to 07:00 the next day, every day."), and, when locking, what a lock still allows and what it doesn't.
- Card usage is the same merged "today" figure Home shows (Fudoshin's count and Android's, larger per app).

## Blocking and usage tracking (Phase 5)

- **One place decides.** `Enforcer` keeps rules, the cold turkey and settings in memory and asks `PolicyEngine`. The accessibility service checks on window changes (content changes throttled to 700 ms) and on a 2-second tick, so a limit running out or a schedule starting blocks the app mid-session.
- **Split screen:** every app window on screen is checked, not only the focused one. Only the focused app's time is counted.
- **Usage for blocking** is the same figure the screens show: Fudoshin's own count (2-second ticks, saved every 10 s, apps that appear in a rule) or Android's usage records (refreshed every minute while the screen is on), whichever is larger. So a rule added in the afternoon knows about the morning's use. Usage is kept for 30 days.
- **"5 minutes left" warning:** once per rule per day, by notification. Limits of 5 minutes or less get none, since the warning would arrive at once.
- **Countdowns** (locks, cold turkey, the filter's 24h delay) are saved every minute while the service runs, and after a reboot or app update by `BootReceiver`.
- **No `ProtectionForegroundService`.** A bound accessibility service already keeps the process alive, so the optional ongoing notification isn't added. It can be added later if a phone brand proves otherwise.
- **The block screen** runs in its own task, is kept out of recents and closes once left (`noHistory`). Back and "Go home" open the home screen.

## Cold turkey (Phase 6)

- **Durations:** 15 minutes to 30 days per start (presets 1 h, 3 h, 1 d, 3 d, 7 d, 30 d, or custom days + hours). Extending adds 0 to 30 days at a time.
- **Extending:** "selected apps" can add apps; "everything except" can only remove kept apps (which blocks them). Neither can shorten it or unblock anything.
- **Hold to confirm:** 5 seconds; letting go early resets it. With a screen reader a double tap starts the same 5-second countdown and a second double tap cancels it, since holding isn't practical there.
- **The review step warns** when USB debugging is on (D3) and says what stays guarded until the end.
- **Progress on Home** is time passed / (time passed + time left), from the start time. Only the display uses the start time; the countdown itself can't be moved by the clock.
- A finished cold turkey is removed and a "Cold turkey finished" notification is shown.

## Adult filter gate and turn-off (Phase 7)

- **"Turn on the adult filter first"** (spec §7.4) applies to starting a cold turkey and to starting a lock on a rule. It's checked in `ColdTurkeyManager` and `RuleManager` too, not just on screen. Extending a running cold turkey or lock is always allowed, since that only makes things stricter. Without a network the filter can't be checked, so that doesn't stop anyone.
- **Turning the filter off:** in the filter screen. "Turn off filter" starts a 24-hour countdown (stored as a countdown, so clock changes don't speed it up). "Keep the filter on" cancels it. Settings shows "Turns off in …".
- **Refused while strict protection runs** (spec §3.6). If the 24 hours run out while a cold turkey or locked rule is running, the filter stays guarded until that ends ("The filter turns off when your cold turkey or locked rules end"), then it's released with a notification.
- **Releasing:** the countdown save every minute releases it (`CountdownKeeper`). Opening the filter screen does the same, in case the accessibility service isn't running.
- **UI tests** check whichever case the device is in: with Private DNS set to the filter, the cold turkey starts after the hold; without it, the start and lock controls are disabled and say why.

## Tamper protection (Phase 8)

- **What's guarded, and when** (D1): with any protection (`tamperGuardActive`): pages about Fudoshin, the Private DNS dialog, browser secure-DNS settings and Developer options (USB / wireless debugging). With a cold turkey or locked rule (`strictActive`) also date & time.
- **Pages about Fudoshin** (D3) are windows from the protected apps (Settings, package installer, permission controller, Play Store, Files, Digital Wellbeing, and common Samsung / Xiaomi / OnePlus equivalents) that name Fudoshin in the window title, a heading, or a dialog, or name it and show a single-app button such as "Force stop" or "Uninstall". Lists that merely include Fudoshin (Accessibility, All apps, Settings search results) stay usable.
- **Phrases and packages are resources** (`res/values/tamper.xml`) so other languages and phone brands can be added without code changes. Matching ignores case; the single-app buttons must match exactly.
- **Browsers:** only their own settings screens are read. Web page content (WebView subtrees) is skipped, so an article about "DNS over HTTPS" isn't blocked and Fudoshin never reads what you browse.
- **The Private DNS dialog stays open while the filter is broken** (off or a different hostname), so it can be fixed. Browsers are blocked and a high-priority notification shows until it is ("Adult filter is off. Tap to fix." opens the filter screen).
- **Closing a guarded screen:** back (closes a dialog), home, then the block screen says what is protected and until when.
- **Locking a rule warns when USB debugging is on**, like the cold turkey review (D3).
- **Pages that grant Fudoshin a missing permission stay open** during protection: device admin activation, the usage access switch, the battery dialog and the notification prompt. Each is let through only while that permission is missing, so a permission skipped during setup can still be granted, and these pages can't take anything away. Their phrases are in `tamper.xml` too.
- **App info pass for restricted settings** (found in the first phone test, Android 17): installs from outside the Play Store must tap "Allow restricted settings" in Fudoshin's App info before Android allows device admin or accessibility. App info is guarded, so with the filter on, device admin could never be activated. The "Greyed out, or Restricted setting?" hint (now on the accessibility and device admin pages) opens App info and starts a 2-minute pass, held in memory only. During it, and only while that permission is still missing, pages about Fudoshin stay open; dialogs about it (uninstall, force stop, clear storage) are still closed. Android's "Allow restricted settings" item and "Restricted setting" dialog are grant phrases for device admin.

## Emergency exits (Phase 9)

- **Where:** the block screen shows "Use emergency exit (X left)" only for blocks that come from time rules (daily limit, schedule, allowed window). Cold turkey, the adult filter and guarded screens never show it. Settings shows how many are left and explains them; Home shows a banner while a pause runs.
- **Dialog:** "You have X exits left this month", what a pause does, and a Confirm button that unlocks after 10 seconds. With none left the button stays off.
- **After confirming:** the exit is logged with trusted time and its month, time rules pause for 15 minutes, and the blocked app reopens. The new pause is handed to the blocking service in memory at once, so the app isn't blocked again before the stored copy arrives.

## Polish (Phase 10)

- **Settings links** to three pages: "How protection works" (what blocks, when protection is on, what's guarded, the filter, emergency exits, and the limits from D3), "Privacy" (the same content as [PRIVACY.md](PRIVACY.md)), and "Open-source licenses" (each library, with the Apache 2.0 text bundled from the AndroidX artifacts). There's no Google licenses plugin, since only AndroidX, Hilt, Room and Kotlin libraries are allowed.
- **"Filter is off" notifications and block screens** open the filter screen directly.
- **USB debugging warning** before turning on the filter too (D3), now shared by the filter screen, rule locks and cold turkey.
- **Privacy wording is exact:** while protection is on, the service reads Settings screens and browsers' own controls, including the address bar. It doesn't read web pages or other apps.
- **Release builds** use R8 with resource shrinking (3.9 MB unsigned APK). Room, Hilt and kotlinx.serialization bring their own keep rules; none were needed beyond keeping line numbers.
- **README.md** covers building, testing (UI tests clear app data), release, phone setup, and the "Allow restricted settings" step for APKs installed from a file.

## Renamed to Fudoshin (2026-12-14)

The spec's name, Unhooked, was too crowded, so the app is now **Fudoshin** (不動心, Japanese for "immovable mind"). The app ID is `com.fudoshin.app` and the code package matches. Wherever docs/SPEC.md says Unhooked or `com.unhooked.app`, read Fudoshin and `com.fudoshin.app`. The spec itself is kept as written.

- A first trademark check (WIPO Global Brand Database, 2026-12-14) found no "Fudoshin" mark for software in the EU, Germany, the UK or the US. In Japan, 不動心 is registered for software (class 9), so leave Japan out if the app is ever published.
- A distinctive name also helps tamper protection, which finds pages about the app by its name on screen.
- The welcome screen explains what the name means.

## Monochrome redesign (2026-12-14)

The stock Material look felt generic, and the launcher icon was still a fishing hook from the old name. The owner picked a new design on a mock-up canvas, and it replaces spec §5's "dynamic color with a calm teal fallback":

- **Monochrome.** Ink on warm paper (`#111111` on `#F4F4F2`), and the reverse in dark mode (`#F2F2F2` on `#0E0E0E`). No wallpaper colors. Cards are white with a hairline border. Blocking states, the selected tab, the main buttons and lock badges are in ink, so they stand out without color. Red is kept only for real errors.
- **Two bundled fonts:** JetBrains Mono for times, headings, buttons and labels; Inter for sentences. Both are under the SIL Open Font License and listed, with the license text, on the licenses screen. They ship in the APK (about 1.3 MB), so the app still makes no network requests and uses no font provider.
- **Progress first.** Home leads with a ring: the cold turkey's time left and how much is done, or, with no cold turkey, what's left of today's daily limits. Daily limits show as flat bars, time rules keep their 24-hour strip, and the block screen counts a cold turkey down by the second (screen readers get it to the minute).
- **The held ring** is the logo: a ring four-fifths closed around a still centre, the same shape as Home's progress ring. It's the launcher icon (white on ink, also the themed-icon layer), the status bar icon, and the mark next to the name on Home and the welcome screen.
- Material 3 Expressive stays: its components, motion and rounded shapes (a little less round than before).

## YouTube Shorts (2026-12-16)

Spec §1 left "Shorts/Reels-only blocking" out of v1. The owner asked for it, so it's in. It covers YouTube Shorts in the YouTube app only.

- **Where it's set.** "YouTube Shorts" is listed next to YouTube in the app lists of rules and cold turkeys, so Shorts get everything apps get: daily limits, blocked and allowed hours, weekdays, locks, the "5 minutes left" warning and emergency exits. Picking it instead of YouTube blocks only Shorts; the rest of YouTube keeps working. A daily limit of 1 minute, or a cold turkey, blocks them almost entirely.
  - A first version had a "Block Shorts" switch on the Rules tab. The owner had it removed the same day: Shorts belong in rules and cold turkeys, which already have locks.
  - It's stored like a package name, `com.google.android.youtube:shorts` (`ShortsTarget`). Package names can't contain ':', so it can't clash with an app. It shows YouTube's icon and is listed only when YouTube is installed.
  - Time counts while Shorts are on screen, as YouTube Shorts and as YouTube. A daily limit on YouTube Shorts counts only that time.
  - "Everything except" cold turkeys block Shorts unless YouTube Shorts is ticked too, so YouTube can be allowed without its Shorts.
- **Detection** (`ShortsDetector`, checked against YouTube 21.18 on the emulator). Either sign is enough:
  - **The Shorts player.** One of its views (`reel_watch_player`, `reel_player_page_container`, `reel_recycler`, `reel_watch_fragment_root`, `reel_a11y_controls`) is visible and fills at least 60% of the window's height. Several open-source Shorts blockers use the same names. A Short opened from search, the feed, a channel or a link shows the player while YouTube's Home tab stays selected, so this is the main sign. `reel_time_bar` is left out: YouTube keeps it over every screen, normal videos included. The height check keeps a row of Shorts in a feed from counting.
  - **The Shorts tab is selected** in YouTube's navigation bar (`pivot_bar`), or in the bottom fifth of the window if the bar is renamed. This is the "Shorts, selected" that TalkBack reads out, so YouTube has to keep it working. A channel's own Shorts tab and the search filter chips sit near the top, so they don't count.
- **Leaving.** Back, which returns to wherever the Short was opened from, then the block screen with the reason. Its button reads "Back to YouTube" and returns there, since the rest of YouTube is still allowed; an emergency exit reopens YouTube. Shorts aren't checked again for 2 seconds, so a slow phone can finish going back first. If Back lands on Shorts three times within 10 seconds (a link that opened YouTube straight into a Short), Fudoshin goes home instead. Checks run with the other blocking checks: on window changes, content changes at most every 700 ms, and a 2-second tick.
- **What's read.** Only YouTube windows, and only while a rule names YouTube Shorts or a cold turkey blocks them. Fudoshin asks only for those view names and for views labelled "Shorts"; video titles and comments aren't read. The privacy policy, the accessibility disclosure, the service description and the "What Fudoshin can't prevent" list say so.
- **Limits.** YouTube can rename its views in an update. The selected-tab check should survive that, but Shorts opened from elsewhere would then play until Fudoshin is updated. youtube.com in a browser isn't covered, because Fudoshin doesn't read web addresses for blocking. A Short can play for a moment before it closes.
