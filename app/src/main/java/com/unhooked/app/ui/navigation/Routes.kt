package com.unhooked.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.ui.graphics.vector.ImageVector
import com.unhooked.app.R
import kotlinx.serialization.Serializable

// --- Root graph ---

@Serializable data object WelcomeRoute
@Serializable data object HowItWorksRoute
@Serializable data class PermissionsRoute(val fromOnboarding: Boolean)

/** [kind] is a [com.unhooked.app.service.permissions.PermissionKind] name. */
@Serializable data class DisclosureRoute(val kind: String)
@Serializable data object AdultFilterRoute
@Serializable data object OnboardingDoneRoute

/** The tabbed app. */
@Serializable data object MainRoute

/** Full-screen rule editor. [ruleId] 0 creates a new rule. */
@Serializable data class RuleEditorRoute(val ruleId: Long = 0)

/** Start a cold turkey, or extend the running one. */
@Serializable data class ColdTurkeyRoute(val extend: Boolean = false)

/** How protection works, privacy, licenses ([com.unhooked.app.ui.info.InfoPage] name). */
@Serializable data class InfoRoute(val page: String)

// --- Tabs inside MainRoute ---

@Serializable data object HomeRoute
@Serializable data object RulesRoute
@Serializable data object SettingsRoute

/** The three tabs (spec §5.1). */
enum class TopLevelDestination(
    val route: Any,
    @param:StringRes val label: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME(HomeRoute, R.string.tab_home, Icons.Filled.Home, Icons.Outlined.Home),
    RULES(RulesRoute, R.string.tab_rules, Icons.Filled.Timer, Icons.Outlined.Timer),
    SETTINGS(SettingsRoute, R.string.tab_settings, Icons.Filled.Settings, Icons.Outlined.Settings),
}
