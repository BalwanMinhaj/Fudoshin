package com.unhooked.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.unhooked.app.R
import kotlinx.coroutines.delay

/**
 * "You have X exits left this month", then a 10-second wait before Confirm works (spec §3.7).
 * The wait is a moment to reconsider.
 */
@Composable
fun EmergencyExitDialog(
    exitsLeft: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    waitSeconds: Int = 10,
) {
    var secondsLeft by rememberSaveable { mutableIntStateOf(waitSeconds) }
    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1_000)
            secondsLeft--
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Outlined.ExitToApp, contentDescription = null) },
        title = { Text(stringResource(R.string.exit_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = pluralStringResource(R.plurals.exit_dialog_left, exitsLeft, exitsLeft),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stringResource(R.string.exit_dialog_body), style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = secondsLeft == 0 && exitsLeft > 0) {
                Text(
                    text = if (secondsLeft > 0) {
                        pluralStringResource(R.plurals.exit_dialog_wait, secondsLeft, secondsLeft)
                    } else {
                        stringResource(R.string.exit_dialog_confirm)
                    },
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.exit_dialog_cancel)) } },
    )
}
