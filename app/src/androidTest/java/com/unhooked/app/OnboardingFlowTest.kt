package com.unhooked.app

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Walks through onboarding on a fresh install: Welcome → How it works → Permissions checklist →
 * a disclosure → Done → Home. Permissions themselves are granted in system screens, which this
 * test doesn't drive.
 *
 * One test on purpose: DataStore keeps settings in memory for the life of the process, so a
 * second test in the same run would not start from a fresh install.
 *
 * Note: this clears Unhooked's settings on the device it runs on.
 */
@RunWith(AndroidJUnit4::class)
class OnboardingFlowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private var scenario: ActivityScenario<MainActivity>? = null

    private fun text(@StringRes id: Int) = context.getString(id)

    @Before
    fun freshInstall() {
        // The settings DataStore is created lazily by the activity, so deleting the file first
        // starts onboarding from the beginning.
        File(context.filesDir, "datastore/settings.preferences_pb").delete()
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun close() {
        scenario?.close()
    }

    @Test
    fun onboarding_shows_disclosures_and_reaches_home() {
        // Welcome
        compose.onNodeWithText(text(R.string.onboarding_welcome_title)).assertExists()
        compose.onNodeWithText(text(R.string.onboarding_get_started)).performClick()

        // How it works
        compose.onNodeWithText(text(R.string.onboarding_how_title)).assertExists()
        compose.onNodeWithText(text(R.string.onboarding_how_cold_turkey_title)).assertExists()
        compose.onNodeWithText(text(R.string.action_continue)).performClick()

        // Permissions checklist lists the three needed permissions.
        compose.onNodeWithText(text(R.string.permissions_title)).assertExists()
        for (name in listOf(R.string.perm_accessibility_name, R.string.perm_usage_name, R.string.perm_admin_name)) {
            compose.onNodeWithText(text(name)).performScrollTo().assertExists()
        }

        // Tapping one opens its disclosure first, not the system screen.
        compose.onNodeWithText(text(R.string.perm_usage_name)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.disclosure_usage_title)).assertExists()
        compose.onNodeWithText(text(R.string.disclosure_uses_title)).assertExists()
        compose.onNodeWithText(text(R.string.disclosure_privacy_title)).performScrollTo().assertExists()
        compose.onNodeWithText(text(R.string.disclosure_agree)).assertExists()

        // "Not now" goes back to the checklist.
        compose.onNodeWithText(text(R.string.disclosure_not_now)).performClick()
        compose.onNodeWithText(text(R.string.permissions_title)).assertExists()
        compose.onNodeWithText(text(R.string.action_continue)).performClick()

        // Done → Home
        compose.onNodeWithText(text(R.string.onboarding_done_title)).assertExists()
        compose.onNodeWithText(text(R.string.onboarding_done_button)).performClick()
        compose.onNodeWithText(text(R.string.home_start_cold_turkey)).assertExists()
        compose.onNodeWithText(text(R.string.tab_rules)).assertExists()
    }
}
