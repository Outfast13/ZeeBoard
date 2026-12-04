package com.zeeboard.app.ime

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.widget.Toast
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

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

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // Database writes live here so a final SESSION_END snapshot still lands when the service is destroyed.
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var trackerEngine: TypingTrackerEngine
    private lateinit var feedback: KeyFeedback
    private lateinit var voice: VoiceInput
    private var clipboardManager: ClipboardManager? = null

    private var lastDeletedQuickRestore by mutableStateOf<String?>(null)
    private var isIncognitoMode by mutableStateOf(false)
    private var isSensitiveField by mutableStateOf(false)
    private var currentImeAction by mutableIntStateOf(EditorInfo.IME_ACTION_NONE)
    private var keyboardKind by mutableStateOf(KeyboardKind.TEXT)
    private var shouldCapitalize by mutableStateOf(false)
    private var settings by mutableStateOf(KeyboardSettings())
    private var gifs by mutableStateOf<List<File>>(emptyList())
    private var voiceListening by mutableStateOf(false)
    private var voiceMessage by mutableStateOf<String?>(null)

    private lateinit var glideDecoder: GlideDecoder
    private val wordBuffer = StringBuilder()
    private var currentWord by mutableStateOf("")
    private var suggestions by mutableStateOf<List<String>>(emptyList())

    private var readJob: Job? = null
    private var lastFieldReadAt = 0L
    private var lastSpaceAt = 0L

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (isIncognitoMode) return@OnPrimaryClipChangedListener
        val clip = clipboardManager?.primaryClip ?: return@OnPrimaryClipChangedListener
        if (clip.itemCount == 0) return@OnPrimaryClipChangedListener
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val isSensitive = clip.description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) == true
            if (isSensitive) return@OnPrimaryClipChangedListener
        }
        val text = clip.getItemAt(0)?.coerceToText(this)?.toString()
        if (!text.isNullOrBlank()) {
            val app = application as ZeeboardApp
            persistScope.launch { app.repository.addClipboardClip(text) }
        }
    }

    private val actions = object : KeyboardActions {
        override fun commitText(text: String) = commitAndTrack(text)
        override fun deleteBackward() = deleteBackwardFast()
        override fun deleteWordBackward() = deleteWordBackwardAndTrack()
        override fun replaceLast(text: String) {
            val ic = currentInputConnection ?: return
            ic.deleteSurroundingText(1, 0)
            ic.commitText(text, 1)
            scheduleFieldRead()
        }
        override fun moveCursor(delta: Int) = moveCursorBy(delta)
        override fun enter() = performEnterAction()
        override fun replaceAllText(text: String) = replaceFieldText(text)
        override fun togglePin(id: Long, pinned: Boolean) {
            val app = application as ZeeboardApp
            serviceScope.launch {
                app.repository.setClipboardTier(id, if (pinned) ClipboardTier.RECENT else ClipboardTier.PINNED)
            }
        }
        override fun saveToVault(id: Long) {
            val app = application as ZeeboardApp
            serviceScope.launch { app.repository.setClipboardTier(id, ClipboardTier.SAVED_VAULT) }
        }
        override fun toggleIncognito() {
            isIncognitoMode = !isIncognitoMode
            trackerEngine.setIncognito(isIncognitoMode, readCurrentFieldText())
        }
        override fun dismissQuickRestore() {
            lastDeletedQuickRestore = null
        }
        override fun openApp() {
            startActivity(Intent(this@ZeeboardImeService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        override fun keyFeedback() = feedback.perform(settings)
        override fun sendGif(file: File) = commitGif(file)
        override fun recordEmoji(emoji: String) {
            val app = application as ZeeboardApp
            persistScope.launch { app.settingsStore.pushRecentEmoji(emoji) }
        }
        override fun toggleVoice() {
            if (voice.isListening) voice.stop() else voice.start(settings)
        }
        override fun pickSuggestion(word: String) = applySuggestion(word)
        override fun moveCaret(keyCode: Int, extend: Boolean) = sendCaretKey(keyCode, extend)
        override fun editCommand(id: Int) {
            currentInputConnection?.performContextMenuAction(id)
            resetWord()
            scheduleFieldRead()
        }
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
            onLargeDeletionDetected = { deletedChunk -> lastDeletedQuickRestore = deletedChunk }
        )

        serviceScope.launch { app.settingsStore.flow.collect { settings = it } }
        serviceScope.launch { withContext(Dispatchers.IO) { app.repository.pruneOldRecentClips() } }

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
                val clipboardItems by app.repository.observeKeyboardClipboard().collectAsState(initial = emptyList())
                val recentEmoji by app.settingsStore.recentEmoji.collectAsState(initial = emptyList())

                ZeeboardKeyboardView(
                    theme = themeConfig,
                    settings = settings,
                    keyboardKind = keyboardKind,
                    typingHistory = typingHistory,
                    deletedVault = deletedVault,
                    clipboardItems = clipboardItems,
                    recentEmoji = recentEmoji,
                    gifs = gifs,
                    suggestions = suggestions,
                    currentWord = currentWord,
                    glideDecoder = glideDecoder,
                    quickRestoreDeleted = lastDeletedQuickRestore,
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
        isSensitiveField = isPassword
        if (!restarting) lastDeletedQuickRestore = null
        resetWord()
        val initialText = if (isPassword) "" else readCurrentFieldText() ?: ""

        trackerEngine.startSession(
            packageName = pkg,
            appLabel = resolveAppLabel(pkg),
            isPassword = isPassword,
            isIncognito = isIncognitoMode,
            initialText = initialText
        )
        updateAutoCapitalize()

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
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        // Never read the field synchronously here: that cross-process call is what made typing feel laggy.
        scheduleFieldRead()
    }

    override fun onDestroy() {
        voice.destroy()
        (application as ZeeboardApp).learnedWords.saveIfDirty()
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

    // ───────────────────────── fast editing helpers ─────────────────────────

    /** Reads the field once after typing pauses (120ms), or at most every 2s during continuous typing. */
    private fun scheduleFieldRead() {
        val now = SystemClock.uptimeMillis()
        if (now - lastFieldReadAt > 2000L) {
            readJob?.cancel()
            readAndTrack()
            return
        }
        readJob?.cancel()
        readJob = serviceScope.launch {
            delay(120L)
            readAndTrack()
        }
    }

    private fun readAndTrack() {
        lastFieldReadAt = SystemClock.uptimeMillis()
        if (!isSensitiveField && !isIncognitoMode) {
            trackerEngine.onTextChanged(readCurrentFieldText())
        }
        updateAutoCapitalize()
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

    private fun commitAndTrack(text: String) {
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        if (text == " " && settings.doubleSpacePeriod && now - lastSpaceAt < 400L) {
            val before = ic.getTextBeforeCursor(2, 0)?.toString().orEmpty()
            if (before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()) {
                ic.deleteSurroundingText(1, 0)
                ic.commitText(". ", 1)
                lastSpaceAt = 0L
                scheduleFieldRead()
                return
            }
        }
        lastSpaceAt = if (text == " ") now else 0L
        ic.commitText(text, 1)
        trackWord(text)
        scheduleFieldRead()
    }

    // ───────────────────────── word learning + suggestions ─────────────────────────

    private fun canLearn(): Boolean =
        settings.learnWords && !isIncognitoMode && !isSensitiveField && keyboardKind == KeyboardKind.TEXT

    /** Follows the word under the cursor from the characters we commit (no extra IPC calls). */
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
            }
        }
        publishSuggestions()
    }

    private fun finishWord() {
        if (wordBuffer.length >= 2 && canLearn()) {
            val word = wordBuffer.toString().lowercase()
            if (word.all { it.isLetter() || it == '\'' }) {
                (application as ZeeboardApp).learnedWords.learn(word)
            }
        }
        wordBuffer.setLength(0)
    }

    private fun resetWord() {
        wordBuffer.setLength(0)
        publishSuggestions()
    }

    private fun publishSuggestions() {
        currentWord = wordBuffer.toString()
        suggestions = if (settings.showSuggestions && !isSensitiveField && wordBuffer.isNotEmpty() &&
            keyboardKind == KeyboardKind.TEXT
        ) {
            glideDecoder.suggest(wordBuffer.toString(), 3)
        } else {
            emptyList()
        }
    }

    private fun applySuggestion(word: String) {
        val ic = currentInputConnection ?: return
        if (wordBuffer.isNotEmpty()) ic.deleteSurroundingText(wordBuffer.length, 0)
        wordBuffer.setLength(0)
        ic.commitText("$word ", 1)
        if (word.length >= 2 && canLearn()) {
            (application as ZeeboardApp).learnedWords.learn(word.lowercase())
        }
        lastSpaceAt = SystemClock.uptimeMillis()
        publishSuggestions()
        scheduleFieldRead()
    }

    private fun sendCaretKey(keyCode: Int, extend: Boolean) {
        val ic = currentInputConnection ?: return
        val meta = if (extend) KeyEvent.META_SHIFT_ON else 0
        val now = SystemClock.uptimeMillis()
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta))
        resetWord()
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
            ic.setSelection(newPos, newPos)
            return
        }
        val beforeLen = ic.getTextBeforeCursor(2000, 0)?.length ?: return
        val afterLen = ic.getTextAfterCursor(2000, 0)?.length ?: 0
        val newPos = (beforeLen + delta).coerceIn(0, beforeLen + afterLen)
        ic.setSelection(newPos, newPos)
    }

    private fun performEnterAction() {
        finishWord()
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
            ic.setSelection(0, extracted.text.length)
            ic.commitText(newText, 1)
        } else {
            val beforeLen = ic.getTextBeforeCursor(4000, 0)?.length ?: 0
            val afterLen = ic.getTextAfterCursor(4000, 0)?.length ?: 0
            if (beforeLen > 0 || afterLen > 0) ic.deleteSurroundingText(beforeLen, afterLen)
            ic.commitText(newText, 1)
        }
        scheduleFieldRead()
    }

    /** Sends an imported GIF through the standard keyboard "commit content" API. */
    private fun commitGif(file: File) {
        val ic = currentInputConnection
        val info = currentInputEditorInfo
        if (ic == null || info == null) return
        val accepted = EditorInfoCompat.getContentMimeTypes(info)
            .any { ClipDescription.compareMimeTypes("image/gif", it) }
        if (!accepted) {
            Toast.makeText(this, "This app doesn't accept GIFs from keyboards", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = FileProvider.getUriForFile(this, "com.zeeboard.app.fileprovider", file)
        val content = InputContentInfoCompat(uri, ClipDescription("GIF", arrayOf("image/gif")), null)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION
        } else {
            0
        }
        val ok = InputConnectionCompat.commitContent(ic, info, content, flags, null)
        if (!ok) Toast.makeText(this, "Couldn't send GIF", Toast.LENGTH_SHORT).show()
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
