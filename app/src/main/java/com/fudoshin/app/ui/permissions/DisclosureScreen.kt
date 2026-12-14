package com.fudoshin.app.ui.permissions

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fudoshin.app.R
import com.fudoshin.app.service.permissions.PermissionIntents
import com.fudoshin.app.service.permissions.PermissionKind
import com.fudoshin.app.ui.components.BackButton
import com.fudoshin.app.ui.components.BottomActions
import com.fudoshin.app.ui.components.ContentMaxWidth
import com.fudoshin.app.ui.components.HeroIcon
import com.fudoshin.app.ui.components.InfoBlock

/**
 * Prominent disclosure shown before each system prompt (spec §6, Google Play policy): what is
 * accessed, why, that nothing leaves the phone, and an explicit "Agree & continue".
 */
@Composable
fun DisclosureScreen(
    kind: PermissionKind,
    onBack: () -> Unit,
    onFinished: () -> Unit,
    viewModel: PermissionsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val statuses by viewModel.statuses.collectAsStateWithLifecycle()
    val granted = viewModel.isGranted(statuses, kind)
    var agreed by rememberSaveable { mutableStateOf(false) }
    var notificationsDenied by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }
    // Back to the checklist as soon as the user has turned it on.
    LaunchedEffect(granted, agreed) {
        if (granted && agreed) onFinished()
    }

    val notificationPrompt = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        viewModel.refresh()
        if (!allowed) notificationsDenied = true
    }

    val onAgree: () -> Unit = {
        agreed = true
        if (kind == PermissionKind.NOTIFICATIONS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPrompt.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            PermissionIntents.open(context, kind)
        }
    }

    val copy = kind.copy
    Scaffold(
        topBar = { TopAppBar(title = {}, navigationIcon = { BackButton(onBack) }) },
        bottomBar = {
            if (granted) {
                BottomActions(stringResource(R.string.action_done), onBack)
            } else {
                BottomActions(
                    primaryLabel = stringResource(R.string.disclosure_agree),
                    onPrimary = onAgree,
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
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                HeroIcon(icon = copy.icon, size = 96.dp)
                Text(
                    text = stringResource(copy.title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                if (granted) {
                    Text(stringResource(R.string.disclosure_already_on), style = MaterialTheme.typography.bodyLarge)
                }
                InfoBlock(Icons.Outlined.Visibility, stringResource(R.string.disclosure_uses_title), stringResource(copy.uses))
                InfoBlock(Icons.AutoMirrored.Outlined.HelpOutline,stringResource(R.string.disclosure_why_title), stringResource(copy.why))
                InfoBlock(Icons.Outlined.Lock, stringResource(R.string.disclosure_privacy_title), stringResource(R.string.disclosure_privacy_body))
                if (!granted) {
                    InfoBlock(Icons.AutoMirrored.Outlined.ArrowForward,stringResource(R.string.disclosure_next_title), stringResource(copy.next))
                }
                if (kind in RESTRICTED_KINDS && !granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    RestrictedSettingsHint(onOpenAppInfo = { viewModel.openAppInfo(context, kind) })
                }
                if (kind == PermissionKind.NOTIFICATIONS && notificationsDenied && !granted) {
                    HintCard(
                        body = stringResource(R.string.disclosure_notifications_denied),
                        action = stringResource(R.string.disclosure_open_settings),
                        onAction = { PermissionIntents.open(context, PermissionKind.NOTIFICATIONS) },
                    )
                }
            }
        }
    }
}

/** Permissions Android locks for installs from outside the Play Store until restricted settings are allowed. */
private val RESTRICTED_KINDS = setOf(PermissionKind.ACCESSIBILITY, PermissionKind.DEVICE_ADMIN)

/** Spec §6: sideloaded installs on Android 13+ must allow restricted settings first. */
@Composable
private fun RestrictedSettingsHint(onOpenAppInfo: () -> Unit) {
    HintCard(
        title = stringResource(R.string.disclosure_restricted_title),
        body = stringResource(R.string.disclosure_restricted_body),
        action = stringResource(R.string.disclosure_open_app_info),
        onAction = onOpenAppInfo,
    )
}

@Composable
private fun HintCard(body: String, action: String, onAction: () -> Unit, title: String? = null) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            }
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = onAction) { Text(action) }
        }
    }
}
