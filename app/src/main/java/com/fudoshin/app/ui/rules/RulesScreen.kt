package com.fudoshin.app.ui.rules

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TimerOff
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fudoshin.app.R
import com.fudoshin.app.domain.rules.RuleStatus
import com.fudoshin.app.ui.components.AppIcon
import com.fudoshin.app.ui.components.ContentMaxWidth
import com.fudoshin.app.ui.components.Eyebrow
import com.fudoshin.app.ui.components.HeroIcon
import com.fudoshin.app.ui.components.MonoBar
import com.fudoshin.app.ui.components.PaperCard
import com.fudoshin.app.ui.format.Formats
import com.fudoshin.app.ui.format.formats

/** The Rules tab (spec §5.2): a card per rule showing what it does now, and a button to add one. */
@Composable
fun RulesScreen(
    onOpenRule: (ruleId: Long) -> Unit,
    viewModel: RulesViewModel = hiltViewModel(),
) {
    val cards by viewModel.cards.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(viewModel) {
        viewModel.problems.collect { snackbar.showSnackbar(resources.getString(it.message)) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }
    var helpExpanded by rememberSaveable { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(title = { Text(stringResource(R.string.rules_title)) }, scrollBehavior = scrollBehavior)
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onOpenRule(0) },
                expanded = fabExpanded,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                // The extended FAB hides its text from screen readers and reads the icon's description.
                icon = { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.rules_add)) },
                text = { Text(stringResource(R.string.rules_add)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val list = cards ?: return@Scaffold
        if (list.isEmpty()) {
            EmptyRules(Modifier.padding(padding))
            return@Scaffold
        }
        val format = formats()
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 96.dp, // room for the FAB
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "help") {
                RulesHelpCard(helpExpanded, { helpExpanded = it }, Modifier.widthIn(max = ContentMaxWidth))
            }
            items(list, key = { it.rule.id }) { card ->
                RuleCard(
                    card = card,
                    format = format,
                    onOpen = { onOpenRule(card.rule.id) },
                    onEnabledChange = { viewModel.setEnabled(card.rule.id, it) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun RuleCard(
    card: RuleCardState,
    format: Formats,
    onOpen: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rule = card.rule
    val typeUi = rule.type.ui
    val scheme = MaterialTheme.colorScheme
    PaperCard(
        onClick = onOpen,
        modifier = modifier
            .widthIn(max = ContentMaxWidth)
            .fillMaxWidth(),
        // A locked rule gets an ink border, so it stands out in the list.
        emphasized = card.lockEndsAt != null,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(scheme.surfaceContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = typeUi.icon,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = if (rule.enabled) scheme.onSurface else scheme.onSurfaceVariant,
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Eyebrow(stringResource(typeUi.title))
                    Text(
                        text = rule.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = format.ruleSummary(rule),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = rule.enabled,
                    onCheckedChange = onEnabledChange,
                    // A locked rule can't be paused (spec §3.1).
                    enabled = card.lockEndsAt == null,
                    modifier = Modifier.semantics { contentDescription = rule.name },
                )
            }
            StatusLine(card, format)
            card.todayBlocked?.takeIf { rule.enabled }?.let { DayTimeline(it, format, nowMinute = card.nowMinuteOfDay) }
            AppIconsRow(card.apps)
            if (card.lockEndsAt != null && card.lockLeftMs != null) {
                LockBadge(stringResource(R.string.rules_lock_left, format.remaining(card.lockLeftMs), format.dateTime(card.lockEndsAt)))
            }
        }
    }
}

/** What the rule is doing right now, in one line (plus a bar for daily limits). */
@Composable
private fun StatusLine(card: RuleCardState, format: Formats) {
    val scheme = MaterialTheme.colorScheme
    val now = card.nowTrusted
    when (val status = card.status) {
        RuleStatus.Paused -> StatusChip(Icons.Outlined.PauseCircle, stringResource(R.string.status_paused), scheme.surfaceVariant, scheme.onSurfaceVariant)
        RuleStatus.NotToday -> StatusChip(Icons.Outlined.TimerOff, stringResource(R.string.status_not_today), scheme.surfaceVariant, scheme.onSurfaceVariant)
        // Blocking is the one state in ink, so it's the first thing you see in the list.
        is RuleStatus.LimitReached -> StatusChip(
            Icons.Outlined.Block,
            stringResource(R.string.status_limit_reached, format.timeSoon(status.untilTrusted, now)),
            scheme.inverseSurface,
            scheme.inverseOnSurface,
        )
        is RuleStatus.BlockingNow -> StatusChip(
            Icons.Outlined.Block,
            status.untilTrusted?.let { stringResource(R.string.status_blocking_until, format.timeSoon(it, now)) }
                ?: stringResource(R.string.status_blocking_always),
            scheme.inverseSurface,
            scheme.inverseOnSurface,
        )
        is RuleStatus.AllowedNow -> StatusChip(
            Icons.Outlined.CheckCircle,
            status.nextBlockTrusted?.let { stringResource(R.string.status_allowed_until, format.timeSoon(it, now)) }
                ?: stringResource(R.string.status_allowed_always),
            scheme.surfaceContainer,
            scheme.onSurface,
        )
        is RuleStatus.ExitPause -> StatusChip(
            Icons.Outlined.PauseCircle,
            stringResource(R.string.status_exit_pause, format.timeSoon(status.untilTrusted, now)),
            scheme.secondaryContainer,
            scheme.onSecondaryContainer,
        )
        is RuleStatus.LimitLeft -> Column(
            modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Timer, contentDescription = null, modifier = Modifier.size(18.dp), tint = scheme.onSurface)
                Text(
                    text = stringResource(R.string.status_limit_left, format.duration(status.leftMs)),
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                )
            }
            MonoBar(status.fraction)
            Text(
                text = stringResource(R.string.status_limit_left_detail, format.duration(status.usedMs), format.duration(status.limitMs)),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatusChip(icon: ImageVector, text: String, container: Color, content: Color) {
    Surface(shape = MaterialTheme.shapes.medium, color = container, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = content)
            Text(text, style = MaterialTheme.typography.titleSmall, color = content)
        }
    }
}

@Composable
private fun AppIconsRow(apps: List<RuleApp>) {
    val shown = apps.take(MAX_ICONS)
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = apps.joinToString(", ") { it.label }
        },
    ) {
        shown.forEach { AppIcon(it.packageName, it.label, size = 24.dp) }
        Text(
            text = if (apps.size > shown.size) {
                stringResource(R.string.rules_more_apps, apps.size - shown.size)
            } else {
                apps.joinToString(", ") { it.label }
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LockBadge(text: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        modifier = Modifier.testTag(LOCK_BADGE_TAG),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun EmptyRules(modifier: Modifier = Modifier) {
    var helpExpanded by rememberSaveable { mutableStateOf(true) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 96.dp), // room for the FAB
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HeroIcon(icon = Icons.Outlined.Timer, shape = MaterialShapes.Cookie6Sided, size = 104.dp)
        Text(
            text = stringResource(R.string.rules_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.rules_empty_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        RulesHelpCard(helpExpanded, { helpExpanded = it }, Modifier.widthIn(max = ContentMaxWidth))
    }
}

private const val MAX_ICONS = 5

/** The lock badge on a rule card, for UI tests. */
const val LOCK_BADGE_TAG = "rule_lock"
