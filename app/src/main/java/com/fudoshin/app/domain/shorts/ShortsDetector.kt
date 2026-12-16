package com.fudoshin.app.domain.shorts

/**
 * Spots YouTube Shorts on screen (docs/DECISIONS.md, "YouTube Shorts"). Pure, so it can be
 * unit-tested; the accessibility service collects the [ShortsSignals].
 *
 * Either of two signs is enough:
 * - **The Shorts player** fills most of the window. A Short opened from search, the feed, a
 *   channel or a link shows the player while the Home tab stays selected, so this is the main sign.
 * - **The Shorts tab is selected** in YouTube's navigation bar. That's what TalkBack reads out as
 *   "Shorts, selected", so YouTube has to keep it working, whatever it renames inside the player.
 */
object ShortsDetector {

    const val YOUTUBE = "com.google.android.youtube"

    /**
     * View names (after ":id/") of the Shorts player. Seen on YouTube 21.18 and used by other
     * open-source Shorts blockers. Not `reel_time_bar`: YouTube keeps that one over every screen,
     * normal videos included, so it says nothing about Shorts.
     */
    val PLAYER_VIEW_IDS = listOf(
        "reel_watch_player",
        "reel_player_page_container",
        "reel_recycler",
        "reel_watch_fragment_root",
        "reel_a11y_controls",
    )

    /** View name of YouTube's navigation bar (Home, Shorts, Subscriptions, You). */
    const val NAV_BAR_VIEW_ID = "pivot_bar"

    /** The Shorts tab's name, as YouTube shows it. */
    const val TAB_LABEL = "Shorts"

    /**
     * The player fills most of the window. A row of Shorts in a feed is far smaller, and some
     * blockers saw `reel_recycler` used for one.
     */
    const val MIN_PLAYER_HEIGHT_SHARE = 0.6f

    /**
     * A selected "Shorts" tab counts only in the navigation bar: a channel's own "Shorts" tab or a
     * search filter chip, near the top, lists Shorts without playing them.
     */
    const val MIN_NAV_BAR_TOP_SHARE = 0.8f

    fun isShorts(signals: ShortsSignals): Boolean =
        signals.playerViews.any { it.visible && it.heightShare >= MIN_PLAYER_HEIGHT_SHARE } ||
            signals.selectedTabs.any { tab ->
                tab.label.trim().equals(TAB_LABEL, ignoreCase = true) &&
                    (tab.inNavBar || tab.topShare >= MIN_NAV_BAR_TOP_SHARE)
            }
}

/** What the service saw in one YouTube window. */
data class ShortsSignals(
    val playerViews: List<PlayerView> = emptyList(),
    val selectedTabs: List<SelectedTab> = emptyList(),
)

/**
 * A view named like part of the Shorts player.
 *
 * @property heightShare its height as a share of the window's (0 to 1).
 */
data class PlayerView(val id: String, val visible: Boolean, val heightShare: Float)

/**
 * A selected view whose text or description is a tab name.
 *
 * @property topShare how far down the window its top edge is (0 at the top, 1 at the bottom).
 * @property inNavBar it's inside YouTube's navigation bar.
 */
data class SelectedTab(val label: String, val topShare: Float, val inNavBar: Boolean)
