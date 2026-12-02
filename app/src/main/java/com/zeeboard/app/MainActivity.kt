package com.zeeboard.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zeeboard.app.data.ClipboardTier
import com.zeeboard.app.data.TypingHistoryEntity
import com.zeeboard.app.theme.ThemePreset
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as ZeeboardApp

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                ZeeboardCompanionScreen(app = app)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZeeboardCompanionScreen(app: ZeeboardApp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }

    var searchQuery by remember { mutableStateOf("") }
    var fromTimestamp by remember { mutableStateOf<Long?>(null) }
    var toTimestamp by remember { mutableStateOf<Long?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var selectedSessionForRewind by remember { mutableStateOf<TypingHistoryEntity?>(null) }

    val historyList by app.repository.searchTypingHistory(searchQuery, fromTimestamp, toTimestamp)
        .collectAsState(initial = emptyList())
    val deletedList by app.repository.searchDeletedVault(searchQuery, fromTimestamp, toTimestamp)
        .collectAsState(initial = emptyList())

    var clipboardFilter by remember { mutableStateOf<ClipboardTier?>(null) }
    val clipboardList by app.repository.searchClipboard(searchQuery, clipboardFilter)
        .collectAsState(initial = emptyList())

    val currentTheme by app.themePreferences.themeFlow.collectAsState(
        initial = com.zeeboard.app.theme.KeyboardThemeConfig()
    )

    if (showDatePicker) {
        val dateRangeState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    fromTimestamp = dateRangeState.selectedStartDateMillis
                    toTimestamp = dateRangeState.selectedEndDateMillis?.plus(86_399_999L)
                    showDatePicker = false
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = {
                    fromTimestamp = null
                    toTimestamp = null
                    showDatePicker = false
                }) { Text("Clear") }
            }
        ) {
            DateRangePicker(state = dateRangeState, modifier = Modifier.height(420.dp))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Zeeboard",
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    TextButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                    }) {
                        Icon(Icons.Default.Keyboard, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Enable")
                    }
                    TextButton(onClick = {
                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                        imm.showInputMethodPicker()
                    }) {
                        Text("Switch")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.History, contentDescription = null) },
                    label = { Text("History") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.DeleteSweep, contentDescription = null) },
                    label = { Text("Deleted") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.ContentPaste, contentDescription = null) },
                    label = { Text("Clipboard") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Palette, contentDescription = null) },
                    label = { Text("Themes") }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            if (selectedTab in 0..2) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search words, apps, snippets...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )

                if (selectedTab in 0..1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = fromTimestamp != null,
                            onClick = { showDatePicker = true },
                            label = {
                                Text(
                                    if (fromTimestamp != null) "Date Filtered"
                                    else "Filter by Date"
                                )
                            }
                        )
                        if (fromTimestamp != null) {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    fromTimestamp = null
                                    toTimestamp = null
                                },
                                label = { Text("Reset Date") }
                            )
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    selectedSessionForRewind?.let { target ->
                        val timeline by app.repository.observeSessionTimeline(target.sessionId)
                            .collectAsState(initial = listOf(target))
                        if (timeline.isNotEmpty()) {
                            var sliderIdx by remember(timeline.size) { mutableFloatStateOf((timeline.size - 1).toFloat()) }
                            val activeSnap = timeline[sliderIdx.toInt().coerceIn(0, timeline.lastIndex)]
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Session Rewind (${sliderIdx.toInt() + 1}/${timeline.size})", fontWeight = FontWeight.Bold)
                                        TextButton(onClick = { selectedSessionForRewind = null }) { Text("Close") }
                                    }
                                    if (timeline.size > 1) {
                                        Slider(
                                            value = sliderIdx,
                                            onValueChange = { sliderIdx = it },
                                            valueRange = 0f..(timeline.lastIndex.toFloat())
                                        )
                                    }
                                    Text(activeSnap.text, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(historyList, key = { it.id }) { item ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedSessionForRewind = item },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${item.appLabel} • ${formatFullDate(item.timestamp)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Row {
                                            IconButton(onClick = { copyToClipboard(context, item.text) }) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(onClick = { scope.launch { app.repository.deleteHistoryItem(item.id) } }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                    Text(text = item.text, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }

                1 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(deletedList, key = { it.id }) { item ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${item.appLabel} • ${formatFullDate(item.timestamp)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                        Row {
                                            IconButton(onClick = { copyToClipboard(context, item.deletedText) }) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(onClick = { scope.launch { app.repository.deleteVaultItem(item.id) } }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                    Text(text = item.deletedText, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }

                2 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(selected = clipboardFilter == null, onClick = { clipboardFilter = null }, label = { Text("All") })
                        FilterChip(selected = clipboardFilter == ClipboardTier.PINNED, onClick = { clipboardFilter = ClipboardTier.PINNED }, label = { Text("Pinned") })
                        FilterChip(selected = clipboardFilter == ClipboardTier.SAVED_VAULT, onClick = { clipboardFilter = ClipboardTier.SAVED_VAULT }, label = { Text("Saved Vault") })
                        FilterChip(selected = clipboardFilter == ClipboardTier.RECENT, onClick = { clipboardFilter = ClipboardTier.RECENT }, label = { Text("Recent") })
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(clipboardList, key = { it.id }) { clip ->
                            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${clip.tier.name} • ${formatFullDate(clip.timestamp)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Row {
                                            IconButton(onClick = {
                                                scope.launch {
                                                    val next = if (clip.tier == ClipboardTier.PINNED) ClipboardTier.RECENT else ClipboardTier.PINNED
                                                    app.repository.setClipboardTier(clip.id, next)
                                                }
                                            }) {
                                                Icon(Icons.Default.PushPin, contentDescription = "Pin", modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(onClick = {
                                                scope.launch {
                                                    app.repository.setClipboardTier(clip.id, ClipboardTier.SAVED_VAULT)
                                                }
                                            }) {
                                                Icon(Icons.Default.Archive, contentDescription = "Save to Vault", modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(onClick = { copyToClipboard(context, clip.text) }) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(onClick = { scope.launch { app.repository.deleteClipboardItem(clip.id) } }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                    Text(text = clip.text, maxLines = 4, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                3 -> {
                    var bgHex by remember { mutableStateOf("#1B1C1E") }
                    var keyHex by remember { mutableStateOf("#2E3034") }
                    var textHex by remember { mutableStateOf("#E8EAED") }
                    var accentHex by remember { mutableStateOf("#8AB4F8") }
                    var cornerRadius by remember { mutableFloatStateOf(currentTheme.keyCornerRadiusDp) }
                    var showBorders by remember { mutableStateOf(currentTheme.showKeyBorders) }

                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text("Built-in Presets", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            ThemePreset.entries.filter { it != ThemePreset.CUSTOM }.forEach { preset ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clickable { scope.launch { app.themePreferences.setPreset(preset) } },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(preset.displayName, fontWeight = FontWeight.Medium)
                                        if (currentTheme.preset == preset) {
                                            Text("Active", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Dedicated Number Row")
                                Switch(
                                    checked = currentTheme.showNumberRow,
                                    onCheckedChange = { scope.launch { app.themePreferences.setShowNumberRow(it) } }
                                )
                            }
                        }

                        item {
                            Text("Custom Theme Studio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = bgHex, onValueChange = { bgHex = it }, label = { Text("Background Hex (#RRGGBB)") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = keyHex, onValueChange = { keyHex = it }, label = { Text("Keycap Fill Hex (#RRGGBB)") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = textHex, onValueChange = { textHex = it }, label = { Text("Key Text Hex (#RRGGBB)") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = accentHex, onValueChange = { accentHex = it }, label = { Text("Accent Hex (#RRGGBB)") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            Text("Key Corner Radius: ${cornerRadius.toInt()} dp")
                            Slider(value = cornerRadius, onValueChange = { cornerRadius = it }, valueRange = 2f..20f)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Show Keycap Borders")
                                Switch(checked = showBorders, onCheckedChange = { showBorders = it })
                            }
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    val custom = currentTheme.copy(
                                        preset = ThemePreset.CUSTOM,
                                        backgroundColor = parseHexColor(bgHex, currentTheme.backgroundColor),
                                        keyFillColor = parseHexColor(keyHex, currentTheme.keyFillColor),
                                        specialKeyFillColor = parseHexColor(keyHex, currentTheme.specialKeyFillColor).copy(alpha = 0.8f),
                                        keyTextColor = parseHexColor(textHex, currentTheme.keyTextColor),
                                        accentColor = parseHexColor(accentHex, currentTheme.accentColor),
                                        keyCornerRadiusDp = cornerRadius,
                                        showKeyBorders = showBorders
                                    )
                                    scope.launch { app.themePreferences.saveCustomTheme(custom) }
                                    Toast.makeText(context, "Custom theme applied!", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Apply Custom Theme")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun parseHexColor(hex: String, fallback: Color): Color {
    return try {
        val clean = hex.trim().removePrefix("#")
        val parsed = when (clean.length) {
            6 -> 0xFF000000L or clean.toLong(16)
            8 -> clean.toLong(16)
            else -> return fallback
        }
        Color(parsed.toULong())
    } catch (_: Exception) {
        fallback
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Zeeboard", text))
    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
}

private fun formatFullDate(ts: Long): String {
    return SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.US).format(Date(ts))
}
