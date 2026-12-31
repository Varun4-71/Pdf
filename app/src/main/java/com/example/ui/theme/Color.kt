package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.engine.AppThemePreset

@Immutable
data class AppPalette(
    val isDark: Boolean,
    val appBackground: Color,
    val surfaceWhite: Color,
    val surfaceSubtle: Color,
    val surfaceElevated: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val primaryBlue: Color,
    val primaryBlueDark: Color,
    val primaryBlueSoft: Color,
    val onPrimary: Color,
    val pdfRed: Color,
    val pdfRedSoft: Color,
    val indigoAccent: Color,
    val indigoSoft: Color,
    val violetAccent: Color,
    val violetSoft: Color,
    val successGreen: Color,
    val successSoft: Color,
    val warningAmber: Color,
    val warningSoft: Color,
    val dangerRed: Color,
    val dangerSoft: Color,
    val tealAccent: Color,
    val tealSoft: Color,
    val slateAccent: Color,
    val slateSoft: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val glassSurfaceDark: Color,
    val brandHighlight: Color = Color(0xFFCEF988),
    val brandDeep: Color = Color(0xFF09250A),
    val glassFill: Color = GlassTokens.GlassFill,
    val glassFallbackFill: Color = GlassTokens.GlassFillFallback,
    val glassBorderStart: Color = GlassTokens.GlassBorderTopLeft,
    val glassBorderEnd: Color = GlassTokens.GlassBorderBottomRight,
    val glassTopHighlight: Color = GlassTokens.GlassTopHighlight,
    val nestedRowSurface: Color = GlassTokens.NestedRowDark,
    val orbPrimary: Color = GlassTokens.OrbIndigo,
    val orbSecondary: Color = GlassTokens.OrbCyan,
    val ambientShadow: Color = GlassTokens.AmbientShadowColor
)

fun buildPalette(preset: AppThemePreset, isDark: Boolean): AppPalette {
    return if (!isDark) {
        val (bg, surface, subtle, elevated, border, borderStrong) = when (preset) {
            AppThemePreset.NEXUS -> SurfaceTokens(
                Color(0xFFF4F7F0), Color(0xFFFFFFFF), Color(0xFFEAEFE3),
                Color(0xFFFAFBF7), Color(0xFFD6DFCC), Color(0xFFB4C1A6)
            )
            AppThemePreset.COBALT -> SurfaceTokens(
                Color(0xFFF7F8FA), Color(0xFFFFFFFF), Color(0xFFF1F5F9),
                Color(0xFFFAFBFD), Color(0xFFE5E9F0), Color(0xFFCBD5E1)
            )
            AppThemePreset.EMERALD -> SurfaceTokens(
                Color(0xFFF4F9F7), Color(0xFFFFFFFF), Color(0xFFECF4F0),
                Color(0xFFF8FCFA), Color(0xFFDCEAE4), Color(0xFFBFD5CB)
            )
            AppThemePreset.INDIGO -> SurfaceTokens(
                Color(0xFFF5F6FB), Color(0xFFFFFFFF), Color(0xFFECEFF8),
                Color(0xFFF9FAFE), Color(0xFFE0E4F2), Color(0xFFC5CCE3)
            )
            AppThemePreset.AMBER -> SurfaceTokens(
                Color(0xFFFAF8F4), Color(0xFFFFFFFF), Color(0xFFF4EFE6),
                Color(0xFFFDFBF8), Color(0xFFECE4D6), Color(0xFFD7CBB5)
            )
            AppThemePreset.ROSE -> SurfaceTokens(
                Color(0xFFFAF6F7), Color(0xFFFFFFFF), Color(0xFFF5ECEF),
                Color(0xFFFDF9FA), Color(0xFFEEE0E5), Color(0xFFD9C3CB)
            )
            AppThemePreset.SLATE -> SurfaceTokens(
                Color(0xFFF6F7F9), Color(0xFFFFFFFF), Color(0xFFEDF0F4),
                Color(0xFFFAFBFD), Color(0xFFE2E6EC), Color(0xFFC8CFD9)
            )
        }
        val (primary, primaryDark, primarySoft, onPrimary) = when (preset) {
            AppThemePreset.NEXUS -> PrimaryTokens(Color(0xFF09250A), Color(0xFF051806), Color(0xFFE9F8CE), Color(0xFFCEF988))
            AppThemePreset.COBALT -> PrimaryTokens(Color(0xFF2563EB), Color(0xFF1D4ED8), Color(0xFFEFF6FF), Color.White)
            AppThemePreset.EMERALD -> PrimaryTokens(Color(0xFF059669), Color(0xFF047857), Color(0xFFECFDF5), Color.White)
            AppThemePreset.INDIGO -> PrimaryTokens(Color(0xFF4F46E5), Color(0xFF4338CA), Color(0xFFEEF2FF), Color.White)
            AppThemePreset.AMBER -> PrimaryTokens(Color(0xFFB45309), Color(0xFF92400E), Color(0xFFFFFBEB), Color.White)
            AppThemePreset.ROSE -> PrimaryTokens(Color(0xFFE11D48), Color(0xFFBE123C), Color(0xFFFFF1F2), Color.White)
            AppThemePreset.SLATE -> PrimaryTokens(Color(0xFF334155), Color(0xFF1E293B), Color(0xFFF1F5F9), Color.White)
        }
        AppPalette(
            isDark = false,
            appBackground = bg,
            surfaceWhite = surface,
            surfaceSubtle = subtle,
            surfaceElevated = elevated,
            borderSubtle = border,
            borderStrong = borderStrong,
            primaryBlue = primary,
            primaryBlueDark = primaryDark,
            primaryBlueSoft = primarySoft,
            onPrimary = onPrimary,
            pdfRed = Color(0xFFDC2626),
            pdfRedSoft = Color(0xFFFEF2F2),
            indigoAccent = Color(0xFF4F46E5),
            indigoSoft = Color(0xFFEEF2FF),
            violetAccent = Color(0xFF7C3AED),
            violetSoft = Color(0xFFF5F3FF),
            successGreen = if (preset == AppThemePreset.NEXUS) Color(0xFF1F6F3D) else Color(0xFF059669),
            successSoft = if (preset == AppThemePreset.NEXUS) Color(0xFFE8F5EC) else Color(0xFFECFDF5),
            warningAmber = Color(0xFFD97706),
            warningSoft = Color(0xFFFFFBEB),
            dangerRed = Color(0xFFDC2626),
            dangerSoft = Color(0xFFFEF2F2),
            tealAccent = Color(0xFF0D9488),
            tealSoft = Color(0xFFF0FDFA),
            slateAccent = Color(0xFF334155),
            slateSoft = Color(0xFFF1F5F9),
            inkPrimary = if (preset == AppThemePreset.NEXUS) Color(0xFF09250A) else Color(0xFF0F172A),
            inkSecondary = if (preset == AppThemePreset.NEXUS) Color(0xFF334D34) else Color(0xFF475569),
            inkMuted = if (preset == AppThemePreset.NEXUS) Color(0xFF536B54) else Color(0xFF64748B),
            glassSurfaceDark = if (preset == AppThemePreset.NEXUS) Color(0xFFE1E8D8) else Color(0xFFE8EDF5),
            glassFill = surface.copy(alpha = 0.78f),
            glassFallbackFill = surface,
            glassBorderStart = borderStrong.copy(alpha = 0.75f),
            glassBorderEnd = border.copy(alpha = 0.45f),
            glassTopHighlight = Color.White.copy(alpha = 0.75f),
            nestedRowSurface = surface,
            orbPrimary = Color.Transparent,
            orbSecondary = Color.Transparent,
            ambientShadow = Color.Black.copy(alpha = 0.10f)
        )
    } else {
        // Unified VisionOS deep obsidian canvas (#090B10) with crisp nested surfaces across dark presets
        val (bg, surface, subtle, elevated, border, borderStrong) = SurfaceTokens(
            bg = GlassTokens.ObsidianCanvas,
            surface = Color(0xFF0F121C),
            subtle = Color(0xFF171B29),
            elevated = GlassTokens.ElevatedDark,
            border = Color(0x1FFFFFFF),
            borderStrong = Color(0x38FFFFFF)
        )
        val (primary, primaryDark, primarySoft, onPrimary) = when (preset) {
            AppThemePreset.NEXUS -> PrimaryTokens(Color(0xFFCEF988), Color(0xFFB6E866), Color(0xFF1A2F1C), Color(0xFF09250A))
            AppThemePreset.COBALT -> PrimaryTokens(Color(0xFF3B82F6), Color(0xFF2563EB), Color(0xFF172554), Color.White)
            AppThemePreset.EMERALD -> PrimaryTokens(Color(0xFF10B981), Color(0xFF059669), Color(0xFF064E3B), Color.White)
            AppThemePreset.INDIGO -> PrimaryTokens(Color(0xFF6366F1), Color(0xFF4F46E5), Color(0xFF1E1B4B), Color.White)
            AppThemePreset.AMBER -> PrimaryTokens(Color(0xFFF59E0B), Color(0xFFD97706), Color(0xFF451A03), Color(0xFF1C1917))
            AppThemePreset.ROSE -> PrimaryTokens(Color(0xFFF43F5E), Color(0xFFE11D48), Color(0xFF4C0519), Color.White)
            AppThemePreset.SLATE -> PrimaryTokens(Color(0xFF94A3B8), Color(0xFF64748B), Color(0xFF1E293B), Color(0xFF0F172A))
        }
        AppPalette(
            isDark = true,
            appBackground = bg,
            surfaceWhite = surface,
            surfaceSubtle = subtle,
            surfaceElevated = elevated,
            borderSubtle = border,
            borderStrong = borderStrong,
            primaryBlue = primary,
            primaryBlueDark = primaryDark,
            primaryBlueSoft = primarySoft,
            onPrimary = onPrimary,
            pdfRed = Color(0xFFF87171),
            pdfRedSoft = Color(0xFF36161B),
            indigoAccent = Color(0xFF818CF8),
            indigoSoft = Color(0xFF1C1F42),
            violetAccent = Color(0xFFA78BFA),
            violetSoft = Color(0xFF251A42),
            successGreen = if (preset == AppThemePreset.NEXUS) Color(0xFF6FE296) else Color(0xFF34D399),
            successSoft = if (preset == AppThemePreset.NEXUS) Color(0xFF112D1E) else Color(0xFF0C2B25),
            warningAmber = Color(0xFFFBBF24),
            warningSoft = Color(0xFF34240B),
            dangerRed = Color(0xFFF87171),
            dangerSoft = Color(0xFF36161B),
            tealAccent = Color(0xFF2DD4BF),
            tealSoft = Color(0xFF0E2B2E),
            slateAccent = Color(0xFFCBD5E1),
            slateSoft = Color(0xFF1C2333),
            // High-contrast WCAG AA+ text tokens over #090B10 and rgba(15, 18, 28, 0.75)
            inkPrimary = Color(0xFFF8FAFC),
            inkSecondary = Color(0xFFCBD5E1),
            inkMuted = Color(0xFF94A3B8),
            glassSurfaceDark = GlassTokens.NestedRowDark,
            glassFill = GlassTokens.GlassFill,
            glassFallbackFill = GlassTokens.GlassFillFallback,
            glassBorderStart = GlassTokens.GlassBorderTopLeft,
            glassBorderEnd = GlassTokens.GlassBorderBottomRight,
            glassTopHighlight = GlassTokens.GlassTopHighlight,
            nestedRowSurface = GlassTokens.NestedRowDark,
            orbPrimary = GlassTokens.OrbIndigo,
            orbSecondary = GlassTokens.OrbCyan,
            ambientShadow = GlassTokens.AmbientShadowColor
        )
    }
}

private data class SurfaceTokens(
    val bg: Color,
    val surface: Color,
    val subtle: Color,
    val elevated: Color,
    val border: Color,
    val borderStrong: Color
)

private data class PrimaryTokens(
    val primary: Color,
    val dark: Color,
    val soft: Color,
    val onPrimary: Color
)

val LocalAppPalette = staticCompositionLocalOf { buildPalette(AppThemePreset.NEXUS, isDark = false) }

// Live theme-reactive color properties backed by LocalAppPalette
val AppBackground: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.appBackground

val SurfaceWhite: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.surfaceWhite

val SurfaceSubtle: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.surfaceSubtle

val SurfaceElevated: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.surfaceElevated

val BorderSubtle: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.borderSubtle

val BorderStrong: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.borderStrong

val PrimaryBlue: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.primaryBlue

val PrimaryBlueDark: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.primaryBlueDark

val PrimaryBlueSoft: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.primaryBlueSoft

val OnPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.onPrimary

val PdfRed: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.pdfRed

val PdfRedSoft: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.pdfRedSoft

val IndigoAccent: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.indigoAccent

val IndigoSoft: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.indigoSoft

val VioletAccent: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.violetAccent

val VioletSoft: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.violetSoft

val SuccessGreen: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.successGreen

val SuccessSoft: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.successSoft

val WarningAmber: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.warningAmber

val WarningSoft: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.warningSoft

val DangerRed: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.dangerRed

val DangerSoft: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.dangerSoft

val TealAccent: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.tealAccent

val TealSoft: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.tealSoft

val SlateAccent: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.slateAccent

val SlateSoft: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.slateSoft

val InkPrimary: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.inkPrimary

val InkSecondary: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.inkSecondary

val InkMuted: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.inkMuted

// Backward-compatible semantic aliases
val DeepObsidian: Color
    @Composable @ReadOnlyComposable get() = AppBackground

val DarkNavy: Color
    @Composable @ReadOnlyComposable get() = SurfaceWhite

val DeepViolet: Color
    @Composable @ReadOnlyComposable get() = SurfaceSubtle

val CardGlassBg: Color
    @Composable @ReadOnlyComposable get() = SurfaceWhite

val CardGlassBorder: Color
    @Composable @ReadOnlyComposable get() = BorderSubtle

val CardGlassHighlight: Color
    @Composable @ReadOnlyComposable get() = BorderStrong

val NeonCyan: Color
    @Composable @ReadOnlyComposable get() = TealAccent

val CyanAccent: Color
    @Composable @ReadOnlyComposable get() = PrimaryBlue

val NeonPurple: Color
    @Composable @ReadOnlyComposable get() = IndigoAccent

val ElectricViolet: Color
    @Composable @ReadOnlyComposable get() = VioletAccent

val GlowBlue: Color
    @Composable @ReadOnlyComposable get() = PrimaryBlue

val SoftEmerald: Color
    @Composable @ReadOnlyComposable get() = SuccessGreen

val WarmAmber: Color
    @Composable @ReadOnlyComposable get() = WarningAmber

val RadiantRose: Color
    @Composable @ReadOnlyComposable get() = DangerRed

val TextPrimary: Color
    @Composable @ReadOnlyComposable get() = InkPrimary

val TextSecondary: Color
    @Composable @ReadOnlyComposable get() = InkSecondary

val TextMuted: Color
    @Composable @ReadOnlyComposable get() = InkMuted

val TextDark: Color
    @Composable @ReadOnlyComposable get() = InkPrimary

val GlassSurfaceLight: Color
    @Composable @ReadOnlyComposable get() = SurfaceSubtle

val GlassSurfaceDark: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.glassSurfaceDark

val GlassSurfaceUltra: Color
    @Composable @ReadOnlyComposable get() = SurfaceWhite

val GlassFillColor: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.glassFill

val GlassNestedRowSurface: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.nestedRowSurface

val GlassBorderStart: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.glassBorderStart

val GlassBorderEnd: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.glassBorderEnd

val GlassTopHighlightColor: Color
    @Composable @ReadOnlyComposable get() = LocalAppPalette.current.glassTopHighlight
