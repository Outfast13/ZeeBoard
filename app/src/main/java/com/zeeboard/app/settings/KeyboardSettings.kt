package com.zeeboard.app.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "zeeboard_settings")

enum class OneHandedMode(val label: String) { OFF("Off"), LEFT("Left"), RIGHT("Right") }

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED")
}

data class VoiceLanguage(val tag: String, val label: String)

val VOICE_LANGUAGES = listOf(
    VoiceLanguage("en-US", "English (US)"),
    VoiceLanguage("en-GB", "English (UK)"),
    VoiceLanguage("en-IN", "English (India)"),
    VoiceLanguage("ur-PK", "Urdu (Pakistan)"),
    VoiceLanguage("hi-IN", "Hindi"),
    VoiceLanguage("ps-AF", "Pashto"),
    VoiceLanguage("fa-IR", "Persian"),
    VoiceLanguage("ar-SA", "Arabic"),
    VoiceLanguage("pa-IN", "Punjabi"),
    VoiceLanguage("bn-BD", "Bengali"),
    VoiceLanguage("tr-TR", "Turkish"),
    VoiceLanguage("ru-RU", "Russian"),
    VoiceLanguage("es-ES", "Spanish"),
    VoiceLanguage("fr-FR", "French"),
    VoiceLanguage("de-DE", "German")
)

data class KeyboardSettings(
    // layout & size
    val heightScale: Float = 1.0f,
    val bottomPaddingDp: Int = 0,
    val oneHanded: OneHandedMode = OneHandedMode.OFF,
    val labelScale: Float = 1.0f,
    val showEmojiKey: Boolean = true,
    val showMicKey: Boolean = true,
    // typing
    val autoCapitalize: Boolean = true,
    val learnWords: Boolean = true,
    val showSuggestions: Boolean = true,
    val doubleSpacePeriod: Boolean = true,
    val glideTyping: Boolean = true,
    val showGlideTrail: Boolean = true,
    val longPressAlternates: Boolean = true,
    val longPressDelayMs: Int = 300,
    val showKeyHints: Boolean = true,
    val spaceCursorScrub: Boolean = true,
    val deleteSwipe: Boolean = true,
    // feedback
    val keyPreview: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val hapticDurationMs: Int = 18,
    val hapticStrength: Int = 90,
    val soundEnabled: Boolean = false,
    val soundVolume: Float = 0.5f,
    // voice
    val voiceLanguage: String = "en-US",
    val voiceTransliterate: Boolean = false,
    val voicePreferOffline: Boolean = false,
    // companion app appearance
    val appThemeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColor: Boolean = true
)

class KeyboardSettingsStore(private val context: Context) {

    private object K {
        val HEIGHT = floatPreferencesKey("height_scale")
        val BOTTOM_PAD = intPreferencesKey("bottom_padding_dp")
        val ONE_HANDED = stringPreferencesKey("one_handed")
        val LABEL_SCALE = floatPreferencesKey("label_scale")
        val EMOJI_KEY = booleanPreferencesKey("show_emoji_key")
        val MIC_KEY = booleanPreferencesKey("show_mic_key")
        val AUTO_CAPS = booleanPreferencesKey("auto_capitalize")
        val LEARN = booleanPreferencesKey("learn_words")
        val SUGGEST = booleanPreferencesKey("show_suggestions")
        val DOUBLE_SPACE = booleanPreferencesKey("double_space_period")
        val GLIDE = booleanPreferencesKey("glide_typing")
        val GLIDE_TRAIL = booleanPreferencesKey("glide_trail")
        val LONG_PRESS = booleanPreferencesKey("long_press_alternates")
        val LONG_PRESS_MS = intPreferencesKey("long_press_delay_ms")
        val HINTS = booleanPreferencesKey("key_hints")
        val SPACE_SCRUB = booleanPreferencesKey("space_scrub")
        val DELETE_SWIPE = booleanPreferencesKey("delete_swipe")
        val PREVIEW = booleanPreferencesKey("key_preview")
        val HAPTICS = booleanPreferencesKey("haptics")
        val HAPTIC_MS = intPreferencesKey("haptic_ms")
        val HAPTIC_STRENGTH = intPreferencesKey("haptic_strength")
        val SOUND = booleanPreferencesKey("sound")
        val SOUND_VOLUME = floatPreferencesKey("sound_volume")
        val VOICE_LANG = stringPreferencesKey("voice_language")
        val VOICE_TRANSLIT = booleanPreferencesKey("voice_transliterate")
        val VOICE_OFFLINE = booleanPreferencesKey("voice_offline")
        val APP_THEME = stringPreferencesKey("app_theme_mode")
        val DYNAMIC = booleanPreferencesKey("dynamic_color")
        val RECENT_EMOJI = stringPreferencesKey("recent_emoji")
    }

    private inline fun <reified E : Enum<E>> enumOf(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default

    private fun read(p: Preferences): KeyboardSettings {
        val d = KeyboardSettings()
        return KeyboardSettings(
            heightScale = p[K.HEIGHT] ?: d.heightScale,
            bottomPaddingDp = p[K.BOTTOM_PAD] ?: d.bottomPaddingDp,
            oneHanded = enumOf(p[K.ONE_HANDED], d.oneHanded),
            labelScale = p[K.LABEL_SCALE] ?: d.labelScale,
            showEmojiKey = p[K.EMOJI_KEY] ?: d.showEmojiKey,
            showMicKey = p[K.MIC_KEY] ?: d.showMicKey,
            autoCapitalize = p[K.AUTO_CAPS] ?: d.autoCapitalize,
            learnWords = p[K.LEARN] ?: d.learnWords,
            showSuggestions = p[K.SUGGEST] ?: d.showSuggestions,
            doubleSpacePeriod = p[K.DOUBLE_SPACE] ?: d.doubleSpacePeriod,
            glideTyping = p[K.GLIDE] ?: d.glideTyping,
            showGlideTrail = p[K.GLIDE_TRAIL] ?: d.showGlideTrail,
            longPressAlternates = p[K.LONG_PRESS] ?: d.longPressAlternates,
            longPressDelayMs = p[K.LONG_PRESS_MS] ?: d.longPressDelayMs,
            showKeyHints = p[K.HINTS] ?: d.showKeyHints,
            spaceCursorScrub = p[K.SPACE_SCRUB] ?: d.spaceCursorScrub,
            deleteSwipe = p[K.DELETE_SWIPE] ?: d.deleteSwipe,
            keyPreview = p[K.PREVIEW] ?: d.keyPreview,
            hapticsEnabled = p[K.HAPTICS] ?: d.hapticsEnabled,
            hapticDurationMs = p[K.HAPTIC_MS] ?: d.hapticDurationMs,
            hapticStrength = p[K.HAPTIC_STRENGTH] ?: d.hapticStrength,
            soundEnabled = p[K.SOUND] ?: d.soundEnabled,
            soundVolume = p[K.SOUND_VOLUME] ?: d.soundVolume,
            voiceLanguage = p[K.VOICE_LANG] ?: d.voiceLanguage,
            voiceTransliterate = p[K.VOICE_TRANSLIT] ?: d.voiceTransliterate,
            voicePreferOffline = p[K.VOICE_OFFLINE] ?: d.voicePreferOffline,
            appThemeMode = enumOf(p[K.APP_THEME], d.appThemeMode),
            dynamicColor = p[K.DYNAMIC] ?: d.dynamicColor
        )
    }

    private fun write(p: androidx.datastore.preferences.core.MutablePreferences, s: KeyboardSettings) {
        p[K.HEIGHT] = s.heightScale
        p[K.BOTTOM_PAD] = s.bottomPaddingDp
        p[K.ONE_HANDED] = s.oneHanded.name
        p[K.LABEL_SCALE] = s.labelScale
        p[K.EMOJI_KEY] = s.showEmojiKey
        p[K.MIC_KEY] = s.showMicKey
        p[K.AUTO_CAPS] = s.autoCapitalize
        p[K.LEARN] = s.learnWords
        p[K.SUGGEST] = s.showSuggestions
        p[K.DOUBLE_SPACE] = s.doubleSpacePeriod
        p[K.GLIDE] = s.glideTyping
        p[K.GLIDE_TRAIL] = s.showGlideTrail
        p[K.LONG_PRESS] = s.longPressAlternates
        p[K.LONG_PRESS_MS] = s.longPressDelayMs
        p[K.HINTS] = s.showKeyHints
        p[K.SPACE_SCRUB] = s.spaceCursorScrub
        p[K.DELETE_SWIPE] = s.deleteSwipe
        p[K.PREVIEW] = s.keyPreview
        p[K.HAPTICS] = s.hapticsEnabled
        p[K.HAPTIC_MS] = s.hapticDurationMs
        p[K.HAPTIC_STRENGTH] = s.hapticStrength
        p[K.SOUND] = s.soundEnabled
        p[K.SOUND_VOLUME] = s.soundVolume
        p[K.VOICE_LANG] = s.voiceLanguage
        p[K.VOICE_TRANSLIT] = s.voiceTransliterate
        p[K.VOICE_OFFLINE] = s.voicePreferOffline
        p[K.APP_THEME] = s.appThemeMode.name
        p[K.DYNAMIC] = s.dynamicColor
    }

    val flow: Flow<KeyboardSettings> = context.settingsDataStore.data.map { read(it) }

    val recentEmoji: Flow<List<String>> = context.settingsDataStore.data.map { p ->
        (p[K.RECENT_EMOJI] ?: "").split(' ').filter { it.isNotEmpty() }
    }

    suspend fun update(transform: (KeyboardSettings) -> KeyboardSettings) {
        context.settingsDataStore.edit { p -> write(p, transform(read(p))) }
    }

    suspend fun pushRecentEmoji(emoji: String) {
        context.settingsDataStore.edit { p ->
            val current = (p[K.RECENT_EMOJI] ?: "").split(' ').filter { it.isNotEmpty() }
            p[K.RECENT_EMOJI] = (listOf(emoji) + current.filter { it != emoji }).take(32).joinToString(" ")
        }
    }
}
