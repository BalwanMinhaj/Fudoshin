package com.fudoshin.app.domain.tamper

import com.fudoshin.app.domain.policy.ProtectionState

/** What a guarded screen was (spec §7.3, docs/DECISIONS.md D1 and D3). */
enum class TamperKind {
    /** A page or dialog about Fudoshin: app info, uninstall, force stop, device admin, its accessibility switch. */
    APP_PAGE,
    PRIVATE_DNS,
    DATE_TIME,
    BROWSER_SECURE_DNS,
    DEVELOPER_OPTIONS,
}

/** Where a window comes from. */
enum class WindowSource {
    /** Settings, the package installer, Play Store, and similar (spec §7.3 list). */
    PROTECTED_APP,
    BROWSER,
}

/** One piece of text on screen. */
data class ScreenText(
    val text: String,
    /** Marked as a heading, or a known page-header or dialog-title view. */
    val heading: Boolean = false,
    /** Part of a dialog (alert title or message). */
    val dialog: Boolean = false,
)

/** Phrases that identify guarded screens. They live in resources, for other languages and phone brands. */
data class TamperPhrases(
    /** Button labels found only on a single app's page, e.g. "Force stop", "Uninstall". Matched exactly. */
    val appActions: List<String>,
    val privateDns: List<String>,
    val dateTime: List<String>,
    /** Titles of the date and time page. Matched exactly against the window title or a heading. */
    val dateTimeTitles: List<String>,
    val secureDns: List<String>,
    val developer: List<String>,
)

/**
 * Decides whether a window is a guarded screen. Pure, so it can be unit-tested; the service
 * collects the text.
 *
 * Pages about Fudoshin are matched narrowly (D3): the window title, a heading, or a dialog must
 * name Fudoshin, or the page must name it and carry a single-app action such as "Force stop".
 * A list that merely includes Fudoshin (Accessibility, All apps) stays usable.
 */
object TamperRules {

    /**
     * @param filterBroken Private DNS is off or set to another hostname. The Private DNS dialog
     *   is then left open so it can be fixed; browsers are blocked until it is.
     * @param grantPhrases Phrases of Android's pages that grant Fudoshin a permission it doesn't
     *   have yet (device admin activation, usage access, battery, notifications). Those pages stay
     *   open so a skipped permission can still be granted; they can't take anything away.
     * @param appInfoPass Fudoshin's own App info was opened from its "Allow restricted settings"
     *   hint and the permission is still missing. Pages about Fudoshin stay open then, so the ⋮
     *   menu can be reached; dialogs about it (uninstall, force stop, clear storage) don't.
     */
    fun check(
        source: WindowSource,
        windowTitle: String?,
        texts: List<ScreenText>,
        appLabel: String,
        protection: ProtectionState,
        filterBroken: Boolean,
        phrases: TamperPhrases,
        grantPhrases: List<String> = emptyList(),
        appInfoPass: Boolean = false,
    ): TamperKind? {
        if (!protection.tamperGuardActive) return null
        fun contains(list: List<String>) = texts.any { t -> list.any { t.text.contains(it, ignoreCase = true) } }

        return when (source) {
            WindowSource.BROWSER -> if (contains(phrases.secureDns)) TamperKind.BROWSER_SECURE_DNS else null
            WindowSource.PROTECTED_APP -> when {
                isAboutApp(windowTitle, texts, appLabel, phrases.appActions) &&
                    !contains(grantPhrases) &&
                    !(appInfoPass && texts.none { it.dialog }) -> TamperKind.APP_PAGE
                !filterBroken && contains(phrases.privateDns) -> TamperKind.PRIVATE_DNS
                contains(phrases.developer) -> TamperKind.DEVELOPER_OPTIONS
                protection.strictActive &&
                    (contains(phrases.dateTime) || isTitled(windowTitle, texts, phrases.dateTimeTitles)) -> TamperKind.DATE_TIME
                else -> null
            }
        }
    }

    private fun isTitled(windowTitle: String?, texts: List<ScreenText>, titles: List<String>): Boolean {
        fun matches(text: String) = titles.any { text.trim().equals(it, ignoreCase = true) }
        return windowTitle?.let(::matches) == true || texts.any { it.heading && matches(it.text) }
    }

    private fun isAboutApp(windowTitle: String?, texts: List<ScreenText>, label: String, actions: List<String>): Boolean {
        if (windowTitle?.contains(label, ignoreCase = true) == true) return true
        val mentions = texts.filter { it.text.contains(label, ignoreCase = true) }
        if (mentions.isEmpty()) return false
        if (mentions.any { it.heading || it.dialog }) return true
        val isDialog = texts.any { it.dialog }
        if (isDialog) return true
        return texts.any { t -> actions.any { t.text.trim().equals(it, ignoreCase = true) } }
    }
}
