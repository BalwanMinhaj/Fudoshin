package com.fudoshin.app.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fudoshin.app.data.settings.SettingsRepository
import com.fudoshin.app.service.permissions.PermissionChecker
import com.fudoshin.app.service.permissions.missingRequired
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val permissions: PermissionChecker,
) : ViewModel() {

    val allRequiredGranted: StateFlow<Boolean> = permissions.statuses
        .map { it.missingRequired.isEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    /** Remembers progress so setup resumes here if the app is closed. */
    fun reachedStep(step: OnboardingStep) {
        viewModelScope.launch { settings.setOnboardingStep(step.ordinal) }
    }

    fun refresh() = permissions.refresh()

    fun finish(then: () -> Unit) {
        viewModelScope.launch {
            settings.setOnboardingDone(true)
            then()
        }
    }
}

enum class OnboardingStep { WELCOME, HOW_IT_WORKS, PERMISSIONS }
