package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.engine.AppThemePreset
import com.example.ui.theme.GlassTokens
import com.example.ui.theme.buildPalette
import com.example.ui.theme.compositeOver
import com.example.ui.theme.contrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassmorphismThemeTest {

    @Test
    fun darkModeGlassTokens_matchVisionOsSpec() {
        assertEquals(Color(0xFF090B10), GlassTokens.ObsidianCanvas)
        assertEquals(Color(0xFF6366F1), GlassTokens.OrbIndigo)
        assertEquals(Color(0xFF06B6D4), GlassTokens.OrbCyan)
        assertEquals(Color(0x0FFFFFFF), GlassTokens.GlassFill)
        assertEquals(Color(0x38FFFFFF), GlassTokens.GlassBorderTopLeft)
        assertEquals(Color(0x0AFFFFFF), GlassTokens.GlassBorderBottomRight)
        assertEquals(Color(0x2EFFFFFF), GlassTokens.GlassTopHighlight)
        assertEquals(Color(0x73000000), GlassTokens.AmbientShadowColor)
        assertEquals(Color(0xBF0F121C), GlassTokens.NestedRowDark)
        assertEquals(20.dp, GlassTokens.BlurRadius)
        assertEquals(0.02f, GlassTokens.NoiseOpacity, 0.0001f)
    }

    @Test
    fun darkModeTextTokens_meetWcagAAOverObsidianNestedRowsAndFrostedGlass() {
        val obsidian = GlassTokens.ObsidianCanvas
        val nestedComposited = compositeOver(GlassTokens.NestedRowDark, obsidian)
        val frostedOnObsidian = compositeOver(GlassTokens.GlassFill, obsidian)
        val orbGlowOnObsidian = compositeOver(
            GlassTokens.OrbIndigo.copy(alpha = GlassTokens.OrbIndigoAlpha),
            obsidian
        )
        val frostedOnOrb = compositeOver(GlassTokens.GlassFill, orbGlowOnObsidian)

        AppThemePreset.entries.forEach { preset ->
            val p = buildPalette(preset, isDark = true)
            assertEquals("preset $preset obsidian bg", obsidian, p.appBackground)
            assertEquals("preset $preset nested row", GlassTokens.NestedRowDark, p.nestedRowSurface)
            assertEquals("preset $preset orb indigo", GlassTokens.OrbIndigo, p.orbPrimary)
            assertEquals("preset $preset orb cyan", GlassTokens.OrbCyan, p.orbSecondary)

            val surfaces = mapOf(
                "obsidian" to obsidian,
                "nested_row" to nestedComposited,
                "frosted_obsidian" to frostedOnObsidian,
                "frosted_indigo_orb" to frostedOnOrb
            )
            surfaces.forEach { (surfaceName, bg) ->
                assertTrue(
                    "$preset inkPrimary on $surfaceName",
                    contrastRatio(p.inkPrimary, bg) >= 4.5f
                )
                assertTrue(
                    "$preset inkSecondary on $surfaceName",
                    contrastRatio(p.inkSecondary, bg) >= 4.5f
                )
                assertTrue(
                    "$preset inkMuted on $surfaceName",
                    contrastRatio(p.inkMuted, bg) >= 4.5f
                )
            }
        }
    }

    @Test
    fun blurFallbackFill_isDistinctOpaqueEnoughAndHighContrast() {
        assertNotEquals(GlassTokens.GlassFill, GlassTokens.GlassFillFallback)
        assertTrue(GlassTokens.GlassFillFallback.alpha >= 0.80f)

        val fallbackComposited = compositeOver(
            GlassTokens.GlassFillFallback,
            GlassTokens.ObsidianCanvas
        )
        val p = buildPalette(AppThemePreset.NEXUS, isDark = true)
        assertTrue(contrastRatio(p.inkPrimary, fallbackComposited) >= 7.0f)
        assertTrue(contrastRatio(p.inkSecondary, fallbackComposited) >= 7.0f)
        assertTrue(contrastRatio(p.inkMuted, fallbackComposited) >= 4.5f)
    }

    @Test
    fun lightModePalette_staysCrispAndUnblurred() {
        AppThemePreset.entries.forEach { preset ->
            val p = buildPalette(preset, isDark = false)
            assertEquals(Color.Transparent, p.orbPrimary)
            assertEquals(Color.Transparent, p.orbSecondary)
            assertEquals(p.surfaceWhite, p.nestedRowSurface)
        }
    }
}
