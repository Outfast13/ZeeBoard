@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.zeeboard.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zeeboard.app.data.ClipboardItemEntity
import com.zeeboard.app.data.ClipboardTier
import kotlinx.coroutines.launch

@Composable
fun ClipboardScreen(
    vm: CompanionViewModel,
    host: UndoHost,
    clips: List<ClipboardItemEntity>?,
    selection: Set<String>,
    tierFilter: ClipboardTier?,
    hasSearch: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val inSelection = selection.isNotEmpty()

    Column(modifier = modifier.fillMaxSize()) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(selected = tierFilter == null, onClick = { vm.setClipboardFilter(null) }, label = { Text("All") })
            }
            item {
                FilterChip(
                    selected = tierFilter == ClipboardTier.PINNED,
                    onClick = { vm.setClipboardFilter(ClipboardTier.PINNED) },
                    label = { Text("Pinned") }
                )
            }
            item {
                FilterChip(
                    selected = tierFilter == ClipboardTier.SAVED_VAULT,
                    onClick = { vm.setClipboardFilter(ClipboardTier.SAVED_VAULT) },
                    label = { Text("Saved Vault") }
                )
            }
            item {
                FilterChip(
                    selected = tierFilter == ClipboardTier.RECENT,
                    onClick = { vm.setClipboardFilter(ClipboardTier.RECENT) },
                    label = { Text("Recent") }
                )
            }
            item {
                AssistChip(
                    onClick = {
                        scope.launch {
                            val undo = vm.clearRecentClips()
                            host.announce("Recent clips cleared", undo)
                        }
                    },
                    label = { Text("Clear recent") },
                    leadingIcon = {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when {
                clips == null -> LoadingPlaceholder()
                clips.isEmpty() -> {
                    if (hasSearch || tierFilter != null) {
                        EmptyState(
                            title = "No matches",
                            subtitle = "No clips match this search or tier filter.",
                            faceIndex = 2
                        )
                    } else {
                        EmptyState(
                            title = "No clipboard items",
                            subtitle = "Copied text shows up here while Zeeboard is your keyboard. Pin favorites or archive notes into the Saved Vault. Recent clips expire after 48 hours.",
                            faceIndex = 3
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(clips, key = { it.id }) { clip ->
                            val key = clip.id.toString()
                            val selected = key in selection
                            val isPinned = clip.tier == ClipboardTier.PINNED
                            val isVaulted = clip.tier == ClipboardTier.SAVED_VAULT

                            SelectableCard(
                                selected = selected,
                                onClick = { if (inSelection) vm.toggleSelection(key) else copyToClipboard(context, clip.text) },
                                onLongClick = { vm.toggleSelection(key) },
                                modifier = Modifier.animateItem()
                            ) {
                                Row(modifier = Modifier.padding(12.dp)) {
                                    Box {
                                        TierAvatar(tier = clip.tier)
                                        if (selected) {
                                            SelectionCheckBadge(modifier = Modifier.align(Alignment.BottomEnd))
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = clip.text.take(400),
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.size(6.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            SmallTag(
                                                text = tierLabel(clip.tier),
                                                container = when (clip.tier) {
                                                    ClipboardTier.PINNED -> MaterialTheme.colorScheme.primaryContainer
                                                    ClipboardTier.SAVED_VAULT -> MaterialTheme.colorScheme.tertiaryContainer
                                                    ClipboardTier.RECENT -> MaterialTheme.colorScheme.secondaryContainer
                                                },
                                                content = when (clip.tier) {
                                                    ClipboardTier.PINNED -> MaterialTheme.colorScheme.onPrimaryContainer
                                                    ClipboardTier.SAVED_VAULT -> MaterialTheme.colorScheme.onTertiaryContainer
                                                    ClipboardTier.RECENT -> MaterialTheme.colorScheme.onSecondaryContainer
                                                }
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = formatFullDate(clip.timestamp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (!inSelection) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                ClipAction(
                                                    icon = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                                    description = if (isPinned) "Unpin" else "Pin",
                                                    active = isPinned
                                                ) {
                                                    vm.setClipTier(clip.id, if (isPinned) ClipboardTier.RECENT else ClipboardTier.PINNED)
                                                }
                                                ClipAction(
                                                    icon = if (isVaulted) Icons.Filled.Unarchive else Icons.Filled.Archive,
                                                    description = if (isVaulted) "Move to Recent" else "Save to Vault",
                                                    active = isVaulted
                                                ) {
                                                    vm.setClipTier(clip.id, if (isVaulted) ClipboardTier.RECENT else ClipboardTier.SAVED_VAULT)
                                                }
                                                ClipAction(icon = Icons.Filled.ContentCopy, description = "Copy", active = false) {
                                                    copyToClipboard(context, clip.text)
                                                }
                                                ClipAction(icon = Icons.Filled.Delete, description = "Delete", active = false) {
                                                    scope.launch {
                                                        val undo = vm.deleteClips(listOf(clip.id))
                                                        host.announce("Clip deleted", undo)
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
}

@Composable
private fun ClipAction(icon: ImageVector, description: String, active: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier.size(18.dp),
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TierAvatar(tier: ClipboardTier) {
    val container: Color
    val content: Color
    val icon: ImageVector
    when (tier) {
        ClipboardTier.PINNED -> {
            container = MaterialTheme.colorScheme.primaryContainer
            content = MaterialTheme.colorScheme.onPrimaryContainer
            icon = Icons.Filled.PushPin
        }
        ClipboardTier.SAVED_VAULT -> {
            container = MaterialTheme.colorScheme.tertiaryContainer
            content = MaterialTheme.colorScheme.onTertiaryContainer
            icon = Icons.Filled.Archive
        }
        ClipboardTier.RECENT -> {
            container = MaterialTheme.colorScheme.secondaryContainer
            content = MaterialTheme.colorScheme.onSecondaryContainer
            icon = Icons.Filled.ContentPaste
        }
    }
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(container),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
    }
}
