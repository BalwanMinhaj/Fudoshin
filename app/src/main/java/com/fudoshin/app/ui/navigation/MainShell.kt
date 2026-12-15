package com.fudoshin.app.ui.navigation

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fudoshin.app.ui.home.HomeScreen
import com.fudoshin.app.ui.info.InfoPage
import com.fudoshin.app.ui.rules.RulesScreen
import com.fudoshin.app.ui.settings.SettingsScreen

/**
 * The tabbed app: a bottom bar on phones, a navigation rail on tablets and unfolded foldables.
 * NavigationSuiteScaffold picks the layout from the window size class.
 */
@Composable
fun MainShell(
    onOpenPermissions: () -> Unit,
    onOpenAdultFilter: () -> Unit,
    onOpenRule: (ruleId: Long) -> Unit,
    onOpenColdTurkey: (extend: Boolean) -> Unit,
    onOpenInfo: (InfoPage) -> Unit,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    // Mono: a white bar with an ink pill behind the selected tab, as in the redesign.
    val scheme = MaterialTheme.colorScheme
    val itemColors = NavigationSuiteDefaults.itemColors(
        navigationBarItemColors = NavigationBarItemDefaults.colors(
            selectedIconColor = scheme.onPrimary,
            selectedTextColor = scheme.onSurface,
            indicatorColor = scheme.primary,
            unselectedIconColor = scheme.onSurfaceVariant,
            unselectedTextColor = scheme.onSurfaceVariant,
        ),
        navigationRailItemColors = NavigationRailItemDefaults.colors(
            selectedIconColor = scheme.onPrimary,
            selectedTextColor = scheme.onSurface,
            indicatorColor = scheme.primary,
            unselectedIconColor = scheme.onSurfaceVariant,
            unselectedTextColor = scheme.onSurfaceVariant,
        ),
    )
    NavigationSuiteScaffold(
        navigationSuiteColors = NavigationSuiteDefaults.colors(
            navigationBarContainerColor = scheme.surfaceContainerLowest,
            navigationRailContainerColor = scheme.surfaceContainerLowest,
        ),
        navigationSuiteItems = {
            TopLevelDestination.entries.forEach { destination ->
                val selected = currentDestination?.hierarchy
                    ?.any { it.hasRoute(destination.route::class) } == true
                item(
                    selected = selected,
                    onClick = { navController.navigateToTopLevel(destination) },
                    icon = {
                        Icon(
                            imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                            contentDescription = null, // the label below names it
                        )
                    },
                    label = { Text(stringResource(destination.label)) },
                    colors = itemColors,
                )
            }
        },
    ) {
        NavHost(navController = navController, startDestination = HomeRoute) {
            composable<HomeRoute> {
                HomeScreen(
                    onFixPermissions = onOpenPermissions,
                    onOpenAdultFilter = onOpenAdultFilter,
                    onOpenColdTurkey = onOpenColdTurkey,
                )
            }
            composable<RulesRoute> { RulesScreen(onOpenRule = onOpenRule) }
            composable<SettingsRoute> {
                SettingsScreen(
                    onOpenPermissions = onOpenPermissions,
                    onOpenAdultFilter = onOpenAdultFilter,
                    onOpenInfo = onOpenInfo,
                )
            }
        }
    }
}

private fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
