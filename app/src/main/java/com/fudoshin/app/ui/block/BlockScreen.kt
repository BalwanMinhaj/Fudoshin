package com.fudoshin.app.ui.block

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fudoshin.app.R
import com.fudoshin.app.domain.shorts.ShortsTarget
import com.fudoshin.app.domain.tamper.TamperKind
import com.fudoshin.app.ui.components.AppIcon
import com.fudoshin.app.ui.components.ContentMaxWidth
import com.fudoshin.app.ui.components.Eyebrow
import com.fudoshin.app.ui.components.MonoBar
import com.fudoshin.app.ui.format.Formats
import com.fudoshin.app.ui.format.formats
import kotlin.math.roundToInt

/**
 * Shown over a blocked app (spec §5.2). A cold turkey gets a live countdown and its progress;
 * every other block says why in a title and a sentence.
 */
@Composable
fun BlockScreen(
    info: BlockInfo,
    nowTrusted: Long,
    onGoHome: () -> Unit,
    onOpenApp: () -> Unit,
    /** When the cold turkey ends, for the countdown. Null for other blocks. */
    coldTurkeyEndsAt: Long? = null,
    /** How much of the cold turkey is done, 0 to 1, if known. */
    coldTurkeyProgress: Float? = null,
    exitButton: @Composable () -> Unit = {},
) {
    val format = formats()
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
                BlockedApp(info)
                if (info.kind == BlockKind.COLD_TURKEY && coldTurkeyEndsAt != null) {
                    ColdTurkeyCountdown(coldTurkeyEndsAt, nowTrusted, coldTurkeyProgress, format)
                } else {
                    val (title, body) = texts(info, nowTrusted, format)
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
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onGoHome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = ButtonDefaults.MediumContainerHeight),
                    contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
                ) {
                    val leave = if (info.packageName == ShortsTarget.ID) R.string.block_back_to_youtube else R.string.block_go_home
                    Text(stringResource(leave), style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight))
                }
                if (info.exitAllowed) exitButton()
                if (info.kind == BlockKind.ADULT_FILTER_OFF) {
                    TextButton(onClick = onOpenApp) { Text(stringResource(R.string.block_fix_filter)) }
                }
            }
        }
    }
}

/** The blocked app's icon, drained of color, and its name. */
@Composable
private fun BlockedApp(info: BlockInfo) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(MaterialTheme.shapes.extraLarge)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), MaterialTheme.shapes.extraLarge),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(info.packageName, info.appLabel, size = 56.dp, grayscale = true)
        }
        Text(
            text = info.appLabel,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ColdTurkeyCountdown(endsAt: Long, now: Long, progress: Float?, format: Formats) {
    val remaining = (endsAt - now).coerceAtLeast(0)
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Eyebrow(stringResource(R.string.block_label_cold_turkey))
        // Read out to the minute: a screen reader doesn't need the seconds ticking.
        val spoken = stringResource(R.string.block_title_cold_turkey, format.remaining(remaining))
        Text(
            text = format.countdown(remaining),
            style = MaterialTheme.typography.displayMedium,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = MaterialTheme.typography.displayMedium.fontSize),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clearAndSetSemantics {
                    contentDescription = spoken
                    heading()
                },
        )
        Text(
            text = stringResource(R.string.block_countdown_left),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (progress != null) {
            MonoBar(progress, Modifier.padding(top = 12.dp), height = 4.dp)
            Text(
                text = stringResource(R.string.home_ring_done, (progress * 100).roundToInt()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = stringResource(R.string.block_body_cold_turkey, format.dateTime(endsAt)),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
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
        // Only when the end time is unknown; otherwise the countdown is shown.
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
