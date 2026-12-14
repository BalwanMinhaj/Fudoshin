package com.fudoshin.app

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import com.fudoshin.app.ui.rules.LOCK_BADGE_TAG
import org.junit.After
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Creating rules (spec §5.2) and the lock (spec §3.1). Uses the Settings app as the target,
 * since every phone has it. Nothing is blocked here: the accessibility service isn't on.
 *
 * Note: UI tests clear Fudoshin's data on the device they run on.
 */
@RunWith(AndroidJUnit4::class)
class RuleCreationTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null

    private val target = "com.android.settings"

    /** "30 min a day · Every day" */
    private val summary30 = text(
        R.string.rule_summary_joined,
        text(R.string.rule_summary_limit, text(R.string.duration_minutes, 30)),
        text(R.string.weekdays_every_day),
    )

    @Before
    fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.finishOnboarding()
    }

    @After
    fun close() {
        scenario?.close()
    }

    /** Type → apps → configure (default 30 min) → finish, optionally locking it. */
    private fun createDailyLimit(lock: Boolean) {
        compose.onNodeWithText(text(R.string.tab_rules)).performClick()
        compose.onNodeWithContentDescription(text(R.string.rules_add)).performClick()

        compose.waitForText(R.string.rule_type_daily_limit)
        compose.onNodeWithText(text(R.string.rule_type_daily_limit)).performClick()
        compose.onNodeWithText(text(R.string.editor_next)).performClick()

        compose.waitForTag(SEARCH_TAG)
        compose.onNodeWithText(text(R.string.picker_show_system)).performClick()
        compose.onNodeWithTag(SEARCH_TAG).performTextInput("Settings")
        compose.waitForTag("app:$target")
        compose.onNodeWithTag("app:$target").performClick()
        compose.onNodeWithText(TestSteps.context.resources.getQuantityString(R.plurals.editor_apps_selected, 1, 1)).assertExists()
        compose.onNodeWithText(text(R.string.editor_next)).performClick()

        compose.onNodeWithText(text(R.string.editor_configure_limit_title)).assertExists()
        compose.onNodeWithText(text(R.string.editor_next)).performClick()

        compose.onNodeWithText(text(R.string.editor_finish_title)).assertExists()
        if (lock) {
            assumeFalse("Private DNS isn't set to the filter here, so a lock can't start", compose.filterGated())
            compose.onNodeWithText(text(R.string.editor_lock_title)).performClick()
        }
        compose.onNodeWithText(text(R.string.editor_save)).performClick()
        if (lock) compose.onNodeWithText(text(R.string.editor_lock_confirm)).performClick()

        compose.waitFor(hasText(summary30))
    }

    @Test
    fun create_daily_limit_rule() {
        createDailyLimit(lock = false)
        compose.onNodeWithText(summary30).assertExists()
        compose.onNodeWithTag(LOCK_BADGE_TAG, useUnmergedTree = true).assertDoesNotExist()

        // An unlocked rule can be deleted.
        compose.onNodeWithText(summary30).performClick()
        compose.waitForText(R.string.editor_title_edit)
        compose.onNodeWithContentDescription(text(R.string.editor_delete)).performClick()
        compose.onNodeWithText(text(R.string.editor_delete_confirm)).performClick()
        compose.waitForText(R.string.rules_empty_title)
    }

    @Test
    fun lock_needs_the_adult_filter() {
        compose.onNodeWithText(text(R.string.tab_rules)).performClick()
        compose.onNodeWithContentDescription(text(R.string.rules_add)).performClick()
        compose.waitForText(R.string.rule_type_daily_limit)
        compose.onNodeWithText(text(R.string.rule_type_daily_limit)).performClick()
        compose.onNodeWithText(text(R.string.editor_next)).performClick()
        compose.waitForTag(SEARCH_TAG)
        compose.onNodeWithText(text(R.string.picker_show_system)).performClick()
        compose.onNodeWithTag(SEARCH_TAG).performTextInput("Settings")
        compose.waitForTag("app:$target")
        compose.onNodeWithTag("app:$target").performClick()
        compose.onNodeWithText(text(R.string.editor_next)).performClick()
        compose.onNodeWithText(text(R.string.editor_next)).performClick()

        assumeTrue("Private DNS is set to the filter here", compose.filterGated())
        compose.onNodeWithText(text(R.string.editor_lock_title)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.filter_first_action)).assertExists()
    }

    @Test
    fun locked_rule_shows_its_lock_and_cant_be_deleted() {
        createDailyLimit(lock = true)
        compose.onNodeWithTag(LOCK_BADGE_TAG, useUnmergedTree = true).assertExists()

        compose.onNodeWithText(summary30).performClick()
        compose.waitForText(R.string.editor_title_edit)
        compose.onNodeWithContentDescription(text(R.string.editor_delete)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.editor_locked_type)).assertExists()
    }
}
