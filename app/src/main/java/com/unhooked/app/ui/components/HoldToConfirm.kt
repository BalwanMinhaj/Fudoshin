package com.unhooked.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.unhooked.app.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * A button that has to be held for [holdMillis] (spec §3.5: 5-second hold-to-confirm).
 * Letting go early resets it. With a screen reader, a double tap starts the same countdown and
 * a second double tap cancels it, since holding isn't practical there.
 */
@Composable
fun HoldToConfirmButton(
    text: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    holdMillis: Int = 5_000,
) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val confirm by rememberUpdatedState(onConfirm)
    var job by remember { mutableStateOf<Job?>(null) }

    fun begin(): Job = scope.launch {
        val left = ((1f - progress.value) * holdMillis).roundToInt().coerceAtLeast(1)
        progress.animateTo(1f, tween(left, easing = LinearEasing))
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        confirm()
    }

    fun cancel() {
        job?.cancel()
        job = null
        scope.launch { progress.animateTo(0f, tween(250)) }
    }

    val seconds = ((1f - progress.value) * holdMillis / 1000f).let { kotlin.math.ceil(it).toInt() }
    val state = if (progress.value > 0f) pluralStringResource(R.plurals.hold_state_seconds, seconds, seconds) else stringResource(R.string.hold_state_idle)
    val actionLabel = stringResource(R.string.hold_action)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.errorContainer)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        job = begin()
                        tryAwaitRelease()
                        if (progress.value < 1f) cancel()
                    },
                )
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                stateDescription = state
                onClick(label = actionLabel) {
                    if (job?.isActive == true) cancel() else job = begin()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .fillMaxWidth(progress.value)
                .background(MaterialTheme.colorScheme.error),
        )
        Text(
            text = if (progress.value > 0f) stringResource(R.string.hold_keep_holding, seconds) else text,
            style = MaterialTheme.typography.titleMedium,
            color = if (progress.value > 0.5f) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onErrorContainer,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        )
    }
}
