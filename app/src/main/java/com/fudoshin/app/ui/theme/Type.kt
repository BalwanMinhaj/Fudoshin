package com.fudoshin.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import com.fudoshin.app.R

/** Body text. Bundled, so the app never fetches fonts. */
val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

/** Numbers, labels and headings. */
val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

private fun TextStyle.mono(weight: FontWeight, tracking: Float = 0f) =
    copy(fontFamily = JetBrainsMono, fontWeight = weight, letterSpacing = tracking.em)

private fun TextStyle.inter(weight: FontWeight) = copy(fontFamily = Inter, fontWeight = weight)

private val Base = Typography()

/**
 * Mono for what you read at a glance (times, headings, buttons, labels), Inter for sentences.
 * Sizes stay Material's, so font scaling and the component defaults still fit.
 */
internal val FudoshinTypography = Typography(
    displayLarge = Base.displayLarge.mono(FontWeight.Medium, -0.02f),
    displayMedium = Base.displayMedium.mono(FontWeight.Medium, -0.02f),
    displaySmall = Base.displaySmall.mono(FontWeight.Medium, -0.02f),
    headlineLarge = Base.headlineLarge.mono(FontWeight.Bold, -0.01f),
    headlineMedium = Base.headlineMedium.mono(FontWeight.Bold, -0.01f),
    headlineSmall = Base.headlineSmall.mono(FontWeight.Bold, -0.01f),
    titleLarge = Base.titleLarge.mono(FontWeight.Bold),
    titleMedium = Base.titleMedium.inter(FontWeight.SemiBold),
    titleSmall = Base.titleSmall.inter(FontWeight.SemiBold),
    bodyLarge = Base.bodyLarge.inter(FontWeight.Normal),
    bodyMedium = Base.bodyMedium.inter(FontWeight.Normal),
    bodySmall = Base.bodySmall.inter(FontWeight.Normal),
    labelLarge = Base.labelLarge.mono(FontWeight.Bold),
    labelMedium = Base.labelMedium.mono(FontWeight.Medium),
    labelSmall = Base.labelSmall.mono(FontWeight.Medium, 0.04f),
)

/** Small caps-style labels above numbers ("COLD TURKEY", "TODAY"). */
internal val EyebrowStyle = Base.labelSmall.mono(FontWeight.Medium, 0.16f)
