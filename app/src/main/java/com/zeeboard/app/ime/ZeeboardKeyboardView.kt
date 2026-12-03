package com.zeeboard.app.ime

import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardCapslock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeeboard.app.data.ClipboardItemEntity
import com.zeeboard.app.data.ClipboardTier
import com.zeeboard.app.data.DeletedTextEntity
import com.zeeboard.app.data.TypingHistoryEntity
import com.zeeboard.app.theme.KeyboardThemeConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private enum class KeyboardPanel {
    KEYS,
    HISTORY,
    DELETED,
    CLIPBOARD
}

private enum class KeyLayer {
    ALPHA,
    SYMBOLS,
    SYMBOLS_ALT
}

private val KEY_HEIGHT = 46.dp
private val NUMBER_ROW_HEIGHT = 38.dp
private val ROW_GAP = 6.dp
private const val QUICK_RESTORE_TIMEOUT_MS = 20_000L

@Composable
fun ZeeboardKeyboardView(
    theme: KeyboardThemeConfig,
    typingHistory: List<TypingHistoryEntity>,
    deletedVault: List<DeletedTextEntity>,
    clipboardItems: List<ClipboardItemEntity>,
    quickRestoreDeleted: String?,
    isIncognito: Boolean,
    isSensitiveField: Boolean = false,
    imeAction: Int = EditorInfo.IME_ACTION_NONE,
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

    // The quick-restore pill disappears on its own so it never lingers in an unrelated field.
    LaunchedEffect(quickRestoreDeleted) {
        if (quickRestoreDeleted != null) {
            delay(QUICK_RESTORE_TIMEOUT_MS)
            onDismissQuickRestore()
        }
    }

    // Every panel is exactly as tall as the key grid so the keyboard never jumps when switching tabs.
    val gridHeight: Dp = (if (theme.showNumberRow) NUMBER_ROW_HEIGHT + ROW_GAP else 0.dp) +
        KEY_HEIGHT * 4 + ROW_GAP * 3

    val isLoggingPaused = isIncognito || isSensitiveField

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(theme.backgroundColor)
            .navigationBarsPadding()
            .padding(bottom = 4.dp)
    ) {
        KeyboardToolbar(
            theme = theme,
            activePanel = activePanel,
            quickRestoreDeleted = quickRestoreDeleted,
            isIncognito = isIncognito,
            isLoggingPaused = isLoggingPaused,
            onSelectPanel = { panel ->
                activePanel = if (panel == KeyboardPanel.KEYS || activePanel == panel) KeyboardPanel.KEYS else panel
            },
            onToggleIncognito = onToggleIncognito,
            onRestore = {
                quickRestoreDeleted?.let { onCommitText(it) }
                onDismissQuickRestore()
            },
            onDismissQuickRestore = onDismissQuickRestore,
            onOpenCompanionApp = onOpenCompanionApp
        )

        when (activePanel) {
            KeyboardPanel.KEYS -> {
                QwertyKeyGrid(
                    theme = theme,
                    layer = keyLayer,
                    isShifted = isShifted || isCapsLock,
                    isCapsLock = isCapsLock,
                    imeAction = imeAction,
                    onKeyPress = { char ->
                        onCommitText(char)
                        if (isShifted && !isCapsLock) isShifted = false
                    },
                    onToggleShiftOrAltSymbols = {
                        when (keyLayer) {
                            KeyLayer.ALPHA -> {
                                if (isShifted) {
                                    isCapsLock = true
                                    isShifted = false
                                } else if (isCapsLock) {
                                    isCapsLock = false
                                } else {
                                    isShifted = true
                                }
                            }
                            KeyLayer.SYMBOLS -> keyLayer = KeyLayer.SYMBOLS_ALT
                            KeyLayer.SYMBOLS_ALT -> keyLayer = KeyLayer.SYMBOLS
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
                DrawerList(
                    title = "Typing History",
                    count = typingHistory.size,
                    theme = theme,
                    height = gridHeight,
                    emptyText = "No typing history saved yet."
                ) {
                    items(typingHistory, key = { it.id }) { item ->
                        DrawerRowCard(
                            header = "${item.appLabel} • ${formatTime(item.timestamp)}",
                            body = item.text,
                            theme = theme,
                            onClick = { onCommitText(item.text) }
                        ) {
                            DrawerTextAction(label = "Replace", theme = theme) { onReplaceAllText(item.text) }
                        }
                    }
                }
            }

            KeyboardPanel.DELETED -> {
                DrawerList(
                    title = "Deleted Vault",
                    count = deletedVault.size,
                    theme = theme,
                    height = gridHeight,
                    emptyText = "No large deletions recorded yet."
                ) {
                    items(deletedVault, key = { it.id }) { item ->
                        DrawerRowCard(
                            header = "${item.appLabel} • ${formatTime(item.timestamp)}",
                            body = item.deletedText,
                            theme = theme,
                            onClick = { onCommitText(item.deletedText) }
                        ) {}
                    }
                }
            }

            KeyboardPanel.CLIPBOARD -> {
                DrawerList(
                    title = "Clipboard",
                    count = clipboardItems.size,
                    theme = theme,
                    height = gridHeight,
                    emptyText = "Clipboard is empty."
                ) {
                    items(clipboardItems, key = { it.id }) { clip ->
                        val isPinned = clip.tier == ClipboardTier.PINNED
                        DrawerRowCard(
                            header = if (isPinned) "Pinned" else "Recent • ${formatTime(clip.timestamp)}",
                            body = clip.text,
                            theme = theme,
                            highlighted = isPinned,
                            onClick = { onCommitText(clip.text) }
                        ) {
                            DrawerIconAction(
                                icon = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                description = if (isPinned) "Unpin" else "Pin",
                                tint = if (isPinned) theme.accentColor else theme.keyTextColor.copy(alpha = 0.6f)
                            ) { onTogglePinClip(clip.id, isPinned) }
                            DrawerIconAction(
                                icon = Icons.Filled.Archive,
                                description = "Move to Saved Vault",
                                tint = theme.keyTextColor.copy(alpha = 0.7f)
                            ) { onSaveClipToVault(clip.id) }
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────────── Toolbar ─────────────────────────────

@Composable
private fun KeyboardToolbar(
    theme: KeyboardThemeConfig,
    activePanel: KeyboardPanel,
    quickRestoreDeleted: String?,
    isIncognito: Boolean,
    isLoggingPaused: Boolean,
    onSelectPanel: (KeyboardPanel) -> Unit,
    onToggleIncognito: () -> Unit,
    onRestore: () -> Unit,
    onDismissQuickRestore: () -> Unit,
    onOpenCompanionApp: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ToolbarTabButton(
                icon = Icons.Filled.Keyboard,
                contentDescription = "Keyboard",
                selected = activePanel == KeyboardPanel.KEYS,
                theme = theme,
                onClick = { onSelectPanel(KeyboardPanel.KEYS) }
            )
            ToolbarTabButton(
                icon = Icons.Filled.History,
                contentDescription = "Typing History",
                selected = activePanel == KeyboardPanel.HISTORY,
                theme = theme,
                onClick = { onSelectPanel(KeyboardPanel.HISTORY) }
            )
            ToolbarTabButton(
                icon = Icons.Filled.DeleteSweep,
                contentDescription = "Deleted Vault",
                selected = activePanel == KeyboardPanel.DELETED,
                theme = theme,
                onClick = { onSelectPanel(KeyboardPanel.DELETED) }
            )
            ToolbarTabButton(
                icon = Icons.Filled.ContentPaste,
                contentDescription = "Clipboard",
                selected = activePanel == KeyboardPanel.CLIPBOARD,
                theme = theme,
                onClick = { onSelectPanel(KeyboardPanel.CLIPBOARD) }
            )
        }

        if (quickRestoreDeleted != null) {
            Surface(
                shape = CircleShape,
                color = theme.accentColor.copy(alpha = 0.2f),
                modifier = Modifier.widthIn(max = 128.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clickable(onClick = onRestore)
                        .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Restore,
                        contentDescription = "Restore Deleted",
                        tint = theme.accentColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Restore (${quickRestoreDeleted.length})",
                        color = theme.accentColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Dismiss Restore",
                        tint = theme.accentColor,
                        modifier = Modifier
                            .size(15.dp)
                            .clickable(onClick = onDismissQuickRestore)
                    )
                }
            }
        } else if (isLoggingPaused) {
            Surface(
                shape = CircleShape,
                color = theme.accentColor.copy(alpha = 0.18f),
                modifier = Modifier.clickable(enabled = isIncognito, onClick = onToggleIncognito)
            ) {
                Text(
                    text = "Paused",
                    color = theme.accentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onToggleIncognito, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Filled.VisibilityOff,
                    contentDescription = if (isIncognito) "Resume Logging" else "Pause Logging",
                    tint = if (isIncognito) theme.accentColor else theme.keyTextColor.copy(alpha = 0.65f),
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onOpenCompanionApp, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Open Zeeboard App",
                    tint = theme.keyTextColor.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ToolbarTabButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    theme: KeyboardThemeConfig,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .size(34.dp)
            .clip(CircleShape)
            .background(if (selected) theme.accentColor.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) theme.accentColor else theme.keyTextColor.copy(alpha = 0.75f),
            modifier = Modifier.size(18.dp)
        )
    }
}

// ───────────────────────────── Key layers ─────────────────────────────

private data class LayerRows(
    val row1: List<String>,
    val row2: List<String>,
    val row3: List<String>
)

private val DIGITS = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")

/**
 * Every ASCII punctuation mark stays reachable whether or not the dedicated number row is on.
 * Without the number row the digits move to the top row of the symbol layer, like Gboard.
 */
private fun layerRows(layer: KeyLayer, hasNumberRow: Boolean): LayerRows = when (layer) {
    KeyLayer.ALPHA -> LayerRows(
        row1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        row2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
        row3 = listOf("z", "x", "c", "v", "b", "n", "m")
    )
    KeyLayer.SYMBOLS -> if (hasNumberRow) {
        LayerRows(
            row1 = listOf("@", "#", "\$", "_", "&", "-", "+", "(", ")", "/"),
            row2 = listOf("*", "\"", "'", ":", ";", "!", "?", "~", "`"),
            row3 = listOf("%", "^", "=", "{", "}", "[", "]")
        )
    } else {
        LayerRows(
            row1 = DIGITS,
            row2 = listOf("@", "#", "\$", "_", "&", "-", "+", "(", ")", "/"),
            row3 = listOf("*", "\"", "'", ":", ";", "!", "?")
        )
    }
    KeyLayer.SYMBOLS_ALT -> if (hasNumberRow) {
        LayerRows(
            row1 = listOf("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "∆"),
            row2 = listOf("£", "¢", "€", "¥", "^", "°", "=", "{", "}"),
            row3 = listOf("\\", "©", "®", "™", "✓", "<", ">")
        )
    } else {
        LayerRows(
            row1 = listOf("~", "`", "|", "%", "^", "=", "{", "}", "[", "]"),
            row2 = listOf("£", "¢", "€", "¥", "°", "•", "√", "π", "÷", "×"),
            row3 = listOf("\\", "<", ">", "©", "®", "™", "✓")
        )
    }
}

@Composable
private fun QwertyKeyGrid(
    theme: KeyboardThemeConfig,
    layer: KeyLayer,
    isShifted: Boolean,
    isCapsLock: Boolean,
    imeAction: Int,
    onKeyPress: (String) -> Unit,
    onToggleShiftOrAltSymbols: () -> Unit,
    onToggleLayer: () -> Unit,
    onBackspace: () -> Unit,
    onBackspaceWordSwipe: () -> Unit,
    onSpaceScrub: (Int) -> Unit,
    onEnter: () -> Unit
) {
    val rows = layerRows(layer, theme.showNumberRow)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val isAlpha = layer == KeyLayer.ALPHA

    fun display(raw: String): String = if (isShifted && isAlpha) raw.uppercase() else raw

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(ROW_GAP)
    ) {
        if (theme.showNumberRow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DIGITS.forEach { num ->
                    TextKey(
                        label = num,
                        theme = theme,
                        isSpecial = false,
                        height = NUMBER_ROW_HEIGHT,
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
            rows.row1.forEach { raw ->
                val ch = display(raw)
                TextKey(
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
                .padding(horizontal = if (rows.row2.size < 10) 14.dp else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            rows.row2.forEach { raw ->
                val ch = display(raw)
                TextKey(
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
            val shiftIcon = when {
                !isAlpha -> null
                isCapsLock -> Icons.Filled.KeyboardCapslock
                else -> Icons.Filled.KeyboardArrowUp
            }
            // The secondary symbol layer key is literally labelled =\< (a backslash inside the string).
            val shiftLabel = when (layer) {
                KeyLayer.ALPHA -> ""
                KeyLayer.SYMBOLS -> "=\\<"
                KeyLayer.SYMBOLS_ALT -> "?123"
            }

            TextKey(
                label = shiftLabel,
                icon = shiftIcon,
                theme = theme,
                isSpecial = true,
                isHighlighted = isAlpha && (isCapsLock || isShifted),
                modifier = Modifier.weight(1.35f),
                onDown = onToggleShiftOrAltSymbols
            )

            rows.row3.forEach { raw ->
                val ch = display(raw)
                TextKey(
                    label = ch,
                    theme = theme,
                    isSpecial = false,
                    modifier = Modifier.weight(1f),
                    onDown = { onKeyPress(ch) }
                )
            }

            val latestBackspace = rememberUpdatedState(onBackspace)
            val latestWordSwipe = rememberUpdatedState(onBackspaceWordSwipe)
            KeyBase(
                theme = theme,
                baseColor = theme.specialKeyFillColor,
                modifier = Modifier.weight(1.35f),
                gesture = { setPressed ->
                    backspaceGesture(
                        haptics = haptics,
                        scope = scope,
                        setPressed = setPressed,
                        onBackspace = { latestBackspace.value() },
                        onWordSwipe = { latestWordSwipe.value() }
                    )
                }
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
            TextKey(
                label = if (isAlpha) "?123" else "ABC",
                theme = theme,
                isSpecial = true,
                modifier = Modifier.weight(1.4f),
                onDown = onToggleLayer
            )
            TextKey(
                label = ",",
                theme = theme,
                isSpecial = true,
                modifier = Modifier.weight(1f),
                onDown = { onKeyPress(",") }
            )

            val latestKeyPress = rememberUpdatedState(onKeyPress)
            val latestScrub = rememberUpdatedState(onSpaceScrub)
            val touchSlop = LocalViewConfiguration.current.touchSlop
            KeyBase(
                theme = theme,
                baseColor = theme.keyFillColor,
                modifier = Modifier.weight(4.4f),
                gesture = { setPressed ->
                    spaceGesture(
                        haptics = haptics,
                        touchSlop = touchSlop,
                        setPressed = setPressed,
                        onSpace = { latestKeyPress.value(" ") },
                        onScrub = { steps -> latestScrub.value(steps) }
                    )
                }
            ) {
                Text(
                    text = "Zeeboard",
                    color = theme.keyTextColor.copy(alpha = 0.45f),
                    fontSize = 12.sp
                )
            }

            TextKey(
                label = ".",
                theme = theme,
                isSpecial = true,
                modifier = Modifier.weight(1f),
                onDown = { onKeyPress(".") }
            )

            val enterIcon = when (imeAction) {
                EditorInfo.IME_ACTION_SEARCH -> Icons.Filled.Search
                EditorInfo.IME_ACTION_SEND -> Icons.AutoMirrored.Filled.Send
                EditorInfo.IME_ACTION_DONE -> Icons.Filled.Done
                else -> Icons.AutoMirrored.Filled.KeyboardReturn
            }
            val onAccent = if (theme.accentColor.luminance() > 0.5f) Color.Black else Color.White
            val latestEnter = rememberUpdatedState(onEnter)
            KeyBase(
                theme = theme,
                baseColor = theme.accentColor,
                pressTint = onAccent,
                modifier = Modifier.weight(1.5f),
                gesture = { setPressed ->
                    keyTapGesture(haptics, setPressed) { latestEnter.value() }
                }
            ) {
                Icon(
                    imageVector = enterIcon,
                    contentDescription = "Enter",
                    tint = onAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

// ───────────────────────────── Key primitives ─────────────────────────────

/**
 * Shared key surface: one shape, one border rule and one pressed-state rule for *every* key
 * (letters, shift, backspace, space and enter) so the keyboard feels uniform.
 */
@Composable
private fun KeyBase(
    theme: KeyboardThemeConfig,
    baseColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = KEY_HEIGHT,
    isHighlighted: Boolean = false,
    pressTint: Color = theme.accentColor,
    gesture: suspend PointerInputScope.(setPressed: (Boolean) -> Unit) -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(theme.keyCornerRadiusDp.dp)
    val fill = when {
        pressed -> lerp(baseColor, pressTint, 0.38f)
        isHighlighted -> lerp(baseColor, theme.accentColor, 0.3f)
        else -> baseColor
    }
    val latestGesture = rememberUpdatedState(gesture)

    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(fill)
            .then(
                if (theme.showKeyBorders) {
                    Modifier.border(1.dp, theme.keyTextColor.copy(alpha = 0.14f), shape)
                } else {
                    Modifier
                }
            )
            .pointerInput(Unit) {
                latestGesture.value.invoke(this) { isDown -> pressed = isDown }
            },
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
private fun TextKey(
    label: String,
    theme: KeyboardThemeConfig,
    isSpecial: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = KEY_HEIGHT,
    isHighlighted: Boolean = false,
    icon: ImageVector? = null,
    onDown: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val latestOnDown = rememberUpdatedState(onDown)

    KeyBase(
        theme = theme,
        baseColor = if (isSpecial) theme.specialKeyFillColor else theme.keyFillColor,
        modifier = modifier,
        height = height,
        isHighlighted = isHighlighted,
        gesture = { setPressed ->
            keyTapGesture(haptics, setPressed) { latestOnDown.value() }
        }
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = label.ifEmpty { "Shift" },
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

/** Fires on touch-down (not on release) for the lowest possible typing latency. */
private suspend fun PointerInputScope.keyTapGesture(
    haptics: HapticFeedback,
    setPressed: (Boolean) -> Unit,
    onDown: () -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        setPressed(true)
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onDown()
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
        }
        setPressed(false)
    }
}

/** Tap deletes one character, hold repeats (accelerating), left-swipe deletes whole words. */
private suspend fun PointerInputScope.backspaceGesture(
    haptics: HapticFeedback,
    scope: CoroutineScope,
    setPressed: (Boolean) -> Unit,
    onBackspace: () -> Unit,
    onWordSwipe: () -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        setPressed(true)
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onBackspace()

        var isSwiping = false
        var swipeAccum = 0f
        val repeatJob = scope.launch {
            delay(380L)
            var repeats = 0
            while (!isSwiping) {
                onBackspace()
                repeats++
                delay(if (repeats > 12) 35L else 55L)
            }
        }

        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            swipeAccum += change.position.x - change.previousPosition.x
            if (swipeAccum < -45f) {
                isSwiping = true
                repeatJob.cancel()
                swipeAccum = 0f
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onWordSwipe()
            }
        }
        repeatJob.cancel()
        setPressed(false)
    }
}

/** Tap inserts a space; a horizontal drag scrubs the cursor one character per 18px. */
private suspend fun PointerInputScope.spaceGesture(
    haptics: HapticFeedback,
    touchSlop: Float,
    setPressed: (Boolean) -> Unit,
    onSpace: () -> Unit,
    onScrub: (Int) -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        setPressed(true)
        var totalDragX = 0f
        var scrubAccum = 0f
        var isScrubbing = false

        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                if (!isScrubbing) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSpace()
                }
                break
            }
            val dx = change.position.x - change.previousPosition.x
            totalDragX += dx
            if (!isScrubbing && abs(totalDragX) > touchSlop) {
                isScrubbing = true
                scrubAccum = totalDragX
            } else if (isScrubbing) {
                scrubAccum += dx
            }
            if (isScrubbing) {
                val stepPx = 18f
                val steps = (scrubAccum / stepPx).toInt()
                if (steps != 0) {
                    scrubAccum -= steps * stepPx
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onScrub(steps)
                }
                change.consume()
            }
        }
        setPressed(false)
    }
}

// ───────────────────────────── Drawers ─────────────────────────────

@Composable
private fun DrawerList(
    title: String,
    count: Int,
    theme: KeyboardThemeConfig,
    height: Dp,
    emptyText: String,
    content: LazyListScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .padding(horizontal = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = theme.accentColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
                shape = CircleShape,
                color = theme.accentColor.copy(alpha = 0.18f)
            ) {
                Text(
                    text = count.toString(),
                    color = theme.accentColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                )
            }
        }
        if (count == 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(text = emptyText, color = theme.keyTextColor.copy(alpha = 0.55f), fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                content = content
            )
        }
    }
}

@Composable
private fun DrawerRowCard(
    header: String,
    body: String,
    theme: KeyboardThemeConfig,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    actions: @Composable RowScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) lerp(theme.keyFillColor, theme.accentColor, 0.14f) else theme.keyFillColor,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = header,
                    color = theme.accentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = body,
                    color = theme.keyTextColor,
                    fontSize = 13.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            actions()
        }
    }
}

@Composable
private fun DrawerTextAction(label: String, theme: KeyboardThemeConfig, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = theme.accentColor.copy(alpha = 0.18f),
        modifier = Modifier
            .padding(start = 8.dp, end = 6.dp)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = theme.accentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun DrawerIconAction(
    icon: ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
    }
}

private fun formatTime(ts: Long): String {
    return SimpleDateFormat("MMM dd, hh:mm a", Locale.US).format(Date(ts))
}
