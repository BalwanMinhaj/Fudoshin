# Testing Fudoshin on a phone

None of this has run on a real device yet, so expect rough edges. Go in this order: each part builds on the one before it.

## 0. Read first: protection is real

Turning on the adult filter, starting a cold turkey, or locking a rule **really locks things**: the Private DNS setting, Fudoshin's app info and uninstalling. That lasts at least 24 hours (filter), 1 hour (shortest cold turkey) or 1 day (shortest lock). Do parts 1 to 4 first; they don't lock anything.

**Way out while testing.** This works for builds installed with Android Studio's Run button, while USB or wireless debugging is still connected:

```powershell
adb shell dpm remove-active-admin com.fudoshin.app/.service.FudoshinDeviceAdminReceiver
```

```powershell
adb uninstall com.fudoshin.app
```

Developer options are guarded during protection, so you can't turn debugging back on once it's off. If debugging disconnects, use safe mode: restart into safe mode, go to Settings → Security → Device admin apps, turn off Fudoshin, then uninstall it.

Emergency exits used while testing count against the real monthly limit until you uninstall.

## 1. Install and set up

1. In Android Studio, pick your phone and press **Run**.
2. Go through Welcome → How it works → Permissions. Grant Accessibility, Usage access and Device admin; Notifications and Battery are optional. **Skip the adult filter for now.**
   - If Android says **"Restricted setting"** or the switch is greyed out ("Controlled by admin"), that's Android's lock on apps from outside the Play Store. On the permission's page, tap **Open App info** on the "Greyed out, or Restricted setting?" card, then **⋮ → Allow restricted settings**, and come back and try again.
3. ✅ Home has no "Protection is off" banner. The chips show "Adult filter off" and "2 exits left".

## 2. Rules

1. **Rules → Add rule → Daily limit.** Pick an app you don't need (Calculator works), set **1 min**, and save.
   - ✅ The card shows "Daily limit", a plain-words summary, a "1 min left today" bar and today's timeline.
2. Use that app for a minute.
   - ✅ You land on the home screen, then the block screen says the daily limit is reached and offers "Use emergency exit (2 left)".
3. **Add rule → Scheduled block** for a time range around now, on another app.
   - ✅ Opening that app blocks it straight away. The card says "Blocking now, until …" and the timeline shows the blocked range with a "now" marker.
4. **Allowed window** for a range that's not now.
   - ✅ The app is blocked outside the window.
5. Open a blocked app from Recents, from a notification, and in split screen.
   - ✅ It's blocked each time.
6. Turn a rule's switch off.
   - ✅ The app opens again.

## 3. Emergency exit

1. On a rule's block screen, tap **Use emergency exit**.
   - ✅ The dialog says how many exits are left, and Confirm counts down from 10 seconds.
2. Confirm.
   - ✅ The app reopens. Home shows "Time rules paused until …". Settings → Emergency exits shows "1 of 2 left this month".
   - ✅ About 15 minutes later, the app is blocked again.

## 4. Settings pages

Settings → **How protection works**, **Privacy** and **Open-source licenses**.
- ✅ Each opens. Licenses can show the Apache 2.0 text.

## 5. Adult filter (locks for at least 24 hours: read part 0)

1. Settings → Adult filter. Copy the hostname, open Private DNS, paste `family-filter-dns.cleanbrowsing.org` and save. Come back and tap **Done**.
   - ✅ The chip shows "Adult filter on".
2. Try each of these:
   - the Private DNS dialog
   - Fudoshin's App info, Uninstall and Force stop
   - its Accessibility page
   - Developer options
   - Chrome → Settings → Privacy → Use secure DNS

   ✅ Each closes, and the block screen says what's protected.
3. Check what should stay usable.
   - ✅ The Accessibility list and the All apps list still open.
4. Break the filter from the computer:

   ```powershell
   adb shell settings put global private_dns_mode off
   ```

   - ✅ Within about 10 seconds, the notification "Adult filter is off. Tap to fix." appears. Tapping it opens the filter screen. Browsers are blocked.

   Put it back with:

   ```powershell
   adb shell settings put global private_dns_mode hostname
   ```

5. Filter screen → **Turn off filter**.
   - ✅ It shows "Turns off in 24 h". **Keep the filter on** cancels it.

## 6. Cold turkey (needs the filter; lasts at least 1 hour)

1. Home → **Start cold turkey** → Selected apps → pick one app → 1 hour → Review. Hold the button for 5 seconds.
   - ✅ Home shows the countdown and progress.
   - ✅ The app is blocked, with no emergency exit button.
   - ✅ Date & time settings now close too.
2. Tap **Extend**.
   - ✅ You can only add time or apps.
3. Restart the phone.
   - ✅ The cold turkey is still running, and the time the phone was off counts.

## 7. Locked rule (needs the filter; lasts at least 1 day)

Edit a rule, turn on the lock and pick 1 day.
- ✅ The card shows "Locked · … left".
- ✅ Editing only allows stricter changes. A lower limit is fine; a higher one is refused.

## Automated tests

```powershell
./gradlew testDebugUnitTest
```

```powershell
./gradlew connectedDebugAndroidTest
```

The second one **clears Fudoshin's data** and needs protection to be off (no device admin), so run it before setting the app up for real, or on another device.

## If something breaks

In Logcat, filter by `package:com.fudoshin.app`. Send the stack trace or a screenshot.

Tamper protection matches English Settings text on Pixel and AOSP. Other brands or languages may need more phrases in `app/src/main/res/values/tamper.xml`.
