# Unhooked — Full Build Specification

> **Instructions for Claude Code:** Build this Android app from scratch, exactly as specified below. Work in the phases listed in §13. After each phase the project must compile and run. Ask before deviating from any decision marked **[DECIDED]**. Do not add analytics, ads, accounts, or any network calls. Unhooked makes no network requests at all (the adult filter uses Android's Private DNS, §7.4). Do not use `VpnService`.

---

## 1. What Unhooked is

Unhooked is a **free, private, offline Android app** that helps people stop compulsive phone use. People choose which apps to limit or block, set time rules, start an unstoppable "cold turkey" block, and get an always-on adult-content filter. While a block or locked rule is running, the app cannot be uninstalled or weakened.

- **Free forever.** No paywall, no subscriptions, no ads, no in-app purchases. [DECIDED]
- **Private.** No account, no backend, no analytics, no crash reporting SDKs. All data stays on the device. [DECIDED]
- **Neutral.** General audience. No religious or other themed content. [DECIDED]
- **Platform:** Android only. [DECIDED]

## 2. Version 1 feature set [DECIDED]

1. **Onboarding & permissions:** a guided setup with a clear explanation screen before every sensitive permission.
2. **App picker:** choose installed apps, with search and icons.
3. **Time rules:** per app or per group:
   - Daily limit (e.g. 30 min/day)
   - Scheduled block (e.g. block 22:00–07:00, per weekday)
   - Allowed window (e.g. only usable 18:00–19:00)
4. **Cold turkey:** instant, unstoppable block for a set duration (minutes, hours or days), in two modes:
   - **Block selected apps**
   - **Block everything except an allowlist** ("dumb phone" mode)
5. **Adult filter:** blocks adult websites in every browser and app, and forces SafeSearch on Google, Bing and YouTube.
6. **Uninstall & tamper protection:** while any cold turkey or locked rule is active, the app can't be uninstalled, force-stopped, or have its permissions turned off, and its rules can't be loosened.
7. **Emergency exits:** 2 per calendar month. Each one pauses app rules for 15 minutes. They never unlock the adult filter or cold turkey.

Out of scope for v1 (don't build): stats charts beyond a simple "today" view, Shorts/Reels-only blocking, notification muting, accountability partners, backups, widgets, iOS.

## 3. Product rules (the logic, precisely)

### 3.1 Rules and locking
- A **rule** targets one or more apps and has one type: `DAILY_LIMIT`, `SCHEDULE`, or `ALLOWED_WINDOW`.
- Rules can be created and edited freely **unless they are locked**.
- **Locking a rule:** when saving a rule, the user can turn on "Lock this rule for N days". While locked:
  - The rule can't be deleted, paused or loosened.
  - It **can** be made stricter: a lower daily limit, a longer scheduled block, a shorter allowed window, or more target apps.
  - The lock end time is shown on the rule card.
- "Stricter" must be validated in code. Any edit that loosens a locked rule is rejected with a clear message.

### 3.2 Daily limit
- Counts foreground time of the target apps, combined across all apps in the rule.
- Resets at local midnight.
- At 5 minutes left: a one-time warning (notification or toast).
- At 0: the target apps are blocked until midnight.

### 3.3 Schedule
- Has a start time, an end time (may cross midnight) and selected weekdays.
- Target apps are blocked inside the window.

### 3.4 Allowed window
- Target apps are blocked **outside** the window on the selected weekdays.

### 3.5 Cold turkey
- The user picks the mode, the apps (or the allowlist) and a duration, then starts it.
- A confirmation dialog appears with a 5-second hold-to-confirm button: "You won't be able to stop this until <end time>."
- Once started, it **cannot be stopped, shortened, or bypassed by emergency exits**.
- It can be extended (more time, more apps).
- **Allowlist mode** always permits: Unhooked itself, the default launcher, System UI, the current keyboard (IME), the default dialer, the default SMS app, emergency calls, and the in-call UI. The user adds any others (Maps, Camera, WhatsApp…). Everything else that has a launcher icon is blocked.
- Only one cold turkey can run at a time.

### 3.6 Adult filter
- Uses Android's Private DNS with CleanBrowsing's Family filter (details in §7.4). It's ON once Unhooked verifies the hostname is active.
- **It can only be turned off when no cold turkey and no locked rule is active**, and turning it off requires a **24-hour delay**: the user taps "Turn off", a 24h countdown starts, and when it ends Unhooked stops guarding the Private DNS setting so the user can change it. The user can cancel the countdown at any time. [DECIDED]
- While a cold turkey or locked rule is active, the Private DNS setting is guarded and can't be changed.

### 3.7 Emergency exits
- 2 per **calendar month**. They reset on the 1st at 00:00 local time, and unused ones don't carry over.
- Using one **pauses all time rules (daily limits, schedules, allowed windows) for 15 minutes**, then everything resumes automatically.
- They **never** affect the adult filter or cold turkey. If an app is blocked by both a rule and cold turkey, it stays blocked.
- To use one: a dialog shows "You have X exits left this month", then a 10-second countdown before the confirm button becomes active.
- Exit usage is stored with trusted time (§7.6), so changing the clock doesn't give new exits.
- The block screen shows a "Use emergency exit (X left)" button when the block comes from a time rule only.

### 3.8 Protection active state
`protectionActive = coldTurkeyActive || anyLockedRuleActive`

While `protectionActive` is true, tamper protection (§7.3) is on.

## 4. Tech stack [DECIDED]

- **Language:** Kotlin (latest stable 2.x)
- **UI:** Jetpack Compose with **Material 3 Expressive** (latest stable Compose BOM / `androidx.compose.material3` with Expressive APIs where available)
- **Architecture:** single-activity, MVVM + unidirectional data flow, Kotlin Coroutines + Flow
- **DI:** Hilt
- **Persistence:** Room (rules, apps, usage, exits) + DataStore (settings, onboarding state)
- **Navigation:** Navigation Compose with type-safe routes
- **Build:** latest stable AGP, Gradle Kotlin DSL, version catalog (`libs.versions.toml`)
- **minSdk 29 (Android 10)**, targetSdk/compileSdk = latest stable
- **Package name:** `com.unhooked.app` (placeholder, easy to change before publishing)
- **No third-party SDKs** beyond AndroidX, Hilt, Room, and Kotlin libraries
- **Tests:** JUnit + Turbine for the logic, Compose UI tests for the key flows

## 5. UI & design [DECIDED]

Follow Google's current Android design guidance:

- **Material 3 Expressive:** expressive shapes, motion and type; large, friendly components; emphasized buttons for the main actions.
- **Dynamic color** (Material You) from the wallpaper, with a calm teal/green fallback palette. Full **dark mode**.
- **Edge-to-edge**, correct insets, **predictive back**.
- **Adaptive layout** that also works on tablets and foldables (use window size classes).
- Accessibility: TalkBack labels, minimum 48dp touch targets, supports font scaling.
- **Tone:** calm and encouraging, never shaming. Short sentences.

### 5.1 Navigation (bottom navigation bar, 3 tabs)
1. **Home:** status at a glance.
2. **Rules:** list and manage rules.
3. **Settings:** adult filter, emergency exits, protection status, permissions, about.

Cold turkey is started from a large FAB / primary button on Home.

### 5.2 Screens
- **Onboarding** (only once, can be resumed): Welcome → How it works (3 short cards) → Permissions checklist (§6) → Done.
- **Home:**
  - Hero card: "Cold turkey active: 2d 4h left" with progress, or a big "Start cold turkey" button.
  - "Today" card: total screen time of limited apps, and the time left per daily-limit rule.
  - Adult filter status chip, emergency exits left chip.
  - A warning banner if any required permission is missing ("Protection is off: fix").
- **Rules list:** cards per rule (type icon, target app icons, summary, lock badge with end date). An FAB adds a rule.
- **Rule editor:** choose type → choose apps → configure (time pickers, weekday chips, minute slider) → optional "Lock for N days" → save.
- **App picker:** searchable list with icons and checkboxes, a "show system apps" toggle, and recently used apps on top.
- **Cold turkey setup:** mode (segmented button: Selected apps / Everything except) → apps → duration (presets 1h, 3h, 1d, 3d, 7d, 30d + custom) → review → hold-to-confirm.
- **Block screen** (full-screen activity shown over a blocked app): app name and icon, the reason ("Daily limit reached", "Blocked until 07:00", "Cold turkey: 3d left"), a "Go home" button, and when allowed, an "Emergency exit (X left)" button.
- **Settings:** adult filter toggle (with the 24h delay flow), emergency exit counter, permissions status list, "How protection works", open-source licenses, version.

## 6. Onboarding & permissions (Google Play compliance is mandatory)

Each sensitive permission gets its **own prominent disclosure screen before** the system prompt. Each screen states what is accessed, why, that nothing leaves the device, and has an affirmative "Agree & continue" button plus "Not now".

| Permission | Purpose | Required for |
|---|---|---|
| Usage access (`PACKAGE_USAGE_STATS`) | Measure time spent per app | Daily limits, Today card |
| Accessibility service | Detect which app is open and show the block screen; protect Unhooked's settings | All blocking, tamper protection |
| Private DNS (a system setting, no permission) | Set once to `family-filter-dns.cleanbrowsing.org` (guided, §7.4) | Adult filter |
| Device admin | Prevent uninstall during protection | Uninstall protection |
| Notifications (Android 13+) | Warnings ("5 min left"), the ongoing status notification | Warnings |
| Ignore battery optimizations | Keep protection running | Reliability |
| Display over other apps — **not needed**; use an Activity for the block screen | — | — |

Also:
- **Sideload note:** if the Accessibility toggle is greyed out (restricted settings on Android 13+ for sideloaded installs), show instructions: App info → ⋮ → "Allow restricted settings".
- **Private DNS check:** the adult filter step is only done when Private DNS is active with exactly `family-filter-dns.cleanbrowsing.org` (§7.4).

## 7. Enforcement engine (core technical design)

### 7.1 Components
- `BlockerAccessibilityService`: foreground app detection, the block decision, tamper protection.
- `DnsFilterMonitor`: watches Android's Private DNS and reports whether the adult filter is active (§7.4). No VPN.
- `UnhookedDeviceAdminReceiver`: uninstall protection.
- `BootReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`): re-syncs state after a reboot or app update.
- `ProtectionForegroundService` (optional, `specialUse` type): ongoing low-priority notification "Unhooked is protecting you", which keeps the process alive and ticks timers. Use it only if needed for reliability.
- `PolicyEngine` (pure Kotlin, unit-tested): given current state + trusted time + foreground package → `Decision(Allow | Block(reason, exitAllowed))`.
- `UsageTracker`: counts foreground time for limited apps (accessibility-based ticking every 1–2 s while the screen is interactive; cross-check with `UsageStatsManager` for the Today view).

### 7.2 Blocking flow
1. The accessibility service receives `TYPE_WINDOW_STATE_CHANGED` (throttled `TYPE_WINDOW_CONTENT_CHANGED`, ~700 ms), plus a 2-second ticker.
2. It reads the foreground package from `rootInActiveWindow.packageName`.
3. It asks `PolicyEngine` for a decision.
4. If blocked: `performGlobalAction(GLOBAL_ACTION_HOME)`, then start `BlockActivity` with the reason (debounce ~1.5 s to avoid loops).
5. The ticker also re-checks the current app every tick, so an app gets blocked mid-session when its limit runs out or a schedule starts.

### 7.3 Tamper protection (only while `protectionActive`)
Block (send home + toast/block screen) when the foreground window is any of the following:
- **Protected packages** (`com.android.settings`, `com.google.android.settings.intelligence`, `com.android.packageinstaller`, `com.google.android.packageinstaller`, `com.android.permissioncontroller`, `com.google.android.permissioncontroller`, `com.google.android.apps.wellbeing`, `com.google.android.apps.nbu.files`, `com.android.vending`, plus Samsung/Xiaomi/OnePlus equivalents) **and** the window text contains the app label "Unhooked". This covers app info, uninstall, accessibility, device admin, and Settings search.
- Settings screens containing "Set time automatically" / "Automatic date & time" / "Set time zone automatically" / "Private DNS provider hostname" (date/time and Private DNS bypass). Keep the phrases in a resource list for localization and other phone brands.
- Browser settings containing "Use secure DNS" / "DNS over HTTPS".
- Never block: Unhooked itself, the dialer and emergency, System UI.
- Note for users: during protection, change Wi-Fi through the Quick Settings tile.

Device admin: `onDisableRequested` returns a message. Since the admin page shows the app label, it's covered by the protection above.

If **Private DNS is changed or turned off** during protection (detected in §7.4): show a high-priority notification "Adult filter is off — tap to fix", and block all browsers until the correct hostname is active again.

### 7.4 Adult filter (Android Private DNS, no VPN) [DECIDED]
**Why not a VPN:** a test build used a local DNS VPN, and it made the internet noticeably slower. Videos loaded slowly and WhatsApp calls had problems. Since Android 10, VPNs count as *metered* by default (apps act as if they're on mobile data), and every DNS lookup went through the app. **Do not use `VpnService` anywhere in Unhooked.**

**How it works:**
- The filter is Android's built-in **Private DNS (DNS-over-TLS)**, set to CleanBrowsing's free Family filter: **`family-filter-dns.cleanbrowsing.org`**. It blocks adult content, mixed-content sites, malware and phishing, and forces SafeSearch on Google, Bing and YouTube. Android handles the DNS itself, so there's no speed cost and no extra battery use, on both Wi-Fi and mobile data.
- Keep the hostname in one constant (`FilterConfig.PRIVATE_DNS_HOST`) so it's easy to change later (e.g. to `adult-filter-dns.cleanbrowsing.org`).

**Setup (onboarding step "Adult filter"):**
1. Explain what Private DNS is and what the filter blocks.
2. A "Copy hostname" button puts `family-filter-dns.cleanbrowsing.org` on the clipboard.
3. An "Open settings" button deep-links to Network & internet (`Settings.ACTION_WIRELESS_SETTINGS`), with on-screen instructions: Private DNS → "Private DNS provider hostname" → paste → Save.
4. The step turns ✅ automatically once verified (below).
5. *(Optional, later)* the accessibility service can fill in the hostname automatically, but only after an explicit user tap and with the prominent disclosure shown.

**Verification (`DnsFilterMonitor`):**
- `ConnectivityManager.registerDefaultNetworkCallback` → `onLinkPropertiesChanged`: the filter is **ON** when `linkProperties.isPrivateDnsActive && linkProperties.privateDnsServerName == FilterConfig.PRIVATE_DNS_HOST`.
- Expose it as a `StateFlow<FilterStatus>` (ON / OFF / WRONG_HOST / NO_NETWORK) for the UI and the PolicyEngine.
- A cold turkey or locked rule can't be started while the filter is OFF/WRONG_HOST. Show "Turn on the adult filter first."

**Keeping it on:**
- During protection or the 24h turn-off delay, the tamper protection in §7.3 blocks the Private DNS dialog ("Private DNS provider hostname") and browser secure-DNS settings ("Use secure DNS" / "DNS over HTTPS"). Browsers then use the system Private DNS.
- When the 24h turn-off delay ends (and no protection is active), stop blocking the Private DNS dialog and tell the user they can now change it in Settings.
- If the status becomes OFF/WRONG_HOST during protection: notify, and block browsers (§7.3) until it's fixed.

**What stays in Unhooked's own code:** no DNS parsing, no packet handling, and no network calls at all.

### 7.5 Browsers (for detecting websites in the address bar, used by tamper checks)
Known address-bar view IDs: Chrome (+beta/dev/canary) `:id/url_bar`, Brave `:id/url_bar`, Edge `:id/url_bar`, Vivaldi `:id/url_bar`, Kiwi `:id/url_bar`, Firefox/Fenix `:id/mozac_browser_toolbar_url_view`, Opera `:id/url_field`, DuckDuckGo `:id/omnibarTextInput`, Samsung Internet `:id/location_bar_edit_text`. The accessibility config needs `flagReportViewIds` + `canRetrieveWindowContent`.

### 7.6 Trusted time (anti clock-cheating)
- `TrustedClock.now()` = `elapsedRealtime + base`, where `base` is refreshed every 30 min from `SystemClock.currentNetworkTimeClock()` (API 33+). Fall back to `System.currentTimeMillis()` when network time is unavailable or on API < 33.
- **Lock/cold-turkey countdowns** are stored as a remaining duration and decremented using `elapsedRealtime` deltas on every tick (so manual clock changes don't affect them). On boot or service restart, add the gap since the last saved trusted time (clamped to 0…60 days).
- Daily resets, the monthly exit reset and schedules use `TrustedClock` converted to the local date/time.

### 7.7 Reliability
- Ask to ignore battery optimizations.
- `BootReceiver` re-syncs state; `DnsFilterMonitor` re-checks Private DNS on every network change.
- The accessibility service re-syncs state in `onServiceConnected`.
- Persist state frequently (DataStore/Room) and throttle writes (~10 s) for tick counters.

## 8. Data model (Room)

```
AppInfo(packageName PK, label, isSystem, lastSeen)
Rule(id PK, name, type[DAILY_LIMIT|SCHEDULE|ALLOWED_WINDOW], targetPackages(List<String>),
     dailyLimitMinutes?, startMinuteOfDay?, endMinuteOfDay?, weekdays(Set<DayOfWeek>),
     enabled, lockRemainingMs?, lockLastTickTrusted?, createdAt)
UsageDay(date + ruleId PK, usedMs, warned)
UsageApp(date + packageName PK, foregroundMs)        // for Today view
ColdTurkey(id PK=1, mode[SELECTED|ALLOWLIST], packages, remainingMs, lastTickTrusted, startedAt)
EmergencyExitLog(id PK, usedAtTrusted, monthKey "YYYY-MM")
```
DataStore: `onboardingDone`, `adultFilterEnabled`, `adultFilterDisableAt?`, `exitPauseUntilTrusted?`, `lastTrustedSave`.

## 9. Edge cases to handle
- Reboot during cold turkey: it resumes correctly and counts the time the phone was off.
- Timezone change: schedules follow the new local time, and lock countdowns are unaffected.
- The app being uninstalled while protection is off: allowed.
- The target app updates or gets reinstalled: rules still apply (by package name).
- A blocked app opened through a notification, the recents screen, or split-screen: still blocked.
- The block screen itself must not be blockable, and pressing back from it goes home.
- Instagram/YouTube in-app browsers: not counted as browsers.
- Work profile / second user: not supported in v1. Say so in "How protection works".

## 10. Google Play readiness
- **Accessibility declaration** in Play Console + a demo video (the prominent disclosure → enabling → a block in action). The store listing must describe the Accessibility use.
- **No VPN is used**, so no VpnService declaration is needed. Mention in the listing that the adult filter uses CleanBrowsing's free Family filter via Android's Private DNS.
- **Device admin:** explain it in the listing.
- **Privacy policy:** a simple page saying no data is collected and everything stays on the device. Link it in-app and in Play Console.
- **Data safety form:** no data collected or shared.
- New personal developer accounts must run a **closed test with 12+ testers for 14 days** before production.
- Release builds: R8 enabled with keep rules for Room/Hilt; signed App Bundle.

## 11. Project structure
```
app/
  src/main/java/com/unhooked/app/
    UnhookedApp.kt                     (Hilt application)
    MainActivity.kt                    (single activity, edge-to-edge)
    ui/theme/                          (Material 3 Expressive theme, dynamic color, typography, shapes)
    ui/navigation/
    ui/onboarding/
    ui/home/
    ui/rules/  (list, editor, app picker)
    ui/coldturkey/
    ui/block/BlockActivity.kt
    ui/settings/
    domain/    (PolicyEngine, models, use cases, TrustedClock)
    data/      (Room db, DAOs, repositories, DataStore)
    service/   (BlockerAccessibilityService, DnsFilterMonitor, DeviceAdminReceiver, BootReceiver)
    util/
  src/main/res/xml/ (accessibility_config.xml, device_admin.xml)
  src/test/   (PolicyEngine, TrustedClock, emergency exits, "stricter" validation, filter status logic)
  src/androidTest/ (onboarding, rule creation, cold turkey flow)
```

## 12. Acceptance criteria (v1 is done when…)
- [ ] Onboarding grants all permissions with a disclosure screen before each.
- [ ] A daily limit of 1 minute on an app blocks it after 1 minute and shows the block screen; it resets at midnight.
- [ ] Schedules and allowed windows block and unblock at the right times, including windows that cross midnight.
- [ ] A locked rule can be made stricter but not looser or deleted.
- [ ] Cold turkey (both modes) can't be stopped; it survives a reboot and the end time stays correct after changing the clock.
- [ ] During protection: uninstalling, the app info page, turning off accessibility, device admin settings, date & time, the Private DNS dialog and browser secure-DNS settings are all blocked.
- [ ] With Private DNS set to the CleanBrowsing Family hostname, the filter shows ON; adult sites are blocked in all browsers; Google/Bing/YouTube are in SafeSearch/Restricted mode.
- [ ] Internet speed, video loading and WhatsApp calls are unaffected (no VPN is running).
- [ ] The adult filter can't be disabled during protection; outside protection, disabling takes 24h.
- [ ] Emergency exits: 2/month, 15-minute pause of time rules only, cold turkey and filter unaffected, a clock change doesn't refill them.
- [ ] The UI follows Material 3 Expressive with dynamic color, dark mode, edge-to-edge and predictive back.
- [ ] Unit tests pass for PolicyEngine, TrustedClock, exits, rule validation and filter status.

## 13. Build phases (do them in order, compile after each)
1. **Project setup:** Gradle, version catalog, Hilt, Room, DataStore, theme (M3 Expressive), navigation skeleton with 3 tabs.
2. **Data + domain:** entities, DAOs, repositories, TrustedClock, PolicyEngine + unit tests.
3. **Onboarding & permissions** with disclosure screens and the status checklist.
4. **App picker + rules** (create/edit/lock/stricter-only validation) + Home "Today" card.
5. **Accessibility service + BlockActivity + usage tracking** (daily limit, schedule, allowed window).
6. **Cold turkey** (both modes, hold-to-confirm, survives reboot).
7. **Adult filter via Private DNS** (guided setup, copy hostname, `DnsFilterMonitor` verification, blocks start of protection when off) + tests.
8. **Tamper protection + device admin + Private-DNS-changed handling.**
9. **Emergency exits.**
10. **Polish:** animations, empty states, strings in `strings.xml`, accessibility, R8 config, a README with build steps, a privacy policy text file.
