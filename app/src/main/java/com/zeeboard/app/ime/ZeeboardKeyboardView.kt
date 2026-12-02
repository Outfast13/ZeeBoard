package com.zeeboard.app.ime

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardCapslock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeeboard.app.data.ClipboardItemEntity
import com.zeeboard.app.data.ClipboardTier
import com.zeeboard.app.data.DeletedTextEntity
import com.zeeboard.app.data.TypingHistoryEntity
import com.zeeboard.app.theme.KeyboardThemeConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class KeyboardPanel {
    KEYS,
    HISTORY,
    DELETED,
    CLIPBOARD
}

private enum class KeyLayer {
    ALPHA,
    SYMBOLS
}

@Composable
fun ZeeboardKeyboardView(
    theme: KeyboardThemeConfig,
    typingHistory: List<TypingHistoryEntity>,
    deletedVault: List<DeletedTextEntity>,
    clipboardItems: List<ClipboardItemEntity>,
    quickRestoreDeleted: String?,
    isIncognito: Boolean,
    onToggleIncognito: () -> Unit,
    onDismissQuickRestore: () -> Unit,
    onCommitText: (String) -> Unit,
    onDeleteBackward: () -> Unit,
    onDeleteWordBackward: () -> Unit,
    onCursorMove: (Int) -> Unit,
    onEnterAction: () -> Unit,
    onReplaceAllText: (String) -> Unit,
    onTogglePinClip: (Long, Boolean) -> Unit,
    onSaveClipToVault: (Long) -> Unit,
    onOpenCompanionApp: () -> Unit
) {
    var activePanel by remember { mutableStateOf(KeyboardPanel.KEYS) }
    var keyLayer by remember { mutableStateOf(KeyLayer.ALPHA) }
    var isShifted by remember { mutableStateOf(false) }
    var isCapsLock by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(theme.backgroundColor)
            .navigationBarsPadding()
            .padding(bottom = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ToolbarTabButton(
                    icon = Icons.Default.Keyboard,
                    selected = activePanel == KeyboardPanel.KEYS,
                    accent = theme.accentColor,
                    tint = theme.keyTextColor,
                    onClick = { activePanel = KeyboardPanel.KEYS }
                )
                ToolbarTabButton(
                    icon = Icons.Default.History,
                    selected = activePanel == KeyboardPanel.HISTORY,
                    accent = theme.accentColor,
                    tint = theme.keyTextColor,
                    onClick = {
                        activePanel = if (activePanel == KeyboardPanel.HISTORY) KeyboardPanel.KEYS else KeyboardPanel.HISTORY
                    }
                )
                ToolbarTabButton(
                    icon = Icons.Default.DeleteSweep,
                    selected = activePanel == KeyboardPanel.DELETED,
                    accent = theme.accentColor,
                    tint = theme.keyTextColor,
                    onClick = {
                        activePanel = if (activePanel == KeyboardPanel.DELETED) KeyboardPanel.KEYS else KeyboardPanel.DELETED
                    }
                )
                ToolbarTabButton(
                    icon = Icons.Default.ContentPaste,
                    selected = activePanel == KeyboardPanel.CLIPBOARD,
                    accent = theme.accentColor,
                    tint = theme.keyTextColor,
                    onClick = {
                        activePanel = if (activePanel == KeyboardPanel.CLIPBOARD) KeyboardPanel.KEYS else KeyboardPanel.CLIPBOARD
                    }
                )
            }

            if (quickRestoreDeleted != null) {
                Surface(
                    shape = CircleShape,
                    color = theme.accentColor.copy(alpha = 0.2f),
                    modifier = Modifier.clickable {
                        onCommitText(quickRestoreDeleted)
                        onDismissQuickRestore()
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restore,
                            contentDescription = "Restore Deleted",
                            tint = theme.accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Restore (${quickRestoreDeleted.length})",
                            color = theme.accentColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleIncognito, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Default.VisibilityOff,
                        contentDescription = "Incognito Pause",
                        tint = if (isIncognito) theme.accentColor else theme.keyTextColor.copy(alpha = 0.6f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onOpenCompanionApp, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Zeeboard App",
                        tint = theme.keyTextColor.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        when (activePanel) {
            KeyboardPanel.KEYS -> {
                QwertyKeyGrid(
                    theme = theme,
                    layer = keyLayer,
                    isShifted = isShifted || isCapsLock,
                    isCapsLock = isCapsLock,
                    onKeyPress = { char ->
                        onCommitText(char)
                        if (isShifted && !isCapsLock) isShifted = false
                    },
                    onToggleShift = {
                        if (isShifted) {
                            isCapsLock = true
                            isShifted = false
                        } else if (isCapsLock) {
                            isCapsLock = false
                        } else {
                            isShifted = true
                        }
                    },
                    onToggleLayer = {
                        keyLayer = if (keyLayer == KeyLayer.ALPHA) KeyLayer.SYMBOLS else KeyLayer.ALPHA
                    },
                    onBackspace = onDeleteBackward,
                    onBackspaceWordSwipe = onDeleteWordBackward,
                    onSpaceScrub = onCursorMove,
                    onEnter = onEnterAction
                )
            }

            KeyboardPanel.HISTORY -> {
                InKeyboardDrawerList(
                    title = "Typing History (1.5s Idle & 50s Active)",
                    theme = theme,
                    isEmpty = typingHistory.isEmpty(),
                    emptyText = "No typing history yet."
                ) {
                    items(typingHistory.take(40), key = { it.id }) { item ->
                        HistoryRowCard(
                            header = "${item.appLabel} • ${formatTime(item.timestamp)} • ${item.triggerReason}",
                            body = item.text,
                            theme = theme,
                            onInsert = { onCommitText(item.text) },
                            onReplace = { onReplaceAllText(item.text) }
                        )
                    }
                }
            }

            KeyboardPanel.DELETED -> {
                InKeyboardDrawerList(
                    title = "Deleted Text Vault (Accidental Erasures)",
                    theme = theme,
                    isEmpty = deletedVault.isEmpty(),
                    emptyText = "No accidentally deleted chunks recorded."
                ) {
                    items(deletedVault.take(40), key = { it.id }) { item ->
                        HistoryRowCard(
                            header = "${item.appLabel} • ${formatTime(item.timestamp)}",
                            body = item.deletedText,
                            theme = theme,
                            onInsert = { onCommitText(item.deletedText) },
                            onReplace = null
                        )
                    }
                }
            }

            KeyboardPanel.CLIPBOARD -> {
                InKeyboardDrawerList(
                    title = "Clipboard (Pinned & Recent)",
                    theme = theme,
                    isEmpty = clipboardItems.isEmpty(),
                    emptyText = "Clipboard is empty."
                ) {
                    items(clipboardItems, key = { it.id }) { clip ->
                        val isPinned = clip.tier == ClipboardTier.PINNED
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = theme.keyFillColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clickable { onCommitText(clip.text) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = clip.text,
                                    color = theme.keyTextColor,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onTogglePinClip(clip.id, isPinned) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PushPin,
                                        contentDescription = "Pin",
                                        tint = if (isPinned) theme.accentColor else theme.keyTextColor.copy(alpha = 0.5f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onSaveClipToVault(clip.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Archive,
                                        contentDescription = "Save to App Vault",
                                        tint = theme.keyTextColor.copy(alpha = 0.7f),
                                        modifier = Modifier.size(16.dp)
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

@Composable
private fun ToolbarTabButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .padding(horizontal = 3.dp)
            .size(34.dp)
            .clip(CircleShape)
            .background(if (selected) accent.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) accent else tint.copy(alpha = 0.75f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun QwertyKeyGrid(
    theme: KeyboardThemeConfig,
    layer: KeyLayer,
    isShifted: Boolean,
    isCapsLock: Boolean,
    onKeyPress: (String) -> Unit,
    onToggleShift: () -> Unit,
    onToggleLayer: () -> Unit,
    onBackspace: () -> Unit,
    onBackspaceWordSwipe: () -> Unit,
    onSpaceScrub: (Int) -> Unit,
    onEnter: () -> Unit
) {
    val numbers = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    val row1 = if (layer == KeyLayer.ALPHA) listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
               else listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/")
    val row2 = if (layer == KeyLayer.ALPHA) listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
               else listOf("*", "\"", "'", ":", ";", "!", "?", "~", "`")
    val row3 = if (layer == KeyLayer.ALPHA) listOf("z", "x", "c", "v", "b", "n", "m")
               else listOf("%", "^", "=", "{", "}", "[", "]")

    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (theme.showNumberRow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                numbers.forEach { num ->
                    FastKeyCap(
                        label = num,
                        theme = theme,
                        isSpecial = false,
                        heightDp = 38,
                        modifier = Modifier.weight(1f),
                        onDown = { onKeyPress(num) }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            row1.forEach { raw ->
                val ch = if (isShifted && layer == KeyLayer.ALPHA) raw.uppercase() else raw
                FastKeyCap(
                    label = ch,
                    theme = theme,
                    isSpecial = false,
                    modifier = Modifier.weight(1f),
                    onDown = { onKeyPress(ch) }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (layer == KeyLayer.ALPHA) 14.dp else 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            row2.forEach { raw ->
                val ch = if (isShifted && layer == KeyLayer.ALPHA) raw.uppercase() else raw
                FastKeyCap(
                    label = ch,
                    theme = theme,
                    isSpecial = false,
                    modifier = Modifier.weight(1f),
                    onDown = { onKeyPress(ch) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FastKeyCap(
                label = if (layer == KeyLayer.ALPHA) "" else "=\\<",
                icon = if (layer == KeyLayer.ALPHA) Icons.Default.KeyboardCapslock else null,
                theme = theme,
                isSpecial = true,
                isHighlighted = isCapsLock || isShifted,
                modifier = Modifier.weight(1.35f),
                onDown = onToggleShift
            )

            row3.forEach { raw ->
                val ch = if (isShifted && layer == KeyLayer.ALPHA) raw.uppercase() else raw
                FastKeyCap(
                    label = ch,
                    theme = theme,
                    isSpecial = false,
                    modifier = Modifier.weight(1f),
                    onDown = { onKeyPress(ch) }
                )
            }

            val haptics = LocalHapticFeedback.current
            var backspaceDragAccum by remember { mutableFloatStateOf(0f) }
            Box(
                modifier = Modifier
                    .weight(1.35f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(theme.keyCornerRadiusDp.dp))
                    .background(theme.specialKeyFillColor)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBackspace()
                            val repeatJob = scope.launch {
                                delay(380L)
                                while (true) {
                                    onBackspace()
                                    delay(55L)
                                }
                            }
                            do {
                                val event = awaitPointerEvent()
                            } while (event.changes.any { it.pressed })
                            repeatJob.cancel()
                        }
                    }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { backspaceDragAccum = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                backspaceDragAccum += dragAmount
                                if (backspaceDragAccum < -45f) {
                                    backspaceDragAccum = 0f
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onBackspaceWordSwipe()
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Backspace",
                    tint = theme.keyTextColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FastKeyCap(
                label = if (layer == KeyLayer.ALPHA) "?123" else "ABC",
                theme = theme,
                isSpecial = true,
                modifier = Modifier.weight(1.4f),
                onDown = onToggleLayer
            )
            FastKeyCap(
                label = ",",
                theme = theme,
                isSpecial = true,
                modifier = Modifier.weight(1f),
                onDown = { onKeyPress(",") }
            )

            var scrubAccum by remember { mutableFloatStateOf(0f) }
            val haptics = LocalHapticFeedback.current
            Box(
                modifier = Modifier
                    .weight(4.4f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(theme.keyCornerRadiusDp.dp))
                    .background(theme.keyFillColor)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { scrubAccum = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                scrubAccum += dragAmount
                                val stepPx = 18f
                                if (scrubAccum >= stepPx) {
                                    val steps = (scrubAccum / stepPx).toInt()
                                    scrubAccum -= steps * stepPx
                                    onCursorMove(steps)
                                } else if (scrubAccum <= -stepPx) {
                                    val steps = (scrubAccum / stepPx).toInt()
                                    scrubAccum -= steps * stepPx
                                    onCursorMove(steps)
                                }
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onKeyPress(" ")
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Zeeboard",
                    color = theme.keyTextColor.copy(alpha = 0.45f),
                    fontSize = 12.sp
                )
            }

            FastKeyCap(
                label = ".",
                theme = theme,
                isSpecial = true,
                modifier = Modifier.weight(1f),
                onDown = { onKeyPress(".") }
            )

            Box(
                modifier = Modifier
                    .weight(1.5f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(theme.keyCornerRadiusDp.dp))
                    .background(theme.accentColor)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            onEnter()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                    contentDescription = "Enter",
                    tint = theme.backgroundColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun FastKeyCap(
    label: String,
    theme: KeyboardThemeConfig,
    isSpecial: Boolean,
    modifier: Modifier = Modifier,
    heightDp: Int = 46,
    isHighlighted: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onDown: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val fill = when {
        isHighlighted -> theme.accentColor.copy(alpha = 0.3f)
        isSpecial -> theme.specialKeyFillColor
        else -> theme.keyFillColor
    }
    val shape = RoundedCornerShape(theme.keyCornerRadiusDp.dp)

    Box(
        modifier = modifier
            .height(heightDp.dp)
            .clip(shape)
            .background(fill)
            .then(
                if (theme.showKeyBorders) Modifier.border(1.dp, theme.keyTextColor.copy(alpha = 0.14f), shape)
                else Modifier
            )
            .pointerInput(label, isHighlighted) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDown()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isHighlighted) theme.accentColor else theme.keyTextColor,
                modifier = Modifier.size(20.dp)
            )
        } else {
            Text(
                text = label,
                color = if (isHighlighted) theme.accentColor else theme.keyTextColor,
                fontSize = if (isSpecial) 14.sp else 19.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun InKeyboardDrawerList(
    title: String,
    theme: KeyboardThemeConfig,
    isEmpty: Boolean,
    emptyText: String,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(235.dp)
            .padding(horizontal = 8.dp)
    ) {
        Text(
            text = title,
            color = theme.accentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(vertical = 4.dp)
        )
        if (isEmpty) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(text = emptyText, color = theme.keyTextColor.copy(alpha = 0.5f), fontSize = 13.sp)
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f), content = content)
        }
    }
}

@Composable
private fun HistoryRowCard(
    header: String,
    body: String,
    theme: KeyboardThemeConfig,
    onInsert: () -> Unit,
    onReplace: (() -> Unit)?
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = theme.keyFillColor,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clickable(onClick = onInsert)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = header,
                    color = theme.accentColor,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onReplace != null) {
                    Text(
                        text = "Replace",
                        color = theme.keyTextColor.copy(alpha = 0.75f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clickable(onClick = onReplace)
                            .padding(start = 8.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = body,
                color = theme.keyTextColor,
                fontSize = 13.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatTime(ts: Long): String {
    return SimpleDateFormat("MMM dd, hh:mm a", Locale.US).format(Date(ts))
}
