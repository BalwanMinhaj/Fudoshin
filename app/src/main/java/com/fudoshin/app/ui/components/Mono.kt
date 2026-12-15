package com.fudoshin.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.fudoshin.app.R
import com.fudoshin.app.ui.theme.EyebrowStyle

/** The held-ring mark and the name in capitals, as at the top of Home. */
@Composable
fun Wordmark(modifier: Modifier = Modifier) {
    val name = stringResource(R.string.home_title)
    Row(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = name
            heading()
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(painterResource(R.drawable.ic_fudoshin_mark), contentDescription = null, modifier = Modifier.size(22.dp))
        Text(
            text = name.uppercase(LocalConfiguration.current.locales[0]),
            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.24.em),
        )
    }
}

/**
 * A small spaced-out label above a number ("COLD TURKEY ACTIVE"). Shown in capitals; screen
 * readers and tests get the words as written.
 */
@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text = text.uppercase(LocalConfiguration.current.locales[0]),
        style = EyebrowStyle,
        color = color,
        modifier = modifier.clearAndSetSemantics { this.text = AnnotatedString(text) },
    )
}

/**
 * The big progress ring that leads Home: [progress] of the circle filled from 12 o'clock,
 * with [content] in the middle. Sized from the width so it fits phones and tablets.
 */
@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    stroke: Dp = 10.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), label = "ring")
    val track = MaterialTheme.colorScheme.surfaceVariant
    val fill = MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .widthIn(max = 280.dp)
            .fillMaxWidth(0.64f)
            .aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val width = stroke.toPx()
            val topLeft = Offset(width / 2, width / 2)
            val arcSize = Size(size.width - width, size.height - width)
            drawArc(track, 0f, 360f, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(width))
            val sweep = 360f * animated
            // Clockwise in left-to-right languages, counter-clockwise in right-to-left ones.
            val start = if (layoutDirection == LayoutDirection.Rtl) -90f - sweep else -90f
            drawArc(fill, start, sweep, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(width))
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = stroke + 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

/** A flat progress bar: ink on a light track. */
@Composable
fun MonoBar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val fill = MaterialTheme.colorScheme.onSurface
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val radius = CornerRadius(size.height / 2, size.height / 2)
        drawRoundRect(track, cornerRadius = radius)
        val width = size.width * fraction.coerceIn(0f, 1f)
        if (width > 0f) {
            val left = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
            drawRoundRect(fill, topLeft = Offset(left, 0f), size = Size(width, size.height), cornerRadius = radius)
        }
    }
}

/** A white card with a hairline border; [emphasized] draws the border in ink (locked rules). */
@Composable
fun PaperCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    emphasized: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)
    val border = BorderStroke(1.dp, if (emphasized) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant)
    val shape = MaterialTheme.shapes.large
    if (onClick != null) {
        OutlinedCard(onClick = onClick, modifier = modifier, shape = shape, colors = colors, border = border, content = content)
    } else {
        OutlinedCard(modifier = modifier, shape = shape, colors = colors, border = border, content = content)
    }
}
