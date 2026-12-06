@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.zeeboard.app.ui

import android.Manifest
import android.content.Intent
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeeboard.app.ZeeboardApp
import com.zeeboard.app.gif.GifThumbnail
import com.zeeboard.app.settings.AppThemeMode
import com.zeeboard.app.settings.DEFAULT_TOOLBAR
import com.zeeboard.app.settings.KeyboardSettings
import com.zeeboard.app.settings.OneHandedMode
import com.zeeboard.app.settings.VOICE_LANGUAGES
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One searchable row of the settings hub. */
private class Pref(val section: String, val title: String, val keywords: String = "", val content: @Composable () -> Unit)

private val TOOLBAR_LABELS = mapOf(
    "HISTORY" to "Typing history", "DELETED" to "Deleted vault", "CLIPBOARD" to "Clipboard",
    "TEXT_EDIT" to "Text editing", "MIC" to "Voice typing", "INCOGNITO" to "Pause / incognito", "SETTINGS" to "Settings shortcut"
)
private val TEXT_EDIT_LABELS = listOf(
    "SELECT_ALL" to "Select all", "COPY" to "Copy", "CUT" to "Cut", "PASTE" to "Paste",
    "CLEAR_ALL" to "Clear all", "HOME" to "Home", "END" to "End", "WORD_L" to "Word left", "WORD_R" to "Word right"
)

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
    var query by remember { mutableStateOf("") }
    var testText by remember { mutableStateOf("") }
    var gifs by remember { mutableStateOf<List<File>>(emptyList()) }
    var micGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var showDictionary by remember { mutableStateOf(false) }
    var showExcluded by remember { mutableStateOf(false) }
    var showWipe by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { gifs = withContext(Dispatchers.IO) { app.gifStore.list() } }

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
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micGranted = it }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val json = buildExport(app)
                        context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                    }.isSuccess
                }
                host.announce(if (ok) "Backup exported" else "Export failed")
            }
        }
    }

    val toolbarOrder = remember(settings.toolbarOrder) {
        val saved = settings.toolbarOrder.split(',').filter { it in TOOLBAR_LABELS }
        saved + DEFAULT_TOOLBAR.split(',').filter { it !in saved }
    }

    val prefs: List<Pref> = buildList {
        // ── Layout, geometry, one-handed ──
        val L = "Layout & ergonomics"
        add(Pref(L, "Keyboard height", "resize size scale") {
            SliderPref("Keyboard height", { "${"%.2f".format(it)}x" }, settings.heightScale, 0.75f..1.35f, 11) { v -> update { it.copy(heightScale = v) } }
        })
        add(Pref(L, "Bottom padding", "chin gesture bar") {
            SliderPref("Bottom padding", { "${it.toInt()} dp" }, settings.bottomPaddingDp.toFloat(), 0f..48f, 11) { v -> update { it.copy(bottomPaddingDp = v.toInt()) } }
        })
        add(Pref(L, "Key gap", "horizontal spacing") {
            SliderPref("Horizontal key gap", { "${it.toInt()} dp" }, settings.keyGapDp, 2f..12f, 9) { v -> update { it.copy(keyGapDp = v) } }
        })
        add(Pref(L, "Row gap", "vertical spacing") {
            SliderPref("Vertical row gap", { "${it.toInt()} dp" }, settings.rowGapDp, 2f..16f, 13) { v -> update { it.copy(rowGapDp = v) } }
        })
        add(Pref(L, "Key corner radius", "round shape") {
            SliderPref("Key corner radius", { "${it.toInt()} dp" }, settings.cornerRadiusDp, 0f..20f, 19) { v -> update { it.copy(cornerRadiusDp = v) } }
        })
        add(Pref(L, "Key text size", "font label") {
            SliderPref("Key text size", { "${(it * 100).toInt()}%" }, settings.labelScale, 0.8f..1.4f, 5) { v -> update { it.copy(labelScale = v) } }
        })
        add(Pref(L, "Number row", "digits") { SwitchPref("Number row", "Show 1–0 above the letters", showNumberRow, onShowNumberRow) })
        add(Pref(L, "Key hints", "long press alternate symbol") {
            SwitchPref("Alternate-symbol hints", "Show the small long-press character on each key", settings.showKeyHints) { v -> update { it.copy(showKeyHints = v) } }
        })
        add(Pref(L, "Emoji key", "emoji gif") {
            SwitchPref("Emoji key", "Emoji and GIF panel next to the comma", settings.showEmojiKey) { v -> update { it.copy(showEmojiKey = v) } }
        })
        add(Pref(L, "Mic key", "voice microphone") {
            SwitchPref("Voice typing button", "Show the microphone in the toolbar", settings.showMicKey) { v -> update { it.copy(showMicKey = v) } }
        })
        add(Pref(L, "One-handed mode", "left right shrink") {
            ChoicePref("One-handed mode", OneHandedMode.entries.map { it.label }, settings.oneHanded.ordinal) { i ->
                update { it.copy(oneHanded = OneHandedMode.entries[i]) }
            }
        })
        add(Pref(L, "One-handed width", "shrink size") {
            SliderPref("One-handed width", { "${(it * 100).toInt()}%" }, settings.oneHandedWidth, 0.6f..0.95f, 6) { v -> update { it.copy(oneHandedWidth = v) } }
        })

        // ── Typing, glide, prediction ──
        val T = "Typing, glide & prediction"
        add(Pref(T, "Glide typing", "swipe slide gesture") {
            SwitchPref("Glide typing", "Slide across letters to type a word", settings.glideTyping) { v -> update { it.copy(glideTyping = v) } }
        })
        add(Pref(T, "Glide trail", "ribbon visible") {
            SwitchPref("Show glide trail", "Draw a fading ribbon while you swipe", settings.showGlideTrail) { v -> update { it.copy(showGlideTrail = v) } }
        })
        add(Pref(T, "Glide sensitivity", "threshold start") {
            SliderPref("Glide sensitivity", { "${"%.1f".format(it)}x" }, settings.glideSensitivity, 0.5f..2f, 14) { v -> update { it.copy(glideSensitivity = v) } }
        })
        add(Pref(T, "Trail smoothing", "fade duration") {
            SliderPref("Trail fade time", { "${it.toInt()} ms" }, settings.trailFadeMs.toFloat(), 60f..500f, 10) { v -> update { it.copy(trailFadeMs = v.toInt()) } }
        })
        add(Pref(T, "Auto-space", "space after glide suggestion") {
            SwitchPref("Auto-space after glide & suggestions", "Adds spaces around swiped words and picked suggestions", settings.autoSpaceAfterGlide) { v -> update { it.copy(autoSpaceAfterGlide = v) } }
        })
        add(Pref(T, "Auto-capitalization", "capital sentence") {
            SwitchPref("Auto-capitalization", "Capitalize the first word of each sentence", settings.autoCapitalize) { v -> update { it.copy(autoCapitalize = v) } }
        })
        add(Pref(T, "Suggestion strip", "completions predictions") {
            SwitchPref("Suggestion strip", "Show three word candidates above the keys", settings.showSuggestions) { v -> update { it.copy(showSuggestions = v) } }
        })
        add(Pref(T, "Next-word prediction", "bigram predict") {
            SwitchPref("Next-word prediction", "Suggest the next word after you finish one", settings.nextWordPrediction) { v -> update { it.copy(nextWordPrediction = v) } }
        })
        add(Pref(T, "Learn my words", "personal dictionary learning") {
            SwitchPref("Learn my words", "Remember words you type or glide (stored only on this device)", settings.learnWords) { v -> update { it.copy(learnWords = v) } }
        })
        add(Pref(T, "Personal dictionary", "custom words add edit delete") {
            PrefCard {
                Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Personal dictionary", style = MaterialTheme.typography.bodyLarge)
                        Text("$learnedCount word(s) • add, edit or delete", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalButton(onClick = { showDictionary = true }) { Text("Manage") }
                }
            }
        })
        add(Pref(T, "Double-space period", "punctuation") {
            SwitchPref("Double-space period", "Two quick spaces insert “. ”", settings.doubleSpacePeriod) { v -> update { it.copy(doubleSpacePeriod = v) } }
        })
        add(Pref(T, "Long-press symbols", "alternate hold") {
            SwitchPref("Long-press for symbols", "Hold a key to type its hint character", settings.longPressAlternates) { v -> update { it.copy(longPressAlternates = v) } }
        })
        add(Pref(T, "Long-press delay", "hold time") {
            SliderPref("Long-press delay", { "${it.toInt()} ms" }, settings.longPressDelayMs.toFloat(), 150f..600f, 8) { v -> update { it.copy(longPressDelayMs = v.toInt()) } }
        })
        add(Pref(T, "Space bar cursor", "scrub drag") {
            SwitchPref("Space bar cursor control", "Drag on the space bar to move the cursor", settings.spaceCursorScrub) { v -> update { it.copy(spaceCursorScrub = v) } }
        })
        add(Pref(T, "Swipe to delete", "backspace word") {
            SwitchPref("Swipe to delete words", "Swipe left on backspace", settings.deleteSwipe) { v -> update { it.copy(deleteSwipe = v) } }
        })

        // ── Haptics, sound, animation ──
        val H = "Haptics, sound & animation"
        add(Pref(H, "Haptic feedback", "vibration") {
            SwitchPref("Haptic feedback", "Vibrate on keypress", settings.hapticsEnabled) { v -> update { it.copy(hapticsEnabled = v) } }
        })
        add(Pref(H, "Vibration strength", "haptic amplitude") {
            SliderPref("Vibration strength", { "${(it * 100 / 255).toInt()}%" }, settings.hapticStrength.toFloat(), 20f..255f, 0) { v -> update { it.copy(hapticStrength = v.toInt()) } }
        })
        add(Pref(H, "Vibration length", "haptic duration") {
            SliderPref("Vibration length", { "${it.toInt()} ms" }, settings.hapticDurationMs.toFloat(), 5f..50f, 8) { v -> update { it.copy(hapticDurationMs = v.toInt()) } }
        })
        add(Pref(H, "Key click sound", "audio") {
            SwitchPref("Key click sound", "Play a click on keypress", settings.soundEnabled) { v -> update { it.copy(soundEnabled = v) } }
        })
        add(Pref(H, "Sound volume", "loudness") {
            SliderPref("Click volume", { "${(it * 100).toInt()}%" }, settings.soundVolume, 0.1f..1f, 8) { v -> update { it.copy(soundVolume = v) } }
        })
        add(Pref(H, "Key preview popup", "enlarged letter bubble") {
            SwitchPref("Popup on keypress", "Show the enlarged letter above the key", settings.keyPreview) { v -> update { it.copy(keyPreview = v) } }
        })
        add(Pref(H, "Animations", "motion reduce") {
            SwitchPref("Animations", "Key morphs, popups and panel transitions", settings.motionEnabled) { v -> update { it.copy(motionEnabled = v) } }
        })
        add(Pref(H, "Animation speed", "motion fast slow") {
            SliderPref("Animation speed", { "${"%.1f".format(it)}x" }, settings.animationSpeed, 0.5f..2f, 14) { v -> update { it.copy(animationSpeed = v) } }
        })

        // ── Toolbar + text editing ──
        val B = "Toolbar & text editing"
        toolbarOrder.forEachIndexed { index, id ->
            add(Pref(B, "Toolbar ${TOOLBAR_LABELS[id]}", "toolbar icon order reorder quick actions") {
                PrefCard {
                    Row(modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(TOOLBAR_LABELS[id].orEmpty(), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        IconButton(enabled = index > 0, onClick = {
                            val list = toolbarOrder.toMutableList().also { java.util.Collections.swap(it, index, index - 1) }
                            update { it.copy(toolbarOrder = list.joinToString(",")) }
                        }) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up") }
                        IconButton(enabled = index < toolbarOrder.lastIndex, onClick = {
                            val list = toolbarOrder.toMutableList().also { java.util.Collections.swap(it, index, index + 1) }
                            update { it.copy(toolbarOrder = list.joinToString(",")) }
                        }) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down") }
                        Switch(
                            checked = id !in settings.toolbarHidden,
                            onCheckedChange = { on ->
                                update { it.copy(toolbarHidden = if (on) it.toolbarHidden - id else it.toolbarHidden + id) }
                            },
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    }
                }
            })
        }
        add(Pref(B, "Text editing chips", "quick actions select copy cut paste home end word clear") {
            PrefCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Text Editing quick chips", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.size(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TEXT_EDIT_LABELS.forEach { (id, label) ->
                            FilterChip(
                                selected = id !in settings.textEditHidden,
                                onClick = {
                                    update { it.copy(textEditHidden = if (id in it.textEditHidden) it.textEditHidden - id else it.textEditHidden + id) }
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        })
        add(Pref(B, "Word-jump step", "words select") {
            SliderPref("Word-jump step", { "${it.toInt()} word(s)" }, settings.wordJumpStep.toFloat(), 1f..5f, 3) { v -> update { it.copy(wordJumpStep = v.toInt()) } }
        })
        add(Pref(B, "Delete repeat speed", "hold backspace") {
            SliderPref("Delete repeat interval", { "${it.toInt()} ms" }, settings.deleteRepeatMs.toFloat(), 20f..200f, 17) { v -> update { it.copy(deleteRepeatMs = v.toInt()) } }
        })
        add(Pref(B, "Clear-all confirmation", "delete all wipe field") {
            SwitchPref("Confirm Clear All", "Tap twice to clear the whole text field", settings.clearAllConfirm) { v -> update { it.copy(clearAllConfirm = v) } }
        })

        // ── Voice ──
        val V = "Voice typing"
        add(Pref(V, "Voice language", "speech recognition language") {
            PrefCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Language", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.size(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
        })
        add(Pref(V, "Transliteration", "roman latin script urdu hindi") {
            SwitchPref("Transliterate to Roman letters", "Converts spoken Urdu, Hindi, Arabic, Pashto… to Latin letters on-device", settings.voiceTransliterate) { v -> update { it.copy(voiceTransliterate = v) } }
        })
        add(Pref(V, "Offline recognition", "prefer language pack") {
            SwitchPref("Prefer offline recognition", "Use downloaded speech packs when available", settings.voicePreferOffline) { v -> update { it.copy(voicePreferOffline = v) } }
        })
        add(Pref(V, "Microphone permission", "mic allow") {
            PrefCard {
                Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Microphone permission", style = MaterialTheme.typography.bodyLarge)
                        Text(if (micGranted) "Allowed" else "Needed for voice typing", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!micGranted) FilledTonalButton(onClick = { micPermission.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Allow") }
                }
            }
        })

        // ── Privacy, logging, clipboard, vault ──
        val P = "Privacy, logging & vault"
        add(Pref(P, "Master logging", "typing history record") {
            SwitchPref("Log typing history", "Master switch for typing history and the clipboard log", settings.loggingEnabled) { v -> update { it.copy(loggingEnabled = v) } }
        })
        add(Pref(P, "Auto-pause in sensitive fields", "password secure") {
            SwitchPref("Pause in password fields", "Keep logging off in password and other sensitive inputs", settings.autoPauseSensitive) { v -> update { it.copy(autoPauseSensitive = v) } }
        })
        add(Pref(P, "Excluded apps", "per-app incognito exclusion package") {
            PrefCard {
                Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Excluded apps", style = MaterialTheme.typography.bodyLarge)
                        Text("${settings.excludedApps.size} app(s) never logged", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalButton(onClick = { showExcluded = true }) { Text("Choose") }
                }
            }
        })
        add(Pref(P, "History retention", "auto prune delete old days") {
            SliderPref("Keep typing history", { if (it < 1f) "Forever" else "${it.toInt()} days" }, settings.historyRetentionDays.toFloat(), 0f..90f, 17) { v -> update { it.copy(historyRetentionDays = v.toInt()) } }
        })
        add(Pref(P, "Deleted vault capture", "recover erased text") {
            SwitchPref("Capture deleted text", "Save large deletions (10+ characters) to the vault", settings.vaultCapture) { v -> update { it.copy(vaultCapture = v) } }
        })
        add(Pref(P, "Vault limit", "retention maximum items") {
            SliderPref("Vault size limit", { "${it.toInt()} items" }, settings.vaultMaxItems.toFloat(), 20f..1000f, 48) { v -> update { it.copy(vaultMaxItems = v.toInt()) } }
        })
        add(Pref(P, "Clipboard size", "history maximum items") {
            SliderPref("Clipboard history size", { "${it.toInt()} clips" }, settings.clipboardMaxItems.toFloat(), 10f..500f, 48) { v -> update { it.copy(clipboardMaxItems = v.toInt()) } }
        })
        add(Pref(P, "Clipboard retention", "hours expire") {
            SliderPref("Recent clips expire after", { "${it.toInt()} h" }, settings.clipboardRetentionHours.toFloat(), 1f..168f, 0) { v -> update { it.copy(clipboardRetentionHours = v.toInt()) } }
        })
        add(Pref(P, "Preview length", "large text truncate") {
            SliderPref("Preview length in lists", { "${it.toInt()} chars" }, settings.clipPreviewChars.toFloat(), 100f..2000f, 18) { v -> update { it.copy(clipPreviewChars = v.toInt()) } }
        })
        add(Pref(P, "Max stored clip size", "large copy paste limit") {
            SliderPref("Largest clip stored", { "${(it / 1000).toInt()}k chars" }, settings.maxClipChars.toFloat(), 10_000f..500_000f, 48) { v -> update { it.copy(maxClipChars = v.toInt()) } }
        })
        add(Pref(P, "Export backup", "export json save data") {
            PrefCard {
                Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Export / backup", style = MaterialTheme.typography.bodyLarge)
                        Text("Saves history, vault, clipboard and dictionary as a JSON file", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalButton(onClick = { exportLauncher.launch("zeeboard-backup.json") }) { Text("Export") }
                }
            }
        })
        add(Pref(P, "Wipe all data", "delete everything erase") {
            PrefCard {
                Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Wipe all data", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
                        Text("Deletes history, vault, clipboard and learned words", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = { showWipe = true }) { Text("Wipe") }
                }
            }
        })

        // ── GIFs + appearance ──
        val G = "GIF library"
        add(Pref(G, "GIF library", "import gif emoji panel") {
            PrefCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Zeeboard is fully offline, so GIFs come from files on your device. Import some, then send them from the emoji panel's GIF tab.",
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
                                        modifier = Modifier.size(84.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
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
                                        modifier = Modifier.align(Alignment.TopEnd).size(28.dp).padding(2.dp).clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f))
                                    ) { Icon(Icons.Filled.Close, contentDescription = "Remove GIF", tint = Color.White, modifier = Modifier.size(14.dp)) }
                                }
                            }
                        }
                    }
                }
            }
        })
        val A = "App appearance"
        add(Pref(A, "App theme", "dark light amoled") {
            ChoicePref("App theme", AppThemeMode.entries.map { it.label }, settings.appThemeMode.ordinal) { i -> update { it.copy(appThemeMode = AppThemeMode.entries[i]) } }
        })
        add(Pref(A, "Dynamic color", "wallpaper monet") {
            SwitchPref("Dynamic color", "Use your wallpaper colors (Android 12+)", settings.dynamicColor) { v -> update { it.copy(dynamicColor = v) } }
        })
        add(Pref("About", "Privacy", "offline internet permission") {
            PrefCard {
                Text(
                    "Zeeboard declares no INTERNET permission. Typing history, the deleted-text vault, clipboard, GIFs and your dictionary never leave this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        })
    }

    val q = query.trim().lowercase()
    val visible = if (q.isEmpty()) prefs else prefs.filter {
        it.title.lowercase().contains(q) || it.keywords.lowercase().contains(q) || it.section.lowercase().contains(q)
    }

    Column(modifier = modifier.fillMaxSize().imePadding()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search settings") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "Clear search") }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (q.isEmpty()) {
                item {
                    OutlinedTextField(
                        value = testText,
                        onValueChange = { testText = it },
                        label = { Text("Try your keyboard here") },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            if (visible.isEmpty()) {
                item {
                    Text(
                        "No settings match “$query”",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
            var lastSection = ""
            visible.forEach { pref ->
                if (pref.section != lastSection) {
                    lastSection = pref.section
                    item(key = "section-${pref.section}") { SectionHeader(pref.section, Modifier.padding(top = 8.dp)) }
                }
                item(key = "${pref.section}-${pref.title}") { pref.content() }
            }
        }
    }

    if (showDictionary) DictionarySheet(app) { showDictionary = false }
    if (showExcluded) ExcludedAppsSheet(settings.excludedApps, { apps -> update { it.copy(excludedApps = apps) } }) { showExcluded = false }
    if (showWipe) {
        AlertDialog(
            onDismissRequest = { showWipe = false },
            title = { Text("Wipe all data?") },
            text = { Text("This permanently deletes typing history, the deleted-text vault, clipboard items and your learned words. It cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    showWipe = false
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            app.repository.wipeAll()
                            app.learnedWords.clear()
                        }
                        host.announce("All data wiped")
                    }
                }) { Text("Wipe", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showWipe = false }) { Text("Cancel") } }
        )
    }
}

// ───────────────────────────── dictionary + app-exclusion sheets ─────────────────────────────

@Composable
private fun DictionarySheet(app: ZeeboardApp, onDismiss: () -> Unit) {
    val size by app.learnedWords.size.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf("") }
    var newWord by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<String?>(null) }
    var editText by remember { mutableStateOf("") }

    val words = remember(size, filter, editing) {
        app.learnedWords.read { map ->
            map.entries.filter { filter.isBlank() || it.key.contains(filter.trim().lowercase()) }
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(300).map { it.key to it.value }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Text("Personal dictionary", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text("$size word(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.size(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newWord, onValueChange = { newWord = it }, label = { Text("Add a word") },
                    singleLine = true, modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(onClick = {
                    app.learnedWords.put(newWord.trim().lowercase())
                    newWord = ""
                }) { Icon(Icons.Filled.Add, contentDescription = "Add word") }
            }
            OutlinedTextField(
                value = filter, onValueChange = { filter = it }, placeholder = { Text("Filter words") },
                singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            LazyColumn(modifier = Modifier.heightIn(max = 380.dp).padding(top = 8.dp)) {
                items(words, key = { it.first }) { (word, count) ->
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(word, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Text("×$count", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        IconButton(onClick = { editing = word; editText = word }) { Icon(Icons.Filled.Edit, contentDescription = "Edit") }
                        IconButton(onClick = { app.learnedWords.forget(word) }) { Icon(Icons.Filled.Delete, contentDescription = "Delete") }
                    }
                }
            }
            Spacer(Modifier.size(16.dp))
        }
    }

    editing?.let { old ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit word") },
            text = { OutlinedTextField(value = editText, onValueChange = { editText = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val count = app.learnedWords.read { it[old] } ?: 5
                    app.learnedWords.forget(old)
                    app.learnedWords.put(editText.trim().lowercase(), count)
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }
}

private class AppRow(val pkg: String, val label: String)

@Composable
private fun ExcludedAppsSheet(excluded: Set<String>, onChange: (Set<String>) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<AppRow>>(emptyList()) }
    var filter by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, 0)
                .map { AppRow(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
                .distinctBy { it.pkg }
                .sortedBy { it.label.lowercase() }
        }
    }
    val shown = apps.filter { filter.isBlank() || it.label.contains(filter, ignoreCase = true) || it.pkg.contains(filter, ignoreCase = true) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Text("Excluded apps", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text("Logging is paused automatically in the apps you tick.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = filter, onValueChange = { filter = it }, placeholder = { Text("Search apps") },
                singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            LazyColumn(modifier = Modifier.heightIn(max = 460.dp)) {
                items(shown, key = { it.pkg }) { row ->
                    val checked = row.pkg in excluded
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIconAvatar(packageName = row.pkg, label = row.label, size = 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(row.pkg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Checkbox(checked = checked, onCheckedChange = { on -> onChange(if (on) excluded + row.pkg else excluded - row.pkg) })
                    }
                }
            }
            Spacer(Modifier.size(16.dp))
        }
    }
}

// ───────────────────────────── export ─────────────────────────────

private suspend fun buildExport(app: ZeeboardApp): String {
    val repo = app.repository
    val root = JSONObject().put("exportedAt", System.currentTimeMillis()).put("app", "Zeeboard")
    root.put("typingHistory", JSONArray().also { arr ->
        repo.getAllTypingSnapshots().forEach {
            arr.put(JSONObject().put("sessionId", it.sessionId).put("package", it.packageName).put("app", it.appLabel)
                .put("text", it.text).put("timestamp", it.timestamp).put("trigger", it.triggerReason))
        }
    })
    root.put("deletedVault", JSONArray().also { arr ->
        repo.getAllDeleted().forEach {
            arr.put(JSONObject().put("package", it.packageName).put("app", it.appLabel)
                .put("deletedText", it.deletedText).put("contextBefore", it.contextBefore).put("timestamp", it.timestamp))
        }
    })
    root.put("clipboard", JSONArray().also { arr ->
        repo.getAllClips().forEach { arr.put(JSONObject().put("text", it.text).put("tier", it.tier.name).put("timestamp", it.timestamp)) }
    })
    root.put("learnedWords", JSONObject().also { o -> app.learnedWords.read { m -> m.forEach { (w, c) -> o.put(w, c) } } })
    return root.toString(2)
}

// ───────────────────────────── building blocks ─────────────────────────────

@Composable
private fun PrefCard(content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) { content() }
}

@Composable
private fun SwitchPref(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    PrefCard {
        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}

/** Writes to DataStore only when the drag ends, so dragging never floods the disk. */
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
                Text(format(shown), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = shown.coerceIn(range.start, range.endInclusive),
                onValueChange = { dragging = true; temp = it },
                onValueChangeFinished = { onCommit(temp); dragging = false },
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
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEachIndexed { i, label -> FilterChip(selected = selected == i, onClick = { onSelect(i) }, label = { Text(label) }) }
            }
        }
    }
}
