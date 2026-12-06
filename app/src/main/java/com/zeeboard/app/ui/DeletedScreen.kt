@file:OptIn(ExperimentalFoundationApi::class)

package com.zeeboard.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zeeboard.app.data.DeletedTextEntity
import kotlinx.coroutines.launch

@Composable
fun DeletedScreen(
    vm: CompanionViewModel,
    host: UndoHost,
    items: List<DeletedTextEntity>?,
    selection: Set<String>,
    hasActiveFilter: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var expandedIds by remember { mutableStateOf(setOf<Long>()) }
    val inSelection = selection.isNotEmpty()

    Box(modifier = modifier.fillMaxSize()) {
        when {
            items == null -> LoadingPlaceholder()
            items.isEmpty() -> {
                if (hasActiveFilter) {
                    EmptyState(
                        title = "No matches",
                        subtitle = "Nothing in the vault matches the current search or filters.",
                        faceIndex = 2
                    )
                } else {
                    EmptyState(
                        title = "Deleted Vault is empty",
                        subtitle = "Large erasures (10+ characters, including held backspace) are captured here so you can recover lost text.",
                        faceIndex = 1
                    )
                }
            }
            else -> {
                val grouped = remember(items) { items.groupBy { localDateOf(it.timestamp) } }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    grouped.forEach { (date, dayEntries) ->
                        stickyHeader(key = "deleted-header-$date") {
                            DayHeader(formatDayHeader(dayEntries.first().timestamp))
                        }
                        items(dayEntries, key = { it.id }) { item ->
                            val key = item.id.toString()
                            val selected = key in selection
                            val expanded = item.id in expandedIds
                            SelectableCard(
                                selected = selected,
                                onClick = {
                                    if (inSelection) {
                                        vm.toggleSelection(key)
                                    } else {
                                        expandedIds = if (expanded) expandedIds - item.id else expandedIds + item.id
                                    }
                                },
                                onLongClick = { vm.toggleSelection(key) },
                                modifier = Modifier.animateItem()
                            ) {
                                Row(modifier = Modifier.padding(12.dp)) {
                                    Box {
                                        AppIconAvatar(packageName = item.packageName, label = item.appLabel)
                                        if (selected) {
                                            SelectionCheckBadge(modifier = Modifier.align(Alignment.BottomEnd))
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = item.appLabel,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = formatClock(item.timestamp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.size(4.dp))
                                        Text(
                                            text = item.deletedText.take(400),
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = if (expanded) Int.MAX_VALUE else 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        AnimatedVisibility(visible = expanded && item.contextBefore.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 8.dp)
                                            ) {
                                                Column(modifier = Modifier.padding(10.dp)) {
                                                    Text(
                                                        text = "Field before deletion",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Spacer(Modifier.size(4.dp))
                                                    Text(
                                                        text = item.contextBefore,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 8,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            SmallTag(
                                                text = "${item.deletedText.length} chars",
                                                container = MaterialTheme.colorScheme.errorContainer,
                                                content = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                            Spacer(Modifier.weight(1f))
                                            if (!inSelection) {
                                                IconButton(
                                                    onClick = { copyToClipboard(context, item.deletedText) },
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
                                                            val undo = vm.deleteVaultItems(listOf(item.id))
                                                            host.announce("Removed from vault", undo)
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
}
