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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DateRangePickerDefaults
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeeboard.app.data.ClipboardTier
import com.zeeboard.app.data.TypingHistoryEntity
import com.zeeboard.app.theme.KeyboardThemeConfig
import com.zeeboard.app.theme.ThemePreset
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale

private enum class TimeFilterMode(val label: String) {
    ALL("All Day"),
    MORNING("Morning"),
    AFTERNOON("Afternoon"),
    EVENING("Evening"),
    CUSTOM("After Time")
}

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

    var timeFilterMode by remember { mutableStateOf(TimeFilterMode.ALL) }
    var customAfterTime by remember { mutableStateOf(LocalTime.of(9, 0)) }
    var showTimePicker by remember { mutableStateOf(false) }

    var selectedSessionForRewind by remember { mutableStateOf<TypingHistoryEntity?>(null) }

    val rawHistory by app.repository.searchTypingHistory(searchQuery, fromTimestamp, toTimestamp)
        .collectAsState(initial = emptyList())
    val rawDeleted by app.repository.searchDeletedVault(searchQuery, fromTimestamp, toTimestamp)
        .collectAsState(initial = emptyList())

    val historyList = remember(rawHistory, timeFilterMode, customAfterTime) {
        rawHistory.filter { matchesTimeFilter(it.timestamp, timeFilterMode, customAfterTime) }
    }
    val deletedList = remember(rawDeleted, timeFilterMode, customAfterTime) {
        rawDeleted.filter { matchesTimeFilter(it.timestamp, timeFilterMode, customAfterTime) }
    }

    var clipboardFilter by remember { mutableStateOf<ClipboardTier?>(null) }
    val clipboardList by app.repository.searchClipboard(searchQuery, clipboardFilter)
        .collectAsState(initial = emptyList())

    val currentTheme by app.themePreferences.themeFlow.collectAsState(
        initial = KeyboardThemeConfig()
    )

    if (showDatePicker) {
        val dateRangeState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val zone = ZoneId.systemDefault()
                    val utc = ZoneId.of("UTC")
                    fromTimestamp = dateRangeState.selectedStartDateMillis?.let { millis ->
                        val localDate = Instant.ofEpochMilli(millis).atZone(utc).toLocalDate()
                        localDate.atStartOfDay(zone).toInstant().toEpochMilli()
                    }
                    toTimestamp = dateRangeState.selectedEndDateMillis?.let { millis ->
                        val localDate = Instant.ofEpochMilli(millis).atZone(utc).toLocalDate()
                        localDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
                    } ?: fromTimestamp?.let { start ->
                        val localDate = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
                        localDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
                    }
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
            DateRangePicker(
                state = dateRangeState,
                title = {
                    Text(
                        text = "Select date range",
                        modifier = Modifier.padding(start = 16.dp, top = 16.dp)
                    )
                },
                headline = {
                    DateRangePickerDefaults.DateRangePickerHeadline(
                        selectedStartDateMillis = dateRangeState.selectedStartDateMillis,
                        selectedEndDateMillis = dateRangeState.selectedEndDateMillis,
                        displayMode = dateRangeState.displayMode,
                        dateFormatter = remember { androidx.compose.material3.DatePickerDefaults.dateFormatter() },
                        modifier = Modifier.padding(start = 16.dp, end = 12.dp, bottom = 12.dp)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(480.dp)
                    .verticalScroll(rememberScrollState())
            )
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = customAfterTime.hour,
            initialMinute = customAfterTime.minute,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    customAfterTime = LocalTime.of(timePickerState.hour, timePickerState.minute)
                    timeFilterMode = TimeFilterMode.CUSTOM
                    showTimePicker = false
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = {
                    timeFilterMode = TimeFilterMode.ALL
                    showTimePicker = false
                }) { Text("Reset") }
            },
            text = {
                TimePicker(state = timePickerState)
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Z",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Zeeboard",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    TextButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                    }) {
                        Icon(Icons.Default.Keyboard, contentDescription = null, modifier = Modifier.size(18.dp))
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
                    icon = { Icon(Icons.Default.History, contentDescription = "History") },
                    label = { Text("History") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.DeleteSweep, contentDescription = "Deleted") },
                    label = { Text("Deleted") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.ContentPaste, contentDescription = "Clipboard") },
                    label = { Text("Clipboard") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Palette, contentDescription = "Themes") },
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
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = fromTimestamp != null,
                                onClick = { showDatePicker = true },
                                label = {
                                    Text(if (fromTimestamp != null) "Date Filtered" else "Date Range")
                                }
                            )
                        }
                        if (fromTimestamp != null) {
                            item {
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
                        items(TimeFilterMode.entries) { mode ->
                            FilterChip(
                                selected = timeFilterMode == mode,
                                onClick = {
                                    if (mode == TimeFilterMode.CUSTOM) {
                                        showTimePicker = true
                                    } else {
                                        timeFilterMode = mode
                                    }
                                },
                                label = {
                                    val label = if (mode == TimeFilterMode.CUSTOM && timeFilterMode == TimeFilterMode.CUSTOM) {
                                        "After ${formatLocalTime(customAfterTime)}"
                                    } else {
                                        mode.label
                                    }
                                    Text(label)
                                }
                            )
                        }
                        item {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    scope.launch {
                                        if (selectedTab == 0) app.repository.clearTypingHistory()
                                        else app.repository.clearDeletedVault()
                                        Toast.makeText(context, "Cleared", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                label = { Text("Clear All") }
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
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Session Rewind (${sliderIdx.toInt() + 1}/${timeline.size})",
                                            fontWeight = FontWeight.Bold
                                        )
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

                    if (historyList.isEmpty()) {
                        EmptyTabState(
                            icon = Icons.Default.History,
                            title = "No typing history yet",
                            subtitle = "Enable Zeeboard and start typing. Drafts save automatically after 1.5s pauses and every 50s while typing."
                        )
                    } else {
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
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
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
                }

                1 -> {
                    if (deletedList.isEmpty()) {
                        EmptyTabState(
                            icon = Icons.Default.DeleteSweep,
                            title = "Deleted Vault is empty",
                            subtitle = "Large accidental erasures (10+ characters) are captured here automatically so you can recover lost text."
                        )
                    } else {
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
                                                color = MaterialTheme.colorScheme.error,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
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
                }

                2 -> {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item {
                            FilterChip(selected = clipboardFilter == null, onClick = { clipboardFilter = null }, label = { Text("All") })
                        }
                        item {
                            FilterChip(selected = clipboardFilter == ClipboardTier.PINNED, onClick = { clipboardFilter = ClipboardTier.PINNED }, label = { Text("Pinned") })
                        }
                        item {
                            FilterChip(selected = clipboardFilter == ClipboardTier.SAVED_VAULT, onClick = { clipboardFilter = ClipboardTier.SAVED_VAULT }, label = { Text("Saved Vault") })
                        }
                        item {
                            FilterChip(selected = clipboardFilter == ClipboardTier.RECENT, onClick = { clipboardFilter = ClipboardTier.RECENT }, label = { Text("Recent") })
                        }
                    }

                    if (clipboardList.isEmpty()) {
                        EmptyTabState(
                            icon = Icons.Default.ContentPaste,
                            title = "No clipboard items",
                            subtitle = "Copied clips appear here when Zeeboard is your active keyboard. Pin favorites or archive long-term notes into Saved Vault."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(clipboardList, key = { it.id }) { clip ->
                                val isPinned = clip.tier == ClipboardTier.PINNED
                                val isVaulted = clip.tier == ClipboardTier.SAVED_VAULT
                                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${friendlyTierLabel(clip.tier)} • ${formatFullDate(clip.timestamp)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Row {
                                                IconButton(onClick = {
                                                    scope.launch {
                                                        val next = if (isPinned) ClipboardTier.RECENT else ClipboardTier.PINNED
                                                        app.repository.setClipboardTier(clip.id, next)
                                                    }
                                                }) {
                                                    Icon(
                                                        imageVector = Icons.Default.PushPin,
                                                        contentDescription = if (isPinned) "Unpin" else "Pin",
                                                        tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                IconButton(onClick = {
                                                    scope.launch {
                                                        val next = if (isVaulted) ClipboardTier.RECENT else ClipboardTier.SAVED_VAULT
                                                        app.repository.setClipboardTier(clip.id, next)
                                                    }
                                                }) {
                                                    Icon(
                                                        imageVector = if (isVaulted) Icons.Default.Unarchive else Icons.Default.Archive,
                                                        contentDescription = if (isVaulted) "Move to Recent" else "Save to Vault",
                                                        modifier = Modifier.size(18.dp)
                                                    )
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
                }

                3 -> {
                    var bgHex by remember { mutableStateOf(toHexString(currentTheme.backgroundColor)) }
                    var keyHex by remember { mutableStateOf(toHexString(currentTheme.keyFillColor)) }
                    var textHex by remember { mutableStateOf(toHexString(currentTheme.keyTextColor)) }
                    var accentHex by remember { mutableStateOf(toHexString(currentTheme.accentColor)) }
                    var cornerRadius by remember { mutableFloatStateOf(currentTheme.keyCornerRadiusDp) }
                    var showBorders by remember { mutableStateOf(currentTheme.showKeyBorders) }

                    LaunchedEffect(currentTheme) {
                        bgHex = toHexString(currentTheme.backgroundColor)
                        keyHex = toHexString(currentTheme.keyFillColor)
                        textHex = toHexString(currentTheme.keyTextColor)
                        accentHex = toHexString(currentTheme.accentColor)
                        cornerRadius = currentTheme.keyCornerRadiusDp
                        showBorders = currentTheme.showKeyBorders
                    }

                    val previewBg = parseHexColor(bgHex, currentTheme.backgroundColor)
                    val previewKey = parseHexColor(keyHex, currentTheme.keyFillColor)
                    val previewText = parseHexColor(textHex, currentTheme.keyTextColor)
                    val previewAccent = parseHexColor(accentHex, currentTheme.accentColor)

                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text("Built-in Presets", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            ThemePreset.entries.filter { it != ThemePreset.CUSTOM }.forEach { preset ->
                                val preview = com.zeeboard.app.theme.presetToConfig(preset, currentTheme)
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clickable { scope.launch { app.themePreferences.setPreset(preset) } },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(preview.backgroundColor)
                                                    .border(1.dp, preview.accentColor, CircleShape)
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(preset.displayName, fontWeight = FontWeight.Medium)
                                        }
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

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = previewBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf("Q", "W", "E", "R").forEach { key ->
                                        val shape = RoundedCornerShape(cornerRadius.dp)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(40.dp)
                                                .clip(shape)
                                                .background(previewKey)
                                                .then(
                                                    if (showBorders) Modifier.border(1.dp, previewText.copy(alpha = 0.2f), shape)
                                                    else Modifier
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(key, color = previewText, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1.3f)
                                            .height(40.dp)
                                            .clip(RoundedCornerShape(cornerRadius.dp))
                                            .background(previewAccent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Go", color = previewBg, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))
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
                                        backgroundColor = previewBg,
                                        keyFillColor = previewKey,
                                        specialKeyFillColor = previewKey.copy(alpha = 0.8f),
                                        keyTextColor = previewText,
                                        accentColor = previewAccent,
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

@Composable
private fun EmptyTabState(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun matchesTimeFilter(timestamp: Long, mode: TimeFilterMode, customAfter: LocalTime): Boolean {
    if (mode == TimeFilterMode.ALL) return true
    val time = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalTime()
    return when (mode) {
        TimeFilterMode.ALL -> true
        TimeFilterMode.MORNING -> time.hour in 5..11
        TimeFilterMode.AFTERNOON -> time.hour in 12..16
        TimeFilterMode.EVENING -> time.hour >= 17 || time.hour < 5
        TimeFilterMode.CUSTOM -> !time.isBefore(customAfter)
    }
}

private fun friendlyTierLabel(tier: ClipboardTier): String {
    return when (tier) {
        ClipboardTier.RECENT -> "Recent"
        ClipboardTier.PINNED -> "Pinned"
        ClipboardTier.SAVED_VAULT -> "Saved Vault"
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
        Color(parsed)
    } catch (_: Exception) {
        fallback
    }
}

private fun toHexString(color: Color): String {
    return String.format("#%06X", 0xFFFFFF and color.toArgb())
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Zeeboard", text))
    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
}

private fun formatFullDate(ts: Long): String {
    return SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.US).format(Date(ts))
}

private fun formatLocalTime(time: LocalTime): String {
    val hour12 = if (time.hour % 12 == 0) 12 else time.hour % 12
    val amPm = if (time.hour < 12) "AM" else "PM"
    return String.format(Locale.US, "%d:%02d %s", hour12, time.minute, amPm)
}
