package com.fudoshin.app.domain.shorts

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The cases come from YouTube 21.18's screen as accessibility reports it (emulator, 1080x2400):
 * the Shorts player spans y 63 to 2211, the navigation bar sits at y 2211, and `reel_time_bar`
 * covers the whole screen everywhere.
 */
class ShortsDetectorTest {

    private val fullPlayer = PlayerView("reel_watch_player", visible = true, heightShare = 2148f / 2400)
    private val navBarShorts = SelectedTab("Shorts", topShare = 2211f / 2400, inNavBar = true)

    @Test
    fun `nothing seen is not Shorts`() {
        assertFalse(ShortsDetector.isShorts(ShortsSignals()))
    }

    @Test
    fun `the player filling the screen is Shorts`() {
        assertTrue(ShortsDetector.isShorts(ShortsSignals(playerViews = listOf(fullPlayer))))
    }

    @Test
    fun `a Short opened from search is Shorts though Home stays the selected tab`() {
        val signals = ShortsSignals(
            playerViews = listOf(fullPlayer),
            selectedTabs = listOf(SelectedTab("Home", topShare = 0.92f, inNavBar = true)),
        )
        assertTrue(ShortsDetector.isShorts(signals))
    }

    @Test
    fun `a row of Shorts in a feed is not the player`() {
        val shelf = PlayerView("reel_recycler", visible = true, heightShare = 0.3f)
        assertFalse(ShortsDetector.isShorts(ShortsSignals(playerViews = listOf(shelf))))
    }

    @Test
    fun `a player that isn't visible doesn't count`() {
        val hidden = fullPlayer.copy(visible = false)
        assertFalse(ShortsDetector.isShorts(ShortsSignals(playerViews = listOf(hidden))))
    }

    @Test
    fun `the time bar YouTube keeps over every screen isn't looked for`() {
        assertFalse("reel_time_bar" in ShortsDetector.PLAYER_VIEW_IDS)
    }

    @Test
    fun `the selected Shorts tab in the navigation bar is Shorts`() {
        assertTrue(ShortsDetector.isShorts(ShortsSignals(selectedTabs = listOf(navBarShorts))))
    }

    @Test
    fun `the tab label is matched whatever its case and spacing`() {
        val tab = navBarShorts.copy(label = " SHORTS ")
        assertTrue(ShortsDetector.isShorts(ShortsSignals(selectedTabs = listOf(tab))))
    }

    @Test
    fun `a selected tab near the bottom counts even if the bar was renamed`() {
        val tab = navBarShorts.copy(inNavBar = false)
        assertTrue(ShortsDetector.isShorts(ShortsSignals(selectedTabs = listOf(tab))))
    }

    @Test
    fun `a channel's Shorts tab or a search chip near the top is not the player`() {
        val chip = SelectedTab("Shorts", topShare = 0.2f, inNavBar = false)
        assertFalse(ShortsDetector.isShorts(ShortsSignals(selectedTabs = listOf(chip))))
    }

    @Test
    fun `other selected tabs are not Shorts`() {
        val home = SelectedTab("Home", topShare = 0.92f, inNavBar = true)
        assertFalse(ShortsDetector.isShorts(ShortsSignals(selectedTabs = listOf(home))))
    }

    @Test
    fun `a video titled with #shorts is not the Shorts tab`() {
        val title = SelectedTab("Ranking Funny Dog Videos! #funny #dog #shorts", topShare = 0.92f, inNavBar = true)
        assertFalse(ShortsDetector.isShorts(ShortsSignals(selectedTabs = listOf(title))))
    }
}
