package com.example.ui.theme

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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Clean workspace canvas following the active theme background.
 */
@Composable
fun MeshBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AppBackground),
        content = content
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
                    ambientColor = Color.Black.copy(alpha = 0.08f),
                    spotColor = Color.Black.copy(alpha = 0.11f)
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
 * Clean flat card with subtle hairline border and optional ripple click interaction.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(NexusRadii.Card),
    backgroundColor: Color = SurfaceWhite,
    borderColor: Color = BorderSubtle,
    borderWidth: Dp = 1.dp,
    elevation: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalAppPalette.current
    val clickableModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = palette.primaryBlue.copy(alpha = 0.14f)),
            onClick = onClick
        )
    } else Modifier

    Box(
        modifier = modifier
            .glassPanel(
                shape = shape,
                backgroundColor = backgroundColor,
                borderColor = borderColor,
                borderWidth = borderWidth,
                elevation = elevation
            )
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
        else -> palette.surfaceWhite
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
