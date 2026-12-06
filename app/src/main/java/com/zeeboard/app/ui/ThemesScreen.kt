@file:OptIn(ExperimentalMaterial3Api::class)

package com.zeeboard.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.zeeboard.app.theme.colorToHex
import com.zeeboard.app.theme.parseHexColorOrNull
import com.zeeboard.app.theme.rememberResolvedTheme
import com.zeeboard.app.theme.withDerivedRoles

@Composable
fun ThemesScreen(
    currentTheme: KeyboardThemeConfig,
    cornerRadiusDp: Float,
    onShowNumberRow: (Boolean) -> Unit,
    onApplyCustom: (KeyboardThemeConfig) -> Unit,
    onResetTonal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val resolved = rememberResolvedTheme(currentTheme)
    var bgHex by remember { mutableStateOf(colorToHex(resolved.backgroundColor)) }
    var keyHex by remember { mutableStateOf(colorToHex(resolved.keyFillColor)) }
    var textHex by remember { mutableStateOf(colorToHex(resolved.keyTextColor)) }
    var accentHex by remember { mutableStateOf(colorToHex(resolved.accentColor)) }
    var borders by remember { mutableStateOf(resolved.showKeyBorders) }

    // Re-seed the editor whenever the active theme changes (apply / reset).
    LaunchedEffect(
        currentTheme.useCustomColors, resolved.backgroundColor, resolved.keyFillColor,
        resolved.keyTextColor, resolved.accentColor, resolved.showKeyBorders
    ) {
        bgHex = colorToHex(resolved.backgroundColor)
        keyHex = colorToHex(resolved.keyFillColor)
        textHex = colorToHex(resolved.keyTextColor)
        accentHex = colorToHex(resolved.accentColor)
        borders = resolved.showKeyBorders
    }

    val bg = parseHexColorOrNull(bgHex)
    val key = parseHexColorOrNull(keyHex)
    val text = parseHexColorOrNull(textHex)
    val accent = parseHexColorOrNull(accentHex)
    val allValid = bg != null && key != null && text != null && accent != null

    val studio = KeyboardThemeConfig(
        useCustomColors = true,
        backgroundColor = bg ?: resolved.backgroundColor,
        keyFillColor = key ?: resolved.keyFillColor,
        keyTextColor = text ?: resolved.keyTextColor,
        accentColor = accent ?: resolved.accentColor,
        showKeyBorders = borders,
        showNumberRow = currentTheme.showNumberRow
    ).withDerivedRoles()

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            KeyboardPreview(config = studio, cornerDp = cornerRadiusDp)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { SectionHeader("Built-in theme") }
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (!currentTheme.useCustomColors) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Material Tonal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Flat tonal surfaces with no shadows. Uses your wallpaper colors on Android 12+ and a clean fallback palette on older versions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (currentTheme.useCustomColors) {
                            Spacer(Modifier.width(12.dp))
                            OutlinedButton(onClick = onResetTonal) { Text("Use") }
                        } else {
                            SmallTag("Active")
                        }
                    }
                }
            }

            item { SectionHeader("Layout", modifier = Modifier.padding(top = 8.dp)) }
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dedicated number row", style = MaterialTheme.typography.bodyLarge)
                            Text("Show 1–0 above the letters", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = currentTheme.showNumberRow, onCheckedChange = onShowNumberRow)
                    }
                }
            }

            item {
                Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SectionHeader("Custom colors (optional)", modifier = Modifier.weight(1f))
                    if (currentTheme.useCustomColors) SmallTag("Active")
                }
            }
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ColorField("Keyboard background", bgHex, bg) { bgHex = it }
                        ColorField("Letter keys", keyHex, key) { keyHex = it }
                        ColorField("Key text", textHex, text) { textHex = it }
                        ColorField("Accent (action key)", accentHex, accent) { accentHex = it }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Key borders", modifier = Modifier.weight(1f))
                            Switch(checked = borders, onCheckedChange = { borders = it })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = onResetTonal, modifier = Modifier.weight(1f)) { Text("Reset to tonal") }
                            Button(enabled = allValid, onClick = { onApplyCustom(studio) }, modifier = Modifier.weight(1f)) { Text("Apply") }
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

/** Miniature, accurate preview of the keyboard (tonal roles, row-2 inset, stadium action key). */
@Composable
fun KeyboardPreview(config: KeyboardThemeConfig, cornerDp: Float = 10f) {
    val shape = RoundedCornerShape(cornerDp.dp)
    val gap = 4.dp

    @Composable
    fun PreviewKey(label: String, modifier: Modifier, fill: Color, textColor: Color) {
        Box(
            modifier = modifier
                .height(30.dp)
                .clip(shape)
                .background(fill)
                .then(
                    if (config.showKeyBorders) Modifier.border(1.dp, textColor.copy(alpha = 0.14f), shape) else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(label, color = textColor, fontSize = 13.sp)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(config.backgroundColor)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(gap)
    ) {
        if (config.showNumberRow) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                "1234567890".forEach { PreviewKey(it.toString(), Modifier.weight(1f), config.keyFillColor, config.keyTextColor) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            "qwertyuiop".forEach { PreviewKey(it.toString(), Modifier.weight(1f), config.keyFillColor, config.keyTextColor) }
        }
        Row(modifier = Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
            "asdfghjkl".forEach { PreviewKey(it.toString(), Modifier.weight(1f), config.keyFillColor, config.keyTextColor) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            PreviewKey("⇧", Modifier.weight(1.5f), config.specialKeyFillColor, config.specialTextColor)
            "zxcvbnm".forEach { PreviewKey(it.toString(), Modifier.weight(1f), config.keyFillColor, config.keyTextColor) }
            PreviewKey("⌫", Modifier.weight(1.5f), config.specialKeyFillColor, config.specialTextColor)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            PreviewKey("?123", Modifier.weight(1.5f), config.specialKeyFillColor, config.specialTextColor)
            PreviewKey(",", Modifier.weight(1f), config.specialKeyFillColor, config.specialTextColor)
            PreviewKey("☺", Modifier.weight(1f), config.specialKeyFillColor, config.specialTextColor)
            PreviewKey("Zeeboard", Modifier.weight(4f), config.keyFillColor, config.keyTextColor.copy(alpha = 0.6f))
            PreviewKey(".", Modifier.weight(1f), config.specialKeyFillColor, config.specialTextColor)
            Box(
                modifier = Modifier
                    .weight(1.5f)
                    .height(30.dp)
                    .clip(CircleShape)
                    .background(config.accentColor),
                contentAlignment = Alignment.Center
            ) { Text("↵", color = config.onAccentColor, fontSize = 14.sp) }
        }
    }
}
