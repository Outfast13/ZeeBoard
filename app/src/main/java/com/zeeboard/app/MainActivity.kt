@file:OptIn(ExperimentalMaterial3Api::class)

package com.zeeboard.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeeboard.app.settings.AppThemeMode
import com.zeeboard.app.settings.KeyboardSettings
import com.zeeboard.app.theme.KeyboardThemeConfig
import com.zeeboard.app.ui.ClipboardScreen
import com.zeeboard.app.ui.CompanionViewModel
import com.zeeboard.app.ui.DateRangeDialog
import com.zeeboard.app.ui.DeletedScreen
import com.zeeboard.app.ui.FilterSheet
import com.zeeboard.app.ui.HistoryScreen
import com.zeeboard.app.ui.SettingsScreen
import com.zeeboard.app.ui.ThemesScreen
import com.zeeboard.app.ui.TimeCutoffDialog
import com.zeeboard.app.ui.TimeFilter
import com.zeeboard.app.ui.TimeFilterMode
import com.zeeboard.app.ui.UndoHost
import com.zeeboard.app.ui.copyToClipboard
import com.zeeboard.app.ui.formatDateOnly
import com.zeeboard.app.ui.formatMinutesOfDay
import com.zeeboard.app.ui.theme.ZeeboardMaterialTheme
import kotlinx.coroutines.launch

private const val TAB_HISTORY = 0
private const val TAB_DELETED = 1
private const val TAB_CLIPBOARD = 2
private const val TAB_THEMES = 3
private const val TAB_SETTINGS = 4

private enum class ImeStatus { NOT_ENABLED, NOT_ACTIVE, ACTIVE }

class MainActivity : ComponentActivity() {
    private val viewModel: CompanionViewModel by viewModels()
    private val requestedTabState = mutableIntStateOf(-1)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedTabState.intValue = intent.getIntExtra("tab", -1)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as ZeeboardApp
        requestedTabState.intValue = intent?.getIntExtra("tab", -1) ?: -1
        setContent {
            val appSettings by app.settingsStore.flow.collectAsStateWithLifecycle(initialValue = KeyboardSettings())
            val dark = when (appSettings.appThemeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK, AppThemeMode.AMOLED -> true
            }
            SideEffect {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark }
                )
            }
            ZeeboardMaterialTheme(
                darkTheme = dark,
                dynamicColor = appSettings.dynamicColor,
                amoled = appSettings.appThemeMode == AppThemeMode.AMOLED
            ) {
                ZeeboardCompanionScreen(
                    app = app,
                    vm = viewModel,
                    appSettings = appSettings,
                    requestedTab = requestedTabState.intValue,
                    onTabConsumed = { requestedTabState.intValue = -1 }
                )
            }
        }
    }
}

private fun readImeStatus(context: Context): ImeStatus {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    val enabled = imm.enabledInputMethodList.any { it.packageName == context.packageName }
    if (!enabled) return ImeStatus.NOT_ENABLED
    val current = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
    return if (current?.startsWith("${context.packageName}/") == true) ImeStatus.ACTIVE else ImeStatus.NOT_ACTIVE
}

private fun openEnableScreen(context: Context) {
    context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
}

private fun openSwitcher(context: Context) {
    (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
}

@Composable
private fun ZeeboardCompanionScreen(
    app: ZeeboardApp,
    vm: CompanionViewModel,
    appSettings: KeyboardSettings,
    requestedTab: Int,
    onTabConsumed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val host = remember(scope, snackbar) { UndoHost(scope, snackbar) }

    var selectedTab by rememberSaveable { mutableIntStateOf(TAB_HISTORY) }
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var confirmClearAll by rememberSaveable { mutableStateOf(false) }
    var imeStatus by remember { mutableStateOf(readImeStatus(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { imeStatus = readImeStatus(context) }

    val query by vm.searchQuery.collectAsStateWithLifecycle()
    val dateRange by vm.dateRange.collectAsStateWithLifecycle()
    val timeFilter by vm.timeFilter.collectAsStateWithLifecycle()
    val clipFilter by vm.clipboardFilter.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val deleted by vm.deleted.collectAsStateWithLifecycle()
    val clips by vm.clipboard.collectAsStateWithLifecycle()
    val historyCount by vm.historyCount.collectAsStateWithLifecycle()
    val deletedCount by vm.deletedCount.collectAsStateWithLifecycle()
    val clipboardCount by vm.clipboardCount.collectAsStateWithLifecycle()
    val currentTheme by app.themePreferences.themeFlow.collectAsStateWithLifecycle(initialValue = KeyboardThemeConfig())

    val inSelection = selection.isNotEmpty()
    val searchable = selectedTab == TAB_HISTORY || selectedTab == TAB_DELETED || selectedTab == TAB_CLIPBOARD
    val filterable = selectedTab == TAB_HISTORY || selectedTab == TAB_DELETED
    val hasActiveFilter = dateRange.isActive || timeFilter.isActive || query.isNotBlank()

    fun switchTab(tab: Int) {
        if (tab == selectedTab) return
        vm.clearSelection()
        searchActive = false
        vm.setSearch("")
        selectedTab = tab
    }

    // Back unwinds selection, then search, then returns to the home tab (History).
    // Only Back on the home tab itself leaves the app.
    BackHandler(enabled = inSelection || searchActive || selectedTab != TAB_HISTORY) {
        when {
            inSelection -> vm.clearSelection()
            searchActive -> {
                searchActive = false
                vm.setSearch("")
            }
            else -> switchTab(TAB_HISTORY)
        }
    }

    LaunchedEffect(requestedTab) {
        if (requestedTab in 0..4) {
            switchTab(requestedTab)
            onTabConsumed()
        }
    }

    val keysForTab: List<String> = when (selectedTab) {
        TAB_HISTORY -> sessions.orEmpty().map { it.latest.sessionId }
        TAB_DELETED -> deleted.orEmpty().map { it.id.toString() }
        else -> clips.orEmpty().map { it.id.toString() }
    }

    fun copySelected() {
        val texts: List<String> = when (selectedTab) {
            TAB_HISTORY -> vm.textsForSessions(selection)
            TAB_DELETED -> deleted.orEmpty().filter { it.id.toString() in selection }.map { it.deletedText }
            else -> clips.orEmpty().filter { it.id.toString() in selection }.map { it.text }
        }
        if (texts.isNotEmpty()) {
            copyToClipboard(context, texts.joinToString("\n\n"), "Copied ${texts.size} item(s)")
        }
        vm.clearSelection()
    }

    fun deleteSelected() {
        val chosen = selection.toList()
        if (chosen.isEmpty()) return
        scope.launch {
            val undo = when (selectedTab) {
                TAB_HISTORY -> vm.deleteSessions(chosen)
                TAB_DELETED -> vm.deleteVaultItems(chosen.mapNotNull { it.toLongOrNull() })
                else -> vm.deleteClips(chosen.mapNotNull { it.toLongOrNull() })
            }
            vm.clearSelection()
            host.announce("Deleted ${chosen.size} item(s)", undo)
        }
    }

    if (showDatePicker) {
        DateRangeDialog(
            initial = dateRange,
            onApply = { from, to ->
                vm.setDateRange(from, to)
                showDatePicker = false
            },
            onClear = {
                vm.clearDateRange()
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }
    if (showTimePicker) {
        TimeCutoffDialog(
            initialMinutes = timeFilter.afterMinutes,
            onApply = { minutes ->
                vm.setTimeFilter(TimeFilter(TimeFilterMode.CUSTOM, minutes))
                showTimePicker = false
            },
            onReset = {
                vm.setTimeFilter(TimeFilter())
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false }
        )
    }
    if (confirmClearAll) {
        val what = if (selectedTab == TAB_HISTORY) "typing history" else "deleted vault"
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Clear $what?") },
            text = { Text("Everything in the $what will be removed. You can undo right after.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearAll = false
                        showFilterSheet = false
                        scope.launch {
                            val undo = if (selectedTab == TAB_HISTORY) vm.clearHistory() else vm.clearDeletedVault()
                            host.announce("Cleared $what", undo)
                        }
                    }
                ) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") } }
        )
    }
    if (showFilterSheet && filterable) {
        FilterSheet(
            clearLabel = if (selectedTab == TAB_HISTORY) "Clear all typing history" else "Clear deleted vault",
            dateRange = dateRange,
            timeFilter = timeFilter,
            onPickDateRange = { showDatePicker = true },
            onClearDateRange = { vm.clearDateRange() },
            onTimeFilter = { mode -> vm.setTimeFilter(TimeFilter(mode, timeFilter.afterMinutes)) },
            onPickCustomTime = { showTimePicker = true },
            onReset = { vm.resetFilters() },
            onClearAll = { confirmClearAll = true },
            onDismiss = { showFilterSheet = false }
        )
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            when {
                inSelection -> SelectionTopBar(
                    count = selection.size,
                    onClose = { vm.clearSelection() },
                    onSelectAll = { vm.selectAll(keysForTab) },
                    onCopy = { copySelected() },
                    onDelete = { deleteSelected() }
                )
                searchActive && searchable -> SearchTopBar(
                    query = query,
                    onQueryChange = { vm.setSearch(it) },
                    onClose = {
                        searchActive = false
                        vm.setSearch("")
                    }
                )
                else -> DefaultTopBar(
                    scrollBehavior = scrollBehavior,
                    showSearch = searchable,
                    showFilter = filterable,
                    filterActive = dateRange.isActive || timeFilter.isActive,
                    onSearch = { searchActive = true },
                    onFilter = { showFilterSheet = true },
                    onEnable = { openEnableScreen(context) },
                    onSwitch = { openSwitcher(context) }
                )
            }
        },
        bottomBar = {
            NavigationBar {
                NavItem(
                    selected = selectedTab == TAB_HISTORY,
                    label = "History",
                    count = historyCount,
                    selectedIcon = { Icon(Icons.Filled.History, contentDescription = null) },
                    icon = { Icon(Icons.Outlined.History, contentDescription = null) },
                    onClick = { switchTab(TAB_HISTORY) }
                )
                NavItem(
                    selected = selectedTab == TAB_DELETED,
                    label = "Deleted",
                    count = deletedCount,
                    selectedIcon = { Icon(Icons.Filled.DeleteSweep, contentDescription = null) },
                    icon = { Icon(Icons.Outlined.DeleteSweep, contentDescription = null) },
                    onClick = { switchTab(TAB_DELETED) }
                )
                NavItem(
                    selected = selectedTab == TAB_CLIPBOARD,
                    label = "Clipboard",
                    count = clipboardCount,
                    selectedIcon = { Icon(Icons.Filled.ContentPaste, contentDescription = null) },
                    icon = { Icon(Icons.Outlined.ContentPaste, contentDescription = null) },
                    onClick = { switchTab(TAB_CLIPBOARD) }
                )
                NavItem(
                    selected = selectedTab == TAB_THEMES,
                    label = "Themes",
                    count = 0,
                    selectedIcon = { Icon(Icons.Filled.Palette, contentDescription = null) },
                    icon = { Icon(Icons.Outlined.Palette, contentDescription = null) },
                    onClick = { switchTab(TAB_THEMES) }
                )
                NavItem(
                    selected = selectedTab == TAB_SETTINGS,
                    label = "Settings",
                    count = 0,
                    selectedIcon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    icon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                    onClick = { switchTab(TAB_SETTINGS) }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding: PaddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            AnimatedVisibility(visible = imeStatus != ImeStatus.ACTIVE) {
                SetupBanner(
                    status = imeStatus,
                    onAction = {
                        if (imeStatus == ImeStatus.NOT_ENABLED) openEnableScreen(context) else openSwitcher(context)
                    }
                )
            }

            if (filterable && (dateRange.isActive || timeFilter.isActive)) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (dateRange.fromTs != null) {
                        item {
                            val to = dateRange.toTs ?: dateRange.fromTs
                            InputChip(
                                selected = true,
                                onClick = { vm.clearDateRange() },
                                label = { Text("${formatDateOnly(dateRange.fromTs!!)} - ${formatDateOnly(to!!)}") },
                                trailingIcon = {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                                }
                            )
                        }
                    }
                    if (timeFilter.isActive) {
                        item {
                            val label = if (timeFilter.mode == TimeFilterMode.CUSTOM) {
                                "After ${formatMinutesOfDay(timeFilter.afterMinutes)}"
                            } else {
                                timeFilter.mode.label
                            }
                            InputChip(
                                selected = true,
                                onClick = { vm.setTimeFilter(TimeFilter()) },
                                label = { Text(label) },
                                trailingIcon = {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                                }
                            )
                        }
                    }
                }
            }

            Crossfade(targetState = selectedTab, label = "tabs", modifier = Modifier.weight(1f)) { tab ->
                when (tab) {
                    TAB_HISTORY -> HistoryScreen(
                        vm = vm,
                        host = host,
                        sessions = sessions,
                        selection = selection,
                        hasActiveFilter = hasActiveFilter
                    )
                    TAB_DELETED -> DeletedScreen(
                        vm = vm,
                        host = host,
                        items = deleted,
                        selection = selection,
                        hasActiveFilter = hasActiveFilter
                    )
                    TAB_CLIPBOARD -> ClipboardScreen(
                        vm = vm,
                        host = host,
                        clips = clips,
                        selection = selection,
                        tierFilter = clipFilter,
                        hasSearch = query.isNotBlank()
                    )
                    TAB_SETTINGS -> SettingsScreen(
                        app = app,
                        settings = appSettings,
                        showNumberRow = currentTheme.showNumberRow,
                        onShowNumberRow = { show -> scope.launch { app.themePreferences.setShowNumberRow(show) } },
                        host = host
                    )
                    else -> ThemesScreen(
                        currentTheme = currentTheme,
                        cornerRadiusDp = appSettings.cornerRadiusDp,
                        onShowNumberRow = { show -> scope.launch { app.themePreferences.setShowNumberRow(show) } },
                        onApplyCustom = { config ->
                            scope.launch { app.themePreferences.saveCustomColors(config) }
                            host.announce("Custom colors applied")
                        },
                        onResetTonal = {
                            scope.launch { app.themePreferences.resetToTonal() }
                            host.announce("Material Tonal restored")
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DefaultTopBar(
    scrollBehavior: TopAppBarScrollBehavior,
    showSearch: Boolean,
    showFilter: Boolean,
    filterActive: Boolean,
    onSearch: () -> Unit,
    onFilter: () -> Unit,
    onEnable: () -> Unit,
    onSwitch: () -> Unit
) {
    TopAppBar(
        scrollBehavior = scrollBehavior,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Z",
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp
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
            if (showSearch) {
                IconButton(onClick = onSearch) { Icon(Icons.Filled.Search, contentDescription = "Search") }
            }
            if (showFilter) {
                IconButton(onClick = onFilter) {
                    BadgedBox(badge = { if (filterActive) Badge() }) {
                        Icon(Icons.Filled.FilterList, contentDescription = "Filter")
                    }
                }
            }
            TextButton(onClick = onEnable, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Enable") }
            TextButton(onClick = onSwitch, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Switch") }
        }
    )
}

@Composable
private fun SearchTopBar(query: String, onQueryChange: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close search")
            }
        },
        title = {
            TextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search words, apps, snippets...") },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
            )
        },
        actions = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear")
                }
            }
        }
    )
}

@Composable
private fun SelectionTopBar(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        navigationIcon = {
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Cancel selection") }
        },
        title = { Text("$count selected") },
        actions = {
            IconButton(onClick = onSelectAll) { Icon(Icons.Filled.SelectAll, contentDescription = "Select all") }
            IconButton(onClick = onCopy) { Icon(Icons.Filled.ContentCopy, contentDescription = "Copy") }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete") }
        }
    )
}

// NavigationBarItem is a RowScope extension, so this helper must be one too.
@Composable
private fun RowScope.NavItem(
    selected: Boolean,
    label: String,
    count: Int,
    selectedIcon: @Composable () -> Unit,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = {
            BadgedBox(
                badge = {
                    if (count > 0) Badge { Text(if (count > 99) "99+" else count.toString()) }
                }
            ) {
                if (selected) selectedIcon() else icon()
            }
        },
        label = { Text(label) }
    )
}

@Composable
private fun SetupBanner(status: ImeStatus, onAction: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Keyboard,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = if (status == ImeStatus.NOT_ENABLED) "Zeeboard isn't enabled yet" else "Zeeboard isn't your active keyboard",
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onAction) {
                Text(if (status == ImeStatus.NOT_ENABLED) "Enable" else "Switch")
            }
        }
    }
}
