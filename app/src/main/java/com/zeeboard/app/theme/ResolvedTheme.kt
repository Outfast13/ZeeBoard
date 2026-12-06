package com.zeeboard.app.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.zeeboard.app.ui.theme.fallbackColorScheme

/**
 * Material Tonal: flat tonal surfaces, no shadows.
 *  canvas = surfaceContainerLow, letter keys = surfaceContainerHighest,
 *  modifier keys = secondaryContainer, action key = primary.
 */
@Composable
fun rememberResolvedTheme(config: KeyboardThemeConfig): KeyboardThemeConfig {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    if (config.useCustomColors) return config.withDerivedRoles()
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        else -> fallbackColorScheme(dark)
    }
    return config.copy(
        backgroundColor = scheme.surfaceContainerLow,
        keyFillColor = scheme.surfaceContainerHighest,
        keyTextColor = scheme.onSurface,
        specialKeyFillColor = scheme.secondaryContainer,
        specialTextColor = scheme.onSecondaryContainer,
        accentColor = scheme.primary,
        onAccentColor = scheme.onPrimary
    )
}
