package com.unhooked.app.ui.coldturkey

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unhooked.app.R
import com.unhooked.app.domain.coldturkey.ColdTurkeyProblem
import com.unhooked.app.domain.model.ColdTurkeyMode
import com.unhooked.app.ui.components.AppPicker
import com.unhooked.app.ui.components.ContentMaxWidth
import com.unhooked.app.ui.components.FilterFirstNote
import com.unhooked.app.ui.components.HeroIcon
import com.unhooked.app.ui.components.HoldToConfirmButton
import com.unhooked.app.ui.components.StepActions
import com.unhooked.app.ui.components.StepColumn
import com.unhooked.app.ui.components.StepProgress
import com.unhooked.app.ui.components.StepSlider
import com.unhooked.app.ui.components.StepTitle
import com.unhooked.app.ui.format.Formats
import com.unhooked.app.ui.format.formats
import kotlin.math.roundToInt

/** Start or extend a cold turkey (spec §3.5, §5.2): mode → apps → duration → review → hold. */
@Composable
fun ColdTurkeyScreen(
    onClose: () -> Unit,
    onOpenAdultFilter: () -> Unit,
    viewModel: ColdTurkeyViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirm by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.done) { if (state.done) onClose() }
    BackHandler { if (!viewModel.back()) onClose() }
    val format = formats()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.extending) R.string.ct_title_extend else R.string.ct_title_start)) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.ct_close)) }
                },
            )
        },
        bottomBar = {
            if (!state.loading) {
                val last = state.step == ColdTurkeyStep.REVIEW
                StepActions(
                    showBack = state.steps.indexOf(state.step) > 0,
                    onBack = { viewModel.back() },
                    nextLabel = stringResource(
                        when {
                            !last -> R.string.editor_next
                            state.extending -> R.string.ct_extend
                            else -> R.string.ct_start
                        },
                    ),
                    nextEnabled = state.canGoNext,
                    onNext = { if (last) confirm = true else viewModel.next() },
                )
            }
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { LoadingIndicator() }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding)) {
            StepProgress(state.steps.indexOf(state.step), state.steps.size)
            AnimatedContent(
                targetState = state.step,
                transitionSpec = {
                    val forward = targetState > initialState
                    slideInHorizontally { if (forward) it else -it } togetherWith slideOutHorizontally { if (forward) -it else it }
                },
                label = "cold turkey step",
                modifier = Modifier.weight(1f),
            ) { step ->
                when (step) {
                    ColdTurkeyStep.MODE -> ModeStep(state, viewModel::setMode, onOpenAdultFilter)
                    ColdTurkeyStep.APPS -> AppsStep(state, viewModel::toggleApp)
                    ColdTurkeyStep.DURATION -> DurationStep(state, format, viewModel)
                    ColdTurkeyStep.REVIEW -> ReviewStep(state, format, viewModel)
                }
            }
        }
    }

    if (confirm) {
        val end = format.dateTime(viewModel.endsAt())
        AlertDialog(
            onDismissRequest = { confirm = false },
            icon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
            title = { Text(stringResource(if (state.extending) R.string.ct_confirm_extend_title else R.string.ct_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(stringResource(R.string.ct_review_no_stop, end), style = MaterialTheme.typography.bodyLarge)
                    HoldToConfirmButton(
                        text = stringResource(if (state.extending) R.string.ct_hold_extend else R.string.ct_hold_start),
                        onConfirm = {
                            confirm = false
                            viewModel.confirm()
                        },
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun ModeStep(state: ColdTurkeyState, onMode: (ColdTurkeyMode) -> Unit, onOpenAdultFilter: () -> Unit) {
    StepColumn {
        if (!state.filterOk) FilterFirstNote(onOpenAdultFilter)
        StepTitle(stringResource(R.string.ct_mode_title))
        val modes = listOf(ColdTurkeyMode.SELECTED, ColdTurkeyMode.ALLOWLIST)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            modes.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = state.mode == mode,
                    onClick = { onMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                ) {
                    Text(stringResource(if (mode == ColdTurkeyMode.SELECTED) R.string.ct_mode_selected else R.string.ct_mode_allowlist))
                }
            }
        }
        ModeCard(
            icon = if (state.mode == ColdTurkeyMode.SELECTED) Icons.Outlined.Block else Icons.Outlined.Apps,
            text = stringResource(if (state.mode == ColdTurkeyMode.SELECTED) R.string.ct_mode_selected_body else R.string.ct_mode_allowlist_body),
        )
        if (state.mode == ColdTurkeyMode.ALLOWLIST) {
            Text(stringResource(R.string.ct_always_allowed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ModeCard(icon: ImageVector, text: String) {
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            HeroIcon(icon = icon, shape = MaterialShapes.Cookie9Sided, size = 56.dp)
            Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun AppsStep(state: ColdTurkeyState, onToggle: (String, Boolean) -> Unit) {
    val allowlist = state.mode == ColdTurkeyMode.ALLOWLIST
    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        StepTitle(stringResource(if (allowlist) R.string.ct_apps_title_allowlist else R.string.ct_apps_title_selected))
                    }
                    Text(
                        text = pluralStringResource(R.plurals.editor_apps_selected, state.packages.size, state.packages.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                val note = when {
                    state.extending && allowlist -> stringResource(R.string.ct_apps_extend_allowlist)
                    state.extending -> stringResource(R.string.ct_apps_extend_selected)
                    allowlist -> stringResource(R.string.ct_always_allowed)
                    else -> null
                }
                note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        AppPicker(
            apps = state.pickerApps,
            lastUsed = state.lastUsed,
            selected = state.packages,
            locked = state.lockedApps,
            onToggle = onToggle,
            contentPadding = PaddingValues(bottom = 16.dp),
        )
    }
}

@Composable
private fun DurationStep(state: ColdTurkeyState, format: Formats, viewModel: ColdTurkeyViewModel) {
    StepColumn {
        StepTitle(stringResource(if (state.extending) R.string.ct_duration_add_title else R.string.ct_duration_title))
        val presets = if (state.extending) EXTEND_PRESETS else START_PRESETS
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { minutes ->
                FilterChip(
                    selected = state.presetMinutes == minutes,
                    onClick = { viewModel.setPreset(minutes) },
                    label = { Text(if (minutes == 0) stringResource(R.string.ct_no_extra_time) else durationLabel(minutes)) },
                )
            }
            FilterChip(
                selected = state.presetMinutes == null,
                onClick = { viewModel.setPreset(null) },
                label = { Text(stringResource(R.string.ct_custom)) },
            )
        }
        if (state.presetMinutes == null) {
            val daysLabel = stringResource(R.string.ct_custom_days, state.customDays)
            Text(daysLabel, style = MaterialTheme.typography.titleMedium)
            StepSlider(
                value = state.customDays.toFloat(),
                valueRange = 0f..30f,
                steps = 29,
                onValueChange = { viewModel.setCustom(it.roundToInt(), state.customHours) },
                modifier = Modifier.semantics {
                    contentDescription = daysLabel
                    stateDescription = state.customDays.toString()
                },
            )
            val hoursLabel = stringResource(R.string.ct_custom_hours, state.customHours)
            Text(hoursLabel, style = MaterialTheme.typography.titleMedium)
            StepSlider(
                value = state.customHours.toFloat(),
                valueRange = 0f..23f,
                steps = 22,
                onValueChange = { viewModel.setCustom(state.customDays, it.roundToInt()) },
                modifier = Modifier.semantics {
                    contentDescription = hoursLabel
                    stateDescription = state.customHours.toString()
                },
            )
        }
        if (state.stepProblem == null) {
            Text(
                text = stringResource(R.string.ct_ends, format.dateTime(viewModel.endsAt())),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        ProblemText(state.stepProblem)
    }
}

@Composable
private fun ReviewStep(state: ColdTurkeyState, format: Formats, viewModel: ColdTurkeyViewModel) {
    val end = format.dateTime(viewModel.endsAt())
    StepColumn {
        StepTitle(stringResource(if (state.extending) R.string.ct_review_extend_title else R.string.ct_review_title))
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val labels = viewModel.labelsOf(state.packages)
                val what = when {
                    state.mode == ColdTurkeyMode.SELECTED -> stringResource(R.string.ct_review_blocks, format.appsPhrase(labels))
                    labels.isEmpty() -> stringResource(R.string.ct_review_blocks_all_none)
                    else -> stringResource(R.string.ct_review_blocks_all, format.appsPhrase(labels))
                }
                ReviewLine(if (state.mode == ColdTurkeyMode.SELECTED) Icons.Outlined.Block else Icons.Outlined.Apps, what)
                val length = durationText(state)
                ReviewLine(
                    Icons.Outlined.Schedule,
                    if (state.extending) stringResource(R.string.ct_review_add, length) else stringResource(R.string.ct_review_for, length),
                )
                ReviewLine(Icons.Outlined.Lock, stringResource(R.string.ct_ends, end))
            }
        }
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.errorContainer) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.ct_review_no_stop, end),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    stringResource(R.string.ct_review_guarded),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
        if (state.adbOn) {
            ReviewLine(Icons.Outlined.Usb, stringResource(R.string.ct_review_adb))
        }
        if (state.nothingToAdd) {
            Text(stringResource(R.string.ct_nothing_added), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        ProblemText(state.stepProblem)
    }
}

@Composable
private fun ReviewLine(icon: ImageVector, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun durationText(state: ColdTurkeyState): String {
    val minutes = (state.durationMs / 60_000L).toInt()
    if (minutes == 0) return stringResource(R.string.ct_no_extra_time)
    val days = minutes / (24 * 60)
    val hours = (minutes % (24 * 60)) / 60
    return when {
        days > 0 && hours > 0 -> pluralStringResource(R.plurals.ct_days, days, days) + " " + pluralStringResource(R.plurals.ct_hours, hours, hours)
        days > 0 -> pluralStringResource(R.plurals.ct_days, days, days)
        else -> pluralStringResource(R.plurals.ct_hours, hours, hours)
    }
}

@Composable
private fun durationLabel(minutes: Int): String =
    if (minutes >= 24 * 60) {
        pluralStringResource(R.plurals.ct_days, minutes / (24 * 60), minutes / (24 * 60))
    } else {
        pluralStringResource(R.plurals.ct_hours, minutes / 60, minutes / 60)
    }

@Composable
private fun ProblemText(problem: ColdTurkeyProblem?) {
    problem ?: return
    Text(
        text = stringResource(problem.message),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

val ColdTurkeyProblem.message: Int
    get() = when (this) {
        ColdTurkeyProblem.ALREADY_RUNNING -> R.string.problem_ct_running
        ColdTurkeyProblem.NOT_RUNNING -> R.string.problem_ct_not_running
        ColdTurkeyProblem.NO_APPS -> R.string.problem_ct_no_apps
        ColdTurkeyProblem.BAD_DURATION -> R.string.problem_ct_duration
        ColdTurkeyProblem.APPS_REMOVED -> R.string.problem_ct_apps_removed
        ColdTurkeyProblem.ALLOWED_ADDED -> R.string.problem_ct_allowed_added
        ColdTurkeyProblem.FILTER_OFF -> R.string.problem_ct_filter_off
    }
