package com.fudoshin.app

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fudoshin.app.ui.components.EmergencyExitDialog
import com.fudoshin.app.ui.theme.FudoshinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The emergency exit dialog (spec §3.7): exits left, then a 10-second wait before Confirm. */
@RunWith(AndroidJUnit4::class)
class EmergencyExitDialogTest {

    @get:Rule
    val compose = createComposeRule()

    private val res = InstrumentationRegistry.getInstrumentation().targetContext.resources

    @Test
    fun confirm_waits_ten_seconds() {
        var confirmed = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            FudoshinTheme { EmergencyExitDialog(exitsLeft = 2, onConfirm = { confirmed++ }, onDismiss = {}) }
        }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText(res.getQuantityString(R.plurals.exit_dialog_left, 2, 2)).assertExists()
        compose.onNodeWithText(res.getQuantityString(R.plurals.exit_dialog_wait, 10, 10)).assertIsNotEnabled()

        compose.mainClock.advanceTimeBy(5_000)
        compose.onNodeWithText(res.getQuantityString(R.plurals.exit_dialog_wait, 5, 5)).assertIsNotEnabled()

        compose.mainClock.advanceTimeBy(5_100)
        compose.onNodeWithText(res.getString(R.string.exit_dialog_confirm)).assertIsEnabled().performClick()
        compose.mainClock.advanceTimeByFrame()
        assertEquals(1, confirmed)
    }

    @Test
    fun no_exits_left_never_confirms() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            FudoshinTheme { EmergencyExitDialog(exitsLeft = 0, onConfirm = {}, onDismiss = {}) }
        }
        compose.mainClock.advanceTimeBy(11_000)
        compose.onNodeWithText(res.getString(R.string.exit_dialog_confirm)).assertIsNotEnabled()
    }
}
