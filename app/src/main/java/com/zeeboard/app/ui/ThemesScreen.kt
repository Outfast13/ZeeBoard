@file:OptIn(ExperimentalMaterial3Api::class)

package com.zeeboard.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeeboard.app.theme.KeyboardThemeConfig
import com.zeeboard.app.theme.ThemePreset
import com.zeeboard.app.theme.colorToHex
import com.zeeboard.app.theme.deriveSpecialKeyColor
import com.zeeboard.app.theme.parseHexColorOrNull
import com.zeeboard.app.theme.presetToConfig
import com.zeeboard.app.theme.rememberResolvedTheme

private val AccentSwatches = listOf(
    0xFF8AB4F8, 0xFF1A73E8, 0xFF64B5F6, 0xFF7AA2F7, 0xFF81C995,
    0xFFF28B82, 0xFFFDD663, 0xFFD7AEFB, 0xFFFF8A65, 0xFF4DD0E1
)

@Composable
fun ThemesScreen(
    currentTheme: KeyboardThemeConfig,
    onPreset: (ThemePreset) -> Unit,
    onShowNumberRow: (Boolean) -> Unit,
    onApplyCustom: (KeyboardThemeConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val resolved = rememberResolvedTheme(currentTheme)
    var bgHex by remember { mutableStateOf(colorToHex(resolved.backgroundColor)) }
    var keyHex by remember { mutableStateOf(colorToHex(resolved.keyFillColor)) }
    var textHex by remember { mutableStateOf(colorToHex(resolved.keyTextColor)) }
    var accentHex by remember { mutableStateOf(colorToHex(resolved.accentColor)) }
    var radius by remember { mutableFloatStateOf(resolved.keyCornerRadiusDp) }
    var borders by remember { mutableStateOf(resolved.showKeyBorders) }

    // Selecting a preset (or saving) re-seeds the studio so it always starts from what is active.
    LaunchedEffect(
        currentTheme.preset, resolved.backgroundColor, resolved.keyFillColor,
        resolved.keyTextColor, resolved.accentColor, resolved.keyCornerRadiusDp,
        resolved.showKeyBorders
    ) {
        bgHex = colorToHex(resolved.backgroundColor)
        keyHex = colorToHex(resolved.keyFillColor)
        textHex = colorToHex(resolved.keyTextColor)
        accentHex = colorToHex(resolved.accentColor)
        radius = resolved.keyCornerRadiusDp
        borders = resolved.showKeyBorders
    }

    val bg = parseHexColorOrNull(bgHex)
    val key = parseHexColorOrNull(keyHex)
    val text = parseHexColorOrNull(textHex)
    val accent = parseHexColorOrNull(accentHex)
    val allValid = bg != null && key != null && text != null && accent != null

    val studioConfig = KeyboardThemeConfig(
        preset = ThemePreset.CUSTOM,
        backgroundColor = bg ?: resolved.backgroundColor,
        keyFillColor = key ?: resolved.keyFillColor,
        specialKeyFillColor = deriveSpecialKeyColor(key ?: resolved.keyFillColor, bg ?: resolved.backgroundColor),
        keyTextColor = text ?: resolved.keyTextColor,
        accentColor = accent ?: resolved.accentColor,
        keyCornerRadiusDp = radius,
        showKeyBorders = borders,
        showNumberRow = currentTheme.showNumberRow
    )

    Column(modifier = modifier.fillMaxSize()) {
        // Live preview stays pinned while the studio scrolls underneath.
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            KeyboardPreview(config = studioConfig)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { SectionHeader("Presets") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(ThemePreset.entries.filter { it != ThemePreset.CUSTOM }) { preset ->
                        PresetCard(
                            preset = preset,
                            config = presetToConfig(preset, currentTheme),
                            selected = currentTheme.preset == preset,
                            onClick = { onPreset(preset) }
                        )
                    }
                }
            }

            item { SectionHeader("Layout", modifier = Modifier.padding(top = 8.dp)) }
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dedicated number row", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Show 1–0 above the letters",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = currentTheme.showNumberRow, onCheckedChange = onShowNumberRow)
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader("Custom theme studio", modifier = Modifier.weight(1f))
                    if (currentTheme.preset == ThemePreset.CUSTOM) {
                        SmallTag("Active")
                    }
                }
            }
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ColorField("Background", bgHex, bg) { bgHex = it }
                        ColorField("Key fill", keyHex, key) { keyHex = it }
                        ColorField("Key text", textHex, text) { textHex = it }
                        ColorField("Accent", accentHex, accent) { accentHex = it }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AccentSwatches) { argb ->
                                val swatch = Color(argb)
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .border(
                                            width = if (accent == swatch) 3.dp else 1.dp,
                                            color = if (accent == swatch) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                            shape = CircleShape
                                        )
                                        .clickable { accentHex = colorToHex(swatch) }
                                )
                            }
                        }

                        Text(
                            text = "Key corner radius: ${radius.toInt()} dp",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        Slider(value = radius, onValueChange = { radius = it }, valueRange = 2f..20f)

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Keycap borders", modifier = Modifier.weight(1f))
                            Switch(checked = borders, onCheckedChange = { borders = it })
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(
                                onClick = {
                                    bgHex = colorToHex(resolved.backgroundColor)
                                    keyHex = colorToHex(resolved.keyFillColor)
                                    textHex = colorToHex(resolved.keyTextColor)
                                    accentHex = colorToHex(resolved.accentColor)
                                    radius = resolved.keyCornerRadiusDp
                                    borders = resolved.showKeyBorders
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Revert")
                            }
                            Button(
                                enabled = allValid,
                                onClick = { onApplyCustom(studioConfig) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Apply") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorField(label: String, value: String, parsed: Color?, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = parsed == null,
        supportingText = { if (parsed == null) Text("Use #RRGGBB or #AARRGGBB") },
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(parsed ?: Color.Transparent)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            )
        },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun PresetCard(preset: ThemePreset, config: KeyboardThemeConfig, selected: Boolean, onClick: () -> Unit) {
    val shown = rememberResolvedTheme(config)
    Column(
        modifier = Modifier
            .width(148.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainerLow
            )
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Box {
            KeyboardPreview(config = shown.copy(showNumberRow = false), compact = true)
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = "Active",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = preset.displayName,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** A miniature, theme-accurate keyboard used for the live preview and the preset cards. */
@Composable
fun KeyboardPreview(config: KeyboardThemeConfig, compact: Boolean = false) {
    val keyHeight = if (compact) 14.dp else 32.dp
    val gap = if (compact) 3.dp else 5.dp
    val shape = RoundedCornerShape((if (compact) config.keyCornerRadiusDp / 2.5f else config.keyCornerRadiusDp).dp)

    @Composable
    fun PreviewKey(label: String, modifier: Modifier, fill: Color, special: Boolean = false) {
        Box(
            modifier = modifier
                .height(keyHeight)
                .clip(shape)
                .background(fill)
                .then(
                    if (config.showKeyBorders) Modifier.border(1.dp, config.keyTextColor.copy(alpha = 0.14f), shape)
                    else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            if (!compact) {
                Text(
                    text = label,
                    color = if (special) config.keyTextColor.copy(alpha = 0.7f) else config.keyTextColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (compact) 10.dp else 18.dp))
            .background(config.backgroundColor)
            .padding(if (compact) 6.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(gap)
    ) {
        if (config.showNumberRow) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                "1234567890".forEach { PreviewKey(it.toString(), Modifier.weight(1f), config.keyFillColor) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            "QWERTYUIOP".forEach { PreviewKey(it.toString(), Modifier.weight(1f), config.keyFillColor) }
        }
        Row(
            modifier = Modifier.padding(horizontal = if (compact) 6.dp else 12.dp),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            "ASDFGHJKL".forEach { PreviewKey(it.toString(), Modifier.weight(1f), config.keyFillColor) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            PreviewKey("⇧", Modifier.weight(1.3f), config.specialKeyFillColor, special = true)
            "ZXCVBNM".forEach { PreviewKey(it.toString(), Modifier.weight(1f), config.keyFillColor) }
            PreviewKey("⌫", Modifier.weight(1.3f), config.specialKeyFillColor, special = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            PreviewKey("?123", Modifier.weight(1.4f), config.specialKeyFillColor, special = true)
            PreviewKey(",", Modifier.weight(1f), config.specialKeyFillColor, special = true)
            PreviewKey("Zeeboard", Modifier.weight(4.4f), config.keyFillColor, special = true)
            PreviewKey(".", Modifier.weight(1f), config.specialKeyFillColor, special = true)
            PreviewKey("", Modifier.weight(1.5f), config.accentColor)
        }
    }
}
