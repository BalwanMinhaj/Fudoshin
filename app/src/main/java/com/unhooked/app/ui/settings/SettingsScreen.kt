package com.unhooked.app.ui.settings

import com.unhooked.app.ui.format.formats
import com.unhooked.app.domain.filter.FilterGuard
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unhooked.app.R


@Composable
fun SettingsScreen(
    onOpenPermissions: () -> Unit,
    onOpenAdultFilter: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val context = LocalContext.current
    val versionName = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding(),
            ),
        ) {
            item {
                SettingsRow(
                    icon = Icons.Outlined.FilterAlt,
                    title = stringResource(R.string.settings_adult_filter),
                    summary = when (val guard = state.filterGuard) {
                        is FilterGuard.TurningOff -> stringResource(R.string.settings_filter_turning_off, formats().remaining(guard.remainingMs))
                        FilterGuard.NotEnabled ->
                            if (state.filterOn) stringResource(R.string.home_chip_filter_on) else stringResource(R.string.settings_adult_filter_summary)
                        else -> stringResource(if (state.filterOn) R.string.home_chip_filter_on else R.string.home_chip_filter_off)
                    },
                    onClick = onOpenAdultFilter,
                )
            }
            item {
                SettingsRow(
                    icon = Icons.AutoMirrored.Outlined.ExitToApp,
                    title = stringResource(R.string.settings_emergency_exits),
                    summary = stringResource(R.string.settings_emergency_exits_summary),
                    onClick = null, // Phase 9
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Outlined.VerifiedUser,
                    title = stringResource(R.string.settings_permissions),
                    summary = stringResource(
                        if (state.protectionMissing) R.string.settings_permissions_missing else R.string.settings_permissions_summary,
                    ),
                    summaryIsWarning = state.protectionMissing,
                    onClick = onOpenPermissions,
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Outlined.Shield,
                    title = stringResource(R.string.settings_how_protection_works),
                    onClick = null, // Phase 10
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Outlined.Description,
                    title = stringResource(R.string.settings_licenses),
                    onClick = null, // Phase 10
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Outlined.Info,
                    title = stringResource(R.string.settings_version, versionName),
                    onClick = null,
                )
            }
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    onClick: (() -> Unit)?,
    summary: String? = null,
    summaryIsWarning: Boolean = false,
) {
    ListItem(
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        leadingContent = { Icon(icon, contentDescription = null) },
        supportingContent = summary?.let {
            {
                Text(
                    text = it,
                    color = if (summaryIsWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    ) {
        Text(title)
    }
}
