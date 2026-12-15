package com.fudoshin.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fudoshin.app.data.apps.AppIconLoader

/** Provided by MainActivity. Null in previews and tests, where a letter is shown instead. */
val LocalAppIconLoader = staticCompositionLocalOf<AppIconLoader?> { null }

/**
 * An app's icon. Decorative: the app's name is always shown next to it. [grayscale] drains the
 * color, as on the block screen.
 */
@Composable
fun AppIcon(packageName: String, label: String, modifier: Modifier = Modifier, size: Dp = 40.dp, grayscale: Boolean = false) {
    val loader = LocalAppIconLoader.current
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val icon: ImageBitmap? by produceState(loader?.cached(packageName, sizePx), packageName, sizePx, loader) {
        if (value == null && loader != null) value = loader.load(packageName, sizePx)
    }
    val current = icon
    if (current != null) {
        Image(
            bitmap = current,
            contentDescription = null,
            modifier = modifier.size(size),
            colorFilter = if (grayscale) Grayscale else null,
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label.firstOrNull()?.uppercase().orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

private val Grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
