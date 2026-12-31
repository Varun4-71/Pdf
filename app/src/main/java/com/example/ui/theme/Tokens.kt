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
 * VisionOS-inspired dark-mode frosted glassmorphism tokens.
 */
object GlassTokens {
    val ObsidianCanvas = Color(0xFF090B10)
    val OrbIndigo = Color(0xFF6366F1)
    val OrbCyan = Color(0xFF06B6D4)

    /** rgba(255, 255, 255, 0.06) frosted surface fill for blur-capable devices. */
    val GlassFill = Color(0x0FFFFFFF)

    /** Solid dark-translucent fallback when real-time blur is unavailable (API < 31). */
    val GlassFillFallback = Color(0xD9121622)

    /** rgba(255, 255, 255, 0.22) top/left rim lighting highlight. */
    val GlassBorderTopLeft = Color(0x38FFFFFF)

    /** rgba(255, 255, 255, 0.04) bottom/right rim lighting fade. */
    val GlassBorderBottomRight = Color(0x0AFFFFFF)

    /** Stronger rim highlight used on non-blur fallback cards. */
    val GlassBorderFallbackTopLeft = Color(0x47FFFFFF)

    /** rgba(255, 255, 255, 0.18) inner top inset highlight. */
    val GlassTopHighlight = Color(0x2EFFFFFF)

    /** rgba(0, 0, 0, 0.45) soft ambient shadow. */
    val AmbientShadowColor = Color(0x73000000)

    /** rgba(15, 18, 28, 0.75) solid dark-translucent surface for nested data rows. */
    val NestedRowDark = Color(0xBF0F121C)

    /** Opaque obsidian elevated surface for dialogs, menus, and sheets. */
    val ElevatedDark = Color(0xFF121622)

    /** Target backdrop/orb blur radius matching 20px design spec. */
    val BlurRadius = 20.dp

    /** Target ambient elevation for primary frosted surfaces. */
    val AmbientShadowElevation = 20.dp

    /** 2% procedural noise grain overlay opacity. */
    const val NoiseOpacity = 0.02f

    /** Low-opacity radial glow strengths behind glass surfaces. */
    const val OrbIndigoAlpha = 0.26f
    const val OrbCyanAlpha = 0.20f
}

/**
 * Alpha-composites [foreground] over opaque [background] for accurate contrast checks.
 */
fun compositeOver(foreground: Color, background: Color): Color {
    val a = foreground.alpha
    val inv = 1f - a
    return Color(
        red = foreground.red * a + background.red * inv,
        green = foreground.green * a + background.green * inv,
        blue = foreground.blue * a + background.blue * inv,
        alpha = 1f
    )
}

/**
 * Computes WCAG 2.1 contrast ratio between two colors (compositing translucent foregrounds
 * if needed via [compositeOver] before calling).
 */
fun contrastRatio(foreground: Color, background: Color): Float {
    val fg = if (foreground.alpha < 1f) compositeOver(foreground, background) else foreground
    val fgLum = fg.luminance()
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
