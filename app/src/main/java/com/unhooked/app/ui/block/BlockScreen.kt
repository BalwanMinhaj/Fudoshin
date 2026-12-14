package com.unhooked.app.ui.block

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.unhooked.app.R
import com.unhooked.app.domain.tamper.TamperKind
import com.unhooked.app.ui.components.AppIcon
import com.unhooked.app.ui.components.ContentMaxWidth
import com.unhooked.app.ui.format.Formats
import com.unhooked.app.ui.format.formats

@Composable
fun BlockScreen(
    info: BlockInfo,
    nowTrusted: Long,
    onGoHome: () -> Unit,
    onOpenApp: () -> Unit,
    exitButton: @Composable () -> Unit = {},
) {
    val format = formats()
    val (title, body) = texts(info, nowTrusted, format)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = ContentMaxWidth)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Surface(
                        modifier = Modifier
                            .size(128.dp)
                            .clip(MaterialShapes.Cookie9Sided.toShape()),
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {}
                    AppIcon(info.packageName, info.appLabel, size = 64.dp)
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(40.dp),
                        shape = MaterialShapes.Circle.toShape(),
                        color = MaterialTheme.colorScheme.error,
                    ) {
                        Icon(
                            Icons.Outlined.Block,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }
                Text(
                    text = info.appLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.heightIn(min = 8.dp))
                Button(
                    onClick = onGoHome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = ButtonDefaults.MediumContainerHeight),
                    contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
                ) {
                    Text(stringResource(R.string.block_go_home), style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight))
                }
                if (info.exitAllowed) exitButton()
                if (info.kind == BlockKind.ADULT_FILTER_OFF) {
                    TextButton(onClick = onOpenApp) { Text(stringResource(R.string.block_fix_filter)) }
                }
            }
        }
    }
}

@Composable
private fun texts(info: BlockInfo, now: Long, format: Formats): Pair<String, String> {
    val until = info.untilTrusted?.let { format.timeSoon(it, now) }
    return when (info.kind) {
        BlockKind.DAILY_LIMIT -> stringResource(R.string.block_title_limit) to
            stringResource(R.string.block_body_limit, info.ruleName, until ?: "")
        BlockKind.SCHEDULE ->
            (until?.let { stringResource(R.string.block_title_schedule, it) } ?: stringResource(R.string.block_title_blocked)) to
                stringResource(R.string.block_body_schedule, info.ruleName)
        BlockKind.ALLOWED_WINDOW -> stringResource(R.string.block_title_window) to
            (until?.let { stringResource(R.string.block_body_window, info.ruleName, it) } ?: stringResource(R.string.block_body_window_never, info.ruleName))
        BlockKind.COLD_TURKEY -> stringResource(R.string.block_title_cold_turkey, format.remaining(info.remainingMs)) to
            stringResource(R.string.block_body_cold_turkey, format.dateTime(now + info.remainingMs))
        BlockKind.ADULT_FILTER_OFF -> stringResource(R.string.block_title_filter) to stringResource(R.string.block_body_filter)
        BlockKind.TAMPER -> {
            val what = stringResource(
                when (info.tamper) {
                    TamperKind.PRIVATE_DNS -> R.string.tamper_body_private_dns
                    TamperKind.DATE_TIME -> R.string.tamper_body_date_time
                    TamperKind.BROWSER_SECURE_DNS -> R.string.tamper_body_secure_dns
                    TamperKind.DEVELOPER_OPTIONS -> R.string.tamper_body_developer
                    TamperKind.APP_PAGE, null -> R.string.tamper_body_app
                },
            )
            val why = stringResource(if (info.strict) R.string.tamper_why_strict else R.string.tamper_why_filter)
            stringResource(R.string.tamper_title) to "$what $why"
        }
    }
}

/** "Use emergency exit (2 left)" on blocks that come only from time rules (spec §3.7). */
@Composable
fun ExitButton(left: Int, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = left > 0,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
    ) {
        Text(
            if (left > 0) pluralStringResource(R.plurals.block_exit, left, left) else stringResource(R.string.block_exit_none),
        )
    }
}
