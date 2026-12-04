package com.zeeboard.app.theme

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "zeeboard_theme_prefs")

enum class ThemePreset(val displayName: String) {
    GBOARD_DARK("Gboard Dark"),
    GBOARD_LIGHT("Gboard Light"),
    AMOLED_BLACK("AMOLED Pitch Black"),
    SLATE_MINIMAL("Slate Minimalist"),
    MATERIAL_YOU("Material You"),
    OCEAN_BLUE("Ocean Blue"),
    ROSE_QUARTZ("Rose Quartz"),
    MOCHA("Mocha"),
    FOREST("Forest"),
    CUSTOM("Custom Theme Studio")
}

data class KeyboardThemeConfig(
    val preset: ThemePreset = ThemePreset.GBOARD_DARK,
    val backgroundColor: Color = Color(0xFF1B1C1E),
    val keyFillColor: Color = Color(0xFF2E3034),
    val specialKeyFillColor: Color = Color(0xFF232528),
    val keyTextColor: Color = Color(0xFFE8EAED),
    val accentColor: Color = Color(0xFF8AB4F8),
    val keyCornerRadiusDp: Float = 8f,
    val showKeyBorders: Boolean = false,
    val showNumberRow: Boolean = true,
    // layout profile (the Gboard presets override these to mirror Google's keyboard)
    val keyHeightDp: Float = 46f,
    val keyGapDp: Float = 4f,
    val rowGapDp: Float = 6f,
    val letterTextSp: Float = 19f,
    val specialTextSp: Float = 14f,
    val letterRegularWeight: Boolean = false,
    val enterPill: Boolean = false,
    val spaceLabel: String = "Zeeboard"
)

fun presetToConfig(preset: ThemePreset, custom: KeyboardThemeConfig): KeyboardThemeConfig {
    return when (preset) {
        ThemePreset.GBOARD_DARK -> KeyboardThemeConfig(
            preset = preset,
            backgroundColor = Color(0xFF202124),
            keyFillColor = Color(0xFF3C4043),
            specialKeyFillColor = Color(0xFF2D2F31),
            keyTextColor = Color(0xFFE8EAED),
            accentColor = Color(0xFF8AB4F8),
            keyCornerRadiusDp = 8f,
            showKeyBorders = false,
                        keyHeightDp = 48f,
            keyGapDp = 4f,
            rowGapDp = 7f,
            letterTextSp = 22f,
            specialTextSp = 15f,
            letterRegularWeight = true,
            enterPill = true,
            spaceLabel = "English (US)",
            showNumberRow = custom.showNumberRow
        )
        ThemePreset.GBOARD_LIGHT -> KeyboardThemeConfig(
            preset = preset,
            backgroundColor = Color(0xFFE8EAED),
            keyFillColor = Color(0xFFFFFFFF),
            specialKeyFillColor = Color(0xFFDADCE0),
            keyTextColor = Color(0xFF202124),
            accentColor = Color(0xFF1A73E8),
            keyCornerRadiusDp = 8f,
            showKeyBorders = false,
            keyHeightDp = 48f,
            keyGapDp = 4f,
            rowGapDp = 7f,
            letterTextSp = 22f,
            specialTextSp = 15f,
            letterRegularWeight = true,
            enterPill = true,
            spaceLabel = "English (US)",
            showNumberRow = custom.showNumberRow
        )
        ThemePreset.AMOLED_BLACK -> KeyboardThemeConfig(
            preset = preset,
            backgroundColor = Color(0xFF000000),
            keyFillColor = Color(0xFF121214),
            specialKeyFillColor = Color(0xFF0B0B0D),
            keyTextColor = Color(0xFFF2F2F5),
            accentColor = Color(0xFF64B5F6),
            keyCornerRadiusDp = 10f,
            showKeyBorders = true,
            showNumberRow = custom.showNumberRow
        )
        ThemePreset.SLATE_MINIMAL -> KeyboardThemeConfig(
            preset = preset,
            backgroundColor = Color(0xFF141820),
            keyFillColor = Color(0xFF1E2430),
            specialKeyFillColor = Color(0xFF181D27),
            keyTextColor = Color(0xFFDDE3EE),
            accentColor = Color(0xFF7AA2F7),
            keyCornerRadiusDp = 12f,
            showKeyBorders = false,
            showNumberRow = custom.showNumberRow
        )
        // Colors are replaced at runtime from the wallpaper palette by rememberResolvedTheme().
        ThemePreset.MATERIAL_YOU -> KeyboardThemeConfig(
            preset = preset,
            backgroundColor = Color(0xFF1D2024),
            keyFillColor = Color(0xFF33353A),
            specialKeyFillColor = Color(0xFF282A2F),
            keyTextColor = Color(0xFFE2E2E9),
            accentColor = Color(0xFFAAC7FF),
            keyCornerRadiusDp = 12f,
            showKeyBorders = false,
            showNumberRow = custom.showNumberRow
        )
        ThemePreset.OCEAN_BLUE -> KeyboardThemeConfig(
            preset = preset,
            backgroundColor = Color(0xFF0B1E2D),
            keyFillColor = Color(0xFF14324A),
            specialKeyFillColor = Color(0xFF0F2639),
            keyTextColor = Color(0xFFE3F2FD),
            accentColor = Color(0xFF4FC3F7),
            keyCornerRadiusDp = 10f,
            showKeyBorders = false,
            showNumberRow = custom.showNumberRow
        )
        ThemePreset.ROSE_QUARTZ -> KeyboardThemeConfig(
            preset = preset,
            backgroundColor = Color(0xFFFCE4EC),
            keyFillColor = Color(0xFFFFFFFF),
            specialKeyFillColor = Color(0xFFF8BBD0),
            keyTextColor = Color(0xFF3E2A30),
            accentColor = Color(0xFFD81B60),
            keyCornerRadiusDp = 14f,
            showKeyBorders = false,
            showNumberRow = custom.showNumberRow
        )
        ThemePreset.MOCHA -> KeyboardThemeConfig(
            preset = preset,
            backgroundColor = Color(0xFF1E1A17),
            keyFillColor = Color(0xFF2F2823),
            specialKeyFillColor = Color(0xFF251F1B),
            keyTextColor = Color(0xFFEDE0D4),
            accentColor = Color(0xFFD7A86E),
            keyCornerRadiusDp = 10f,
            showKeyBorders = false,
            showNumberRow = custom.showNumberRow
        )
        ThemePreset.FOREST -> KeyboardThemeConfig(
            preset = preset,
            backgroundColor = Color(0xFF0F1A14),
            keyFillColor = Color(0xFF1B2B22),
            specialKeyFillColor = Color(0xFF15221A),
            keyTextColor = Color(0xFFDDEEE3),
            accentColor = Color(0xFF81C995),
            keyCornerRadiusDp = 12f,
            showKeyBorders = false,
            showNumberRow = custom.showNumberRow
        )
        ThemePreset.CUSTOM -> custom
    }
}

class ThemePreferences(private val context: Context) {
    private object Keys {
        val PRESET = stringPreferencesKey("theme_preset")
        val BG_COLOR = longPreferencesKey("custom_bg_color_v2")
        val KEY_COLOR = longPreferencesKey("custom_key_color_v2")
        val SPECIAL_KEY_COLOR = longPreferencesKey("custom_special_key_color_v2")
        val TEXT_COLOR = longPreferencesKey("custom_text_color_v2")
        val ACCENT_COLOR = longPreferencesKey("custom_accent_color_v2")
        val CORNER_RADIUS = floatPreferencesKey("custom_corner_radius")
        val SHOW_BORDERS = booleanPreferencesKey("custom_show_borders")
        val SHOW_NUMBER_ROW = booleanPreferencesKey("show_number_row")
    }

    private fun packed(argb: Long): Long = Color(argb).value.toLong()

    val themeFlow: Flow<KeyboardThemeConfig> = context.dataStore.data.map { prefs ->
        val presetName = prefs[Keys.PRESET] ?: ThemePreset.GBOARD_DARK.name
        val preset = runCatching { ThemePreset.valueOf(presetName) }.getOrDefault(ThemePreset.GBOARD_DARK)
        val custom = KeyboardThemeConfig(
            preset = preset,
            backgroundColor = Color((prefs[Keys.BG_COLOR] ?: packed(0xFF1B1C1E)).toULong()),
            keyFillColor = Color((prefs[Keys.KEY_COLOR] ?: packed(0xFF2E3034)).toULong()),
            specialKeyFillColor = Color((prefs[Keys.SPECIAL_KEY_COLOR] ?: packed(0xFF232528)).toULong()),
            keyTextColor = Color((prefs[Keys.TEXT_COLOR] ?: packed(0xFFE8EAED)).toULong()),
            accentColor = Color((prefs[Keys.ACCENT_COLOR] ?: packed(0xFF8AB4F8)).toULong()),
            keyCornerRadiusDp = prefs[Keys.CORNER_RADIUS] ?: 8f,
            showKeyBorders = prefs[Keys.SHOW_BORDERS] ?: false,
            showNumberRow = prefs[Keys.SHOW_NUMBER_ROW] ?: true
        )
        presetToConfig(preset, custom)
    }

    suspend fun setPreset(preset: ThemePreset) {
        context.dataStore.edit { it[Keys.PRESET] = preset.name }
    }

    suspend fun saveCustomTheme(config: KeyboardThemeConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PRESET] = ThemePreset.CUSTOM.name
            prefs[Keys.BG_COLOR] = config.backgroundColor.value.toLong()
            prefs[Keys.KEY_COLOR] = config.keyFillColor.value.toLong()
            prefs[Keys.SPECIAL_KEY_COLOR] = config.specialKeyFillColor.value.toLong()
            prefs[Keys.TEXT_COLOR] = config.keyTextColor.value.toLong()
            prefs[Keys.ACCENT_COLOR] = config.accentColor.value.toLong()
            prefs[Keys.CORNER_RADIUS] = config.keyCornerRadiusDp
            prefs[Keys.SHOW_BORDERS] = config.showKeyBorders
            prefs[Keys.SHOW_NUMBER_ROW] = config.showNumberRow
        }
    }

    suspend fun setShowNumberRow(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_NUMBER_ROW] = show }
    }
}

/**
 * Parses `#RRGGBB` or `#AARRGGBB` (the leading `#` is optional).
 * Returns null when the text is not a valid color so the UI can show an error state.
 */
fun parseHexColorOrNull(input: String): Color? {
    val clean = input.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return null
    if (!clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
    val value = clean.toLong(16)
    val argb = if (clean.length == 6) 0xFF000000L or value else value
    return Color(argb)
}

/** `#RRGGBB` when fully opaque, otherwise `#AARRGGBB`. */
fun colorToHex(color: Color): String {
    val argb = color.toArgb()
    val alpha = (argb ushr 24) and 0xFF
    return if (alpha == 0xFF) {
        String.format("#%06X", argb and 0xFFFFFF)
    } else {
        String.format("#%08X", argb)
    }
}

/** Special keys (shift, symbols, comma, period) sit between the key fill and the background. */
fun deriveSpecialKeyColor(keyFill: Color, background: Color): Color =
    lerp(keyFill, background, 0.45f)
