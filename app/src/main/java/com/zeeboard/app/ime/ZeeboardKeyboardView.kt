package com.zeeboard.app.ime

import android.os.SystemClock
import android.view.inputmethod.EditorInfo
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardCapslock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import com.zeeboard.app.settings.DEFAULT_TOOLBAR
import com.zeeboard.app.settings.KeyboardSettings
import com.zeeboard.app.settings.OneHandedMode
import com.zeeboard.app.settings.anim
import com.zeeboard.app.theme.KeyboardThemeConfig
import com.zeeboard.app.theme.rememberResolvedTheme
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal enum class KeyboardPanel { KEYS, HISTORY, DELETED, CLIPBOARD, EMOJI, TEXT_EDIT }

private enum class KeyLayer { ALPHA, SYMBOLS, SYMBOLS_ALT }

private enum class TopMode { TOOLS, STRIP, NONE }

private val TOOLBAR_HEIGHT = 44.dp
private class LabelHolder { var text: String = "" }

@Composable
fun ZeeboardKeyboardView(
    themeConfig: KeyboardThemeConfig,
    settings: KeyboardSettings,
    keyboardKind: KeyboardKind,
    typingHistory: List<TypingHistoryEntity>,
    deletedVault: List<DeletedTextEntity>,
    clipboardItems: List<ClipboardItemEntity>,
    recentEmoji: List<String>,
    gifs: List<File>,
    suggestions: List<String>,
    glideDecoder: GlideDecoder,
    isIncognito: Boolean,
    isSensitiveField: Boolean,
    imeAction: Int,
    shouldCapitalize: Boolean,
    voiceListening: Boolean,
    voiceMessage: String?,
    actions: KeyboardActions
) {
    val theme = rememberResolvedTheme(themeConfig)
    var activePanel by remember { mutableStateOf(KeyboardPanel.KEYS) }
    var keyLayer by remember { mutableStateOf(KeyLayer.ALPHA) }
    var isShifted by remember { mutableStateOf(false) }
    var isCapsLock by remember { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }

    LaunchedEffect(shouldCapitalize) {
        if (shouldCapitalize && !isCapsLock && keyLayer == KeyLayer.ALPHA) isShifted = true
    }

    // Key metrics: 50dp keys, 6dp key gap, 8dp row gap by default (all adjustable in Settings).
    val rowGap = settings.rowGapDp.dp
    val keyHeight = 50.dp * settings.heightScale
    val numberRowHeight = keyHeight * 0.82f
    val gridHeight: Dp = (if (theme.showNumberRow) numberRowHeight + rowGap else 0.dp) + keyHeight * 4 + rowGap * 3

    val scope = rememberCoroutineScope()
    val geometry = remember { KeyGeometry() }
    val preview = remember { KeyPreviewState() }
    val trail = remember { mutableStateListOf<TrailPoint>() }
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val env = remember(settings, actions, keyHeight, touchSlop, glideDecoder) {
        KeyEnv(settings, actions, scope, geometry, preview, trail, glideDecoder, keyHeight, touchSlop)
    }
    env.shifted = isShifted || isCapsLock

    val alignment = when (settings.oneHanded) {
        OneHandedMode.LEFT -> Alignment.BottomStart
        OneHandedMode.RIGHT -> Alignment.BottomEnd
        OneHandedMode.OFF -> Alignment.BottomCenter
    }
    val widthFraction = if (settings.oneHanded == OneHandedMode.OFF) 1f else settings.oneHandedWidth.coerceIn(0.6f, 0.95f)

    val topMode = when {
        activePanel == KeyboardPanel.TEXT_EDIT -> TopMode.NONE
        activePanel == KeyboardPanel.KEYS && settings.showSuggestions && suggestions.isNotEmpty() && !showTools -> TopMode.STRIP
        else -> TopMode.TOOLS
    }
    val dur = settings.anim(120)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(theme.backgroundColor) // surfaceContainerLow canvas
    ) {
        Column(
            modifier = Modifier
                .align(alignment)
                .fillMaxWidth(widthFraction)
                .navigationBarsPadding()
                .padding(bottom = 4.dp + settings.bottomPaddingDp.dp)
        ) {
            AnimatedContent(
                targetState = topMode,
                transitionSpec = {
                    (slideInVertically(tween(dur)) { -it / 3 } + fadeIn(tween(dur))) togetherWith
                        (slideOutVertically(tween(dur)) { it / 3 } + fadeOut(tween(dur)))
                },
                label = "topStrip"
            ) { mode ->
                when (mode) {
                    TopMode.NONE -> Spacer(Modifier.height(0.dp))
                    TopMode.STRIP -> SuggestionStrip(theme, suggestions, actions) { showTools = true }
                    TopMode.TOOLS -> KeyboardToolbar(
                        theme = theme,
                        settings = settings,
                        activePanel = activePanel,
                        isIncognito = isIncognito,
                        isLoggingPaused = isIncognito || isSensitiveField,
                        voiceListening = voiceListening,
                        voiceMessage = voiceMessage,
                        actions = actions,
                        onSelectPanel = { panel ->
                            if (panel == KeyboardPanel.KEYS) showTools = false
                            activePanel = if (panel == KeyboardPanel.KEYS || activePanel == panel) KeyboardPanel.KEYS else panel
                        }
                    )
                }
            }

            AnimatedContent(
                targetState = activePanel,
                transitionSpec = {
                    (fadeIn(tween(dur)) + slideInVertically(tween(dur)) { it / 10 }) togetherWith fadeOut(tween(dur))
                },
                label = "panel"
            ) { panel ->
                when (panel) {
                    KeyboardPanel.TEXT_EDIT -> TextEditingPanel(
                        theme = theme,
                        env = env,
                        height = gridHeight + TOOLBAR_HEIGHT,
                        onClose = { activePanel = KeyboardPanel.KEYS }
                    )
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
                    KeyboardPanel.HISTORY -> HistoryDrawer(theme, gridHeight, typingHistory, actions, settings.clipPreviewChars)
                    KeyboardPanel.DELETED -> DeletedDrawer(theme, gridHeight, deletedVault, actions, settings.clipPreviewChars)
                    KeyboardPanel.CLIPBOARD -> ClipboardDrawer(theme, gridHeight, clipboardItems, actions)
                }
            }
        }

        KeyboardOverlay(theme = theme, settings = settings, geometry = geometry, preview = preview, trail = trail)
    }
}

// ───────────────────────────── Overlay: glide ribbon + key preview ─────────────────────────────

@Composable
private fun KeyboardOverlay(
    theme: KeyboardThemeConfig,
    settings: KeyboardSettings,
    geometry: KeyGeometry,
    preview: KeyPreviewState,
    trail: androidx.compose.runtime.snapshots.SnapshotStateList<TrailPoint>
) {
    var now by remember { mutableLongStateOf(0L) }
    val fadeMs = settings.trailFadeMs.coerceIn(60, 600).toLong()

    // Frame loop that only runs while the ribbon has points: each point fades over ~fadeMs, even after lift.
    LaunchedEffect(trail.isNotEmpty()) {
        while (trail.isNotEmpty()) {
            androidx.compose.runtime.withFrameMillis { }
            now = SystemClock.uptimeMillis()
            trail.removeAll { now - it.time > fadeMs }
        }
    }

    val labelHolder = remember { LabelHolder() }
    val label = preview.label
    if (label != null) labelHolder.text = label

    Box(
        modifier = Modifier
            .matchParentSize()
            .onGloballyPositioned { geometry.overlayOrigin = it.positionInWindow() }
            .onSizeChanged { geometry.overlaySize = it }
    ) {
        if (trail.size > 1) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val t = now // read so the ribbon redraws every frame
                val pts = trail.toList()
                for (i in 1 until pts.size) {
                    val a = pts[i - 1]
                    val b = pts[i]
                    val age = (t - b.time).coerceAtLeast(0L)
                    val life = (1f - age.toFloat() / fadeMs).coerceIn(0f, 1f)
                    if (life <= 0f) continue
                    val dt = max(1L, b.time - a.time).toFloat()
                    val speed = (b.pos - a.pos).getDistance() / dt // px per ms
                    val velocityFactor = 1.15f - min(speed / 3f, 1f) * 0.55f
                    val taper = 0.25f + 0.75f * (i.toFloat() / pts.size)
                    val width = 16f * taper * velocityFactor
                    drawLine(
                        color = theme.accentColor.copy(alpha = life * life),
                        start = a.pos - geometry.overlayOrigin,
                        end = b.pos - geometry.overlayOrigin,
                        strokeWidth = width.coerceAtLeast(2f),
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = label != null && settings.keyPreview,
            enter = fadeIn(tween(settings.anim(40))) + scaleIn(tween(settings.anim(55)), initialScale = 0.85f),
            exit = fadeOut(tween(settings.anim(90))),
            modifier = Modifier.offset {
                val rect = preview.rect
                val w = 58.dp.roundToPx()
                val h = 66.dp.roundToPx()
                val maxX = max(0, geometry.overlaySize.width - w)
                val x = (rect.center.x - geometry.overlayOrigin.x - w / 2f).roundToInt().coerceIn(0, maxX)
                val y = (rect.top - geometry.overlayOrigin.y - h - 4.dp.roundToPx()).roundToInt().coerceAtLeast(0)
                IntOffset(x, y)
            }
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp, 66.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(theme.specialKeyFillColor)
                    .border(1.dp, theme.accentColor.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labelHolder.text,
                    color = theme.specialTextColor,
                    fontSize = (32 * settings.labelScale).sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

// ───────────────────────────── Toolbar ─────────────────────────────

private fun toolbarIds(settings: KeyboardSettings): List<String> {
    val saved = settings.toolbarOrder.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    val all = DEFAULT_TOOLBAR.split(',')
    return (saved.filter { it in all } + all.filter { it !in saved }).filter { it !in settings.toolbarHidden }
}

@Composable
private fun KeyboardToolbar(
    theme: KeyboardThemeConfig,
    settings: KeyboardSettings,
    activePanel: KeyboardPanel,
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
            .height(TOOLBAR_HEIGHT)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ToolbarButton(Icons.Filled.Keyboard, "Keyboard", activePanel == KeyboardPanel.KEYS, theme) {
            onSelectPanel(KeyboardPanel.KEYS)
        }
        toolbarIds(settings).forEach { id ->
            when (id) {
                "HISTORY" -> ToolbarButton(Icons.Filled.History, "Typing History", activePanel == KeyboardPanel.HISTORY, theme) {
                    onSelectPanel(KeyboardPanel.HISTORY)
                }
                "DELETED" -> ToolbarButton(Icons.Filled.DeleteSweep, "Deleted Vault", activePanel == KeyboardPanel.DELETED, theme) {
                    onSelectPanel(KeyboardPanel.DELETED)
                }
                "CLIPBOARD" -> ToolbarButton(Icons.Filled.ContentPaste, "Clipboard", activePanel == KeyboardPanel.CLIPBOARD, theme) {
                    onSelectPanel(KeyboardPanel.CLIPBOARD)
                }
                "TEXT_EDIT" -> ToolbarButton(Icons.Filled.Edit, "Text editing", false, theme) {
                    onSelectPanel(KeyboardPanel.TEXT_EDIT)
                }
                "MIC" -> if (settings.showMicKey) {
                    ToolbarButton(Icons.Filled.Mic, if (voiceListening) "Stop voice typing" else "Voice typing", voiceListening, theme) {
                        actions.toggleVoice()
                    }
                }
                "INCOGNITO" -> ToolbarButton(Icons.Filled.VisibilityOff, if (isIncognito) "Resume Logging" else "Pause Logging", isIncognito, theme) {
                    actions.toggleIncognito()
                }
                "SETTINGS" -> ToolbarButton(Icons.Filled.Settings, "Open Settings", false, theme) {
                    actions.openSettings()
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            when {
                voiceMessage != null -> StatusChip(voiceMessage, theme)
                isLoggingPaused -> StatusChip("Paused", theme)
            }
        }
    }
}

@Composable
private fun StatusChip(text: String, theme: KeyboardThemeConfig) {
    Surface(shape = CircleShape, color = theme.specialKeyFillColor) {
        Text(
            text = text,
            color = theme.specialTextColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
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
            .size(34.dp)
            .clip(CircleShape)
            .background(if (selected) theme.specialKeyFillColor else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (selected) theme.specialTextColor else theme.keyTextColor.copy(alpha = 0.78f),
            modifier = Modifier.size(19.dp)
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

/** One long-press alternate per letter, shown as a small hint in the key's top-right corner. */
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
        settings = env.settings,
        baseColor = theme.specialKeyFillColor,
        modifier = modifier,
        height = height,
        gesture = { setPressed -> backspaceGesture(env, setPressed) }
    ) {
        Icon(
            Icons.AutoMirrored.Filled.Backspace,
            contentDescription = "Backspace",
            tint = theme.specialTextColor,
            modifier = Modifier.size(22.dp)
        )
    }
}

/** Primary action key: full stadium pill in the accent color with an onPrimary icon. */
@Composable
internal fun EnterKey(theme: KeyboardThemeConfig, env: KeyEnv, imeAction: Int, modifier: Modifier, height: Dp = env.keyHeight) {
    val icon = when (imeAction) {
        EditorInfo.IME_ACTION_SEARCH -> Icons.Filled.Search
        EditorInfo.IME_ACTION_SEND -> Icons.AutoMirrored.Filled.Send
        EditorInfo.IME_ACTION_DONE -> Icons.Filled.Done
        else -> Icons.AutoMirrored.Filled.KeyboardReturn
    }
    KeyBase(
        theme = theme,
        settings = env.settings,
        baseColor = theme.accentColor,
        pressTint = theme.onAccentColor,
        cornerRadius = 100.dp,
        modifier = modifier,
        height = height,
        gesture = { setPressed -> keyTapGesture(env, setPressed) { env.actions.enter() } }
    ) {
        Icon(icon, contentDescription = "Enter", tint = theme.onAccentColor, modifier = Modifier.size(22.dp))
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
    val keyGap = settings.keyGapDp.dp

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
        verticalArrangement = Arrangement.spacedBy(settings.rowGapDp.dp)
    ) {
        if (theme.showNumberRow) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(keyGap)) {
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
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(keyGap)) {
            rows.row1.forEach { CharKey(it, Modifier.weight(1f)) }
        }
        // Row 2 (9 keys) is centered with 15dp padding each side so its keys match row 1's width.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (rows.row2.size < 10) 15.dp else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(keyGap)
        ) {
            rows.row2.forEach { CharKey(it, Modifier.weight(1f)) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(keyGap),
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
            horizontalArrangement = Arrangement.spacedBy(keyGap),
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
                settings = settings,
                baseColor = theme.keyFillColor,
                modifier = Modifier.weight(if (settings.showEmojiKey) 4f else 5f),
                height = env.keyHeight,
                gesture = { setPressed -> spaceGesture(env, setPressed) }
            ) {
                Text("Zeeboard", color = theme.keyTextColor.copy(alpha = 0.55f), fontSize = 12.sp)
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
    val gap = env.settings.rowGapDp.dp
    val keyH = (totalHeight - gap * 3) / 4
    val bottom = if (kind == KeyboardKind.PHONE) listOf("*", "0", "#") else listOf(",", "0", ".")
    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), bottom)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(gap)
    ) {
        Column(modifier = Modifier.weight(3f), verticalArrangement = Arrangement.spacedBy(gap)) {
            rows.forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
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
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
            BackspaceKey(theme, env, Modifier.fillMaxWidth(), keyH)
            EnterKey(theme, env, imeAction, Modifier.fillMaxWidth(), totalHeight - keyH - gap)
        }
    }
}
