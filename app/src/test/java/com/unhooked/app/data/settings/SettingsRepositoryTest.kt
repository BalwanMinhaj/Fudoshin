package com.unhooked.app.data.settings

import app.cash.turbine.test
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.unhooked.app.domain.time.Countdown
import com.unhooked.app.domain.time.TickStamp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val storeScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val repository by lazy {
        SettingsRepository(
            PreferenceDataStoreFactory.create(scope = storeScope) { File(tmp.root, "settings.preferences_pb") },
        )
    }

    @After
    fun tearDown() = storeScope.cancel()

    @Test
    fun `filter turn-off countdown is saved and cleared`() = runTest {
        val countdown = Countdown.start(24 * 60 * 60 * 1000L, TickStamp(trusted = 1_800_000_000_000L, elapsed = 5_000, bootCount = 9))

        repository.settings.map { it.filterTurnOff }.distinctUntilChanged().test {
            assertNull(awaitItem())

            repository.setFilterTurnOff(countdown)
            assertEquals(countdown, awaitItem())

            repository.setFilterTurnOff(null)
            assertNull(awaitItem())
        }
    }

    @Test
    fun `defaults, then onboarding and filter flags`() = runTest {
        repository.settings.test {
            val initial = awaitItem()
            assertFalse(initial.onboardingDone)
            assertFalse(initial.adultFilterEnabled)

            repository.setOnboardingDone(true)
            assertTrue(awaitItem().onboardingDone)

            repository.setAdultFilterEnabled(true)
            assertTrue(awaitItem().adultFilterEnabled)
        }
    }
}
