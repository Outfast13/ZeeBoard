package com.zeeboard.app.theme

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "zeeboard_theme_prefs")

/**
 * Keyboard colors. The only built-in theme is "Material Tonal": when [useCustomColors] is false every
 * color role is taken from the device's Material 3 scheme (dynamic color on Android 12+).
 * When it is true the four custom colors below are used and the remaining roles are derived from them.
 */
data class KeyboardThemeConfig(
    val useCustomColors: Boolean = false,
    val backgroundColor: Color = Color(0xFF191C20),
    val keyFillColor: Color = Color(0xFF33353A),
    val specialKeyFillColor: Color = Color(0xFF3E4759),
    val keyTextColor: Color = Color(0xFFE2E2E9),
    val specialTextColor: Color = Color(0xFFDAE2F9),
    val accentColor: Color = Color(0xFFAAC7FF),
    val onAccentColor: Color = Color(0xFF002F65),
    val showKeyBorders: Boolean = false,
    val showNumberRow: Boolean = true
)

/** Fills the derived roles (modifier keys, labels on the accent key) for a custom color set. */
fun KeyboardThemeConfig.withDerivedRoles(): KeyboardThemeConfig = copy(
    specialKeyFillColor = deriveSpecialKeyColor(keyFillColor, accentColor),
    specialTextColor = keyTextColor,
    onAccentColor = if (accentColor.luminance() > 0.5f) Color.Black else Color.White
)

class ThemePreferences(private val context: Context) {
    private object Keys {
        val USE_CUSTOM = booleanPreferencesKey("use_custom_colors")
        val BG_COLOR = longPreferencesKey("custom_bg_color_v2")
        val KEY_COLOR = longPreferencesKey("custom_key_color_v2")
        val TEXT_COLOR = longPreferencesKey("custom_text_color_v2")
        val ACCENT_COLOR = longPreferencesKey("custom_accent_color_v2")
        val SHOW_BORDERS = booleanPreferencesKey("custom_show_borders")
        val SHOW_NUMBER_ROW = booleanPreferencesKey("show_number_row")
    }

    private fun packed(argb: Long): Long = Color(argb).value.toLong()

    val themeFlow: Flow<KeyboardThemeConfig> = context.dataStore.data.map { prefs ->
        val custom = prefs[Keys.USE_CUSTOM] ?: false
        KeyboardThemeConfig(
            useCustomColors = custom,
            backgroundColor = Color((prefs[Keys.BG_COLOR] ?: packed(0xFF191C20)).toULong()),
            keyFillColor = Color((prefs[Keys.KEY_COLOR] ?: packed(0xFF33353A)).toULong()),
            keyTextColor = Color((prefs[Keys.TEXT_COLOR] ?: packed(0xFFE2E2E9)).toULong()),
            accentColor = Color((prefs[Keys.ACCENT_COLOR] ?: packed(0xFFAAC7FF)).toULong()),
            showKeyBorders = prefs[Keys.SHOW_BORDERS] ?: false,
            showNumberRow = prefs[Keys.SHOW_NUMBER_ROW] ?: true
        ).let { if (custom) it.withDerivedRoles() else it }
    }

    suspend fun saveCustomColors(config: KeyboardThemeConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USE_CUSTOM] = true
            prefs[Keys.BG_COLOR] = config.backgroundColor.value.toLong()
            prefs[Keys.KEY_COLOR] = config.keyFillColor.value.toLong()
            prefs[Keys.TEXT_COLOR] = config.keyTextColor.value.toLong()
            prefs[Keys.ACCENT_COLOR] = config.accentColor.value.toLong()
            prefs[Keys.SHOW_BORDERS] = config.showKeyBorders
        }
    }

    suspend fun resetToTonal() {
        context.dataStore.edit { it[Keys.USE_CUSTOM] = false }
    }

    suspend fun setShowKeyBorders(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_BORDERS] = show }
    }

    suspend fun setShowNumberRow(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_NUMBER_ROW] = show }
    }
}

/** Parses `#RRGGBB` or `#AARRGGBB` (the leading `#` is optional). Null when invalid. */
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
    return if (alpha == 0xFF) String.format("#%06X", argb and 0xFFFFFF) else String.format("#%08X", argb)
}

/** Modifier keys sit between the letter-key fill and the accent. */
fun deriveSpecialKeyColor(keyFill: Color, accent: Color): Color = lerp(keyFill, accent, 0.22f)
