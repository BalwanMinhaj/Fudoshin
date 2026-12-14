package com.fudoshin.app

import androidx.annotation.StringRes
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollAction
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fudoshin.app.TestSteps.finishOnboarding
import com.fudoshin.app.TestSteps.text
import com.fudoshin.app.TestSteps.waitForText
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Settings links to How protection works, Privacy and Licenses (spec §5.4, §10). */
@RunWith(AndroidJUnit4::class)
class SettingsPagesTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.finishOnboarding()
        compose.onAllNodesWithText(text(R.string.tab_settings)).onFirst().performClick()
        compose.waitForText(R.string.settings_how_protection_works)
    }

    @After
    fun close() {
        scenario?.close()
    }

    private fun openAndCheck(@StringRes row: Int, @StringRes section: Int) {
        val list = compose.onNode(hasScrollAction())
        list.performScrollToNode(hasText(text(row)) and hasClickAction())
        compose.onNode(hasText(text(row)) and hasClickAction()).performClick()
        compose.waitForText(section)
        compose.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        compose.waitForText(R.string.settings_how_protection_works)
    }

    @Test
    fun how_protection_works_lists_the_limits() {
        compose.onNodeWithText(text(R.string.settings_how_protection_works)).performClick()
        compose.waitForText(R.string.how_guarded_title)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text(R.string.how_limits_title)))
        compose.onNodeWithText(text(R.string.how_limits_title)).assertExists()
    }

    @Test
    fun privacy_and_licenses_open() {
        openAndCheck(R.string.privacy_title, R.string.privacy_nothing_title)
        openAndCheck(R.string.settings_licenses, R.string.licenses_intro)
    }
}
