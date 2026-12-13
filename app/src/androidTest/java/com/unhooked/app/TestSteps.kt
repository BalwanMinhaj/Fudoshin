package com.unhooked.app

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry

/** Shared steps for UI tests. Every test starts from a fresh install (test orchestrator). */
object TestSteps {
    val context = InstrumentationRegistry.getInstrumentation().targetContext!!

    fun text(@StringRes id: Int): String = context.getString(id)

    fun text(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    /** Waits for screens that load on a background thread (the app list, a rule). */
    fun ComposeTestRule.waitFor(matcher: SemanticsMatcher, timeoutMs: Long = 10_000) {
        waitUntil(timeoutMs) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    fun ComposeTestRule.waitForText(@StringRes id: Int) = waitFor(hasText(text(id)))

    fun ComposeTestRule.waitForTag(tag: String) = waitFor(hasTestTag(tag))

    /** Goes through onboarding without granting anything, ending on Home. */
    fun ComposeTestRule.finishOnboarding() {
        waitForText(R.string.onboarding_get_started)
        onNodeWithText(text(R.string.onboarding_get_started)).performClick()
        onNodeWithText(text(R.string.action_continue)).performClick()
        onNodeWithText(text(R.string.action_continue)).performClick()
        onNodeWithText(text(R.string.onboarding_done_button)).performClick()
        waitForText(R.string.home_start_cold_turkey)
    }
}
