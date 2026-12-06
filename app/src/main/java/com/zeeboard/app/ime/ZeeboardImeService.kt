package com.zeeboard.app.ime

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.SystemClock
import android.text.InputType
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.widget.Toast
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.FileProvider
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.zeeboard.app.MainActivity
import com.zeeboard.app.ZeeboardApp
import com.zeeboard.app.data.ClipboardTier
import com.zeeboard.app.settings.KeyboardSettings
import com.zeeboard.app.theme.KeyboardThemeConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

class ZeeboardImeService : InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    // UI-facing work only. Every database / disk operation goes through [persistScope] (Dispatchers.IO).
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var trackerEngine: TypingTrackerEngine
    private lateinit var feedback: KeyFeedback
    private lateinit var voice: VoiceInput
    private lateinit var glideDecoder: GlideDecoder
    private var clipboardManager: ClipboardManager? = null

    private var isIncognitoMode by mutableStateOf(false)
    private var isSensitiveField by mutableStateOf(false)
    private var currentImeAction by mutableIntStateOf(EditorInfo.IME_ACTION_NONE)
    private var keyboardKind by mutableStateOf(KeyboardKind.TEXT)
    private var shouldCapitalize by mutableStateOf(false)
    private var settings by mutableStateOf(KeyboardSettings())
    private var gifs by mutableStateOf<List<File>>(emptyList())
    private var voiceListening by mutableStateOf(false)
    private var voiceMessage by mutableStateOf<String?>(null)
    private var suggestions by mutableStateOf<List<String>>(emptyList())

    // word under the cursor + last completed word (drive learning, completions and next-word prediction)
    private val wordBuffer = StringBuilder()
    private var lastWord = ""

    // Text Editing selection state
    private var selecting = false
    private var selAnchor = 0
    private var selCursor = 0

    private var readJob: Job? = null
    private var lastFieldReadAt = 0L
    private var lastSpaceAt = 0L

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (isIncognitoMode || !settings.loggingEnabled) return@OnPrimaryClipChangedListener
        val clip = clipboardManager?.primaryClip ?: return@OnPrimaryClipChangedListener
        if (clip.itemCount == 0) return@OnPrimaryClipChangedListener
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val sensitive = clip.description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) == true
            if (sensitive) return@OnPrimaryClipChangedListener
        }
        val s = settings
        val app = application as ZeeboardApp
        // Reading and storing the clip (possibly 10,000+ characters) never touches the main thread.
        persistScope.launch {
            val text = runCatching { clip.getItemAt(0)?.coerceToText(this@ZeeboardImeService)?.toString() }.getOrNull()
            if (!text.isNullOrBlank()) {
                app.repository.addClipboardClip(text, s.maxClipChars)
                app.repository.runRetention(s.historyRetentionDays, s.vaultMaxItems, s.clipboardMaxItems, s.clipboardRetentionHours)
            }
        }
    }

    private val actions = object : KeyboardActions {
        override fun commitText(text: String) = commitAndTrack(text)
        override fun commitGlideWord(text: String, isWord: Boolean) = commitGlide(text, isWord)
        override fun deleteBackward() = deleteBackwardFast()
        override fun deleteWordBackward() = deleteWordBackwardAndTrack()
        override fun replaceLast(text: String) {
            val ic = currentInputConnection ?: return
            ic.deleteSurroundingText(1, 0)
            if (wordBuffer.isNotEmpty()) wordBuffer.setLength(wordBuffer.length - 1)
            if (text.isNotEmpty()) {
                ic.commitText(text, 1)
                trackWord(text)
            } else {
                publishSuggestions()
            }
            scheduleFieldRead()
        }
        override fun moveCursor(delta: Int) = moveCursorBy(delta)
        override fun enter() = performEnterAction()
        override fun replaceAllText(text: String) = replaceFieldText(text)
        override fun togglePin(id: Long, pinned: Boolean) {
            val app = application as ZeeboardApp
            persistScope.launch { app.repository.setClipboardTier(id, if (pinned) ClipboardTier.RECENT else ClipboardTier.PINNED) }
        }
        override fun saveToVault(id: Long) {
            val app = application as ZeeboardApp
            persistScope.launch { app.repository.setClipboardTier(id, ClipboardTier.SAVED_VAULT) }
        }
        override fun commitClip(id: Long) {
            val app = application as ZeeboardApp
            persistScope.launch {
                val text = app.repository.getClipText(id)
                if (text != null) withContext(Dispatchers.Main) { commitAndTrack(text) }
            }
        }
        override fun toggleIncognito() {
            isIncognitoMode = !isIncognitoMode
            trackerEngine.setIncognito(isIncognitoMode, readCurrentFieldText())
        }
        override fun openApp() = launchCompanion(-1)
        override fun openSettings() = launchCompanion(4)
        override fun keyFeedback() = feedback.perform(settings)
        override fun scrubTick() {
            if (!settings.hapticsEnabled) return
            val view = window?.window?.decorView
            if (view != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                view.performHapticFeedback(HapticFeedbackConstants.TEXT_HANDLE_MOVE)
            } else {
                feedback.perform(settings)
            }
        }
        override fun sendGif(file: File) = commitGif(file)
        override fun recordEmoji(emoji: String) {
            val app = application as ZeeboardApp
            persistScope.launch { app.settingsStore.pushRecentEmoji(emoji) }
        }
        override fun toggleVoice() {
            if (voice.isListening) voice.stop() else voice.start(settings)
        }
        override fun pickSuggestion(word: String) = applySuggestion(word)
        override fun setSelecting(on: Boolean) = setSelectMode(on)
        override fun moveCaret(move: CaretMove, extend: Boolean) = moveCaretBy(move, extend)
        override fun editCommand(id: Int) {
            currentInputConnection?.performContextMenuAction(id)
            resetWord()
            scheduleFieldRead()
        }
        override fun deleteAction(step: Int) = deleteSelectionOrChar(step)
        override fun clearAll() = clearEntireField()
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        val app = application as ZeeboardApp
        feedback = KeyFeedback(this)
        glideDecoder = GlideDecoder(app.learnedWords)
        voice = VoiceInput(
            context = this,
            onText = { text -> commitAndTrack(text) },
            onStatus = { listening, message ->
                voiceListening = listening
                voiceMessage = message
                if (!listening && message != null) {
                    serviceScope.launch {
                        delay(2500L)
                        if (!voiceListening) voiceMessage = null
                    }
                }
            }
        )
        trackerEngine = TypingTrackerEngine(
            repository = app.repository,
            scope = serviceScope,
            persistScope = persistScope,
            onLargeDeletionDetected = { },
            vaultEnabled = { settings.vaultCapture }
        )

        serviceScope.launch { app.settingsStore.flow.collect { settings = it } }
        persistScope.launch {
            val s = app.settingsStore.flow.first()
            app.repository.runRetention(s.historyRetentionDays, s.vaultMaxItems, s.clipboardMaxItems, s.clipboardRetentionHours)
        }

        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboardManager?.addPrimaryClipChangedListener(clipListener)
    }

    override fun onCreateInputView(): View {
        val decorView = window?.window?.decorView
        decorView?.setViewTreeLifecycleOwner(this)
        decorView?.setViewTreeViewModelStoreOwner(this)
        decorView?.setViewTreeSavedStateRegistryOwner(this)

        val app = application as ZeeboardApp

        return ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(this@ZeeboardImeService)
            setViewTreeViewModelStoreOwner(this@ZeeboardImeService)
            setViewTreeSavedStateRegistryOwner(this@ZeeboardImeService)

            setContent {
                val themeConfig by app.themePreferences.themeFlow.collectAsState(initial = KeyboardThemeConfig())
                val typingHistory by app.repository.observeKeyboardHistory().collectAsState(initial = emptyList())
                val deletedVault by app.repository.observeKeyboardDeleted().collectAsState(initial = emptyList())
                val clipFlow = remember(settings.clipPreviewChars) {
                    app.repository.observeKeyboardClipboardPreview(settings.clipPreviewChars)
                }
                val clipboardItems by clipFlow.collectAsState(initial = emptyList())
                val recentEmoji by app.settingsStore.recentEmoji.collectAsState(initial = emptyList())

                ZeeboardKeyboardView(
                    themeConfig = themeConfig,
                    settings = settings,
                    keyboardKind = keyboardKind,
                    typingHistory = typingHistory,
                    deletedVault = deletedVault,
                    clipboardItems = clipboardItems,
                    recentEmoji = recentEmoji,
                    gifs = gifs,
                    suggestions = suggestions,
                    glideDecoder = glideDecoder,
                    isIncognito = isIncognitoMode,
                    isSensitiveField = isSensitiveField,
                    imeAction = currentImeAction,
                    shouldCapitalize = shouldCapitalize,
                    voiceListening = voiceListening,
                    voiceMessage = voiceMessage,
                    actions = actions
                )
            }
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        }
        if (!lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        val noEnterAction = (info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        currentImeAction = if (noEnterAction) {
            EditorInfo.IME_ACTION_NONE
        } else {
            (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        }
        keyboardKind = detectKind(info)

        val pkg = info?.packageName ?: "unknown"
        val isPassword = isPasswordField(info)
        isSensitiveField = isPassword && settings.autoPauseSensitive
        lastWord = ""
        resetWord()
        selecting = false

        // Logging is off when: master switch off, user incognito, app excluded, or a sensitive field (if enabled).
        val logOff = isIncognitoMode || !settings.loggingEnabled || pkg in settings.excludedApps
        val initialText = if (isPassword || logOff) "" else readCurrentFieldText() ?: ""
        trackerEngine.startSession(
            packageName = pkg,
            appLabel = resolveAppLabel(pkg),
            isPassword = isSensitiveField,
            isIncognito = logOff,
            initialText = initialText
        )
        updateAutoCapitalize()
        refreshWordFromField()

        val app = application as ZeeboardApp
        persistScope.launch {
            val list = app.gifStore.list()
            withContext(Dispatchers.Main) { gifs = list }
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onFinishInputView(finishingInput: Boolean) {
        voice.stop()
        readJob?.cancel()
        resetWord()
        persistScope.launch { (application as ZeeboardApp).learnedWords.saveIfDirty() }
        trackerEngine.flushSessionEnd()
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        }
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
        super.onFinishInputView(finishingInput)
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        scheduleFieldRead() // never read the field synchronously here
    }

    override fun onDestroy() {
        voice.destroy()
        persistScope.launch { (application as ZeeboardApp).learnedWords.saveIfDirty() }
        trackerEngine.flushSessionEnd()
        clipboardManager?.removePrimaryClipChangedListener(clipListener)
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.CREATED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
        store.clear()
        serviceScope.cancel()
        // persistScope is deliberately not cancelled: queued writes (e.g. the SESSION_END snapshot) must finish.
        super.onDestroy()
    }

    // ───────────────────────── debounced background tracking ─────────────────────────

    /** Typing history / caps / word context are refreshed 400ms after typing pauses (and at most every 3s while typing). */
    private fun scheduleFieldRead() {
        val now = SystemClock.uptimeMillis()
        if (now - lastFieldReadAt > 3000L) {
            readJob?.cancel()
            readAndTrack()
            return
        }
        readJob?.cancel()
        readJob = serviceScope.launch {
            delay(400L)
            readAndTrack()
        }
    }

    private fun readAndTrack() {
        lastFieldReadAt = SystemClock.uptimeMillis()
        if (!isSensitiveField && !isIncognitoMode && settings.loggingEnabled) {
            trackerEngine.onTextChanged(readCurrentFieldText())
        }
        updateAutoCapitalize()
        refreshWordFromField()
    }

    private fun updateAutoCapitalize() {
        val info = currentInputEditorInfo
        val ic = currentInputConnection
        shouldCapitalize = if (settings.autoCapitalize && keyboardKind == KeyboardKind.TEXT && ic != null && info != null) {
            ic.getCursorCapsMode(info.inputType) != 0
        } else {
            false
        }
    }

    /** Looks at the 64 characters before the cursor to find the word being typed / the last completed word. */
    private fun refreshWordFromField() {
        val ic = currentInputConnection ?: return
        if (isSensitiveField || keyboardKind != KeyboardKind.TEXT) {
            suggestions = emptyList()
            return
        }
        val before = ic.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        if (before.isEmpty()) {
            wordBuffer.setLength(0)
            lastWord = ""
        } else if (before.last().isWhitespace()) {
            wordBuffer.setLength(0)
            val trimmed = before.trimEnd()
            lastWord = if (trimmed.isNotEmpty() && trimmed.last() in ".!?") "" else trimmed.takeLastWhile { it.isLetter() || it == '\'' }.lowercase()
        } else {
            val tail = before.takeLastWhile { it.isLetter() || it == '\'' }
            if (tail.isNotEmpty() && tail.length == before.length - before.dropLast(tail.length).length) {
                wordBuffer.setLength(0)
                wordBuffer.append(tail)
                val rest = before.dropLast(tail.length).trimEnd()
                lastWord = if (rest.isNotEmpty() && rest.last() in ".!?") "" else rest.takeLastWhile { it.isLetter() || it == '\'' }.lowercase()
            } else {
                wordBuffer.setLength(0)
                lastWord = ""
            }
        }
        publishSuggestions()
    }

    // ───────────────────────── word learning + suggestions ─────────────────────────

    private fun canLearn(): Boolean =
        settings.learnWords && !isIncognitoMode && !isSensitiveField && keyboardKind == KeyboardKind.TEXT

    private fun trackWord(text: String) {
        if (text.length > 48) {
            resetWord()
            return
        }
        for (c in text) {
            if (c.isLetter() || (c == '\'' && wordBuffer.isNotEmpty())) {
                wordBuffer.append(c)
            } else {
                finishWord()
                if (c == '.' || c == '!' || c == '?') lastWord = ""
            }
        }
        publishSuggestions()
    }

    private fun finishWord() {
        if (wordBuffer.length >= 2) {
            val word = wordBuffer.toString().lowercase()
            if (canLearn() && word.all { it.isLetter() || it == '\'' }) {
                val learned = (application as ZeeboardApp).learnedWords
                learned.learn(word)
                if (lastWord.isNotEmpty()) learned.learnBigram(lastWord, word)
            }
            lastWord = word
        }
        wordBuffer.setLength(0)
    }

    private fun resetWord() {
        wordBuffer.setLength(0)
        publishSuggestions()
    }

    /** Completions while typing a word; next-word predictions right after one (bigrams, then starters). */
    private fun publishSuggestions() {
        suggestions = when {
            !settings.showSuggestions || isSensitiveField || keyboardKind != KeyboardKind.TEXT -> emptyList()
            wordBuffer.isNotEmpty() -> glideDecoder.suggest(wordBuffer.toString(), 3)
            settings.nextWordPrediction && lastWord.isNotEmpty() -> glideDecoder.nextWords(lastWord, 3)
            else -> emptyList()
        }
    }

    private fun needsLeadingSpace(): Boolean {
        val before = currentInputConnection?.getTextBeforeCursor(1, 0)?.toString().orEmpty()
        return before.isNotEmpty() && !before.last().isWhitespace() && before.last() !in "([{\"'"
    }

    private fun applySuggestion(word: String) {
        val ic = currentInputConnection ?: return
        val replacing = wordBuffer.isNotEmpty()
        if (replacing) ic.deleteSurroundingText(wordBuffer.length, 0)
        wordBuffer.setLength(0)
        val lead = if (!replacing && settings.autoSpaceAfterGlide && needsLeadingSpace()) " " else ""
        val trail = if (settings.autoSpaceAfterGlide) " " else ""
        ic.commitText("$lead$word$trail", 1)
        val lower = word.lowercase()
        if (word.length >= 2 && canLearn()) {
            val learned = (application as ZeeboardApp).learnedWords
            learned.learn(lower)
            if (lastWord.isNotEmpty()) learned.learnBigram(lastWord, lower)
        }
        lastWord = lower
        lastSpaceAt = SystemClock.uptimeMillis()
        publishSuggestions()
        scheduleFieldRead()
    }

    // ───────────────────────── editing helpers ─────────────────────────

    private fun commitAndTrack(text: String) {
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        if (text == " " && settings.doubleSpacePeriod && now - lastSpaceAt < 400L) {
            val before = ic.getTextBeforeCursor(2, 0)?.toString().orEmpty()
            if (before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()) {
                ic.deleteSurroundingText(1, 0)
                ic.commitText(". ", 1)
                lastSpaceAt = 0L
                lastWord = ""
                publishSuggestions()
                scheduleFieldRead()
                return
            }
        }
        lastSpaceAt = if (text == " ") now else 0L
        ic.commitText(text, 1)
        trackWord(text)
        scheduleFieldRead()
    }

    /** Word decoded from a glide: adds a leading space unless we are at the start / after whitespace or an opening bracket/quote. */
    private fun commitGlide(text: String, isWord: Boolean) {
        val auto = settings.autoSpaceAfterGlide && isWord
        val lead = if (auto && needsLeadingSpace()) " " else ""
        val trail = if (auto) " " else ""
        commitAndTrack("$lead$text$trail")
    }

    /** DEL key event handles selections natively and needs no read-back, so held backspace stays instant. */
    private fun deleteBackwardFast() {
        val ic = currentInputConnection ?: return
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
        if (wordBuffer.isNotEmpty()) wordBuffer.setLength(wordBuffer.length - 1)
        publishSuggestions()
        scheduleFieldRead()
    }

    private fun deleteWordBackwardAndTrack() {
        resetWord()
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(64, 0)?.toString() ?: return
        if (before.isEmpty()) return
        var idx = before.length - 1
        while (idx > 0 && before[idx].isWhitespace()) idx--
        while (idx > 0 && !before[idx - 1].isWhitespace()) idx--
        val deleteCount = before.length - idx
        if (deleteCount > 0) {
            ic.deleteSurroundingText(deleteCount, 0)
            scheduleFieldRead()
        }
    }

    private fun moveCursorBy(delta: Int) {
        resetWord()
        val ic = currentInputConnection ?: return
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        if (extracted != null) {
            val newPos = (extracted.selectionEnd + delta).coerceIn(0, extracted.text.length)
            ic.setSelection(extracted.startOffset + newPos, extracted.startOffset + newPos)
            return
        }
        val beforeLen = ic.getTextBeforeCursor(2000, 0)?.length ?: return
        val afterLen = ic.getTextAfterCursor(2000, 0)?.length ?: 0
        val newPos = (beforeLen + delta).coerceIn(0, beforeLen + afterLen)
        ic.setSelection(newPos, newPos)
    }

    private fun performEnterAction() {
        finishWord()
        lastWord = ""
        publishSuggestions()
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        val noEnterAction = (info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        val action = if (noEnterAction) {
            EditorInfo.IME_ACTION_NONE
        } else {
            info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        }
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            trackerEngine.markSendAction()
            trackerEngine.flushSessionEnd()
            ic.performEditorAction(action)
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            scheduleFieldRead()
        }
    }

    private fun replaceFieldText(newText: String) {
        resetWord()
        val ic = currentInputConnection ?: return
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        if (extracted != null) {
            ic.setSelection(extracted.startOffset, extracted.startOffset + extracted.text.length)
            ic.commitText(newText, 1)
        } else {
            val beforeLen = ic.getTextBeforeCursor(4000, 0)?.length ?: 0
            val afterLen = ic.getTextAfterCursor(4000, 0)?.length ?: 0
            if (beforeLen > 0 || afterLen > 0) ic.deleteSurroundingText(beforeLen, afterLen)
            ic.commitText(newText, 1)
        }
        scheduleFieldRead()
    }

    // ───────────────────────── Text Editing panel ─────────────────────────

    private class FieldSel(val text: String, val start: Int, val end: Int, val base: Int)

    private fun readSelection(): FieldSel? {
        val ic = currentInputConnection ?: return null
        val request = ExtractedTextRequest().apply { hintMaxChars = 100_000 }
        val ex = ic.getExtractedText(request, 0) ?: return null
        val text = ex.text?.toString() ?: return null
        val a = ex.selectionStart.coerceIn(0, text.length)
        val b = ex.selectionEnd.coerceIn(0, text.length)
        return FieldSel(text, min(a, b), max(a, b), ex.startOffset)
    }

    private fun setSelectMode(on: Boolean) {
        selecting = on
        if (on) {
            val sel = readSelection() ?: return
            selAnchor = sel.start
            selCursor = sel.end
        }
    }

    private fun moveCaretBy(move: CaretMove, extend: Boolean) {
        val ic = currentInputConnection ?: return
        val sel = readSelection() ?: return
        resetWord()
        val text = sel.text
        val hasSelection = sel.start != sel.end
        val step = settings.wordJumpStep.coerceIn(1, 5)

        if (extend) {
            if (!selecting) {
                selecting = true
                selAnchor = sel.start
                selCursor = sel.end
            } else if (!hasSelection) {
                selAnchor = sel.start
                selCursor = sel.start
            }
            selCursor = caretTarget(text, selCursor, move, step)
            ic.setSelection(sel.base + selAnchor, sel.base + selCursor)
        } else {
            val pos = when {
                hasSelection && (move == CaretMove.LEFT || move == CaretMove.UP || move == CaretMove.WORD_LEFT || move == CaretMove.HOME) -> sel.start
                hasSelection -> sel.end
                else -> sel.start
            }
            val target = if (hasSelection && (move == CaretMove.LEFT || move == CaretMove.RIGHT)) pos else caretTarget(text, pos, move, step)
            ic.setSelection(sel.base + target, sel.base + target)
            selAnchor = target
            selCursor = target
        }
    }

    private fun lineStart(text: String, pos: Int): Int = text.lastIndexOf('\n', pos - 1) + 1

    private fun lineEnd(text: String, pos: Int): Int {
        val i = text.indexOf('\n', pos)
        return if (i == -1) text.length else i
    }

    private fun caretTarget(text: String, pos: Int, move: CaretMove, step: Int): Int {
        val len = text.length
        return when (move) {
            CaretMove.LEFT -> max(0, pos - 1)
            CaretMove.RIGHT -> min(len, pos + 1)
            CaretMove.HOME -> lineStart(text, pos)
            CaretMove.END -> lineEnd(text, pos)
            CaretMove.UP -> {
                val start = lineStart(text, pos)
                if (start == 0) {
                    0
                } else {
                    val col = pos - start
                    val prevStart = lineStart(text, start - 1)
                    prevStart + min(col, start - 1 - prevStart)
                }
            }
            CaretMove.DOWN -> {
                val end = lineEnd(text, pos)
                if (end >= len) {
                    len
                } else {
                    val col = pos - lineStart(text, pos)
                    val nextStart = end + 1
                    nextStart + min(col, lineEnd(text, nextStart) - nextStart)
                }
            }
            CaretMove.WORD_LEFT -> {
                var p = pos
                repeat(step) {
                    while (p > 0 && !text[p - 1].isLetterOrDigit()) p--
                    while (p > 0 && text[p - 1].isLetterOrDigit()) p--
                }
                p
            }
            CaretMove.WORD_RIGHT -> {
                var p = pos
                repeat(step) {
                    while (p < len && !text[p].isLetterOrDigit()) p++
                    while (p < len && text[p].isLetterOrDigit()) p++
                }
                p
            }
        }
    }

    /**
     * DELETE: with a selection, removes the whole block in one commitText("") and logs it to the vault;
     * otherwise removes one character, and while held accelerates from characters to words.
     */
    private fun deleteSelectionOrChar(step: Int) {
        val ic = currentInputConnection ?: return
        if (step == 0) {
            val sel = readSelection()
            if (sel != null && sel.start != sel.end) {
                val deleted = sel.text.substring(sel.start, sel.end)
                ic.commitText("", 1)
                trackerEngine.recordManualDeletion(deleted, sel.text)
                resetWord()
                scheduleFieldRead()
                return
            }
        }
        if (step < 12) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) ic.deleteSurroundingTextInCodePoints(1, 0) else ic.deleteSurroundingText(1, 0)
            if (wordBuffer.isNotEmpty()) wordBuffer.setLength(wordBuffer.length - 1)
            publishSuggestions()
            scheduleFieldRead()
        } else {
            deleteWordBackwardAndTrack()
        }
    }

    private fun clearEntireField() {
        val ic = currentInputConnection ?: return
        val sel = readSelection()
        ic.performContextMenuAction(android.R.id.selectAll)
        ic.commitText("", 1)
        if (sel != null && sel.text.isNotBlank()) trackerEngine.recordManualDeletion(sel.text, sel.text)
        resetWord()
        lastWord = ""
        scheduleFieldRead()
    }

    private fun launchCompanion(tab: Int) {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (tab >= 0) intent.putExtra("tab", tab)
        startActivity(intent)
    }

    /** Sends an imported GIF through the standard keyboard "commit content" API. */
    private fun commitGif(file: File) {
        val ic = currentInputConnection
        val info = currentInputEditorInfo
        if (ic == null || info == null) return
        val accepted = EditorInfoCompat.getContentMimeTypes(info).any { ClipDescription.compareMimeTypes("image/gif", it) }
        if (!accepted) {
            Toast.makeText(this, "This app doesn't accept GIFs from keyboards", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = FileProvider.getUriForFile(this, "com.zeeboard.app.fileprovider", file)
        val content = InputContentInfoCompat(uri, ClipDescription("GIF", arrayOf("image/gif")), null)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION else 0
        if (!InputConnectionCompat.commitContent(ic, info, content, flags, null)) {
            Toast.makeText(this, "Couldn't send GIF", Toast.LENGTH_SHORT).show()
        }
    }

    private fun readCurrentFieldText(): String? {
        val ic = currentInputConnection ?: return null
        ic.getExtractedText(ExtractedTextRequest(), 0)?.text?.let { return it.toString() }
        val before = ic.getTextBeforeCursor(2000, 0) ?: return null
        val selected = ic.getSelectedText(0) ?: ""
        val after = ic.getTextAfterCursor(2000, 0) ?: ""
        return buildString {
            append(before)
            append(selected)
            append(after)
        }
    }

    private fun detectKind(info: EditorInfo?): KeyboardKind {
        val type = info?.inputType ?: return KeyboardKind.TEXT
        val variation = type and InputType.TYPE_MASK_VARIATION
        return when (type and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_DATETIME -> KeyboardKind.NUMBER
            InputType.TYPE_CLASS_PHONE -> KeyboardKind.PHONE
            InputType.TYPE_CLASS_TEXT -> when (variation) {
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> KeyboardKind.EMAIL
                InputType.TYPE_TEXT_VARIATION_URI -> KeyboardKind.URL
                else -> KeyboardKind.TEXT
            }
            else -> KeyboardKind.TEXT
        }
    }

    private fun isPasswordField(info: EditorInfo?): Boolean {
        val inputType = info?.inputType ?: return false
        if (inputType == InputType.TYPE_NULL) return false
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (inputClass) {
            InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    private fun resolveAppLabel(pkg: String): String {
        return try {
            val appInfo = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            pkg.substringAfterLast('.')
        }
    }
}
