package com.fudoshin.app.ui.rules

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fudoshin.app.R
import com.fudoshin.app.domain.model.Rule
import com.fudoshin.app.domain.model.RuleType
import com.fudoshin.app.domain.time.MINUTES_PER_DAY
import com.fudoshin.app.ui.format.Formats

/**
 * A 24-hour bar for one day: blocked stretches filled in, with a marker for now.
 * Screen readers get the blocked times as text.
 */
@Composable
fun DayTimeline(
    blocked: List<IntRange>,
    format: Formats,
    modifier: Modifier = Modifier,
    nowMinute: Int? = null,
) {
    val description = if (blocked.isEmpty()) {
        stringResource(R.string.timeline_description_none)
    } else {
        stringResource(R.string.timeline_description, format.ranges(blocked))
    }
    val track = MaterialTheme.colorScheme.surfaceVariant
    val fill = MaterialTheme.colorScheme.onSurface
    val marker = MaterialTheme.colorScheme.onSurface
    // A card-colored outline keeps the now marker visible on top of a blocked (ink) stretch.
    val markerOutline = MaterialTheme.colorScheme.surfaceContainerLowest
    Column(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(14.dp),
        ) {
            val radius = CornerRadius(size.height / 2, size.height / 2)
            drawRoundRect(track, cornerRadius = radius)
            val perMinute = size.width / MINUTES_PER_DAY
            for (range in blocked) {
                val left = range.first * perMinute
                val width = (range.last + 1 - range.first) * perMinute
                drawRoundRect(fill, topLeft = Offset(left, 0f), size = Size(width, size.height), cornerRadius = radius)
            }
            if (nowMinute != null) {
                val x = nowMinute * perMinute
                val overhang = 3.dp.toPx()
                val outline = 2.dp.toPx()
                val width = 2.dp.toPx()
                drawRect(
                    markerOutline,
                    topLeft = Offset(x - width / 2 - outline, -overhang - outline),
                    size = Size(width + 2 * outline, size.height + 2 * (overhang + outline)),
                )
                drawRect(marker, topLeft = Offset(x - width / 2, -overhang), size = Size(width, size.height + 2 * overhang))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf(0, 6 * 60, 12 * 60, 18 * 60).forEach { minute ->
                Text(
                    text = format.minuteOfDay(minute),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** The rule described in plain words (editor). */
@Composable
fun ExplainCard(rule: Rule, labels: List<String>, format: Formats, todayBlocked: List<IntRange>?, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.explain_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.semantics { heading() },
            )
            format.explain(rule, labels).forEach {
                Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            if (todayBlocked != null) DayTimeline(todayBlocked, format, Modifier.padding(top = 4.dp))
        }
    }
}

/** What a locked rule still allows, and what it doesn't (spec §3.1). */
@Composable
fun LockRulesText(type: RuleType, modifier: Modifier = Modifier) {
    val timed = type != RuleType.DAILY_LIMIT
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.lock_can_title), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(if (timed) R.string.lock_can_time else R.string.lock_can_limit), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.lock_cant_title), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(if (timed) R.string.lock_cant_time else R.string.lock_cant_limit), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.lock_exits_note), style = MaterialTheme.typography.bodySmall)
    }
}

/** "How rules work", folded away once the user has rules. */
@Composable
fun RulesHelpCard(expanded: Boolean, onExpandedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .toggleable(value = expanded, role = Role.Button, onValueChange = onExpandedChange)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                text = stringResource(R.string.rules_help_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            Text(
                text = stringResource(if (expanded) R.string.rules_help_hide else R.string.rules_help_show),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null)
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HelpLine(RuleType.DAILY_LIMIT.ui.icon, R.string.rules_help_limit)
                HelpLine(RuleType.SCHEDULE.ui.icon, R.string.rules_help_schedule)
                HelpLine(RuleType.ALLOWED_WINDOW.ui.icon, R.string.rules_help_window)
                HelpLine(Icons.Outlined.Lock, R.string.rules_help_lock)
                Text(stringResource(R.string.rules_help_exits), style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = stringResource(R.string.rules_help_service),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HelpLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}
