@file:OptIn(ExperimentalMaterial3Api::class)

package com.zeeboard.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Palette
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
import com.zeeboard.app.theme.KeyboardThemeConfig
import com.zeeboard.app.ui.ClipboardScreen
import com.zeeboard.app.ui.CompanionViewModel
import com.zeeboard.app.ui.DateRangeDialog
import com.zeeboard.app.ui.DeletedScreen
import com.zeeboard.app.ui.FilterSheet
import com.zeeboard.app.ui.HistoryScreen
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

private enum class KeyboardState {
    DISABLED,
    INACTIVE,
    ACTIVE
}

class MainActivity : ComponentActivity() {
    private val companionViewModel: CompanionViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appInstance = application as ZeeboardApp
        setContent {
            ZeeboardMaterialTheme {
                ZeeboardHost(
                    app = appInstance,
                    vm = companionViewModel
                )
            }
        }
    }
}

private fun detectKeyboardState(context: Context): KeyboardState {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    val isEnabled = imm.enabledInputMethodList.any { it.packageName == context.packageName }
    if (!isEnabled) return KeyboardState.DISABLED
    val activeIme = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
    return if (activeIme?.startsWith("${context.packageName}/") == true) {
        KeyboardState.ACTIVE
    } else {
        KeyboardState.INACTIVE
    }
}

private fun launchImeSettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
}

private fun launchImePicker(context: Context) {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    imm.showInputMethodPicker()
}

@Composable
private fun ZeeboardHost(
    app: ZeeboardApp,
    vm: CompanionViewModel
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val undoHost = remember(coroutineScope, snackbarHostState) {
        UndoHost(coroutineScope, snackbarHostState)
    }

    var activeTab by rememberSaveable { mutableIntStateOf(TAB_HISTORY) }
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var isFilterOpen by rememberSaveable { mutableStateOf(false) }
    var isDateDialogOpen by rememberSaveable { mutableStateOf(false) }
    var isTimeDialogOpen by rememberSaveable { mutableStateOf(false) }
    var isClearConfirmOpen by rememberSaveable { mutableStateOf(false) }
    var keyboardState by remember { mutableStateOf(detectKeyboardState(context)) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        keyboardState = detectKeyboardState(context)
    }

    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val dateRange by vm.dateRange.collectAsStateWithLifecycle()
    val timeFilter by vm.timeFilter.collectAsStateWithLifecycle()
    val clipboardFilter by vm.clipboardFilter.collectAsStateWithLifecycle()
    val selectedKeys by vm.selection.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val deletedItems by vm.deleted.collectAsStateWithLifecycle()
    val clipboardItems by vm.clipboard.collectAsStateWithLifecycle()
    val historyBadge by vm.historyCount.collectAsStateWithLifecycle()
    val deletedBadge by vm.deletedCount.collectAsStateWithLifecycle()
    val clipboardBadge by vm.clipboardCount.collectAsStateWithLifecycle()
    val themeConfig by app.themePreferences.themeFlow.collectAsStateWithLifecycle(
        initialValue = KeyboardThemeConfig()
    )

    val hasSelection = selectedKeys.isNotEmpty()
    val supportsSearch = activeTab != TAB_THEMES
    val supportsFilter = activeTab == TAB_HISTORY || activeTab == TAB_DELETED
    val anyFilterActive = dateRange.isActive || timeFilter.isActive || searchQuery.isNotBlank()

    fun selectTab(nextTab: Int) {
        if (nextTab == activeTab) return
        vm.clearSelection()
        activeTab = nextTab
    }

    BackHandler(enabled = hasSelection || isSearchOpen) {
        if (hasSelection) {
            vm.clearSelection()
        } else {
            isSearchOpen = false
            vm.setSearch("")
        }
    }

    val selectableKeys: List<String> = when (activeTab) {
        TAB_HISTORY -> sessions.orEmpty().map { it.latest.sessionId }
        TAB_DELETED -> deletedItems.orEmpty().map { it.id.toString() }
        else -> clipboardItems.orEmpty().map { it.id.toString() }
    }

    fun copySelectedItems() {
        val payload = when (activeTab) {
            TAB_HISTORY -> vm.textsForSessions(selectedKeys)
            TAB_DELETED -> deletedItems.orEmpty()
                .filter { it.id.toString() in selectedKeys }
                .map { it.deletedText }
            else -> clipboardItems.orEmpty()
                .filter { it.id.toString() in selectedKeys }
                .map { it.text }
        }
        copyToClipboard(context, payload.joinToString("\n\n"), "Copied ${payload.size} item(s)")
        vm.clearSelection()
    }

    fun deleteSelectedItems() {
        val targetKeys = selectedKeys.toList()
        coroutineScope.launch {
            val undoAction = when (activeTab) {
                TAB_HISTORY -> vm.deleteSessions(targetKeys)
                TAB_DELETED -> vm.deleteVaultItems(targetKeys.mapNotNull { it.toLongOrNull() })
                else -> vm.deleteClips(targetKeys.mapNotNull { it.toLongOrNull() })
            }
            vm.clearSelection()
            undoHost.announce("Deleted ${targetKeys.size} item(s)", undoAction)
        }
    }

    if (isDateDialogOpen) {
        DateRangeDialog(
            initial = dateRange,
            onApply = { start, end ->
                vm.setDateRange(start, end)
                isDateDialogOpen = false
            },
            onClear = {
                vm.clearDateRange()
                isDateDialogOpen = false
            },
            onDismiss = { isDateDialogOpen = false }
        )
    }

    if (isTimeDialogOpen) {
        TimeCutoffDialog(
            initialMinutes = timeFilter.afterMinutes,
            onApply = { minutes ->
                vm.setTimeFilter(TimeFilter(TimeFilterMode.CUSTOM, minutes))
                isTimeDialogOpen = false
            },
            onReset = {
                vm.setTimeFilter(TimeFilter())
                isTimeDialogOpen = false
            },
            onDismiss = { isTimeDialogOpen = false }
        )
    }

    if (isClearConfirmOpen) {
        val sectionName = if (activeTab == TAB_HISTORY) "typing history" else "deleted vault"
        AlertDialog(
            onDismissRequest = { isClearConfirmOpen = false },
            title = { Text("Clear $sectionName?") },
            text = { Text("Everything in the $sectionName will be removed. You can undo right after.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        isClearConfirmOpen = false
                        isFilterOpen = false
                        coroutineScope.launch {
                            val undoAction = if (activeTab == TAB_HISTORY) {
                                vm.clearHistory()
                            } else {
                                vm.clearDeletedVault()
                            }
                            undoHost.announce("Cleared $sectionName", undoAction)
                        }
                    }
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { isClearConfirmOpen = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (isFilterOpen && supportsFilter) {
        FilterSheet(
            clearLabel = if (activeTab == TAB_HISTORY) "Clear all typing history" else "Clear deleted vault",
            dateRange = dateRange,
            timeFilter = timeFilter,
            onPickDateRange = { isDateDialogOpen = true },
            onClearDateRange = { vm.clearDateRange() },
            onTimeFilter = { mode -> vm.setTimeFilter(TimeFilter(mode, timeFilter.afterMinutes)) },
            onPickCustomTime = { isTimeDialogOpen = true },
            onReset = { vm.resetFilters() },
            onClearAll = { isClearConfirmOpen = true },
            onDismiss = { isFilterOpen = false }
        )
    }

    val topBarScroll = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(topBarScroll.nestedScrollConnection),
        topBar = {
            when {
                hasSelection -> SelectionAppBar(
                    selectedCount = selectedKeys.size,
                    onCancel = { vm.clearSelection() },
                    onSelectAll = { vm.selectAll(selectableKeys) },
                    onCopy = { copySelectedItems() },
                    onDelete = { deleteSelectedItems() }
                )
                isSearchOpen && supportsSearch -> SearchAppBar(
                    query = searchQuery,
                    onQueryChange = { vm.setSearch(it) },
                    onClose = {
                        isSearchOpen = false
                        vm.setSearch("")
                    }
                )
                else -> MainAppBar(
                    scrollBehavior = topBarScroll,
                    canSearch = supportsSearch,
                    canFilter = supportsFilter,
                    isFilterActive = dateRange.isActive || timeFilter.isActive,
                    onOpenSearch = { isSearchOpen = true },
                    onOpenFilter = { isFilterOpen = true },
                    onEnable = { launchImeSettings(context) },
                    onSwitch = { launchImePicker(context) }
                )
            }
        },
        bottomBar = {
            NavigationBar {
                ZeeboardNavItem(
                    selected = activeTab == TAB_HISTORY,
                    label = "History",
                    badgeCount = historyBadge,
                    activeIcon = { Icon(Icons.Filled.History, contentDescription = null) },
                    inactiveIcon = { Icon(Icons.Outlined.History, contentDescription = null) },
                    onClick = { selectTab(TAB_HISTORY) }
                )
                ZeeboardNavItem(
                    selected = activeTab == TAB_DELETED,
                    label = "Deleted",
                    badgeCount = deletedBadge,
                    activeIcon = { Icon(Icons.Filled.DeleteSweep, contentDescription = null) },
                    inactiveIcon = { Icon(Icons.Outlined.DeleteSweep, contentDescription = null) },
                    onClick = { selectTab(TAB_DELETED) }
                )
                ZeeboardNavItem(
                    selected = activeTab == TAB_CLIPBOARD,
                    label = "Clipboard",
                    badgeCount = clipboardBadge,
                    activeIcon = { Icon(Icons.Filled.ContentPaste, contentDescription = null) },
                    inactiveIcon = { Icon(Icons.Outlined.ContentPaste, contentDescription = null) },
                    onClick = { selectTab(TAB_CLIPBOARD) }
                )
                ZeeboardNavItem(
                    selected = activeTab == TAB_THEMES,
                    label = "Themes",
                    badgeCount = 0,
                    activeIcon = { Icon(Icons.Filled.Palette, contentDescription = null) },
                    inactiveIcon = { Icon(Icons.Outlined.Palette, contentDescription = null) },
                    onClick = { selectTab(TAB_THEMES) }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding: PaddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedVisibility(visible = keyboardState != KeyboardState.ACTIVE) {
                KeyboardSetupCard(
                    state = keyboardState,
                    onAction = {
                        if (keyboardState == KeyboardState.DISABLED) {
                            launchImeSettings(context)
                        } else {
                            launchImePicker(context)
                        }
                    }
                )
            }

            if (supportsFilter && (dateRange.isActive || timeFilter.isActive)) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (dateRange.fromTs != null) {
                        item {
                            val endTs = dateRange.toTs ?: dateRange.fromTs
                            InputChip(
                                selected = true,
                                onClick = { vm.clearDateRange() },
                                label = {
                                    Text("${formatDateOnly(dateRange.fromTs!!)} - ${formatDateOnly(endTs!!)}")
                                },
                                trailingIcon = {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Remove date filter",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                    if (timeFilter.isActive) {
                        item {
                            val chipText = if (timeFilter.mode == TimeFilterMode.CUSTOM) {
                                "After ${formatMinutesOfDay(timeFilter.afterMinutes)}"
                            } else {
                                timeFilter.mode.label
                            }
                            InputChip(
                                selected = true,
                                onClick = { vm.setTimeFilter(TimeFilter()) },
                                label = { Text(chipText) },
                                trailingIcon = {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Remove time filter",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }

            Crossfade(
                targetState = activeTab,
                label = "zeeboard_tab_transition",
                modifier = Modifier.weight(1f)
            ) { currentTab ->
                when (currentTab) {
                    TAB_HISTORY -> HistoryScreen(
                        vm = vm,
                        host = undoHost,
                        sessions = sessions,
                        selection = selectedKeys,
                        hasActiveFilter = anyFilterActive
                    )
                    TAB_DELETED -> DeletedScreen(
                        vm = vm,
                        host = undoHost,
                        items = deletedItems,
                        selection = selectedKeys,
                        hasActiveFilter = anyFilterActive
                    )
                    TAB_CLIPBOARD -> ClipboardScreen(
                        vm = vm,
                        host = undoHost,
                        clips = clipboardItems,
                        selection = selectedKeys,
                        tierFilter = clipboardFilter,
                        hasSearch = searchQuery.isNotBlank()
                    )
                    else -> ThemesScreen(
                        currentTheme = themeConfig,
                        onPreset = { preset -> coroutineScope.launch { app.themePreferences.setPreset(preset) } },
                        onShowNumberRow = { show -> coroutineScope.launch { app.themePreferences.setShowNumberRow(show) } },
                        onApplyCustom = { customConfig ->
                            coroutineScope.launch { app.themePreferences.saveCustomTheme(customConfig) }
                            undoHost.announce("Custom theme applied")
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MainAppBar(
    scrollBehavior: TopAppBarScrollBehavior,
    canSearch: Boolean,
    canFilter: Boolean,
    isFilterActive: Boolean,
    onOpenSearch: () -> Unit,
    onOpenFilter: () -> Unit,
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
            if (canSearch) {
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Filled.Search, contentDescription = "Search")
                }
            }
            if (canFilter) {
                IconButton(onClick = onOpenFilter) {
                    BadgedBox(badge = { if (isFilterActive) Badge() }) {
                        Icon(Icons.Filled.FilterList, contentDescription = "Filter")
                    }
                }
            }
            TextButton(onClick = onEnable, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text("Enable")
            }
            TextButton(onClick = onSwitch, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text("Switch")
            }
        }
    )
}

@Composable
private fun SearchAppBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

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
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
        },
        actions = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                }
            }
        }
    )
}

@Composable
private fun SelectionAppBar(
    selectedCount: Int,
    onCancel: () -> Unit,
    onSelectAll: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
        ),
        navigationIcon = {
            IconButton(onClick = onCancel) {
                Icon(Icons.Filled.Close, contentDescription = "Cancel selection")
            }
        },
        title = { Text("$selectedCount selected") },
        actions = {
            IconButton(onClick = onSelectAll) {
                Icon(Icons.Filled.SelectAll, contentDescription = "Select all")
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete")
            }
        }
    )
}

@Composable
private fun RowScope.ZeeboardNavItem(
    selected: Boolean,
    label: String,
    badgeCount: Int,
    activeIcon: @Composable () -> Unit,
    inactiveIcon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = {
            BadgedBox(
                badge = {
                    if (badgeCount > 0) {
                        Badge { Text(if (badgeCount > 99) "99+" else badgeCount.toString()) }
                    }
                }
            ) {
                if (selected) activeIcon() else inactiveIcon()
            }
        },
        label = { Text(label) }
    )
}

@Composable
private fun KeyboardSetupCard(
    state: KeyboardState,
    onAction: () -> Unit
) {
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
                text = if (state == KeyboardState.DISABLED) {
                    "Zeeboard isn't enabled yet"
                } else {
                    "Zeeboard isn't your active keyboard"
                },
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onAction) {
                Text(if (state == KeyboardState.DISABLED) "Enable" else "Switch")
            }
        }
    }
}
