package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/**
 * Centralized 8.dp-based spacing scale for Nexus layouts.
 */
object NexusSpacing {
    val None = 0.dp
    val Xxs = 4.dp
    val Xs = 8.dp
    val Sm = 12.dp
    val Md = 16.dp
    val Lg = 20.dp
    val Xl = 24.dp
    val Xxl = 32.dp
}

/**
 * Unified corner-radius scale across cards, controls, sheets, and pills.
 */
object NexusRadii {
    val Chip = 8.dp
    val Small = 10.dp
    val Field = 12.dp
    val Button = 14.dp
    val Card = 16.dp
    val Sheet = 24.dp
}

/**
 * Restrained motion timings (milliseconds) keeping transitions responsive and calm.
 */
object NexusMotion {
    const val QuickMs = 140
    const val StandardMs = 220
    const val ScreenMs = 260
    const val IndicatorHideDelayMs = 1600L
}

/**
 * Computes WCAG 2.1 contrast ratio between two opaque colors (range 1.0..21.0).
 */
fun contrastRatio(foreground: Color, background: Color): Float {
    val fgLum = foreground.luminance()
    val bgLum = background.luminance()
    val lighter = max(fgLum, bgLum)
    val darker = min(fgLum, bgLum)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/**
 * Picks whichever of [dark] or [light] yields higher WCAG contrast on [background].
 */
fun readableContentColorOn(
    background: Color,
    dark: Color = Color(0xFF09250A),
    light: Color = Color.White
): Color {
    return if (contrastRatio(dark, background) >= contrastRatio(light, background)) dark else light
}
