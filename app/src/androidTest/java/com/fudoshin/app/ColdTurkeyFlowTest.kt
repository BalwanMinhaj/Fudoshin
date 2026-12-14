package com.fudoshin.app

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fudoshin.app.TestSteps.filterGated
import com.fudoshin.app.TestSteps.finishOnboarding
import com.fudoshin.app.TestSteps.text
import com.fudoshin.app.TestSteps.waitFor
import com.fudoshin.app.TestSteps.waitForTag
import com.fudoshin.app.TestSteps.waitForText
import com.fudoshin.app.ui.components.SEARCH_TAG
import org.junit.After
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The cold turkey flow (spec §3.5, §5.2): mode → apps → duration → review → 5-second hold.
 * Starting one needs the adult filter on (spec §7.4); which test runs depends on whether this
 * device has Private DNS set to the filter.
 *
 * Note: UI tests clear Fudoshin's data on the device they run on, which also ends the test's
 * cold turkey.
 */
@RunWith(AndroidJUnit4::class)
class ColdTurkeyFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.finishOnboarding()
        compose.onNodeWithText(text(R.string.home_start_cold_turkey)).performClick()
        compose.waitForText(R.string.ct_mode_title)
    }

    @After
    fun close() {
        scenario?.close()
    }

    @Test
    fun needs_the_adult_filter_first() {
        assumeTrue("Private DNS is set to the filter here", compose.filterGated())
        compose.onNodeWithText(text(R.string.editor_next)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.filter_first_action)).assertExists()
    }

    @Test
    fun starts_after_holding_and_shows_on_home() {
        assumeFalse("Private DNS isn't set to the filter here", compose.filterGated())
        compose.onNodeWithText(text(R.string.editor_next)).performClick()

        compose.waitForTag(SEARCH_TAG)
        compose.onNodeWithText(text(R.string.picker_show_system)).performClick()
        compose.onNodeWithTag(SEARCH_TAG).performTextInput("Settings")
        compose.waitForTag("app:com.android.settings")
        compose.onNodeWithTag("app:com.android.settings").performClick()
        compose.onNodeWithText(text(R.string.editor_next)).performClick()

        compose.waitForText(R.string.ct_duration_title)
        compose.onNodeWithText(text(R.string.editor_next)).performClick()

        compose.waitForText(R.string.ct_review_title)
        compose.onNodeWithText(text(R.string.ct_start)).performClick()

        // A quick tap doesn't start it; the screen-reader action runs the 5-second countdown.
        compose.onNodeWithText(text(R.string.ct_hold_start)).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitFor(hasText(text(R.string.home_cold_turkey_active)), timeoutMs = 15_000)
        compose.onNodeWithText(text(R.string.home_extend)).assertExists()
    }
}
