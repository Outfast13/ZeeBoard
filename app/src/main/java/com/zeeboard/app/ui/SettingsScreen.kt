@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.zeeboard.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeeboard.app.ZeeboardApp
import com.zeeboard.app.gif.GifThumbnail
import com.zeeboard.app.settings.AppThemeMode
import com.zeeboard.app.settings.KeyboardSettings
import com.zeeboard.app.settings.OneHandedMode
import com.zeeboard.app.settings.VOICE_LANGUAGES
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SettingsScreen(
    app: ZeeboardApp,
    settings: KeyboardSettings,
    showNumberRow: Boolean,
    onShowNumberRow: (Boolean) -> Unit,
    host: UndoHost,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = app.settingsStore
    fun update(transform: (KeyboardSettings) -> KeyboardSettings) {
        scope.launch { store.update(transform) }
    }

    val learnedCount by app.learnedWords.size.collectAsStateWithLifecycle()
    var testText by remember { mutableStateOf("") }
    var gifs by remember { mutableStateOf<List<File>>(emptyList()) }
    var micGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        gifs = withContext(Dispatchers.IO) { app.gifStore.list() }
    }

    val importGifs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    val count = uris.count { app.gifStore.import(it) }
                    gifs = app.gifStore.list()
                    count
                }
                host.announce("Imported $imported GIF(s)")
            }
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micGranted = granted
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item {
            OutlinedTextField(
                value = testText,
                onValueChange = { testText = it },
                label = { Text("Try your keyboard here") },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
        }

        item { SectionHeader("Layout & size") }
        item {
            SliderPref(
                title = "Keyboard height",
                format = { "${(it * 100).toInt()}%" },
                value = settings.heightScale, range = 0.75f..1.4f, steps = 12
            ) { v -> update { it.copy(heightScale = v) } }
        }
        item {
            SliderPref(
                title = "Bottom padding",
                format = { "${it.toInt()} dp" },
                value = settings.bottomPaddingDp.toFloat(), range = 0f..48f, steps = 11
            ) { v -> update { it.copy(bottomPaddingDp = v.toInt()) } }
        }
        item {
            SliderPref(
                title = "Key text size",
                format = { "${(it * 100).toInt()}%" },
                value = settings.labelScale, range = 0.8f..1.4f, steps = 5
            ) { v -> update { it.copy(labelScale = v) } }
        }
        item {
            ChoicePref(
                title = "One-handed mode",
                options = OneHandedMode.entries.map { it.label },
                selected = settings.oneHanded.ordinal
            ) { i -> update { it.copy(oneHanded = OneHandedMode.entries[i]) } }
        }
        item { SwitchPref("Number row", "Show 1–0 above the letters", showNumberRow, onShowNumberRow) }
        item {
            SwitchPref("Emoji key", "Emoji and GIF panel next to the space bar", settings.showEmojiKey) { v ->
                update { it.copy(showEmojiKey = v) }
            }
        }
        item {
            SwitchPref("Voice typing button", "Microphone in the keyboard toolbar", settings.showMicKey) { v ->
                update { it.copy(showMicKey = v) }
            }
        }

        item { SectionHeader("Typing", Modifier.padding(top = 8.dp)) }
        item {
            SwitchPref("Glide typing", "Slide your finger across letters to type a word", settings.glideTyping) { v ->
                update { it.copy(glideTyping = v) }
            }
        }
        item {
            SwitchPref("Show glide trail", "Draw the swipe path while gliding", settings.showGlideTrail) { v ->
                update { it.copy(showGlideTrail = v) }
            }
        }
        item {
            SwitchPref("Learn my words", "Remember words you type or glide so glide typing and suggestions improve", settings.learnWords) { v ->
                update { it.copy(learnWords = v) }
            }
        }
        item {
            SwitchPref("Suggestion strip", "Show word completions above the keys while typing", settings.showSuggestions) { v ->
                update { it.copy(showSuggestions = v) }
            }
        }
        item {
            PrefCard {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Personal dictionary", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "$learnedCount learned word(s), stored only on this device",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        enabled = learnedCount > 0,
                        onClick = {
                            scope.launch {
                                val previous = withContext(Dispatchers.IO) { app.learnedWords.clear() }
                                host.announce("Personal dictionary cleared") {
                                    withContext(Dispatchers.IO) { app.learnedWords.restore(previous) }
                                }
                            }
                        }
                    ) { Text("Clear") }
                }
            }
        }
        item {
            SwitchPref("Auto-capitalization", "Capitalize the first word of each sentence", settings.autoCapitalize) { v ->
                update { it.copy(autoCapitalize = v) }
            }
        }
        item {
            SwitchPref("Double-space period", "Two quick spaces insert “. ”", settings.doubleSpacePeriod) { v ->
                update { it.copy(doubleSpacePeriod = v) }
            }
        }
        item {
            SwitchPref("Long-press for symbols", "Hold a key to type its small hint character", settings.longPressAlternates) { v ->
                update { it.copy(longPressAlternates = v) }
            }
        }
        item {
            SliderPref(
                title = "Long-press delay",
                format = { "${it.toInt()} ms" },
                value = settings.longPressDelayMs.toFloat(), range = 150f..600f, steps = 8
            ) { v -> update { it.copy(longPressDelayMs = v.toInt()) } }
        }
        item {
            SwitchPref("Key hints", "Show the small alternate character on keys", settings.showKeyHints) { v ->
                update { it.copy(showKeyHints = v) }
            }
        }
        item {
            SwitchPref("Space bar cursor control", "Drag on the space bar to move the cursor", settings.spaceCursorScrub) { v ->
                update { it.copy(spaceCursorScrub = v) }
            }
        }
        item {
            SwitchPref("Swipe to delete words", "Swipe left on backspace", settings.deleteSwipe) { v ->
                update { it.copy(deleteSwipe = v) }
            }
        }

        item { SectionHeader("Key feedback", Modifier.padding(top = 8.dp)) }
        item {
            SwitchPref("Popup on keypress", "Show the enlarged letter above the key you press", settings.keyPreview) { v ->
                update { it.copy(keyPreview = v) }
            }
        }
        item {
            SwitchPref("Haptic feedback", "Vibrate on keypress", settings.hapticsEnabled) { v ->
                update { it.copy(hapticsEnabled = v) }
            }
        }
        item {
            SliderPref(
                title = "Vibration length",
                format = { "${it.toInt()} ms" },
                value = settings.hapticDurationMs.toFloat(), range = 5f..50f, steps = 8
            ) { v -> update { it.copy(hapticDurationMs = v.toInt()) } }
        }
        item {
            SliderPref(
                title = "Vibration strength",
                format = { "${(it * 100 / 255).toInt()}%" },
                value = settings.hapticStrength.toFloat(), range = 20f..255f, steps = 0
            ) { v -> update { it.copy(hapticStrength = v.toInt()) } }
        }
        item {
            SwitchPref("Sound on keypress", "Play a click sound", settings.soundEnabled) { v ->
                update { it.copy(soundEnabled = v) }
            }
        }
        item {
            SliderPref(
                title = "Sound volume",
                format = { "${(it * 100).toInt()}%" },
                value = settings.soundVolume, range = 0.1f..1f, steps = 8
            ) { v -> update { it.copy(soundVolume = v) } }
        }

        item { SectionHeader("Voice typing", Modifier.padding(top = 8.dp)) }
        item {
            PrefCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Language", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.size(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        VOICE_LANGUAGES.forEach { lang ->
                            FilterChip(
                                selected = settings.voiceLanguage == lang.tag,
                                onClick = { update { it.copy(voiceLanguage = lang.tag) } },
                                label = { Text(lang.label) }
                            )
                        }
                    }
                }
            }
        }
        item {
            SwitchPref(
                "Transliterate to Roman letters",
                "Turns Urdu, Hindi, Arabic, Pashto, Cyrillic… speech into Latin letters (on-device)",
                settings.voiceTransliterate
            ) { v -> update { it.copy(voiceTransliterate = v) } }
        }
        item {
            SwitchPref(
                "Prefer offline recognition",
                "Uses downloaded speech packs when available",
                settings.voicePreferOffline
            ) { v -> update { it.copy(voicePreferOffline = v) } }
        }
        item {
            PrefCard {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Microphone permission", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (micGranted) "Allowed" else "Needed for voice typing. Zeeboard has no internet permission.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!micGranted) {
                        FilledTonalButton(onClick = { micPermission.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Allow") }
                    }
                }
            }
        }

        item { SectionHeader("GIF library", Modifier.padding(top = 8.dp)) }
        item {
            PrefCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Zeeboard is fully offline, so GIFs come from files on your device. Import some, then send them from the keyboard's emoji panel (GIF tab).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.size(12.dp))
                    Button(onClick = { importGifs.launch(arrayOf("image/gif")) }) { Text("Import GIFs") }
                    if (gifs.isNotEmpty()) {
                        Spacer(Modifier.size(12.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(gifs, key = { it.path }) { file ->
                                Box {
                                    GifThumbnail(
                                        file = file,
                                        modifier = Modifier
                                            .size(84.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    )
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    app.gifStore.delete(file)
                                                    gifs = app.gifStore.list()
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(28.dp)
                                            .padding(2.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f))
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Remove GIF",
                                            tint = androidx.compose.ui.graphics.Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { SectionHeader("App appearance", Modifier.padding(top = 8.dp)) }
        item {
            ChoicePref(
                title = "App theme",
                options = AppThemeMode.entries.map { it.label },
                selected = settings.appThemeMode.ordinal
            ) { i -> update { it.copy(appThemeMode = AppThemeMode.entries[i]) } }
        }
        item {
            SwitchPref("Dynamic color", "Use your wallpaper colors (Android 12+)", settings.dynamicColor) { v ->
                update { it.copy(dynamicColor = v) }
            }
        }

        item { SectionHeader("Privacy", Modifier.padding(top = 8.dp)) }
        item {
            PrefCard {
                Text(
                    "Zeeboard declares no INTERNET permission. Typing history, the deleted-text vault, clipboard and GIFs never leave this device. Password fields are never logged.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun PrefCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) { content() }
}

@Composable
private fun SwitchPref(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    PrefCard {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}

/** Slider that only writes to DataStore when the drag ends, so dragging never floods the disk. */
@Composable
private fun SliderPref(
    title: String,
    format: (Float) -> String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onCommit: (Float) -> Unit
) {
    var dragging by remember { mutableStateOf(false) }
    var temp by remember { mutableFloatStateOf(value) }
    val shown = if (dragging) temp else value
    PrefCard {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    text = format(shown),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = shown,
                onValueChange = {
                    dragging = true
                    temp = it
                },
                onValueChangeFinished = {
                    onCommit(temp)
                    dragging = false
                },
                valueRange = range,
                steps = steps
            )
        }
    }
}

@Composable
private fun ChoicePref(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    PrefCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.size(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                options.forEachIndexed { i, label ->
                    FilterChip(selected = selected == i, onClick = { onSelect(i) }, label = { Text(label) })
                }
            }
        }
    }
}
