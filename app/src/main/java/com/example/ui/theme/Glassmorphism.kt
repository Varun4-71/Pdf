package com.example.ui.theme

import android.graphics.Bitmap
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.random.Random

/**
 * Returns true when Android's real-time [RenderEffect] blur pipeline is supported (API 31+).
 */
fun supportsRealtimeBlur(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

private object GlassNoiseCache {
    @Volatile
    private var cachedBrush: ShaderBrush? = null

    fun brush(): ShaderBrush {
        cachedBrush?.let { return it }
        synchronized(this) {
            cachedBrush?.let { return it }
            val size = 64
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(size * size)
            val rng = Random(0x4E58474C) // Deterministic monochrome grain seed
            val alpha = (GlassTokens.NoiseOpacity * 255f).toInt().coerceIn(4, 12)
            for (i in pixels.indices) {
                val lum = if (rng.nextBoolean()) 255 else 0
                pixels[i] = (alpha shl 24) or (lum shl 16) or (lum shl 8) or lum
            }
            bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
            val shader = ImageShader(
                image = bitmap.asImageBitmap(),
                tileModeX = TileMode.Repeated,
                tileModeY = TileMode.Repeated
            )
            return ShaderBrush(shader).also { cachedBrush = it }
        }
    }
}

/**
 * Dark ambient obsidian canvas (`#090B10`) with two blurred, low-opacity radial glow orbs
 * (`#6366F1` and `#06B6D4`) positioned behind primary frosted surfaces so blur has color to refract.
 * Falls back cleanly to smooth radial falloffs on pre-API 31 devices and to [AppBackground] in light mode.
 */
@Composable
fun MeshBackground(
    modifier: Modifier = Modifier,
    supportsBlur: Boolean = supportsRealtimeBlur(),
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalAppPalette.current
    val density = LocalDensity.current

    if (!palette.isDark) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(palette.appBackground),
            content = content
        )
        return
    }

    val orbBlurPx = with(density) { (GlassTokens.BlurRadius * 2.5f).toPx() }
    val orbLayerModifier = remember(supportsBlur, orbBlurPx) {
        if (supportsBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.graphicsLayer {
                renderEffect = RenderEffect
                    .createBlurEffect(orbBlurPx, orbBlurPx, Shader.TileMode.CLAMP)
                    .asComposeRenderEffect()
            }
        } else {
            Modifier
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.appBackground)
    ) {
        // Dedicated orb layer: blur applies strictly to glow orbs, never foreground text
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(orbLayerModifier)
        ) {
            val minDim = size.minDimension
            val indigoRadius = max(minDim * 0.78f, size.width * 0.72f)
            val cyanRadius = max(minDim * 0.72f, size.width * 0.66f)

            val indigoCenter = Offset(x = size.width * 0.16f, y = size.height * 0.14f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.orbPrimary.copy(alpha = GlassTokens.OrbIndigoAlpha),
                        palette.orbPrimary.copy(alpha = GlassTokens.OrbIndigoAlpha * 0.42f),
                        Color.Transparent
                    ),
                    center = indigoCenter,
                    radius = indigoRadius
                ),
                radius = indigoRadius,
                center = indigoCenter
            )

            val cyanCenter = Offset(x = size.width * 0.86f, y = size.height * 0.82f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.orbSecondary.copy(alpha = GlassTokens.OrbCyanAlpha),
                        palette.orbSecondary.copy(alpha = GlassTokens.OrbCyanAlpha * 0.38f),
                        Color.Transparent
                    ),
                    center = cyanCenter,
                    radius = cyanRadius
                ),
                radius = cyanRadius,
                center = cyanCenter
            )
        }

        content()
    }
}

/**
 * VisionOS-inspired frosted glass surface modifier:
 * - Translucent fill (`rgba(255,255,255,0.06)`) on blur-capable devices or higher-opacity fallback
 * - `1.dp` directional linear-gradient rim border (top-left `0.22` -> bottom-right `0.04`)
 * - Subtle inner top inset highlight (`rgba(255,255,255,0.18)`)
 * - `2%` tiled procedural noise grain overlay
 * - Soft ambient shadow (`0 20 40 rgba(0,0,0,0.45)`)
 */
@Composable
fun Modifier.frostedGlassSurface(
    shape: Shape = RoundedCornerShape(NexusRadii.Card),
    elevation: Dp = GlassTokens.AmbientShadowElevation,
    borderWidth: Dp = 1.dp,
    supportsBlur: Boolean = supportsRealtimeBlur(),
    includeNoise: Boolean = true
): Modifier {
    val palette = LocalAppPalette.current
    val noiseBrush = remember(includeNoise) { if (includeNoise) GlassNoiseCache.brush() else null }

    val fillColor = if (supportsBlur) {
        palette.glassFill
    } else {
        palette.glassFallbackFill
    }
    val topLeftRim = if (supportsBlur) {
        palette.glassBorderStart
    } else {
        if (palette.isDark) GlassTokens.GlassBorderFallbackTopLeft else palette.glassBorderStart
    }
    val bottomRightRim = palette.glassBorderEnd
    val topHighlight = palette.glassTopHighlight
    val shadowColor = palette.ambientShadow

    return this
        .then(
            if (elevation > 0.dp) {
                Modifier.shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor,
                    clip = false
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .background(fillColor)
        .drawWithCache {
            val insetHighlightBrush = Brush.horizontalGradient(
                colors = listOf(
                    topHighlight.copy(alpha = 0f),
                    topHighlight,
                    topHighlight.copy(alpha = topHighlight.alpha * 0.5f),
                    topHighlight.copy(alpha = 0f)
                )
            )
            val highlightStrokePx = 1.dp.toPx()
            val insetOffsetPx = 1.dp.toPx()
            onDrawWithContent {
                if (noiseBrush != null) {
                    drawRect(brush = noiseBrush)
                }
                drawLine(
                    brush = insetHighlightBrush,
                    start = Offset(insetOffsetPx * 4f, insetOffsetPx),
                    end = Offset(size.width - insetOffsetPx * 4f, insetOffsetPx),
                    strokeWidth = highlightStrokePx
                )
                drawContent()
            }
        }
        .border(
            width = borderWidth,
            brush = Brush.linearGradient(
                colors = listOf(topLeftRim, bottomRightRim)
            ),
            shape = shape
        )
}

/**
 * Clean elevated surface modifier using the resolved theme surface and hairline border.
 */
fun Modifier.glassPanel(
    shape: Shape = RoundedCornerShape(NexusRadii.Card),
    backgroundColor: Color = Color.Unspecified,
    borderColor: Color = Color.Transparent,
    borderWidth: Dp = 1.dp,
    elevation: Dp = 0.dp
): Modifier {
    val resolvedBg = if (backgroundColor == Color.Unspecified) Color.Transparent else backgroundColor
    return this
        .then(
            if (elevation > 0.dp) {
                Modifier.shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = GlassTokens.AmbientShadowColor.copy(alpha = 0.25f),
                    spotColor = GlassTokens.AmbientShadowColor.copy(alpha = 0.30f)
                )
            } else {
                Modifier
            }
        )
        .clip(shape)
        .background(resolvedBg)
        .then(
            if (borderWidth > 0.dp && borderColor != Color.Transparent) {
                Modifier.border(width = borderWidth, color = borderColor, shape = shape)
            } else {
                Modifier
            }
        )
}

/**
 * Reusable container card.
 * - When [frosted] is true (reserved for primary hero cards and floating bottom navigation),
 *   applies the full VisionOS frosted glassmorphism treatment with API < 31 fallback.
 * - When [frosted] is false (default for nested data rows and forms), uses the crisp solid
 *   dark-translucent surface (`rgba(15, 18, 28, 0.75)`) in dark mode for WCAG AA+ contrast.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(NexusRadii.Card),
    backgroundColor: Color = Color.Unspecified,
    borderColor: Color = BorderSubtle,
    borderWidth: Dp = 1.dp,
    elevation: Dp = 0.dp,
    frosted: Boolean = false,
    supportsBlur: Boolean = supportsRealtimeBlur(),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalAppPalette.current
    val resolvedBg = if (backgroundColor == Color.Unspecified) {
        palette.nestedRowSurface
    } else {
        backgroundColor
    }
    val clickableModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = palette.primaryBlue.copy(alpha = 0.16f)),
            onClick = onClick
        )
    } else Modifier

    val surfaceModifier = if (frosted && palette.isDark) {
        Modifier.frostedGlassSurface(
            shape = shape,
            elevation = if (elevation > 0.dp) elevation else GlassTokens.AmbientShadowElevation,
            borderWidth = borderWidth,
            supportsBlur = supportsBlur
        )
    } else {
        Modifier.glassPanel(
            shape = shape,
            backgroundColor = resolvedBg,
            borderColor = borderColor,
            borderWidth = borderWidth,
            elevation = elevation
        )
    }

    Box(
        modifier = modifier
            .then(surfaceModifier)
            .then(clickableModifier),
        content = content
    )
}

/**
 * Crisp modern button following the active theme accent and surface contrast.
 */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPrimary: Boolean = true,
    shape: Shape = RoundedCornerShape(NexusRadii.Button),
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalAppPalette.current
    val bgColor = when {
        !enabled && isPrimary -> palette.surfaceSubtle
        isPrimary -> palette.primaryBlue
        !enabled -> palette.surfaceSubtle
        else -> palette.nestedRowSurface
    }
    val borderColor = when {
        !enabled -> palette.borderSubtle
        isPrimary -> Color.Transparent
        else -> palette.borderStrong
    }
    val rippleColor = if (isPrimary) {
        palette.onPrimary.copy(alpha = 0.22f)
    } else {
        palette.primaryBlue.copy(alpha = 0.14f)
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgColor)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.border(1.dp, borderColor, shape)
                } else Modifier
            )
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = rippleColor),
                onClick = onClick
            )
            .padding(horizontal = NexusSpacing.Md, vertical = 12.dp),
        contentAlignment = Alignment.Center,
        content = content
    )
}
