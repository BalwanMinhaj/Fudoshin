package com.fudoshin.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.fudoshin.app.data.settings.SettingsRepository
import com.fudoshin.app.service.permissions.PermissionKind
import com.fudoshin.app.ui.coldturkey.ColdTurkeyScreen
import com.fudoshin.app.ui.filter.AdultFilterSetupScreen
import com.fudoshin.app.ui.info.InfoPage
import com.fudoshin.app.ui.info.InfoScreen
import com.fudoshin.app.ui.onboarding.HowItWorksScreen
import com.fudoshin.app.ui.onboarding.OnboardingDoneScreen
import com.fudoshin.app.ui.onboarding.OnboardingStep
import com.fudoshin.app.ui.onboarding.OnboardingViewModel
import com.fudoshin.app.ui.onboarding.WelcomeScreen
import com.fudoshin.app.ui.permissions.DisclosureScreen
import com.fudoshin.app.ui.permissions.PermissionsScreen
import com.fudoshin.app.ui.rules.editor.RuleEditorScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Decides where the app opens: onboarding (resumed at the last step) or the tabs. */
@HiltViewModel
class RootViewModel @Inject constructor(settings: SettingsRepository) : ViewModel() {
    private val _start = MutableStateFlow<Any?>(null)
    val start: StateFlow<Any?> = _start.asStateFlow()

    init {
        viewModelScope.launch {
            val current = settings.current()
            _start.value = when {
                current.onboardingDone -> MainRoute
                current.onboardingStep >= OnboardingStep.PERMISSIONS.ordinal -> PermissionsRoute(fromOnboarding = true)
                current.onboardingStep == OnboardingStep.HOW_IT_WORKS.ordinal -> HowItWorksRoute
                else -> WelcomeRoute
            }
        }
    }
}

@Composable
fun FudoshinRoot(
    openAdultFilter: Boolean = false,
    onOpened: () -> Unit = {},
    viewModel: RootViewModel = hiltViewModel(),
) {
    val start by viewModel.start.collectAsStateWithLifecycle()
    // Settings load in a few milliseconds; the window background shows until then.
    start?.let { RootNavHost(startDestination = it, openAdultFilter = openAdultFilter, onOpened = onOpened) }
}

@Composable
private fun RootNavHost(startDestination: Any, openAdultFilter: Boolean, onOpened: () -> Unit) {
    val nav = rememberNavController()
    LaunchedEffect(openAdultFilter) {
        if (!openAdultFilter) return@LaunchedEffect
        // Only once set up; during onboarding the filter step comes in its own time.
        if (startDestination == MainRoute) nav.navigate(AdultFilterRoute) { launchSingleTop = true }
        onOpened()
    }
    val onboarding: OnboardingViewModel = hiltViewModel()

    NavHost(navController = nav, startDestination = startDestination) {
        composable<WelcomeRoute> {
            WelcomeScreen(onGetStarted = {
                onboarding.reachedStep(OnboardingStep.HOW_IT_WORKS)
                nav.navigate(HowItWorksRoute)
            })
        }
        composable<HowItWorksRoute> {
            HowItWorksScreen(
                onBack = nav.backOrNull(),
                onContinue = {
                    onboarding.reachedStep(OnboardingStep.PERMISSIONS)
                    nav.navigate(PermissionsRoute(fromOnboarding = true))
                },
            )
        }
        composable<PermissionsRoute> { entry ->
            val route = entry.toRoute<PermissionsRoute>()
            PermissionsScreen(
                fromOnboarding = route.fromOnboarding,
                onBack = nav.backOrNull(),
                onOpen = { kind ->
                    if (kind == PermissionKind.ADULT_FILTER) nav.navigate(AdultFilterRoute)
                    else nav.navigate(DisclosureRoute(kind.name))
                },
                onContinue = { nav.navigate(OnboardingDoneRoute) },
            )
        }
        composable<DisclosureRoute> { entry ->
            val kind = PermissionKind.valueOf(entry.toRoute<DisclosureRoute>().kind)
            DisclosureScreen(kind = kind, onBack = { nav.popBackStack() }, onFinished = { nav.popBackStack() })
        }
        composable<AdultFilterRoute> {
            AdultFilterSetupScreen(onBack = { nav.popBackStack() }, onDone = { nav.popBackStack() })
        }
        composable<OnboardingDoneRoute> {
            val allGranted by onboarding.allRequiredGranted.collectAsStateWithLifecycle()
            OnboardingDoneScreen(
                allRequiredGranted = allGranted,
                onFinish = {
                    onboarding.finish {
                        nav.navigate(MainRoute) { popUpTo(nav.graph.id) { inclusive = true } }
                    }
                },
            )
        }
        composable<MainRoute> {
            MainShell(
                onOpenPermissions = { nav.navigate(PermissionsRoute(fromOnboarding = false)) },
                onOpenAdultFilter = { nav.navigate(AdultFilterRoute) },
                onOpenRule = { id -> nav.navigate(RuleEditorRoute(id)) },
                onOpenColdTurkey = { extend -> nav.navigate(ColdTurkeyRoute(extend)) },
                onOpenInfo = { page -> nav.navigate(InfoRoute(page.name)) },
            )
        }
        composable<InfoRoute> { entry ->
            InfoScreen(page = InfoPage.valueOf(entry.toRoute<InfoRoute>().page), onBack = { nav.popBackStack() })
        }
        composable<RuleEditorRoute> {
            RuleEditorScreen(onClose = { nav.popBackStack() }, onOpenAdultFilter = { nav.navigate(AdultFilterRoute) })
        }
        composable<ColdTurkeyRoute> {
            ColdTurkeyScreen(onClose = { nav.popBackStack() }, onOpenAdultFilter = { nav.navigate(AdultFilterRoute) })
        }
    }
}

/** A back action, or null on the first screen (where back leaves the app). */
private fun NavHostController.backOrNull(): (() -> Unit)? =
    if (previousBackStackEntry != null) ({ popBackStack() }) else null
