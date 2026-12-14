package com.unhooked.app.domain.tamper

import com.unhooked.app.domain.policy.ProtectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TamperRulesTest {

    private val phrases = TamperPhrases(
        appActions = listOf("Force stop", "Uninstall", "Deactivate this device admin app"),
        privateDns = listOf("Private DNS provider hostname"),
        dateTime = listOf("Set time automatically", "Automatic date & time"),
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
    ) = TamperRules.check(source, title, texts, "Unhooked", protection, filterBroken, phrases, grants, appInfoPass)

    private fun t(vararg texts: String) = texts.map { ScreenText(it) }

    @Test
    fun `nothing is guarded without protection`() {
        assertNull(check(t("App info", "Unhooked", "Force stop"), ProtectionState.NONE))
    }

    @Test
    fun `app info page with its action buttons is guarded`() {
        assertEquals(TamperKind.APP_PAGE, check(t("App info", "Unhooked", "Open", "Force stop")))
    }

    @Test
    fun `a heading or window title naming Unhooked is guarded`() {
        assertEquals(TamperKind.APP_PAGE, check(listOf(ScreenText("Unhooked", heading = true), ScreenText("Use Unhooked"))))
        assertEquals(TamperKind.APP_PAGE, check(t("Use Unhooked"), title = "Unhooked"))
    }

    @Test
    fun `uninstall dialog is guarded`() {
        val dialog = listOf(ScreenText("Unhooked", dialog = true), ScreenText("Do you want to uninstall this app?", dialog = true))
        assertEquals(TamperKind.APP_PAGE, check(dialog))
    }

    @Test
    fun `lists that only include Unhooked stay usable`() {
        // Accessibility settings: TalkBack users need this page (D3).
        assertNull(check(listOf(ScreenText("Accessibility", heading = true), ScreenText("Downloaded apps"), ScreenText("Unhooked"), ScreenText("TalkBack"))))
        // All apps list.
        assertNull(check(t("All apps", "Calculator", "Unhooked", "12 MB")))
    }

    @Test
    fun `force stop on another app's page isn't about Unhooked`() {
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
    fun `developer options are guarded with any protection`() {
        assertEquals(TamperKind.DEVELOPER_OPTIONS, check(t("Developer options", "USB debugging"), filterOnly))
    }

    @Test
    fun `browser secure DNS settings are guarded, other browser screens aren't`() {
        assertEquals(TamperKind.BROWSER_SECURE_DNS, check(t("Privacy and security", "Use secure DNS"), source = WindowSource.BROWSER))
        assertNull(check(t("New tab", "Search or type URL"), source = WindowSource.BROWSER))
        // Browsers aren't Unhooked's pages even when they mention it.
        assertNull(check(t("Unhooked", "Uninstall"), source = WindowSource.BROWSER))
    }

    @Test
    fun `pages granting a missing permission stay open`() {
        val activate = listOf(
            ScreenText("Activate device admin app?", dialog = true),
            ScreenText("Unhooked", heading = true),
            ScreenText("Activate this device admin app"),
        )
        assertNull(check(activate, grants = listOf("Activate this device admin app")))
        // Once it's granted, the phrase isn't passed in and the page is guarded again.
        assertEquals(TamperKind.APP_PAGE, check(activate))
    }

    @Test
    fun `the app info pass opens Unhooked's page but not its dialogs`() {
        val appInfo = t("App info", "Unhooked", "Open", "Force stop", "Uninstall")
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
