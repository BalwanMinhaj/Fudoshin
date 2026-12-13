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
