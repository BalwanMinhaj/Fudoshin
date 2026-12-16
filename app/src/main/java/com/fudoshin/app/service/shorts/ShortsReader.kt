package com.fudoshin.app.service.shorts

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.fudoshin.app.domain.shorts.PlayerView
import com.fudoshin.app.domain.shorts.SelectedTab
import com.fudoshin.app.domain.shorts.ShortsDetector
import com.fudoshin.app.domain.shorts.ShortsSignals

/**
 * Collects the [ShortsSignals] of one YouTube window for [ShortsDetector]. It asks YouTube for a
 * few named views and for views labelled "Shorts", instead of reading the whole screen: video
 * titles, comments and everything else stay unread.
 */
object ShortsReader {

    fun read(root: AccessibilityNodeInfo): ShortsSignals {
        val pkg = root.packageName?.toString() ?: return ShortsSignals()
        val window = Rect().also(root::getBoundsInScreen)
        if (window.height() <= 0) return ShortsSignals()

        // Stop at the first part of the player that fills the screen: one is enough.
        val players = ArrayList<PlayerView>()
        for (id in ShortsDetector.PLAYER_VIEW_IDS) {
            for (node in root.findAccessibilityNodeInfosByViewId("$pkg:id/$id")) {
                val bounds = Rect().also(node::getBoundsInScreen)
                players += PlayerView(id, node.isVisibleToUser, bounds.height().toFloat() / window.height())
            }
            if (ShortsDetector.isShorts(ShortsSignals(playerViews = players))) return ShortsSignals(playerViews = players)
        }

        // Matches text or description containing "Shorts", e.g. every "#shorts" title in a feed;
        // the detector keeps only a selected tab named exactly that.
        val tabs = root.findAccessibilityNodeInfosByText(ShortsDetector.TAB_LABEL)
            .filter { it.isSelected }
            .map { node ->
                val bounds = Rect().also(node::getBoundsInScreen)
                SelectedTab(
                    label = (node.text ?: node.contentDescription)?.toString().orEmpty(),
                    topShare = (bounds.top - window.top).toFloat() / window.height(),
                    inNavBar = isInNavBar(node, "$pkg:id/${ShortsDetector.NAV_BAR_VIEW_ID}"),
                )
            }
        return ShortsSignals(playerViews = players, selectedTabs = tabs)
    }

    private fun isInNavBar(node: AccessibilityNodeInfo, navBarId: String): Boolean {
        var current: AccessibilityNodeInfo? = node.parent
        repeat(MAX_NAV_BAR_DEPTH) {
            val parent = current ?: return false
            if (parent.viewIdResourceName == navBarId) return true
            current = parent.parent
        }
        return false
    }

    /** The tab's label sits two or three levels below the bar. */
    private const val MAX_NAV_BAR_DEPTH = 4
}
