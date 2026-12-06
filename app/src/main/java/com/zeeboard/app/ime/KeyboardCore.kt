package com.zeeboard.app.ime

import android.os.SystemClock
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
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
import com.zeeboard.app.settings.anim
import com.zeeboard.app.theme.KeyboardThemeConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.max

enum class KeyboardKind { TEXT, EMAIL, URL, NUMBER, PHONE }

enum class CaretMove { LEFT, RIGHT, UP, DOWN, WORD_LEFT, WORD_RIGHT, HOME, END }

/** Everything the keyboard UI can ask the IME service to do. */
interface KeyboardActions {
    fun commitText(text: String)
    /** A word decoded from a glide gesture; adds a leading space when needed. */
    fun commitGlideWord(text: String, isWord: Boolean)
    fun deleteBackward()
    fun deleteWordBackward()
    fun replaceLast(text: String)
    fun moveCursor(delta: Int)
    fun enter()
    fun replaceAllText(text: String)
    fun togglePin(id: Long, pinned: Boolean)
    fun saveToVault(id: Long)
    fun commitClip(id: Long)
    fun toggleIncognito()
    fun openApp()
    fun openSettings()
    fun keyFeedback()
    fun scrubTick()
    fun sendGif(file: File)
    fun recordEmoji(emoji: String)
    fun toggleVoice()
    fun pickSuggestion(word: String)
    // Text Editing panel
    fun setSelecting(on: Boolean)
    fun moveCaret(move: CaretMove, extend: Boolean)
    /** One of android.R.id.selectAll / cut / copy / paste. */
    fun editCommand(id: Int)
    /** [step] is the hold-repeat index: 0 = first press, then accelerating. */
    fun deleteAction(step: Int)
    fun clearAll()
}

internal class RectHolder { var rect: Rect = Rect.Zero }

internal class KeyGeometry {
    val rects = HashMap<String, Rect>()
    var overlayOrigin: Offset = Offset.Zero
    var overlaySize: IntSize = IntSize.Zero
    fun hit(p: Offset): String? = rects.entries.firstOrNull { it.value.contains(p) }?.key
    /** Real on-screen key centers (window coordinates), so decoding follows layout, one-handed mode and density. */
    fun centers(): Map<String, Offset> = rects.mapValues { it.value.center }
}

internal class KeyPreviewState {
    var label by mutableStateOf<String?>(null)
    var rect by mutableStateOf(Rect.Zero)
    var token = 0
}

internal class TrailPoint(val pos: Offset, val time: Long)

/** Shared state for all keys: settings, callbacks, glide geometry and the key-preview bubble. */
internal class KeyEnv(
    val settings: KeyboardSettings,
    val actions: KeyboardActions,
    val scope: CoroutineScope,
    val geometry: KeyGeometry,
    val preview: KeyPreviewState,
    val trail: SnapshotStateList<TrailPoint>,
    val decoder: GlideDecoder,
    val keyHeight: Dp,
    val touchSlop: Float
) {
    var shifted: Boolean = false
}

private const val LETTER_SP = 22f
private const val SPECIAL_SP = 14f

/**
 * One shape, one border rule and one pressed-state rule for every key. Press and release are animated:
 * the corner radius morphs (fast ease-out in, springy release) and the fill shifts tonally.
 */
@Composable
internal fun KeyBase(
    theme: KeyboardThemeConfig,
    settings: KeyboardSettings,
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
    val baseRadius = cornerRadius ?: settings.cornerRadiusDp.dp
    val pressedRadius = if (cornerRadius != null) cornerRadius else baseRadius * 1.9f

    val radiusSpec: AnimationSpec<Dp> = when {
        !settings.motionEnabled -> snap()
        pressed -> tween(settings.anim(60), easing = FastOutSlowInEasing)
        else -> spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium)
    }
    val radius by animateDpAsState(if (pressed) pressedRadius else baseRadius, radiusSpec, label = "keyRadius")

    val target = when {
        pressed -> lerp(baseColor, pressTint, 0.28f)
        isHighlighted -> lerp(baseColor, theme.accentColor, 0.3f)
        else -> baseColor
    }
    val fill by animateColorAsState(
        targetValue = target,
        animationSpec = if (settings.motionEnabled) tween(settings.anim(70)) else snap(),
        label = "keyFill"
    )
    val shape = RoundedCornerShape(radius.coerceAtLeast(0.dp))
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

/** Modifier / function key (shift, ?123, comma, period, emoji): secondaryContainer with onSecondaryContainer content. */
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
    val content = if (isSpecial) theme.specialTextColor else theme.keyTextColor
    KeyBase(
        theme = theme,
        settings = env.settings,
        baseColor = if (isSpecial) theme.specialKeyFillColor else theme.keyFillColor,
        modifier = modifier,
        height = env.keyHeight,
        isHighlighted = isHighlighted,
        gesture = { setPressed -> keyTapGesture(env, setPressed) { latestOnDown.value() } }
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = iconDescription,
                tint = if (isHighlighted) theme.accentColor else content,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Text(
                text = label,
                color = if (isHighlighted) theme.accentColor else content,
                fontSize = (SPECIAL_SP * env.settings.labelScale).sp,
                fontWeight = FontWeight.Medium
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
        settings = env.settings,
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
            fontSize = (LETTER_SP * env.settings.labelScale).sp,
            fontWeight = FontWeight.Normal
        )
        if (alt != null && env.settings.showKeyHints) {
            Text(
                text = alt,
                color = theme.keyTextColor.copy(alpha = 0.55f),
                fontSize = (9.5f * env.settings.labelScale).sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 3.dp, end = 5.dp)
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
        val glideThreshold = max(env.touchSlop * 3f, bounds.rect.width * 0.9f) / settings.glideSensitivity.coerceIn(0.5f, 2f)
        val keyPath = ArrayList<String>()
        val points = ArrayList<Offset>()
        if (glideId != null) keyPath.add(glideId)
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
                    env.actions.replaceLast("") // remove the first letter that was committed on touch-down
                    env.preview.label = null
                    env.trail.clear()
                    points.add(startWindow)
                    env.trail.add(TrailPoint(startWindow, SystemClock.uptimeMillis()))
                }
                if (gliding) {
                    points.add(windowPos)
                    if (settings.showGlideTrail) env.trail.add(TrailPoint(windowPos, SystemClock.uptimeMillis()))
                    val key = env.geometry.hit(windowPos)
                    if (key != null && keyPath.last() != key) keyPath.add(key)
                    change.consume()
                }
            }
        }
        longJob?.cancel()

        if (gliding) {
            // The trail is not cleared here: it fades out on its own (see the overlay in the keyboard view).
            val keyWidth = env.geometry.rects["q"]?.width ?: bounds.rect.width
            val word = env.decoder.decode(points, keyPath, env.geometry.centers(), keyWidth)
            val raw = word ?: keyPath.joinToString("")
            val out = if (wasShifted && raw.isNotEmpty()) raw.replaceFirstChar { it.uppercaseChar() } else raw
            env.actions.commitGlideWord(out, word != null)
        }
        setPressed(false)

        // Hide the preview on lift; the bubble animates its own 90ms fade-out.
        if (env.preview.token == token) env.preview.label = null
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
        val interval = env.settings.deleteRepeatMs.toLong().coerceAtLeast(20L)
        val repeatJob = env.scope.launch {
            delay(380L)
            var repeats = 0
            while (!isSwiping) {
                env.actions.deleteBackward()
                repeats++
                delay(if (repeats > 12) (interval * 0.6f).toLong().coerceAtLeast(16L) else interval)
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

/** Tap inserts a space; a horizontal drag scrubs the cursor one character per 18px with a haptic tick. */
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
                    env.actions.scrubTick()
                }
                change.consume()
            }
        }
        setPressed(false)
    }
}

/** Fires [onStep] (with the repeat index) on touch-down, then repeats while held. */
internal suspend fun PointerInputScope.repeatGesture(
    env: KeyEnv,
    setPressed: (Boolean) -> Unit,
    intervalMs: Long = 60L,
    onStep: (Int) -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        setPressed(true)
        env.actions.keyFeedback()
        onStep(0)
        val repeatJob = env.scope.launch {
            delay(350L)
            var i = 1
            while (true) {
                onStep(i++)
                delay(intervalMs)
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
