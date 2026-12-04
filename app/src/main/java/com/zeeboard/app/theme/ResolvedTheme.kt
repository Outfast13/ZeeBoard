package com.zeeboard.app.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/** Replaces the MATERIAL_YOU placeholder colors with the device's wallpaper palette (Android 12+). */
@Composable
fun rememberResolvedTheme(config: KeyboardThemeConfig): KeyboardThemeConfig {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    if (config.preset != ThemePreset.MATERIAL_YOU || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return config
    val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    return config.copy(
        backgroundColor = scheme.surfaceContainerLow,
        keyFillColor = scheme.surfaceContainerHighest,
        specialKeyFillColor = scheme.surfaceContainerHigh,
        keyTextColor = scheme.onSurface,
        accentColor = scheme.primary
    )
}
