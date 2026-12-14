package com.unhooked.app.ui.rules.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold

import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unhooked.app.R
import com.unhooked.app.domain.model.RuleType
import com.unhooked.app.domain.rules.RuleEdits
import com.unhooked.app.ui.components.AppPicker
import com.unhooked.app.ui.components.ContentMaxWidth
import com.unhooked.app.ui.components.HeroIcon
import com.unhooked.app.ui.components.StepSlider
import com.unhooked.app.ui.format.Formats
import com.unhooked.app.ui.format.formats
import com.unhooked.app.ui.rules.DayTimeline
import com.unhooked.app.ui.rules.ExplainCard
import com.unhooked.app.ui.rules.LockRulesText
import com.unhooked.app.ui.rules.message
import com.unhooked.app.ui.rules.ui
import com.unhooked.app.domain.rules.WeeklyMask
import java.time.DayOfWeek
import kotlin.math.roundToInt

/** Daily limit choices for the minute slider. Fine steps where they matter, coarser above an hour. */
val LIMIT_STEPS = listOf(1, 2, 5, 10, 15, 20, 30, 45, 60, 75, 90, 120, 150, 180, 240, 300, 360, 480)

/** Create or edit a rule (spec §5.2). */
@Composable
fun RuleEditorScreen(
    onClose: () -> Unit,
    viewModel: RuleEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmLock by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.done) { if (state.done) onClose() }
    BackHandler(enabled = state.step != EditorStep.TYPE) { viewModel.back() }

    val format = formats()
    val onNext: () -> Unit = {
        if (state.step == EditorStep.FINISH && state.draft.lockOn) confirmLock = true else viewModel.next()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isNew) R.string.editor_title_new else R.string.editor_title_edit)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.editor_close))
                    }
                },
                actions = {
                    if (!state.isNew && !state.isLocked && !state.loading) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.editor_delete))
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (!state.loading) {
                StepActions(
                    showBack = state.step != EditorStep.TYPE,
                    onBack = { viewModel.back() },
                    nextLabel = stringResource(if (state.step == EditorStep.FINISH) R.string.editor_save else R.string.editor_next),
                    nextEnabled = state.canGoNext,
                    onNext = onNext,
                )
            }
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { LoadingIndicator() }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding)) {
            StepHeader(state.step)
            AnimatedContent(
                targetState = state.step,
                transitionSpec = {
                    val forward = targetState > initialState
                    slideInHorizontally { if (forward) it else -it } togetherWith slideOutHorizontally { if (forward) -it else it }
                },
                label = "editor step",
                modifier = Modifier.weight(1f),
            ) { step ->
                when (step) {
                    EditorStep.TYPE -> TypeStep(state, viewModel::selectType)
                    EditorStep.APPS -> AppsStep(state, viewModel::toggleApp)
                    EditorStep.CONFIGURE -> ConfigureStep(state, format, viewModel)
                    EditorStep.FINISH -> FinishStep(state, format, viewModel)
                }
            }
        }
    }

    if (confirmLock) {
        val endsAt = state.newLockEndsAt
        AlertDialog(
            onDismissRequest = { confirmLock = false },
            icon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
            title = { Text(stringResource(R.string.editor_lock_confirm_title, endsAt?.let(format::dateTime).orEmpty())) },
            text = { Text(stringResource(R.string.editor_lock_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLock = false
                    viewModel.save()
                }) { Text(stringResource(R.string.editor_lock_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirmLock = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.editor_delete_confirm_title)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete()
                }) { Text(stringResource(R.string.editor_delete_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun StepHeader(step: EditorStep) {
    val count = EditorStep.entries.size
    val label = stringResource(R.string.editor_step, step.ordinal + 1, count)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LinearProgressIndicator(
                progress = { (step.ordinal + 1f) / count },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = label },
            )
        }
    }
}

/** A scrolling, centered column for the steps that aren't lists. */
@Composable
private fun StepColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}

@Composable
private fun StepTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
}

// --- Step 1: type ---

@Composable
private fun TypeStep(state: EditorState, onSelect: (RuleType) -> Unit) {
    StepColumn {
        StepTitle(stringResource(R.string.editor_type_title))
        if (state.isLocked) LockedNote(stringResource(R.string.editor_locked_type))
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RuleType.entries.forEach { type ->
                val enabled = !state.isLocked || type == state.stored?.type
                TypeCard(type, selected = state.draft.type == type, enabled = enabled) { onSelect(type) }
            }
        }
    }
}

@Composable
private fun TypeCard(type: RuleType, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val ui = type.ui
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeroIcon(
                icon = ui.icon,
                shape = ui.shape,
                size = 56.dp,
                containerColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(ui.title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(ui.body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(ui.example), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RadioButton(selected = selected, onClick = null, enabled = enabled)
        }
    }
}

// --- Step 2: apps ---

@Composable
private fun AppsStep(state: EditorState, onToggle: (String, Boolean) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) { StepTitle(stringResource(R.string.editor_apps_title)) }
                Text(
                    text = pluralStringResource(R.plurals.editor_apps_selected, state.draft.packages.size, state.draft.packages.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        AppPicker(
            apps = state.apps,
            lastUsed = state.lastUsed,
            selected = state.draft.packages,
            locked = if (state.isLocked) state.stored?.targetPackages.orEmpty() else emptySet(),
            onToggle = onToggle,
            contentPadding = PaddingValues(bottom = 16.dp),
        )
    }
}

// --- Step 3: configure ---

@Composable
private fun ConfigureStep(state: EditorState, format: Formats, viewModel: RuleEditorViewModel) {
    val draft = state.draft
    val type = draft.type ?: return
    StepColumn {
        if (state.isLocked) LockedNote(stringResource(R.string.editor_locked_banner, format.dateTime(state.lockEndsAt!!)))
        StepTitle(
            stringResource(
                when (type) {
                    RuleType.DAILY_LIMIT -> R.string.editor_configure_limit_title
                    RuleType.SCHEDULE -> R.string.editor_configure_schedule_title
                    RuleType.ALLOWED_WINDOW -> R.string.editor_configure_window_title
                },
            ),
        )
        when (type) {
            RuleType.DAILY_LIMIT -> LimitPicker(
                minutes = draft.limitMinutes,
                maxMinutes = if (state.isLocked) state.stored?.dailyLimitMinutes else null,
                format = format,
                onChange = viewModel::setLimit,
            )
            RuleType.SCHEDULE, RuleType.ALLOWED_WINDOW -> TimeRange(
                startLabel = stringResource(if (type == RuleType.SCHEDULE) R.string.editor_block_from else R.string.editor_allow_from),
                start = draft.startMinute,
                end = draft.endMinute,
                format = format,
                onStart = viewModel::setStart,
                onEnd = viewModel::setEnd,
                note = if (type == RuleType.ALLOWED_WINDOW) stringResource(R.string.editor_window_note) else null,
            )
        }
        DayChips(
            selected = draft.weekdays,
            locked = if (state.isLocked) state.stored?.weekdays.orEmpty() else emptySet(),
            format = format,
            onToggle = viewModel::toggleDay,
        )
        ProblemText(state)
        if (state.stepProblem == null) {
            val rule = draft.toRule(name = "", enabled = true)
            ExplainCard(
                rule = rule,
                labels = state.labelsOf(draft.packages),
                format = format,
                todayBlocked = WeeklyMask.of(rule)?.blockedRangesOn(java.time.LocalDate.now().dayOfWeek),
            )
        }
    }
}

@Composable
private fun LimitPicker(minutes: Int, maxMinutes: Int?, format: Formats, onChange: (Int) -> Unit) {
    val index = LIMIT_STEPS.indexOfFirst { it >= minutes }.let { if (it < 0) LIMIT_STEPS.lastIndex else it }
    // A locked limit can only go down; stop the slider at the current limit.
    val maxIndex = maxMinutes?.let { max -> LIMIT_STEPS.indexOfLast { it <= max }.coerceAtLeast(0) } ?: LIMIT_STEPS.lastIndex
    val text = format.durationMinutes(minutes)
    val sliderLabel = stringResource(R.string.editor_limit_slider)
    Text(
        text = text,
        style = MaterialTheme.typography.displayMedium,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    StepSlider(
        value = index.toFloat(),
        onValueChange = { onChange(LIMIT_STEPS[it.roundToInt().coerceIn(0, maxIndex)]) },
        valueRange = 0f..LIMIT_STEPS.lastIndex.toFloat(),
        steps = LIMIT_STEPS.size - 2,
        modifier = Modifier.semantics {
            contentDescription = sliderLabel
            stateDescription = text
        },
    )
    Text(stringResource(R.string.editor_limit_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun TimeRange(
    startLabel: String,
    start: Int,
    end: Int,
    format: Formats,
    onStart: (Int) -> Unit,
    onEnd: (Int) -> Unit,
    note: String?,
) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val untilLabel = stringResource(R.string.editor_until)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TimeField(startLabel, start, format, Modifier.weight(1f)) { editing = "start" }
        TimeField(untilLabel, end, format, Modifier.weight(1f)) { editing = "end" }
    }
    if (end < start) {
        Text(stringResource(R.string.editor_next_day), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (note != null) {
        Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    when (editing) {
        "start" -> TimeDialog(startLabel, start, onDismiss = { editing = null }) { onStart(it); editing = null }
        "end" -> TimeDialog(untilLabel, end, onDismiss = { editing = null }) { onEnd(it); editing = null }
    }
}

@Composable
private fun TimeField(label: String, minute: Int, format: Formats, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val time = format.minuteOfDay(minute)
    val description = stringResource(R.string.editor_time_button, label, time)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FilledTonalButton(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .semantics { contentDescription = description },
            shape = MaterialTheme.shapes.large,
        ) {
            Text(time, style = MaterialTheme.typography.headlineSmall)
        }
    }
}

@Composable
private fun TimeDialog(title: String, minute: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val is24Hour = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val pickerState = rememberTimePickerState(initialHour = minute / 60, initialMinute = minute % 60, is24Hour = is24Hour)
    TimePickerDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        confirmButton = {
            TextButton(onClick = { onConfirm(pickerState.hour * 60 + pickerState.minute) }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    ) {
        TimePicker(state = pickerState)
    }
}

@Composable
private fun DayChips(selected: Set<DayOfWeek>, locked: Set<DayOfWeek>, format: Formats, onToggle: (DayOfWeek) -> Unit) {
    Text(
        text = stringResource(R.string.editor_days_title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        format.orderedWeek().forEach { day ->
            val isSelected = day in selected
            val fullName = format.fullDay(day)
            FilterChip(
                selected = isSelected,
                onClick = { onToggle(day) },
                enabled = !(isSelected && day in locked),
                label = { Text(format.shortDay(day)) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = fullName },
            )
        }
    }
}

// --- Step 4: name, lock, save ---

@Composable
private fun FinishStep(state: EditorState, format: Formats, viewModel: RuleEditorViewModel) {
    val draft = state.draft
    val type = draft.type ?: return
    val defaultName = viewModel.defaultName(draft.packages)
    StepColumn {
        StepTitle(stringResource(R.string.editor_finish_title))
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                HeroIcon(icon = type.ui.icon, shape = type.ui.shape, size = 48.dp)
                Column(Modifier.weight(1f)) {
                    Text(draft.name.ifBlank { defaultName }, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = format.ruleSummary(draft.toRule(name = "", enabled = true)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val rule = draft.toRule(name = "", enabled = true)
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                format.explain(rule, state.labelsOf(draft.packages)).forEach {
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
                WeeklyMask.of(rule)?.let { mask ->
                    DayTimeline(mask.blockedRangesOn(java.time.LocalDate.now().dayOfWeek), format)
                }
            }
        }
        OutlinedTextField(
            value = draft.name,
            onValueChange = viewModel::setName,
            label = { Text(stringResource(R.string.editor_name_label)) },
            placeholder = { Text(defaultName) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        LockCard(state, format, viewModel)
        ProblemText(state)
    }
}

@Composable
private fun LockCard(state: EditorState, format: Formats, viewModel: RuleEditorViewModel) {
    val draft = state.draft
    val extending = state.isLocked
    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = if (draft.lockOn || extending) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (extending) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lock, contentDescription = null)
                    Text(stringResource(R.string.rules_locked_until, format.dateTime(state.lockEndsAt!!)), style = MaterialTheme.typography.titleSmall)
                }
            }
            val switchLabel = stringResource(if (extending) R.string.editor_lock_more_title else R.string.editor_lock_title)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = draft.lockOn, role = Role.Switch, onValueChange = viewModel::setLockOn),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(switchLabel, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Switch(checked = draft.lockOn, onCheckedChange = null)
            }
            if (!extending) {
                Text(stringResource(R.string.editor_lock_body), style = MaterialTheme.typography.bodyMedium)
            }
            if (draft.lockOn || extending) {
                draft.type?.let { LockRulesText(it) }
            }
            if (draft.lockOn) {
                val days = format.days(draft.lockDays)
                val amount = stringResource(if (extending) R.string.editor_lock_add_days else R.string.editor_lock_days, days)
                Text(amount, style = MaterialTheme.typography.titleMedium)
                StepSlider(
                    value = draft.lockDays.toFloat(),
                    onValueChange = { viewModel.setLockDays(it.roundToInt()) },
                    valueRange = 1f..RuleEdits.MAX_LOCK_DAYS.toFloat(),
                    steps = RuleEdits.MAX_LOCK_DAYS - 2,
                    modifier = Modifier.semantics {
                        contentDescription = switchLabel
                        stateDescription = days
                    },
                )
                state.newLockEndsAt?.let {
                    Text(stringResource(R.string.editor_lock_until, format.dateTime(it)), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

// --- Shared ---

@Composable
private fun LockedNote(text: String) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.tertiaryContainer) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
        }
    }
}

@Composable
private fun ProblemText(state: EditorState) {
    val problem = state.stepProblem ?: return
    Text(
        text = stringResource(problem.message),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun StepActions(showBack: Boolean, onBack: () -> Unit, nextLabel: String, nextEnabled: Boolean, onNext: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (showBack) {
                    OutlinedButton(
                        onClick = onBack,
                        modifier = Modifier.weight(1f).heightIn(min = ButtonDefaults.MediumContainerHeight),
                    ) { Text(stringResource(R.string.action_back)) }
                }
                Button(
                    onClick = onNext,
                    enabled = nextEnabled,
                    modifier = Modifier.weight(if (showBack) 2f else 1f).heightIn(min = ButtonDefaults.MediumContainerHeight),
                    contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
                ) {
                    Text(nextLabel, style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight))
                }
            }
        }
    }
}
