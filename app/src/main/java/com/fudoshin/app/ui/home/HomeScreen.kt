package com.fudoshin.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fudoshin.app.R
import com.fudoshin.app.domain.model.ColdTurkeyMode
import com.fudoshin.app.domain.usage.LimitProgress
import com.fudoshin.app.ui.components.ContentMaxWidth
import com.fudoshin.app.ui.components.Eyebrow
import com.fudoshin.app.ui.components.MonoBar
import com.fudoshin.app.ui.components.PaperCard
import com.fudoshin.app.ui.components.ProgressRing
import com.fudoshin.app.ui.components.Wordmark
import com.fudoshin.app.ui.format.Formats
import com.fudoshin.app.ui.format.formats
import kotlin.math.roundToInt

/**
 * Home (spec §5.2), progress first: a ring for the running cold turkey, or for what's left of
 * today's daily limits, then each limit, then the filter and exits.
 */
@Composable
fun HomeScreen(
    onFixPermissions: () -> Unit,
    onOpenAdultFilter: () -> Unit,
    onOpenColdTurkey: (extend: Boolean) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val coldTurkey by viewModel.coldTurkey.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Wordmark() },
                actions = { if (!state.protectionMissing) ProtectedPill(Modifier.padding(end = 12.dp)) },
            )
        },
    ) { padding ->
        val itemModifier = Modifier.widthIn(max = ContentMaxWidth)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                AnimatedVisibility(visible = state.protectionMissing) {
                    ProtectionOffBanner(onFix = onFixPermissions, modifier = itemModifier)
                }
            }
            state.pauseUntilTrusted?.let { until ->
                item { PauseBanner(until, itemModifier) }
            }
            item {
                val card = coldTurkey
                if (card != null) {
                    ColdTurkeyHero(card, onExtend = { onOpenColdTurkey(true) }, modifier = itemModifier)
                } else {
                    IdleHero(today, onStart = { onOpenColdTurkey(false) }, modifier = itemModifier)
                }
            }
            item { TodayCard(today, modifier = itemModifier) }
            item { StatusChips(state, onOpenAdultFilter, itemModifier) }
        }
    }
}

/** Shown in the top bar while every required permission is granted. Information only. */
@Composable
private fun ProtectedPill(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.home_protected), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun ProtectionOffBanner(onFix: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.inverseSurface, contentColor = scheme.inverseOnSurface),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.GppMaybe, contentDescription = null)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_banner_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.home_banner_body), style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                onClick = onFix,
                colors = ButtonDefaults.buttonColors(containerColor = scheme.inverseOnSurface, contentColor = scheme.inverseSurface),
            ) {
                Text(stringResource(R.string.home_banner_fix))
            }
        }
    }
}

/** The running cold turkey: how much is done, what's left, and when it ends. */
@Composable
private fun ColdTurkeyHero(card: ColdTurkeyCard, onExtend: () -> Unit, modifier: Modifier = Modifier) {
    val format = formats()
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Eyebrow(stringResource(R.string.home_cold_turkey_active), Modifier.semantics { heading() })
        RingWithInfo(
            progress = card.progress,
            label = stringResource(R.string.home_ring_left),
            value = format.remaining(card.remainingMs),
            detail = stringResource(R.string.home_ring_done, (card.progress * 100).roundToInt()),
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = when {
                    card.mode == ColdTurkeyMode.SELECTED ->
                        pluralStringResource(R.plurals.home_cold_turkey_blocking, card.appCount, card.appCount)
                    card.appCount == 0 -> stringResource(R.string.home_cold_turkey_all)
                    else -> pluralStringResource(R.plurals.home_cold_turkey_allowing, card.appCount, card.appCount)
                },
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.home_cold_turkey_ends, format.dateTime(card.endsAtTrusted)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        OutlinedButton(
            onClick = onExtend,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface),
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text(stringResource(R.string.home_extend))
        }
    }
}

/** No cold turkey: what's left of today's daily limits, and the button to start one. */
@Composable
private fun IdleHero(today: TodayState?, onStart: () -> Unit, modifier: Modifier = Modifier) {
    val format = formats()
    val limits = today?.summary?.limits.orEmpty()
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (limits.isNotEmpty()) {
            val limitMs = limits.sumOf { it.limitMs }
            val leftMs = limits.sumOf { it.leftMs }
            Eyebrow(pluralStringResource(R.plurals.home_today_limits, limits.size, limits.size), Modifier.semantics { heading() })
            RingWithInfo(
                progress = if (limitMs <= 0) 1f else 1f - leftMs.toFloat() / limitMs,
                label = stringResource(R.string.home_ring_left_today),
                value = format.duration(leftMs),
                detail = stringResource(R.string.home_ring_of, format.duration(limitMs)),
            )
        } else {
            Text(
                text = stringResource(R.string.home_cold_turkey_idle_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = 24.dp)
                    .semantics { heading() },
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = ButtonDefaults.MediumContainerHeight),
                contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                Text(
                    text = stringResource(R.string.home_start_cold_turkey),
                    style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight),
                )
            }
            Text(
                text = stringResource(R.string.home_cold_turkey_idle_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun RingWithInfo(progress: Float, label: String, value: String, detail: String) {
    ProgressRing(
        progress = progress,
        modifier = Modifier.semantics(mergeDescendants = true) {
            progressBarRangeInfo = ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f)
        },
    ) {
        Eyebrow(label)
        Text(
            text = value,
            style = MaterialTheme.typography.displaySmall,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = MaterialTheme.typography.displaySmall.fontSize),
            textAlign = TextAlign.Center,
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Screen time on apps with rules, and each daily limit as a bar (spec §5.2). */
@Composable
private fun TodayCard(today: TodayState?, modifier: Modifier = Modifier) {
    val format = formats()
    PaperCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val summary = today?.summary
            Row(
                modifier = Modifier.semantics(mergeDescendants = true) { heading() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Eyebrow(stringResource(R.string.home_today_title), Modifier.weight(1f))
                if (summary != null && summary.hasRules) {
                    Text(
                        text = stringResource(R.string.home_today_used, format.duration(summary.totalMs)),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            if (summary == null || !summary.hasRules) {
                Text(
                    text = stringResource(R.string.home_today_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            summary.limits.forEach { LimitRow(it, format) }
            if (!today.usageAccess) {
                Text(
                    text = stringResource(R.string.home_today_no_usage_access),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LimitRow(limit: LimitProgress, format: Formats) {
    val reached = limit.leftMs == 0L
    Column(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = limit.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (reached) {
                    stringResource(R.string.home_today_back_tomorrow)
                } else {
                    stringResource(R.string.home_today_left, format.duration(limit.leftMs), format.duration(limit.limitMs))
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        MonoBar(limit.fraction)
    }
}

@Composable
private fun StatusChips(state: HomeState, onOpenAdultFilter: () -> Unit, modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AssistChip(
            onClick = onOpenAdultFilter,
            label = {
                Text(stringResource(if (state.filterOn) R.string.home_chip_filter_on else R.string.home_chip_filter_off))
            },
            leadingIcon = {
                Icon(
                    imageVector = if (state.filterOn) Icons.Outlined.FilterAlt else Icons.Outlined.FilterAltOff,
                    contentDescription = null,
                    modifier = Modifier.size(AssistChipDefaults.IconSize),
                )
            },
            modifier = Modifier.heightIn(min = 48.dp),
        )
        // Information only, so not a button.
        Surface(
            shape = MaterialTheme.shapes.small,
            color = Color.Transparent,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .heightIn(min = 32.dp)
                .align(Alignment.CenterVertically),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.AutoMirrored.Outlined.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    text = pluralStringResource(R.plurals.home_chip_exits, state.exitsLeft, state.exitsLeft),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

/** An emergency exit is running (spec §3.7). */
@Composable
private fun PauseBanner(untilTrusted: Long, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Outlined.ExitToApp, contentDescription = null)
            Text(
                text = stringResource(R.string.exits_paused_until, formats().timeSoon(untilTrusted, System.currentTimeMillis())),
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }
}
