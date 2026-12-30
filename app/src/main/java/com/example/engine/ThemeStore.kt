package com.example.engine

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
enum class ThemeMode(val id: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromId(id: String?): ThemeMode =
            values().firstOrNull { it.id == id } ?: SYSTEM
    }
}

@Immutable
enum class AppThemePreset(
    val id: String,
    val label: String,
    val previewPrimaryHex: Long,
    val previewSoftHex: Long
) {
    NEXUS("nexus", "Nexus", 0xFFCEF988, 0xFF09250A),
    COBALT("cobalt", "Cobalt", 0xFF2563EB, 0xFFDBEAFE),
    EMERALD("emerald", "Emerald", 0xFF059669, 0xFFD1FAE5),
    INDIGO("indigo", "Indigo", 0xFF4F46E5, 0xFFE0E7FF),
    AMBER("amber", "Amber", 0xFFD97706, 0xFFFEF3C7),
    ROSE("rose", "Rose", 0xFFE11D48, 0xFFFFE4E6),
    SLATE("slate", "Slate", 0xFF475569, 0xFFE2E8F0);

    companion object {
        fun fromId(id: String?): AppThemePreset =
            values().firstOrNull { it.id == id } ?: NEXUS
    }
}

@Immutable
data class ThemeSettings(
    val preset: AppThemePreset = AppThemePreset.NEXUS,
    val mode: ThemeMode = ThemeMode.SYSTEM
)

/** Persists the user's selected color theme and Light/Dark/System mode. */
object ThemeStore {
    private const val PREFS = "pdfkit_theme"
    private const val KEY_PRESET = "preset"
    private const val KEY_MODE = "mode"

    private val _settings = MutableStateFlow(ThemeSettings())
    val settings: StateFlow<ThemeSettings> = _settings.asStateFlow()

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Fresh installs default to Nexus + System; existing saved preferences are never overwritten.
        val preset = if (prefs.contains(KEY_PRESET)) {
            AppThemePreset.fromId(prefs.getString(KEY_PRESET, null))
        } else {
            AppThemePreset.NEXUS
        }
        val mode = if (prefs.contains(KEY_MODE)) {
            ThemeMode.fromId(prefs.getString(KEY_MODE, null))
        } else {
            ThemeMode.SYSTEM
        }
        _settings.value = ThemeSettings(preset = preset, mode = mode)
    }

    fun setPreset(context: Context, preset: AppThemePreset) {
        _settings.value = _settings.value.copy(preset = preset)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PRESET, preset.id)
            .apply()
    }

    fun setMode(context: Context, mode: ThemeMode) {
        _settings.value = _settings.value.copy(mode = mode)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MODE, mode.id)
            .apply()
    }
}
