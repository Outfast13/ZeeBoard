package com.zeeboard.app.ime

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeeboard.app.settings.KeyboardSettings
import com.zeeboard.app.theme.KeyboardThemeConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.max

enum class KeyboardKind { TEXT, EMAIL, URL, NUMBER, PHONE }

/** Everything the keyboard UI can ask the IME service to do. */
interface KeyboardActions {
    fun commitText(text: String)
    fun deleteBackward()
    fun deleteWordBackward()
    fun replaceLast(text: String)
    fun moveCursor(delta: Int)
    fun enter()
    fun replaceAllText(text: String)
    fun togglePin(id: Long, pinned: Boolean)
    fun saveToVault(id: Long)
    fun toggleIncognito()
    fun dismissQuickRestore()
    fun openApp()
    fun keyFeedback()
    fun sendGif(file: File)
    fun recordEmoji(emoji: String)
    fun toggleVoice()
    fun pickSuggestion(word: String)
    /** [keyCode] is a KeyEvent.KEYCODE_DPAD_* value; [extend] holds Shift so the selection grows. */
    fun moveCaret(keyCode: Int, extend: Boolean)
    /** One of android.R.id.selectAll / copy / paste. */
    fun editCommand(id: Int)
}

internal class RectHolder { var rect: Rect = Rect.Zero }

internal class KeyGeometry {
    val rects = HashMap<String, Rect>()
    var overlayOrigin: Offset = Offset.Zero
    var overlaySize: IntSize = IntSize.Zero
    fun hit(p: Offset): String? = rects.entries.firstOrNull { it.value.contains(p) }?.key
}

internal class KeyPreviewState {
    var label by mutableStateOf<String?>(null)
    var rect by mutableStateOf(Rect.Zero)
    var token = 0
}

/** Shared state for all keys: settings, callbacks, glide geometry and the key-preview bubble. */
internal class KeyEnv(
    val settings: KeyboardSettings,
    val actions: KeyboardActions,
    val scope: CoroutineScope,
    val geometry: KeyGeometry,
    val preview: KeyPreviewState,
    val trail: SnapshotStateList<Offset>,
    val decoder: GlideDecoder,
    val keyHeight: Dp,
    val touchSlop: Float
) {
    var shifted: Boolean = false
}

/**
 * One shape, one border rule and one pressed-state rule for *every* key so the keyboard feels uniform.
 */
@Composable
internal fun KeyBase(
    theme: KeyboardThemeConfig,
    baseColor: Color,
    modifier: Modifier = Modifier,
    height: Dp,
    isHighlighted: Boolean = false,
    pressTint: Color = theme.accentColor,
    cornerRadius: Dp? = null,
    onBounds: ((Rect) -> Unit)? = null,
    gesture: suspend PointerInputScope.(setPressed: (Boolean) -> Unit) -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(cornerRadius ?: theme.keyCornerRadiusDp.dp)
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
                if (theme.showKeyBorders) Modifier.border(1.dp, theme.keyTextColor.copy(alpha = 0.14f), shape)
                else Modifier
            )
            .then(
                if (onBounds != null) Modifier.onGloballyPositioned { onBounds(it.boundsInWindow()) }
                else Modifier
            )
            .pointerInput(Unit) {
                latestGesture.value.invoke(this) { isDown -> pressed = isDown }
            },
        contentAlignment = Alignment.Center,
        content = content
    )
}

/** Functional key (shift, ?123, comma, emoji...): fires on touch-down for the lowest possible latency. */
@Composable
internal fun SimpleKey(
    label: String,
    theme: KeyboardThemeConfig,
    env: KeyEnv,
    modifier: Modifier = Modifier,
    isSpecial: Boolean = true,
    isHighlighted: Boolean = false,
    icon: ImageVector? = null,
    iconDescription: String = label,
    onDown: () -> Unit
) {
    val latestOnDown = rememberUpdatedState(onDown)
    KeyBase(
        theme = theme,
        baseColor = if (isSpecial) theme.specialKeyFillColor else theme.keyFillColor,
        modifier = modifier,
        height = env.keyHeight,
        isHighlighted = isHighlighted,
        gesture = { setPressed ->
            keyTapGesture(env, setPressed) { latestOnDown.value() }
        }
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = iconDescription,
                tint = if (isHighlighted) theme.accentColor else theme.keyTextColor,
                modifier = Modifier.size(20.dp)
            )
        } else {
            Text(
                text = label,
                color = if (isHighlighted) theme.accentColor else theme.keyTextColor,
                fontSize = (theme.specialTextSp * env.settings.labelScale).sp,
                fontWeight = if (theme.letterRegularWeight) FontWeight.Normal else FontWeight.Medium
            )
        }
    }
}

/**
 * Character key: popup preview, long-press alternate and glide typing on letters.
 * [glideId] is non-null only for ALPHA-layer letters that take part in glide typing.
 */
@Composable
internal fun LetterKey(
    label: String,
    theme: KeyboardThemeConfig,
    env: KeyEnv,
    modifier: Modifier = Modifier,
    height: Dp = env.keyHeight,
    glideId: String? = null,
    alt: String? = null,
    onDown: () -> Unit
) {
    val bounds = remember { RectHolder() }
    val latestOnDown = rememberUpdatedState(onDown)
    val geometry = env.geometry

    if (glideId != null) {
        DisposableEffect(glideId) { onDispose { geometry.rects.remove(glideId) } }
    }

    KeyBase(
        theme = theme,
        baseColor = theme.keyFillColor,
        modifier = modifier,
        height = height,
        onBounds = { rect ->
            bounds.rect = rect
            if (glideId != null) geometry.rects[glideId] = rect
        },
        gesture = { setPressed ->
            letterGesture(env, setPressed, label, glideId, alt, bounds) { latestOnDown.value() }
        }
    ) {
        Text(
            text = label,
            color = theme.keyTextColor,
            fontSize = (theme.letterTextSp * env.settings.labelScale).sp,
            fontWeight = if (theme.letterRegularWeight) FontWeight.Normal else FontWeight.Medium
        )
        if (alt != null && env.settings.showKeyHints) {
            Text(
                text = alt,
                color = theme.keyTextColor.copy(alpha = 0.45f),
                fontSize = (9 * env.settings.labelScale).sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 4.dp)
            )
        }
    }
}

// ───────────────────────────── gestures ─────────────────────────────

internal suspend fun PointerInputScope.keyTapGesture(
    env: KeyEnv,
    setPressed: (Boolean) -> Unit,
    onDown: () -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        setPressed(true)
        env.actions.keyFeedback()
        onDown()
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
        }
        setPressed(false)
    }
}

private suspend fun PointerInputScope.letterGesture(
    env: KeyEnv,
    setPressed: (Boolean) -> Unit,
    label: String,
    glideId: String?,
    alt: String?,
    bounds: RectHolder,
    onDown: () -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val settings = env.settings
        setPressed(true)
        env.actions.keyFeedback()

        val token = ++env.preview.token
        if (settings.keyPreview) {
            env.preview.rect = bounds.rect
            env.preview.label = label
        }
        val wasShifted = env.shifted
        onDown()

        val canGlide = settings.glideTyping && glideId != null
        val startWindow = bounds.rect.topLeft + down.position
        val glideThreshold = max(env.touchSlop * 3f, bounds.rect.width * 0.9f)
        val path = ArrayList<String>()
        if (glideId != null) path.add(glideId)
        var gliding = false
        var longPressed = false

        val longJob = if (alt != null && settings.longPressAlternates) {
            env.scope.launch {
                delay(settings.longPressDelayMs.toLong())
                if (!gliding) {
                    longPressed = true
                    env.actions.keyFeedback()
                    env.actions.replaceLast(alt)
                    if (settings.keyPreview) env.preview.label = alt
                }
            }
        } else {
            null
        }

        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            if (canGlide && !longPressed) {
                val windowPos = bounds.rect.topLeft + change.position
                if (!gliding && (windowPos - startWindow).getDistance() > glideThreshold) {
                    gliding = true
                    longJob?.cancel()
                    env.actions.deleteBackward() // remove the first letter that was committed on touch-down
                    env.preview.label = null
                    env.trail.clear()
                    env.trail.add(startWindow)
                }
                if (gliding) {
                    if (settings.showGlideTrail) env.trail.add(windowPos)
                    val key = env.geometry.hit(windowPos)
                    if (key != null && path.last() != key) path.add(key)
                    change.consume()
                }
            }
        }
        longJob?.cancel()

        if (gliding) {
            env.trail.clear()
            val word = env.decoder.decode(path)
            val text = word ?: path.joinToString("")
            val out = if (wasShifted && text.isNotEmpty()) text.replaceFirstChar { it.uppercaseChar() } else text
            env.actions.commitText(if (word != null) "$out " else out)
        }
        setPressed(false)

        env.scope.launch {
            delay(70L)
            if (env.preview.token == token) env.preview.label = null
        }
    }
}

/** Tap deletes one character, hold repeats (accelerating), left-swipe deletes whole words. */
internal suspend fun PointerInputScope.backspaceGesture(
    env: KeyEnv,
    setPressed: (Boolean) -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        setPressed(true)
        env.actions.keyFeedback()
        env.actions.deleteBackward()

        var isSwiping = false
        var swipeAccum = 0f
        val repeatJob = env.scope.launch {
            delay(380L)
            var repeats = 0
            while (!isSwiping) {
                env.actions.deleteBackward()
                repeats++
                delay(if (repeats > 12) 35L else 55L)
            }
        }

        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            if (env.settings.deleteSwipe) {
                swipeAccum += change.position.x - change.previousPosition.x
                if (swipeAccum < -45f) {
                    isSwiping = true
                    repeatJob.cancel()
                    swipeAccum = 0f
                    env.actions.keyFeedback()
                    env.actions.deleteWordBackward()
                }
            }
        }
        repeatJob.cancel()
        setPressed(false)
    }
}

/** Tap inserts a space; a horizontal drag scrubs the cursor one character per 18px. */
internal suspend fun PointerInputScope.spaceGesture(
    env: KeyEnv,
    setPressed: (Boolean) -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        setPressed(true)
        env.actions.keyFeedback()
        var totalDragX = 0f
        var scrubAccum = 0f
        var isScrubbing = false

        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                if (!isScrubbing) env.actions.commitText(" ")
                break
            }
            if (!env.settings.spaceCursorScrub) continue
            val dx = change.position.x - change.previousPosition.x
            totalDragX += dx
            if (!isScrubbing && abs(totalDragX) > env.touchSlop) {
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
                    env.actions.moveCursor(steps)
                }
                change.consume()
            }
        }
        setPressed(false)
    }
}

/** Fires [onStep] on touch-down, then repeats while held (used by the Text Editing D-pad). */
internal suspend fun PointerInputScope.repeatGesture(
    env: KeyEnv,
    setPressed: (Boolean) -> Unit,
    onStep: () -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        setPressed(true)
        env.actions.keyFeedback()
        onStep()
        val repeatJob = env.scope.launch {
            delay(350L)
            while (true) {
                onStep()
                delay(60L)
            }
        }
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
        }
        repeatJob.cancel()
        setPressed(false)
    }
}
