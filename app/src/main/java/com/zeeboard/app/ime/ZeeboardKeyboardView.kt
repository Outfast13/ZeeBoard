package com.zeeboard.app.ime

import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardCapslock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeeboard.app.data.ClipboardItemEntity
import com.zeeboard.app.data.DeletedTextEntity
import com.zeeboard.app.data.TypingHistoryEntity
import com.zeeboard.app.settings.KeyboardSettings
import com.zeeboard.app.settings.OneHandedMode
import com.zeeboard.app.theme.KeyboardThemeConfig
import com.zeeboard.app.theme.rememberResolvedTheme
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

internal enum class KeyboardPanel { KEYS, HISTORY, DELETED, CLIPBOARD, EMOJI, TEXT_EDIT }

private enum class KeyLayer { ALPHA, SYMBOLS, SYMBOLS_ALT }

private const val QUICK_RESTORE_TIMEOUT_MS = 20_000L

@Composable
fun ZeeboardKeyboardView(
    theme themeIn: KeyboardThemeConfig,
    settings: KeyboardSettings,
    keyboardKind: KeyboardKind,
    typingHistory: List<TypingHistoryEntity>,
    deletedVault: List<DeletedTextEntity>,
    clipboardItems: List<ClipboardItemEntity>,
    recentEmoji: List<String>,
    gifs: List<File>,
    suggestions: List<String>,
    currentWord: String,
    glideDecoder: GlideDecoder,
    quickRestoreDeleted: String?,
    isIncognito: Boolean,
    isSensitiveField: Boolean,
    imeAction: Int,
    shouldCapitalize: Boolean,
    voiceListening: Boolean,
    voiceMessage: String?,
    actions: KeyboardActions
) {
    val theme = rememberResolvedTheme(themeIn)
    var activePanel by remember { mutableStateOf(KeyboardPanel.KEYS) }
    var keyLayer by remember { mutableStateOf(KeyLayer.ALPHA) }
    var isShifted by remember { mutableStateOf(false) }
    var isCapsLock by remember { mutableStateOf(false) }

    LaunchedEffect(quickRestoreDeleted) {
        if (quickRestoreDeleted != null) {
            delay(QUICK_RESTORE_TIMEOUT_MS)
            actions.dismissQuickRestore()
        }
    }
    LaunchedEffect(shouldCapitalize) {
        if (shouldCapitalize && !isCapsLock && keyLayer == KeyLayer.ALPHA) isShifted = true
    }

    val keyHeight = theme.keyHeightDp.dp * settings.heightScale
    val numberRowHeight = (theme.keyHeightDp * 0.82f).dp * settings.heightScale
    val gridHeight: Dp = (if (theme.showNumberRow) numberRowHeight + theme.rowGapDp.dp else 0.dp) +
        keyHeight * 4 + theme.rowGapDp.dp * 3

    val scope = rememberCoroutineScope()
    val geometry = remember { KeyGeometry() }
    val preview = remember { KeyPreviewState() }
    val trail = remember { mutableStateListOf<Offset>() }
    val decoder = glideDecoder
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val env = remember(settings, actions, keyHeight, touchSlop, decoder) {
        KeyEnv(settings, actions, scope, geometry, preview, trail, decoder, keyHeight, touchSlop)
    }
    env.shifted = isShifted || isCapsLock

    val alignment = when (settings.oneHanded) {
        OneHandedMode.LEFT -> Alignment.BottomStart
        OneHandedMode.RIGHT -> Alignment.BottomEnd
        OneHandedMode.OFF -> Alignment.BottomCenter
    }
    val widthFraction = if (settings.oneHanded == OneHandedMode.OFF) 1f else 0.84f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(theme.backgroundColor)
    ) {
        Column(
            modifier = Modifier
                .align(alignment)
                .fillMaxWidth(widthFraction)
                .navigationBarsPadding()
                .padding(bottom = 4.dp + settings.bottomPaddingDp.dp)
        ) {
            if (activePanel == KeyboardPanel.TEXT_EDIT) {
                TextEditingPanel(
                    theme = theme,
                    env = env,
                    height = gridHeight + 44.dp,
                    onClose = { activePanel = KeyboardPanel.KEYS }
                )
            } else if (activePanel == KeyboardPanel.KEYS && settings.showSuggestions && suggestions.isNotEmpty()) {
                SuggestionStrip(theme, currentWord, suggestions, actions)
            } else KeyboardToolbar(
                theme = theme,
                settings = settings,
                activePanel = activePanel,
                quickRestoreDeleted = quickRestoreDeleted,
                isIncognito = isIncognito,
                isLoggingPaused = isIncognito || isSensitiveField,
                voiceListening = voiceListening,
                voiceMessage = voiceMessage,
                actions = actions,
                onSelectPanel = { panel ->
                    activePanel = if (panel == KeyboardPanel.KEYS || activePanel == panel) KeyboardPanel.KEYS else panel
                }
            )

            when (activePanel) {
                KeyboardPanel.TEXT_EDIT -> Unit
                KeyboardPanel.KEYS -> {
                    if (keyboardKind == KeyboardKind.NUMBER || keyboardKind == KeyboardKind.PHONE) {
                        NumericPad(theme, env, keyboardKind, imeAction, gridHeight)
                    } else {
                        QwertyKeyGrid(
                            theme = theme,
                            env = env,
                            kind = keyboardKind,
                            layer = keyLayer,
                            isShifted = isShifted || isCapsLock,
                            isCapsLock = isCapsLock,
                            imeAction = imeAction,
                            numberRowHeight = numberRowHeight,
                            onKeyPress = { char ->
                                actions.commitText(char)
                                if (isShifted && !isCapsLock) isShifted = false
                            },
                            onToggleShift = {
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
                            onOpenEmoji = { activePanel = KeyboardPanel.EMOJI }
                        )
                    }
                }
                KeyboardPanel.EMOJI -> EmojiPanel(
                    theme = theme,
                    env = env,
                    height = gridHeight,
                    recent = recentEmoji,
                    gifs = gifs,
                    onClose = { activePanel = KeyboardPanel.KEYS }
                )
                KeyboardPanel.HISTORY -> HistoryDrawer(theme, gridHeight, typingHistory, actions)
                KeyboardPanel.DELETED -> DeletedDrawer(theme, gridHeight, deletedVault, actions)
                KeyboardPanel.CLIPBOARD -> ClipboardDrawer(theme, gridHeight, clipboardItems, actions)
            }
        }

        // Overlay: glide trail + enlarged key preview bubble. It never consumes touches.
        Box(
            modifier = Modifier
                .matchParentSize()
                .onGloballyPositioned { geometry.overlayOrigin = it.positionInWindow() }
                .onSizeChanged { geometry.overlaySize = it }
        ) {
            if (trail.size > 1) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val path = Path()
                    trail.forEachIndexed { i, p ->
                        val x = p.x - geometry.overlayOrigin.x
                        val y = p.y - geometry.overlayOrigin.y
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = theme.accentColor.copy(alpha = 0.75f),
                        style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
            val label = preview.label
            if (label != null && settings.keyPreview) {
                val rect = preview.rect
                Box(
                    modifier = Modifier
                        .offset {
                            val w = 58.dp.roundToPx()
                            val h = 66.dp.roundToPx()
                            val maxX = max(0, geometry.overlaySize.width - w)
                            val x = (rect.center.x - geometry.overlayOrigin.x - w / 2f).roundToInt().coerceIn(0, maxX)
                            val y = (rect.top - geometry.overlayOrigin.y - h - 4.dp.roundToPx()).roundToInt().coerceAtLeast(0)
                            IntOffset(x, y)
                        }
                        .size(58.dp, 66.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(lerp(theme.keyFillColor, theme.accentColor, 0.22f))
                        .border(1.dp, theme.accentColor.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = theme.keyTextColor,
                        fontSize = (32 * settings.labelScale).sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

// ───────────────────────────── Toolbar ─────────────────────────────

@Composable
private fun KeyboardToolbar(
    theme: KeyboardThemeConfig,
    settings: KeyboardSettings,
    activePanel: KeyboardPanel,
    quickRestoreDeleted: String?,
    isIncognito: Boolean,
    isLoggingPaused: Boolean,
    voiceListening: Boolean,
    voiceMessage: String?,
    actions: KeyboardActions,
    onSelectPanel: (KeyboardPanel) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToolbarButton(Icons.Filled.Keyboard, "Keyboard", activePanel == KeyboardPanel.KEYS, theme) {
            onSelectPanel(KeyboardPanel.KEYS)
        }
        ToolbarButton(Icons.Filled.History, "Typing History", activePanel == KeyboardPanel.HISTORY, theme) {
            onSelectPanel(KeyboardPanel.HISTORY)
        }
        ToolbarButton(Icons.Filled.DeleteSweep, "Deleted Vault", activePanel == KeyboardPanel.DELETED, theme) {
            onSelectPanel(KeyboardPanel.DELETED)
        }
        ToolbarButton(Icons.Filled.ContentPaste, "Clipboard", activePanel == KeyboardPanel.CLIPBOARD, theme) {
            onSelectPanel(KeyboardPanel.CLIPBOARD)
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                voiceMessage != null -> Surface(shape = CircleShape, color = theme.accentColor.copy(alpha = 0.2f)) {
                    Text(
                        text = voiceMessage,
                        color = theme.accentColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                quickRestoreDeleted != null -> Surface(shape = CircleShape, color = theme.accentColor.copy(alpha = 0.2f)) {
                    Row(
                        modifier = Modifier
                            .clickable {
                                actions.commitText(quickRestoreDeleted)
                                actions.dismissQuickRestore()
                            }
                            .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Restore (${quickRestoreDeleted.length})",
                            color = theme.accentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Dismiss Restore",
                            tint = theme.accentColor,
                            modifier = Modifier
                                .size(15.dp)
                                .clickable { actions.dismissQuickRestore() }
                        )
                    }
                }
                isLoggingPaused -> Surface(
                    shape = CircleShape,
                    color = theme.accentColor.copy(alpha = 0.18f),
                    modifier = Modifier.clickable(enabled = isIncognito) { actions.toggleIncognito() }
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
        }

        ToolbarButton(Icons.Filled.Edit, "Text editing", activePanel == KeyboardPanel.TEXT_EDIT, theme) {
            onSelectPanel(KeyboardPanel.TEXT_EDIT)
        }
        if (settings.showMicKey) {
            ToolbarButton(Icons.Filled.Mic, if (voiceListening) "Stop voice typing" else "Voice typing", voiceListening, theme) {
                actions.toggleVoice()
            }
        }
        IconButton(onClick = { actions.toggleIncognito() }, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Filled.VisibilityOff,
                contentDescription = if (isIncognito) "Resume Logging" else "Pause Logging",
                tint = if (isIncognito) theme.accentColor else theme.keyTextColor.copy(alpha = 0.65f),
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(onClick = { actions.openApp() }, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Filled.Settings,
                contentDescription = "Open Zeeboard App",
                tint = theme.keyTextColor.copy(alpha = 0.72f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ToolbarButton(
    icon: ImageVector,
    description: String,
    selected: Boolean,
    theme: KeyboardThemeConfig,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .padding(horizontal = 1.dp)
            .size(32.dp)
            .clip(CircleShape)
            .background(if (selected) theme.accentColor.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (selected) theme.accentColor else theme.keyTextColor.copy(alpha = 0.75f),
            modifier = Modifier.size(18.dp)
        )
    }
}

// ───────────────────────────── Key layers ─────────────────────────────

private data class LayerRows(val row1: List<String>, val row2: List<String>, val row3: List<String>)

internal val DIGITS = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")

/** Every ASCII punctuation mark stays reachable with or without the dedicated number row. */
private fun layerRows(layer: KeyLayer, hasNumberRow: Boolean): LayerRows = when (layer) {
    KeyLayer.ALPHA -> LayerRows(
        listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
        listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
        listOf("z", "x", "c", "v", "b", "n", "m")
    )
    KeyLayer.SYMBOLS -> if (hasNumberRow) {
        LayerRows(
            listOf("@", "#", "\$", "_", "&", "-", "+", "(", ")", "/"),
            listOf("*", "\"", "'", ":", ";", "!", "?", "~", "`"),
            listOf("%", "^", "=", "{", "}", "[", "]")
        )
    } else {
        LayerRows(
            DIGITS,
            listOf("@", "#", "\$", "_", "&", "-", "+", "(", ")", "/"),
            listOf("*", "\"", "'", ":", ";", "!", "?")
        )
    }
    KeyLayer.SYMBOLS_ALT -> if (hasNumberRow) {
        LayerRows(
            listOf("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "∆"),
            listOf("£", "¢", "€", "¥", "^", "°", "=", "{", "}"),
            listOf("\\", "©", "®", "™", "✓", "<", ">")
        )
    } else {
        LayerRows(
            listOf("~", "`", "|", "%", "^", "=", "{", "}", "[", "]"),
            listOf("£", "¢", "€", "¥", "°", "•", "√", "π", "÷", "×"),
            listOf("\\", "<", ">", "©", "®", "™", "✓")
        )
    }
}

/** One long-press alternate per letter (shown as a small hint, Gboard style). */
private fun alternateFor(letter: String, hasNumberRow: Boolean): String? {
    val numbers = mapOf("q" to "1", "w" to "2", "e" to "3", "r" to "4", "t" to "5", "y" to "6", "u" to "7", "i" to "8", "o" to "9", "p" to "0")
    val symbols = mapOf(
        "q" to "%", "w" to "\\", "e" to "|", "r" to "=", "t" to "[", "y" to "]", "u" to "<", "i" to ">", "o" to "{", "p" to "}",
        "a" to "@", "s" to "#", "d" to "&", "f" to "-", "g" to "+", "h" to "(", "j" to ")", "k" to "/", "l" to "\"",
        "z" to "*", "x" to "!", "c" to "?", "v" to ":", "b" to ";", "n" to "'", "m" to "_"
    )
    return if (hasNumberRow) symbols[letter] else (numbers[letter] ?: symbols[letter])
}

@Composable
internal fun BackspaceKey(theme: KeyboardThemeConfig, env: KeyEnv, modifier: Modifier, height: Dp = env.keyHeight) {
    KeyBase(
        theme = theme,
        baseColor = theme.specialKeyFillColor,
        modifier = modifier,
        height = height,
        gesture = { setPressed -> backspaceGesture(env, setPressed) }
    ) {
        Icon(
            Icons.AutoMirrored.Filled.Backspace,
            contentDescription = "Backspace",
            tint = theme.keyTextColor,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
internal fun EnterKey(theme: KeyboardThemeConfig, env: KeyEnv, imeAction: Int, modifier: Modifier, height: Dp = env.keyHeight) {
    val icon = when (imeAction) {
        EditorInfo.IME_ACTION_SEARCH -> Icons.Filled.Search
        EditorInfo.IME_ACTION_SEND -> Icons.AutoMirrored.Filled.Send
        EditorInfo.IME_ACTION_DONE -> Icons.Filled.Done
        else -> Icons.AutoMirrored.Filled.KeyboardReturn
    }
    val onAccent = if (theme.accentColor.luminance() > 0.5f) Color.Black else Color.White
    KeyBase(
        theme = theme,
        baseColor = theme.accentColor,
        pressTint = onAccent,
        cornerRadius = if (theme.enterPill) 26.dp else null,
        modifier = modifier,
        height = height,
        gesture = { setPressed -> keyTapGesture(env, setPressed) { env.actions.enter() } }
    ) {
        Icon(icon, contentDescription = "Enter", tint = onAccent, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun QwertyKeyGrid(
    theme: KeyboardThemeConfig,
    env: KeyEnv,
    kind: KeyboardKind,
    layer: KeyLayer,
    isShifted: Boolean,
    isCapsLock: Boolean,
    imeAction: Int,
    numberRowHeight: Dp,
    onKeyPress: (String) -> Unit,
    onToggleShift: () -> Unit,
    onToggleLayer: () -> Unit,
    onOpenEmoji: () -> Unit
) {
    val settings = env.settings
    val rows = layerRows(layer, theme.showNumberRow)
    val isAlpha = layer == KeyLayer.ALPHA

    fun display(raw: String): String = if (isShifted && isAlpha) raw.uppercase() else raw

    @Composable
    fun CharKey(raw: String, modifier: Modifier) {
        val ch = display(raw)
        LetterKey(
            label = ch,
            theme = theme,
            env = env,
            modifier = modifier,
            glideId = if (isAlpha) raw else null,
            alt = if (isAlpha && settings.longPressAlternates) alternateFor(raw, theme.showNumberRow) else null,
            onDown = { onKeyPress(ch) }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(theme.rowGapDp.dp)
    ) {
        if (theme.showNumberRow) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(theme.keyGapDp.dp)) {
                DIGITS.forEach { num ->
                    LetterKey(
                        label = num,
                        theme = theme,
                        env = env,
                        height = numberRowHeight,
                        modifier = Modifier.weight(1f),
                        onDown = { onKeyPress(num) }
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(theme.keyGapDp.dp)) {
            rows.row1.forEach { CharKey(it, Modifier.weight(1f)) }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (rows.row2.size < 10) 14.dp else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(theme.keyGapDp.dp)
        ) {
            rows.row2.forEach { CharKey(it, Modifier.weight(1f)) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(theme.keyGapDp.dp),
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
            SimpleKey(
                label = shiftLabel,
                theme = theme,
                env = env,
                modifier = Modifier.weight(1.5f),
                icon = shiftIcon,
                iconDescription = "Shift",
                isHighlighted = isAlpha && (isCapsLock || isShifted),
                onDown = onToggleShift
            )
            rows.row3.forEach { CharKey(it, Modifier.weight(1f)) }
            BackspaceKey(theme, env, Modifier.weight(1.5f))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(theme.keyGapDp.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SimpleKey(
                label = if (isAlpha) "?123" else "ABC",
                theme = theme, env = env,
                modifier = Modifier.weight(1.5f),
                onDown = onToggleLayer
            )
            val sideKey = when (kind) {
                KeyboardKind.EMAIL -> "@"
                KeyboardKind.URL -> "/"
                else -> ","
            }
            SimpleKey(
                label = sideKey, theme = theme, env = env,
                modifier = Modifier.weight(1f),
                onDown = { onKeyPress(sideKey) }
            )
            if (settings.showEmojiKey) {
                SimpleKey(
                    label = "Emoji",
                    theme = theme, env = env,
                    modifier = Modifier.weight(1f),
                    icon = Icons.Filled.EmojiEmotions,
                    onDown = onOpenEmoji
                )
            }

            KeyBase(
                theme = theme,
                baseColor = theme.keyFillColor,
                modifier = Modifier.weight(if (settings.showEmojiKey) 4f else 5f),
                height = env.keyHeight,
                gesture = { setPressed -> spaceGesture(env, setPressed) }
            ) {
                Text(theme.spaceLabel, color = theme.keyTextColor.copy(alpha = 0.5f), fontSize = 12.sp)
            }

            SimpleKey(
                label = ".", theme = theme, env = env,
                modifier = Modifier.weight(1f),
                onDown = { onKeyPress(".") }
            )
            EnterKey(theme, env, imeAction, Modifier.weight(1.5f))
        }
    }
}

/** Dedicated number / phone keypad shown for numeric fields. */
@Composable
private fun NumericPad(
    theme: KeyboardThemeConfig,
    env: KeyEnv,
    kind: KeyboardKind,
    imeAction: Int,
    totalHeight: Dp
) {
    val keyH = (totalHeight - theme.rowGapDp.dp * 3) / 4
    val bottom = if (kind == KeyboardKind.PHONE) listOf("*", "0", "#") else listOf(",", "0", ".")
    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), bottom)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(theme.rowGapDp.dp)
    ) {
        Column(modifier = Modifier.weight(3f), verticalArrangement = Arrangement.spacedBy(theme.rowGapDp.dp)) {
            rows.forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(theme.rowGapDp.dp)) {
                    row.forEach { ch ->
                        LetterKey(
                            label = ch,
                            theme = theme,
                            env = env,
                            height = keyH,
                            alt = if (kind == KeyboardKind.PHONE && ch == "0") "+" else null,
                            modifier = Modifier.weight(1f),
                            onDown = { env.actions.commitText(ch) }
                        )
                    }
                }
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(theme.rowGapDp.dp)) {
            BackspaceKey(theme, env, Modifier.fillMaxWidth(), keyH)
            EnterKey(theme, env, imeAction, Modifier.fillMaxWidth(), totalHeight - keyH - theme.rowGapDp.dp)
        }
    }
}
