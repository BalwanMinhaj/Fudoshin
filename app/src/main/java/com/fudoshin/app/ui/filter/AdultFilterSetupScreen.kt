package com.fudoshin.app.ui.filter

import com.fudoshin.app.ui.format.formats
import com.fudoshin.app.domain.filter.FilterGuard
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fudoshin.app.R
import com.fudoshin.app.service.DeviceChecks
import com.fudoshin.app.domain.filter.FilterConfig
import com.fudoshin.app.domain.model.FilterStatus
import com.fudoshin.app.service.permissions.PermissionIntents
import com.fudoshin.app.ui.components.BackButton
import com.fudoshin.app.ui.components.BottomActions
import com.fudoshin.app.ui.components.ContentMaxWidth
import com.fudoshin.app.ui.components.HeroIcon
import kotlinx.coroutines.launch

/** Guided Private DNS setup (spec §7.4). Turns green by itself once Android reports the hostname. */
@Composable
fun AdultFilterSetupScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
    viewModel: AdultFilterViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val status by viewModel.status.collectAsStateWithLifecycle()
    val guard by viewModel.guard.collectAsStateWithLifecycle()
    var confirmTurnOff by rememberSaveable { mutableStateOf(false) }
    var adbOn by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val copiedMessage = stringResource(R.string.filter_copied)

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
        adbOn = DeviceChecks.usbDebuggingOn(context)
    }

    Scaffold(
        topBar = { TopAppBar(title = {}, navigationIcon = { BackButton(onBack) }) },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (status == FilterStatus.ON) {
                BottomActions(stringResource(R.string.action_done), onPrimary = { viewModel.confirmOn(onDone) })
            } else {
                BottomActions(
                    primaryLabel = stringResource(R.string.filter_open_settings),
                    onPrimary = { PermissionIntents.openNetworkSettings(context) },
                    secondaryLabel = stringResource(R.string.disclosure_not_now),
                    onSecondary = onBack,
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                HeroIcon(icon = Icons.Outlined.FilterAlt, size = 96.dp)
                Text(
                    text = stringResource(
                        if (guard == null || guard == FilterGuard.NotEnabled) R.string.filter_title else R.string.filter_title_enabled,
                    ),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                StatusCard(status)
                guard?.takeIf { it != FilterGuard.NotEnabled }?.let {
                    TurnOffCard(it, onTurnOff = { confirmTurnOff = true }, onKeepOn = viewModel::cancelTurnOff)
                }
                Text(stringResource(R.string.filter_intro), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = stringResource(R.string.filter_speed_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HostnameCard(
                    onCopy = {
                        PermissionIntents.copyFilterHostname(context)
                        // Android 13+ shows its own "Copied" confirmation.
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            scope.launch { snackbar.showSnackbar(copiedMessage) }
                        }
                    },
                )
                Steps()
                Text(
                    text = stringResource(R.string.filter_guard_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // D3: before the filter starts being guarded.
                if (adbOn && (guard == null || guard == FilterGuard.NotEnabled)) {
                    Text(
                        text = stringResource(R.string.ct_review_adb),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
    if (confirmTurnOff) {
        AlertDialog(
            onDismissRequest = { confirmTurnOff = false },
            title = { Text(stringResource(R.string.filter_confirm_title)) },
            text = { Text(stringResource(R.string.filter_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmTurnOff = false
                    viewModel.startTurnOff()
                }) { Text(stringResource(R.string.filter_confirm_action)) }
            },
            dismissButton = { TextButton(onClick = { confirmTurnOff = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun StatusCard(status: FilterStatus) {
    AnimatedContent(targetState = status, label = "filter status") { current ->
        val (icon: ImageVector, text: Int, color: Color) = when (current) {
            FilterStatus.ON -> Triple(Icons.Filled.CheckCircle, R.string.filter_status_on, MaterialTheme.colorScheme.primary)
            FilterStatus.OFF -> Triple(Icons.Outlined.ErrorOutline, R.string.filter_status_off, MaterialTheme.colorScheme.onSurfaceVariant)
            FilterStatus.WRONG_HOST -> Triple(Icons.Outlined.ErrorOutline, R.string.filter_status_wrong_host, MaterialTheme.colorScheme.error)
            FilterStatus.NO_NETWORK -> Triple(Icons.Outlined.WifiOff, R.string.filter_status_no_network, MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = if (current == FilterStatus.ON) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            ),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = null, tint = color)
                Text(stringResource(text), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun HostnameCard(onCopy: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.filter_hostname_label), style = MaterialTheme.typography.labelLarge)
            SelectionContainer {
                Text(
                    text = FilterConfig.PRIVATE_DNS_HOST,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = FontFamily.Monospace,
                )
            }
            FilledTonalButton(onClick = onCopy) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.filter_copy), modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun Steps() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.filter_steps_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        listOf(R.string.filter_step_1, R.string.filter_step_2, R.string.filter_step_3, R.string.filter_step_4)
            .forEachIndexed { index, step ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "${index + 1}.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(stringResource(step), style = MaterialTheme.typography.bodyLarge)
                }
            }
    }
}


/** The 24-hour turn-off (spec §3.6): start it, see the time left, or cancel. */
@Composable
private fun TurnOffCard(guard: FilterGuard, onTurnOff: () -> Unit, onKeepOn: () -> Unit) {
    val format = formats()
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.filter_manage_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            when (guard) {
                is FilterGuard.On -> if (guard.canTurnOff) {
                    Text(stringResource(R.string.filter_turn_off_body), style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = onTurnOff) { Text(stringResource(R.string.filter_turn_off)) }
                } else {
                    Text(stringResource(R.string.filter_turn_off_blocked), style = MaterialTheme.typography.bodyMedium)
                }
                is FilterGuard.TurningOff -> {
                    Text(
                        text = stringResource(R.string.filter_turning_off, format.remaining(guard.remainingMs)),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(stringResource(R.string.filter_turning_off_body), style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = onKeepOn) { Text(stringResource(R.string.filter_keep_on)) }
                }
                FilterGuard.WaitingForProtection -> {
                    Text(stringResource(R.string.filter_waiting), style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = onKeepOn) { Text(stringResource(R.string.filter_keep_on)) }
                }
                FilterGuard.NotEnabled -> Unit
            }
        }
    }
}
