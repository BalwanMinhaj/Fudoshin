package com.fudoshin.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Policy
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fudoshin.app.R
import com.fudoshin.app.domain.filter.FilterGuard
import com.fudoshin.app.ui.info.InfoPage
import com.fudoshin.app.ui.format.formats

@Composable
fun SettingsScreen(
    onOpenPermissions: () -> Unit,
    onOpenAdultFilter: () -> Unit,
    onOpenInfo: (InfoPage) -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val context = LocalContext.current
    val versionName = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    var showExits by rememberSaveable { mutableStateOf(false) }
    if (showExits) {
        AlertDialog(
            onDismissRequest = { showExits = false },
            icon = { Icon(Icons.AutoMirrored.Outlined.ExitToApp, contentDescription = null) },
            title = { Text(stringResource(R.string.settings_emergency_exits)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = pluralStringResource(R.plurals.settings_exits_left, state.exits.left, state.exits.left),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(stringResource(R.string.exits_info_body))
                }
            },
            confirmButton = { TextButton(onClick = { showExits = false }) { Text(stringResource(R.string.action_close)) } },
        )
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
                    summary = state.exits.pauseUntilTrusted?.let {
                        stringResource(R.string.exits_paused_until, formats().timeSoon(it, System.currentTimeMillis()))
                    } ?: pluralStringResource(R.plurals.settings_exits_left, state.exits.left, state.exits.left),
                    onClick = { showExits = true },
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
                    summary = stringResource(R.string.settings_how_protection_works_summary),
                    onClick = { onOpenInfo(InfoPage.HOW_PROTECTION_WORKS) },
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Outlined.Policy,
                    title = stringResource(R.string.privacy_title),
                    summary = stringResource(R.string.settings_privacy_summary),
                    onClick = { onOpenInfo(InfoPage.PRIVACY) },
                )
            }
            item {
                SettingsRow(
                    icon = Icons.Outlined.Description,
                    title = stringResource(R.string.settings_licenses),
                    onClick = { onOpenInfo(InfoPage.LICENSES) },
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
