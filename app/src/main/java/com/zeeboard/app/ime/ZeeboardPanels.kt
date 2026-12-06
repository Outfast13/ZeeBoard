package com.zeeboard.app.ime

import android.view.KeyEvent
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.heightIn
import com.zeeboard.app.settings.KeyboardSettings
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowLeft
import androidx.compose.material.icons.automirrored.filled.ArrowRight
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.min
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeeboard.app.data.ClipboardItemEntity
import com.zeeboard.app.data.ClipboardTier
import com.zeeboard.app.data.DeletedTextEntity
import com.zeeboard.app.data.TypingHistoryEntity
import com.zeeboard.app.gif.GifThumbnail
import com.zeeboard.app.theme.KeyboardThemeConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ───────────────────────────── Emoji + GIF ─────────────────────────────

@Composable
internal fun EmojiPanel(
    theme: KeyboardThemeConfig,
    env: KeyEnv,
    height: Dp,
    recent: List<String>,
    gifs: List<File>,
    onClose: () -> Unit
) {
    val categories = EmojiData.categories
    val gifTab = categories.size + 1 // index 0 = recent, 1..n = categories, n+1 = GIF
    var tab by remember { mutableIntStateOf(if (recent.isNotEmpty()) 0 else 1) }
    val tabIcons = listOf("🕘") + categories.map { it.second.first() } + listOf("GIF")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .padding(horizontal = 4.dp)
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(tabIcons.size) { index ->
                val selected = tab == index
                Box(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .size(width = if (index == gifTab) 48.dp else 38.dp, height = 32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) theme.accentColor.copy(alpha = 0.25f) else Color.Transparent)
                        .clickable { tab = index },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tabIcons[index],
                        fontSize = if (index == gifTab) 12.sp else 18.sp,
                        fontWeight = if (index == gifTab) FontWeight.Bold else FontWeight.Normal,
                        color = if (index == gifTab) theme.accentColor else theme.keyTextColor
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            if (tab == gifTab) {
                if (gifs.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "No GIFs yet",
                            color = theme.keyTextColor,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Zeeboard is fully offline. Import GIFs in the app: Settings → GIF library.",
                            color = theme.keyTextColor.copy(alpha = 0.6f),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = theme.accentColor.copy(alpha = 0.2f),
                            modifier = Modifier.clickable { env.actions.openApp() }
                        ) {
                            Text(
                                "Open Zeeboard",
                                color = theme.accentColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(92.dp),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(gifs, key = { it.path }) { file ->
                            GifThumbnail(
                                file = file,
                                modifier = Modifier
                                    .height(92.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(theme.keyFillColor)
                                    .clickable {
                                        env.actions.keyFeedback()
                                        env.actions.sendGif(file)
                                    }
                            )
                        }
                    }
                }
            } else {
                val emojis = if (tab == 0) recent else categories[tab - 1].second
                if (emojis.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Emojis you use will show up here", color = theme.keyTextColor.copy(alpha = 0.55f), fontSize = 13.sp)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(42.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(emojis, key = { "$tab-$it" }) { emoji ->
                            Box(
                                modifier = Modifier
                                    .height(42.dp)
                                    .clickable {
                                        env.actions.keyFeedback()
                                        env.actions.commitText(emoji)
                                        env.actions.recordEmoji(emoji)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(emoji, fontSize = 24.sp)
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(env.keyHeight),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SimpleKey(
                label = "ABC", theme = theme, env = env,
                modifier = Modifier.weight(1.4f),
                onDown = onClose
            )
            Spacer(Modifier.weight(5f))
            BackspaceKey(theme, env, Modifier.weight(1.4f))
        }
    }
}

// ───────────────────────────── Drawers ─────────────────────────────

@Composable
internal fun HistoryDrawer(theme: KeyboardThemeConfig, height: Dp, items: List<TypingHistoryEntity>, actions: KeyboardActions, previewChars: Int) {
    DrawerList("Typing History", items.size, theme, height, "No typing history saved yet.") {
        items(items, key = { it.id }) { item ->
            DrawerRowCard(
                header = "${item.appLabel} • ${formatTime(item.timestamp)}",
                body = item.text.take(previewChars),
                theme = theme,
                onClick = { actions.commitText(item.text) }
            ) {
                DrawerTextAction("Replace", theme) { actions.replaceAllText(item.text) }
            }
        }
    }
}

@Composable
internal fun DeletedDrawer(theme: KeyboardThemeConfig, height: Dp, items: List<DeletedTextEntity>, actions: KeyboardActions, previewChars: Int) {
    DrawerList("Deleted Vault", items.size, theme, height, "No large deletions recorded yet.") {
        items(items, key = { it.id }) { item ->
            DrawerRowCard(
                header = "${item.appLabel} • ${formatTime(item.timestamp)}",
                body = item.deletedText.take(previewChars),
                theme = theme,
                onClick = { actions.commitText(item.deletedText) }
            ) {}
        }
    }
}

/** Rows arrive with the text already cut in SQL; tapping fetches the full clip lazily from the database. */
@Composable
internal fun ClipboardDrawer(theme: KeyboardThemeConfig, height: Dp, items: List<ClipboardItemEntity>, actions: KeyboardActions) {
    DrawerList("Clipboard", items.size, theme, height, "Clipboard is empty.") {
        items(items, key = { it.id }) { clip ->
            val isPinned = clip.tier == ClipboardTier.PINNED
            DrawerRowCard(
                header = if (isPinned) "Pinned" else "Recent • ${formatTime(clip.timestamp)}",
                body = clip.text,
                theme = theme,
                highlighted = isPinned,
                onClick = { actions.commitClip(clip.id) }
            ) {
                DrawerIconAction(
                    icon = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    description = if (isPinned) "Unpin" else "Pin",
                    tint = if (isPinned) theme.accentColor else theme.keyTextColor.copy(alpha = 0.6f)
                ) { actions.togglePin(clip.id, isPinned) }
                DrawerIconAction(
                    icon = Icons.Filled.Archive,
                    description = "Move to Saved Vault",
                    tint = theme.keyTextColor.copy(alpha = 0.7f)
                ) { actions.saveToVault(clip.id) }
            }
        }
    }
}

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
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = theme.accentColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(6.dp))
            Surface(shape = CircleShape, color = theme.specialKeyFillColor) {
                Text(
                    text = count.toString(),
                    color = theme.specialTextColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                )
            }
        }
        if (count == 0) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(emptyText, color = theme.keyTextColor.copy(alpha = 0.55f), fontSize = 13.sp)
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f), content = content)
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
        color = if (highlighted) theme.specialKeyFillColor else theme.keyFillColor,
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
                    header,
                    color = theme.accentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(body, color = theme.keyTextColor, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            actions()
        }
    }
}

@Composable
private fun DrawerTextAction(label: String, theme: KeyboardThemeConfig, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = theme.specialKeyFillColor,
        modifier = Modifier.padding(start = 8.dp, end = 6.dp).clickable(onClick = onClick)
    ) {
        Text(
            label,
            color = theme.specialTextColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun DrawerIconAction(icon: ImageVector, description: String, tint: Color, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(17.dp))
    }
}

private fun formatTime(ts: Long): String = SimpleDateFormat("MMM dd, hh:mm a", Locale.US).format(Date(ts))

// ───────────────────────────── Suggestion strip ─────────────────────────────

/** Three evenly spaced candidates split by hairlines; the best match sits in the center in a heavier weight. */
@Composable
internal fun SuggestionStrip(
    theme: KeyboardThemeConfig,
    candidates: List<String>,
    actions: KeyboardActions,
    onTools: () -> Unit
) {
    val slots = listOf(candidates.getOrNull(1).orEmpty(), candidates.getOrNull(0).orEmpty(), candidates.getOrNull(2).orEmpty())
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onTools, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Filled.Apps, contentDescription = "Toolbar", tint = theme.keyTextColor.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
        }
        slots.forEachIndexed { index, word ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(22.dp)
                        .background(theme.keyTextColor.copy(alpha = 0.14f))
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(enabled = word.isNotEmpty()) {
                        actions.keyFeedback()
                        actions.pickSuggestion(word)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = word,
                    color = if (index == 1) theme.keyTextColor else theme.keyTextColor.copy(alpha = 0.75f),
                    fontSize = 16.sp,
                    fontWeight = if (index == 1) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }
        }
    }
}

// ───────────────────────────── Text Editing ─────────────────────────────

/**
 * Text Editing panel. Selection, caret moves, cut/copy/paste, delete and clear-all are all done through the
 * InputConnection (setSelection / commitText / context-menu actions) so they work in multi-line editors too.
 */
@Composable
internal fun TextEditingPanel(
    theme: KeyboardThemeConfig,
    env: KeyEnv,
    height: Dp,
    onClose: () -> Unit
) {
    val settings = env.settings
    val actions = env.actions
    var selecting by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    fun shown(id: String) = id !in settings.textEditHidden

    DisposableEffect(Unit) { onDispose { actions.setSelecting(false) } }
    LaunchedEffect(confirmClear) {
        if (confirmClear) {
            delay(2500L)
            confirmClear = false
        }
    }

    val dpadSize = min(height - 44.dp - 52.dp - 16.dp, 156.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .background(theme.backgroundColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = theme.keyTextColor)
            }
            Text(
                text = "Text Editing",
                color = theme.keyTextColor,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            )
            IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.Keyboard, contentDescription = "Keyboard", tint = theme.keyTextColor)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
            ) {
                if (shown("SELECT_ALL")) ActionPill(Icons.Filled.SelectAll, "SELECT ALL", theme, env) { actions.editCommand(android.R.id.selectAll) }
                if (shown("COPY")) ActionPill(Icons.Filled.ContentCopy, "COPY", theme, env) { actions.editCommand(android.R.id.copy) }
                if (shown("CUT")) ActionPill(Icons.Filled.ContentCut, "CUT", theme, env) { actions.editCommand(android.R.id.cut) }
            }

            Box(
                modifier = Modifier
                    .size(dpadSize)
                    .clip(CircleShape)
                    .background(theme.keyFillColor) // surfaceContainerHighest D-pad
            ) {
                ArrowButton(Icons.Filled.ArrowDropUp, "Up", theme, env, Modifier.align(Alignment.TopCenter)) {
                    actions.moveCaret(CaretMove.UP, selecting)
                }
                ArrowButton(Icons.Filled.ArrowDropDown, "Down", theme, env, Modifier.align(Alignment.BottomCenter)) {
                    actions.moveCaret(CaretMove.DOWN, selecting)
                }
                ArrowButton(Icons.AutoMirrored.Filled.ArrowLeft, "Left", theme, env, Modifier.align(Alignment.CenterStart)) {
                    actions.moveCaret(CaretMove.LEFT, selecting)
                }
                ArrowButton(Icons.AutoMirrored.Filled.ArrowRight, "Right", theme, env, Modifier.align(Alignment.CenterEnd)) {
                    actions.moveCaret(CaretMove.RIGHT, selecting)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(dpadSize * 0.4f)
                        .clip(CircleShape)
                        .background(if (selecting) theme.accentColor else theme.specialKeyFillColor)
                        .clickable {
                            actions.keyFeedback()
                            selecting = !selecting
                            actions.setSelecting(selecting)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "SELECT",
                        color = if (selecting) theme.onAccentColor else theme.specialTextColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
            ) {
                if (shown("PASTE")) ActionPill(Icons.Filled.ContentPaste, "PASTE", theme, env) { actions.editCommand(android.R.id.paste) }
                ActionPill(Icons.AutoMirrored.Filled.Backspace, "DELETE", theme, env, onHold = { step -> actions.deleteAction(step) })
                if (shown("CLEAR_ALL")) {
                    ActionPill(
                        icon = Icons.Filled.DeleteForever,
                        label = if (confirmClear) "TAP AGAIN" else "CLEAR ALL",
                        theme = theme,
                        env = env,
                        highlight = confirmClear
                    ) {
                        if (settings.clearAllConfirm && !confirmClear) {
                            confirmClear = true
                        } else {
                            confirmClear = false
                            actions.clearAll()
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (shown("HOME")) ChipPill("HOME", theme, env, Modifier.weight(1f)) { actions.moveCaret(CaretMove.HOME, selecting) }
            if (shown("WORD_L")) ChipPill("◀ WORD", theme, env, Modifier.weight(1f)) { actions.moveCaret(CaretMove.WORD_LEFT, selecting) }
            if (shown("WORD_R")) ChipPill("WORD ▶", theme, env, Modifier.weight(1f)) { actions.moveCaret(CaretMove.WORD_RIGHT, selecting) }
            if (shown("END")) ChipPill("END", theme, env, Modifier.weight(1f)) { actions.moveCaret(CaretMove.END, selecting) }
        }
    }
}

/** secondaryContainer stadium pill; with [onHold] it repeats while held (used by DELETE). */
@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    theme: KeyboardThemeConfig,
    env: KeyEnv,
    highlight: Boolean = false,
    onHold: ((Int) -> Unit)? = null,
    onClick: () -> Unit = {}
) {
    var pressed by remember { mutableStateOf(false) }
    val latestClick = rememberUpdatedState(onClick)
    val latestHold = rememberUpdatedState(onHold)
    val container = when {
        highlight -> theme.accentColor
        pressed -> lerp(theme.specialKeyFillColor, theme.accentColor, 0.28f)
        else -> theme.specialKeyFillColor
    }
    val content = if (highlight) theme.onAccentColor else theme.specialTextColor
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(CircleShape)
            .background(container)
            .pointerInput(Unit) {
                if (latestHold.value != null) {
                    repeatGesture(env, { pressed = it }, env.settings.deleteRepeatMs.toLong().coerceAtLeast(20L)) { step ->
                        latestHold.value?.invoke(step)
                    }
                } else {
                    keyTapGesture(env, { pressed = it }) { latestClick.value() }
                }
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = content, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun ChipPill(label: String, theme: KeyboardThemeConfig, env: KeyEnv, modifier: Modifier, onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val latest = rememberUpdatedState(onClick)
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .background(if (pressed) lerp(theme.specialKeyFillColor, theme.accentColor, 0.28f) else theme.specialKeyFillColor)
            .pointerInput(Unit) {
                repeatGesture(env, { pressed = it }) { latest.value() }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = theme.specialTextColor, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun ArrowButton(
    icon: ImageVector,
    description: String,
    theme: KeyboardThemeConfig,
    env: KeyEnv,
    modifier: Modifier,
    onStep: () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val latest = rememberUpdatedState(onStep)
    Box(
        modifier = modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(if (pressed) theme.accentColor.copy(alpha = 0.28f) else Color.Transparent)
            .pointerInput(Unit) {
                repeatGesture(env, { isDown -> pressed = isDown }) { latest.value() }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = theme.keyTextColor, modifier = Modifier.size(36.dp))
    }
}
