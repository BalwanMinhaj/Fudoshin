package com.fudoshin.app.domain.tamper

import com.fudoshin.app.domain.policy.ProtectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TamperRulesTest {

    private val phrases = TamperPhrases(
        appActions = listOf("Force stop", "Uninstall", "Deactivate this device admin app"),
        privateDns = listOf("Private DNS provider hostname"),
        dateTime = listOf("Set time automatically", "Automatic date & time"),
        dateTimeTitles = listOf("Date & time", "Date and time"),
        secureDns = listOf("Use secure DNS", "DNS over HTTPS"),
        developer = listOf("USB debugging", "Wireless debugging"),
    )
    private val strict = ProtectionState(strictActive = true, filterGuardActive = true)
    private val filterOnly = ProtectionState(strictActive = false, filterGuardActive = true)

    private fun check(
        texts: List<ScreenText>,
        protection: ProtectionState = strict,
        source: WindowSource = WindowSource.PROTECTED_APP,
        title: String? = null,
        filterBroken: Boolean = false,
        grants: List<String> = emptyList(),
        appInfoPass: Boolean = false,
    ) = TamperRules.check(source, title, texts, "Fudoshin", protection, filterBroken, phrases, grants, appInfoPass)

    private fun t(vararg texts: String) = texts.map { ScreenText(it) }

    @Test
    fun `nothing is guarded without protection`() {
        assertNull(check(t("App info", "Fudoshin", "Force stop"), ProtectionState.NONE))
    }

    @Test
    fun `app info page with its action buttons is guarded`() {
        assertEquals(TamperKind.APP_PAGE, check(t("App info", "Fudoshin", "Open", "Force stop")))
    }

    @Test
    fun `a heading or window title naming Fudoshin is guarded`() {
        assertEquals(TamperKind.APP_PAGE, check(listOf(ScreenText("Fudoshin", heading = true), ScreenText("Use Fudoshin"))))
        assertEquals(TamperKind.APP_PAGE, check(t("Use Fudoshin"), title = "Fudoshin"))
    }

    @Test
    fun `uninstall dialog is guarded`() {
        val dialog = listOf(ScreenText("Fudoshin", dialog = true), ScreenText("Do you want to uninstall this app?", dialog = true))
        assertEquals(TamperKind.APP_PAGE, check(dialog))
    }

    @Test
    fun `lists that only include Fudoshin stay usable`() {
        // Accessibility settings: TalkBack users need this page (D3).
        assertNull(check(listOf(ScreenText("Accessibility", heading = true), ScreenText("Downloaded apps"), ScreenText("Fudoshin"), ScreenText("TalkBack"))))
        // All apps list.
        assertNull(check(t("All apps", "Calculator", "Fudoshin", "12 MB")))
    }

    @Test
    fun `force stop on another app's page isn't about Fudoshin`() {
        assertNull(check(t("App info", "Calculator", "Force stop")))
    }

    @Test
    fun `private dns dialog is guarded unless the filter is already broken`() {
        val dialog = t("Private DNS", "Private DNS provider hostname", "family-filter-dns.cleanbrowsing.org")
        assertEquals(TamperKind.PRIVATE_DNS, check(dialog, filterOnly))
        assertNull(check(dialog, filterOnly, filterBroken = true))
    }

    @Test
    fun `date and time are guarded only under strict protection`() {
        val page = t("Date & time", "Set time automatically")
        assertEquals(TamperKind.DATE_TIME, check(page, strict))
        assertNull(check(page, filterOnly))
    }

    @Test
    fun `date and time page is known by its title when its switches are hidden`() {
        // Android 17 hides the automatic time switches from Fudoshin; only the rest is readable.
        val rest = t("Navigate up", "Date", "December 14, 2026", "Time", "Time zone")
        assertEquals(TamperKind.DATE_TIME, check(rest, title = "Date & time"))
        assertEquals(TamperKind.DATE_TIME, check(listOf(ScreenText("Date & time", heading = true)) + rest))
        assertNull(check(rest, filterOnly, title = "Date & time"))
        // The System page only lists it as a row.
        assertNull(check(t("System", "Languages", "Date & time", "GMT+01:00"), title = "System"))
    }

    @Test
    fun `developer options are guarded with any protection`() {
        assertEquals(TamperKind.DEVELOPER_OPTIONS, check(t("Developer options", "USB debugging"), filterOnly))
    }

    @Test
    fun `browser secure DNS settings are guarded, other browser screens aren't`() {
        assertEquals(TamperKind.BROWSER_SECURE_DNS, check(t("Privacy and security", "Use secure DNS"), source = WindowSource.BROWSER))
        assertNull(check(t("New tab", "Search or type URL"), source = WindowSource.BROWSER))
        // Browsers aren't Fudoshin's pages even when they mention it.
        assertNull(check(t("Fudoshin", "Uninstall"), source = WindowSource.BROWSER))
    }

    @Test
    fun `pages granting a missing permission stay open`() {
        val activate = listOf(
            ScreenText("Activate device admin app?", dialog = true),
            ScreenText("Fudoshin", heading = true),
            ScreenText("Activate this device admin app"),
        )
        assertNull(check(activate, grants = listOf("Activate this device admin app")))
        // Once it's granted, the phrase isn't passed in and the page is guarded again.
        assertEquals(TamperKind.APP_PAGE, check(activate))
    }

    @Test
    fun `the app info pass opens Fudoshin's page but not its dialogs`() {
        val appInfo = t("App info", "Fudoshin", "Open", "Force stop", "Uninstall")
        assertNull(check(appInfo, filterOnly, appInfoPass = true))
        assertEquals(TamperKind.APP_PAGE, check(appInfo, filterOnly))
        val forceStop = appInfo.map { it.copy(dialog = false) } +
            listOf(ScreenText("Force stop?", dialog = true), ScreenText("If you force stop an app, it may misbehave.", dialog = true))
        assertEquals(TamperKind.APP_PAGE, check(forceStop, filterOnly, appInfoPass = true))
    }

    @Test
    fun `the app info pass doesn't open other guarded screens`() {
        assertEquals(TamperKind.DEVELOPER_OPTIONS, check(t("Developer options", "USB debugging"), filterOnly, appInfoPass = true))
    }

    @Test
    fun `a grant phrase doesn't open other guarded screens`() {
        assertEquals(
            TamperKind.DEVELOPER_OPTIONS,
            check(t("USB debugging", "Permit usage access"), filterOnly, grants = listOf("Permit usage access")),
        )
    }

    @Test
    fun `matching ignores case`() {
        assertEquals(TamperKind.DEVELOPER_OPTIONS, check(t("usb debugging"), filterOnly))
    }
}
