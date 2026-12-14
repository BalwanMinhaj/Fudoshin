package com.fudoshin.app.ui.home

import com.fudoshin.app.domain.model.ColdTurkeyMode
import androidx.compose.material.icons.filled.Add
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fudoshin.app.R
import com.fudoshin.app.domain.usage.LimitProgress
import com.fudoshin.app.ui.components.ContentMaxWidth
import com.fudoshin.app.ui.format.Formats
import com.fudoshin.app.ui.format.formats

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

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.home_title)) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        val itemModifier = Modifier.widthIn(max = ContentMaxWidth)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                AnimatedVisibility(visible = state.protectionMissing) {
                    ProtectionOffBanner(onFix = onFixPermissions, modifier = itemModifier)
                }
            }
            item { StatusChips(state, onOpenAdultFilter, itemModifier) }
            state.pauseUntilTrusted?.let { until ->
                item { PauseBanner(until, itemModifier) }
            }
            item {
                ColdTurkeyHeroCard(
                    card = coldTurkey,
                    onStart = { onOpenColdTurkey(false) },
                    onExtend = { onOpenColdTurkey(true) },
                    modifier = itemModifier,
                )
            }
            item { TodayCard(today, modifier = itemModifier) }
        }
    }
}

@Composable
private fun ProtectionOffBanner(onFix: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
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
            FilledTonalButton(onClick = onFix) { Text(stringResource(R.string.home_banner_fix)) }
        }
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
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.heightIn(min = 32.dp).align(Alignment.CenterVertically),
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

@Composable
private fun ColdTurkeyHeroCard(
    card: ColdTurkeyCard?,
    onStart: () -> Unit,
    onExtend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = card != null
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = if (active) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
            contentColor = if (active) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (card != null) {
                val format = formats()
                Text(
                    text = stringResource(R.string.home_cold_turkey_active),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    text = stringResource(R.string.home_cold_turkey_left, format.remaining(card.remainingMs)),
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.semantics { heading() },
                )
                LinearWavyProgressIndicator(
                    progress = { card.progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.tertiary,
                )
                Text(
                    text = when {
                        card.mode == ColdTurkeyMode.SELECTED ->
                            pluralStringResource(R.plurals.home_cold_turkey_blocking, card.appCount, card.appCount)
                        card.appCount == 0 -> stringResource(R.string.home_cold_turkey_all)
                        else -> pluralStringResource(R.plurals.home_cold_turkey_allowing, card.appCount, card.appCount)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = stringResource(R.string.home_cold_turkey_ends, format.dateTime(card.endsAtTrusted)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                FilledTonalButton(onClick = onExtend) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text(stringResource(R.string.home_extend))
                }
            } else {
                Text(
                    text = stringResource(R.string.home_cold_turkey_idle_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(R.string.home_cold_turkey_idle_body),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Button(
                    onClick = onStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = ButtonDefaults.MediumContainerHeight),
                    contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Block,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                    Text(
                        text = stringResource(R.string.home_start_cold_turkey),
                        style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight),
                    )
                }
            }
        }
    }
}

/** Screen time on apps with rules, and what's left of each daily limit (spec §5.2). */
@Composable
private fun TodayCard(today: TodayState?, modifier: Modifier = Modifier) {
    val format = formats()
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.home_today_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            val summary = today?.summary
            if (summary == null || !summary.hasRules) {
                Text(
                    text = stringResource(R.string.home_today_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(
                    text = format.duration(summary.totalMs),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.home_today_total_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            summary.limits.forEach { LimitRow(it, format) }
            if (!today.usageAccess) {
                Text(
                    text = stringResource(R.string.home_today_no_usage_access),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary,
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
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(limit.name, style = MaterialTheme.typography.titleSmall)
        LinearWavyProgressIndicator(
            progress = { limit.fraction },
            modifier = Modifier.fillMaxWidth(),
            color = if (reached) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
        Text(
            text = if (reached) {
                stringResource(R.string.home_today_reached)
            } else {
                stringResource(R.string.home_today_left, format.duration(limit.leftMs), format.duration(limit.limitMs))
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (reached) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
