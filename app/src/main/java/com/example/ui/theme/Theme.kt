package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.example.engine.AppThemePreset
import com.example.engine.ThemeMode
import com.example.engine.ThemeStore

val AppShapes = Shapes(
    small = RoundedCornerShape(NexusRadii.Small),
    medium = RoundedCornerShape(NexusRadii.Button),
    large = RoundedCornerShape(NexusRadii.Card),
    extraLarge = RoundedCornerShape(NexusRadii.Sheet)
)

@Composable
fun MyApplicationTheme(
    presetOverride: AppThemePreset? = null,
    modeOverride: ThemeMode? = null,
    content: @Composable () -> Unit
) {
    val settings by ThemeStore.settings.collectAsState()
    val preset = presetOverride ?: settings.preset
    val mode = modeOverride ?: settings.mode
    val systemDark = isSystemInDarkTheme()
    val isDark = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val palette = remember(preset, isDark) { buildPalette(preset, isDark) }
    val colorScheme = remember(palette) {
        val onSecondary = readableContentColorOn(palette.indigoAccent)
        val onTertiary = readableContentColorOn(palette.tealAccent)
        val onError = readableContentColorOn(palette.dangerRed)
        if (palette.isDark) {
            darkColorScheme(
                primary = palette.primaryBlue,
                onPrimary = palette.onPrimary,
                primaryContainer = palette.primaryBlueSoft,
                onPrimaryContainer = palette.primaryBlue,
                secondary = palette.indigoAccent,
                onSecondary = onSecondary,
                secondaryContainer = palette.indigoSoft,
                onSecondaryContainer = palette.indigoAccent,
                tertiary = palette.tealAccent,
                onTertiary = onTertiary,
                tertiaryContainer = palette.tealSoft,
                onTertiaryContainer = palette.tealAccent,
                background = palette.appBackground,
                onBackground = palette.inkPrimary,
                surface = palette.surfaceWhite,
                onSurface = palette.inkPrimary,
                surfaceVariant = palette.surfaceSubtle,
                onSurfaceVariant = palette.inkSecondary,
                outline = palette.borderStrong,
                outlineVariant = palette.borderSubtle,
                error = palette.dangerRed,
                onError = onError,
                errorContainer = palette.dangerSoft,
                onErrorContainer = palette.dangerRed
            )
        } else {
            lightColorScheme(
                primary = palette.primaryBlue,
                onPrimary = palette.onPrimary,
                primaryContainer = palette.primaryBlueSoft,
                onPrimaryContainer = palette.primaryBlueDark,
                secondary = palette.indigoAccent,
                onSecondary = onSecondary,
                secondaryContainer = palette.indigoSoft,
                onSecondaryContainer = palette.indigoAccent,
                tertiary = palette.tealAccent,
                onTertiary = onTertiary,
                tertiaryContainer = palette.tealSoft,
                onTertiaryContainer = palette.tealAccent,
                background = palette.appBackground,
                onBackground = palette.inkPrimary,
                surface = palette.surfaceWhite,
                onSurface = palette.inkPrimary,
                surfaceVariant = palette.surfaceSubtle,
                onSurfaceVariant = palette.inkSecondary,
                outline = palette.borderStrong,
                outlineVariant = palette.borderSubtle,
                error = palette.dangerRed,
                onError = onError,
                errorContainer = palette.dangerSoft,
                onErrorContainer = palette.dangerRed
            )
        }
    }

    CompositionLocalProvider(LocalAppPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
