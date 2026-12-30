package com.example

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.engine.AppThemePreset
import com.example.engine.ThemeMode
import com.example.engine.ThemeStore
import com.example.model.PdfTool
import com.example.ui.theme.buildPalette
import com.example.ui.theme.contrastRatio
import com.example.ui.theme.readableContentColorOn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase5ATest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("pdfkit_theme", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun themeStore_defaultsToNexusAndSystemOnlyOnFreshInstall() {
        val prefs = context.getSharedPreferences("pdfkit_theme", Context.MODE_PRIVATE)
        assertFalse(prefs.contains("preset"))
        assertFalse(prefs.contains("mode"))

        ThemeStore.init(context)
        assertEquals(AppThemePreset.NEXUS, ThemeStore.settings.value.preset)
        assertEquals(ThemeMode.SYSTEM, ThemeStore.settings.value.mode)

        // init() must not persist defaults over an empty prefs store
        assertFalse(prefs.contains("preset"))
        assertFalse(prefs.contains("mode"))
    }

    @Test
    fun themeStore_preservesExistingSavedUserPreferences() {
        val prefs = context.getSharedPreferences("pdfkit_theme", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("preset", AppThemePreset.COBALT.id)
            .putString("mode", ThemeMode.DARK.id)
            .commit()

        ThemeStore.init(context)
        assertEquals(AppThemePreset.COBALT, ThemeStore.settings.value.preset)
        assertEquals(ThemeMode.DARK, ThemeStore.settings.value.mode)

        // Updating only mode keeps saved preset intact
        ThemeStore.setMode(context, ThemeMode.LIGHT)
        ThemeStore.init(context)
        assertEquals(AppThemePreset.COBALT, ThemeStore.settings.value.preset)
        assertEquals(ThemeMode.LIGHT, ThemeStore.settings.value.mode)
    }

    @Test
    fun nexusBrandPalette_meetsWcagContrastInLightAndDarkModes() {
        val brandLight = Color(0xFFCEF988)
        val brandDeep = Color(0xFF09250A)
        assertTrue(
            "Expected >= 4.5:1 for #09250A on #CEF988, got ${contrastRatio(brandDeep, brandLight)}",
            contrastRatio(brandDeep, brandLight) >= 4.5f
        )
        assertEquals(brandDeep, readableContentColorOn(brandLight))
        assertEquals(Color.White, readableContentColorOn(Color(0xFF2563EB)))

        listOf(false, true).forEach { isDark ->
            val p = buildPalette(AppThemePreset.NEXUS, isDark)
            val label = if (isDark) "dark" else "light"
            assertTrue("$label onPrimary/primary", contrastRatio(p.onPrimary, p.primaryBlue) >= 4.5f)
            assertTrue("$label primary/surface", contrastRatio(p.primaryBlue, p.surfaceWhite) >= 4.5f)
            assertTrue("$label primary/bg", contrastRatio(p.primaryBlue, p.appBackground) >= 4.5f)
            assertTrue("$label primary/soft", contrastRatio(p.primaryBlue, p.primaryBlueSoft) >= 4.5f)
            assertTrue("$label inkPrimary/surface", contrastRatio(p.inkPrimary, p.surfaceWhite) >= 4.5f)
            assertTrue("$label inkSecondary/surface", contrastRatio(p.inkSecondary, p.surfaceWhite) >= 4.5f)
            assertTrue("$label inkMuted/surface", contrastRatio(p.inkMuted, p.surfaceWhite) >= 4.5f)
            assertTrue("$label inkMuted/bg", contrastRatio(p.inkMuted, p.appBackground) >= 4.5f)
        }
    }

    @Test
    fun pdfTool_usesSemanticAccentRoles() {
        assertEquals(8, PdfTool.values().size)
        assertTrue(PdfTool.values().all { it.accent.name.isNotBlank() })
    }
}
