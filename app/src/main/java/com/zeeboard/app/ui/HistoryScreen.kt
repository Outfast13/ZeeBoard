@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.zeeboard.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zeeboard.app.data.SessionSummary
import com.zeeboard.app.data.TypingHistoryEntity
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen(
    vm: CompanionViewModel,
    host: UndoHost,
    sessions: List<SessionSummary>?,
    selection: Set<String>,
    hasActiveFilter: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var openSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    val inSelection = selection.isNotEmpty()

    Box(modifier = modifier.fillMaxSize()) {
        when {
            sessions == null -> LoadingPlaceholder()
            sessions.isEmpty() -> {
                if (hasActiveFilter) {
                    EmptyState(
                        title = "No matches",
                        subtitle = "Nothing in your typing history matches the current search or filters.",
                        faceIndex = 2
                    )
                } else {
                    EmptyState(
                        title = "No typing history yet",
                        subtitle = "Enable Zeeboard and start typing. Drafts save after a 1.5s pause and every 50s while you type.",
                        faceIndex = 0
                    )
                }
            }
            else -> {
                val grouped = remember(sessions) { sessions.groupBy { localDateOf(it.latest.timestamp) } }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 0.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    grouped.forEach { (date, dayEntries) ->
                        stickyHeader(key = "header-$date") {
                            DayHeader(formatDayHeader(dayEntries.first().latest.timestamp))
                        }
                        items(dayEntries, key = { it.latest.sessionId }) { summary ->
                            val key = summary.latest.sessionId
                            val selected = key in selection
                            SelectableCard(
                                selected = selected,
                                onClick = {
                                    if (inSelection) vm.toggleSelection(key) else openSessionId = key
                                },
                                onLongClick = { vm.toggleSelection(key) },
                                modifier = Modifier.animateItem()
                            ) {
                                Row(modifier = Modifier.padding(12.dp)) {
                                    Box {
                                        AppIconAvatar(
                                            packageName = summary.latest.packageName,
                                            label = summary.latest.appLabel
                                        )
                                        if (selected) {
                                            SelectionCheckBadge(modifier = Modifier.align(Alignment.BottomEnd))
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = summary.latest.appLabel,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = formatClock(summary.latest.timestamp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.size(4.dp))
                                        Text(
                                            text = summary.latest.text.take(400),
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (summary.versionCount > 1) {
                                                SmallTag("${summary.versionCount} versions")
                                            }
                                            Spacer(Modifier.weight(1f))
                                            if (!inSelection) {
                                                IconButton(
                                                    onClick = { copyToClipboard(context, summary.latest.text) },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Filled.ContentCopy,
                                                        contentDescription = "Copy",
                                                        modifier = Modifier.size(18.dp),
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        scope.launch {
                                                            val undo = vm.deleteSessions(listOf(key))
                                                            host.announce("Deleted from history", undo)
                                                        }
                                                    },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Delete,
                                                        contentDescription = "Delete",
                                                        modifier = Modifier.size(18.dp),
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    openSessionId?.let { sessionId ->
        RewindSheet(
            sessionId = sessionId,
            vm = vm,
            host = host,
            onDismiss = { openSessionId = null }
        )
    }
}

private fun triggerLabel(reason: String): String = when (reason) {
    "IDLE_1_5S" -> "Idle save"
    "ACTIVE_50S" -> "50s checkpoint"
    "SESSION_END" -> "Session end"
    else -> reason
}

/** Bottom sheet with the session timeline "rewind" slider. */
@Composable
private fun RewindSheet(
    sessionId: String,
    vm: CompanionViewModel,
    host: UndoHost,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timelineState by remember(sessionId) { vm.sessionTimeline(sessionId) }
        .collectAsStateWithLifecycle(initialValue = null)
    var rawIndex by remember { mutableFloatStateOf(Float.MAX_VALUE) }

    val timeline = timelineState
    LaunchedEffect(timeline) {
        if (timeline != null && timeline.isEmpty()) onDismiss()
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        if (timeline.isNullOrEmpty()) {
            Spacer(Modifier.size(96.dp))
            return@ModalBottomSheet
        }
        val position = rawIndex.toInt().coerceIn(0, timeline.lastIndex)
        val snapshot: TypingHistoryEntity = timeline[position]

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconAvatar(packageName = snapshot.packageName, label = snapshot.appLabel, size = 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = snapshot.appLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatFullDate(snapshot.timestamp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SmallTag(triggerLabel(snapshot.triggerReason))
            }

            Spacer(Modifier.size(16.dp))
            Text(
                text = "Session rewind • version ${position + 1} of ${timeline.size}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            if (timeline.size > 1) {
                Slider(
                    value = position.toFloat(),
                    onValueChange = { rawIndex = it },
                    valueRange = 0f..timeline.lastIndex.toFloat(),
                    steps = (timeline.size - 2).coerceAtLeast(0)
                )
            } else {
                Spacer(Modifier.size(8.dp))
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                SelectionContainer {
                    Text(
                        text = snapshot.text,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .heightIn(max = 240.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp)
                    )
                }
            }

            Spacer(Modifier.size(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(
                    onClick = { copyToClipboard(context, snapshot.text) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Copy")
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val undo = vm.deleteSnapshot(snapshot)
                            host.announce("Version deleted", undo)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Delete version")
                }
            }
        }
    }
}
