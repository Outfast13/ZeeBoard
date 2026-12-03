package com.zeeboard.app.ime

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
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
import com.zeeboard.app.theme.KeyboardThemeConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    private var clipboardManager: ClipboardManager? = null

    private var lastDeletedQuickRestore by mutableStateOf<String?>(null)
    private var isIncognitoMode by mutableStateOf(false)
    private var isSensitiveField by mutableStateOf(false)
    private var currentImeAction by mutableIntStateOf(EditorInfo.IME_ACTION_NONE)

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
            persistScope.launch {
                app.repository.addClipboardClip(text)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        val app = application as ZeeboardApp
        trackerEngine = TypingTrackerEngine(
            repository = app.repository,
            scope = serviceScope,
            persistScope = persistScope,
            onLargeDeletionDetected = { deletedChunk ->
                lastDeletedQuickRestore = deletedChunk
            }
        )

        serviceScope.launch {
            withContext(Dispatchers.IO) { app.repository.pruneOldRecentClips() }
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
                val clipboardItems by app.repository.observeKeyboardClipboard().collectAsState(initial = emptyList())

                ZeeboardKeyboardView(
                    theme = themeConfig,
                    typingHistory = typingHistory,
                    deletedVault = deletedVault,
                    clipboardItems = clipboardItems,
                    quickRestoreDeleted = lastDeletedQuickRestore,
                    isIncognito = isIncognitoMode,
                    isSensitiveField = isSensitiveField,
                    imeAction = currentImeAction,
                    onToggleIncognito = {
                        isIncognitoMode = !isIncognitoMode
                        trackerEngine.setIncognito(isIncognitoMode, readCurrentFieldText())
                    },
                    onDismissQuickRestore = { lastDeletedQuickRestore = null },
                    onCommitText = { text -> commitAndTrack(text) },
                    onDeleteBackward = { deleteBackwardAndTrack() },
                    onDeleteWordBackward = { deleteWordBackwardAndTrack() },
                    onCursorMove = { delta -> moveCursor(delta) },
                    onEnterAction = { performEnterAction() },
                    onReplaceAllText = { newText -> replaceFieldText(newText) },
                    onTogglePinClip = { id, currentlyPinned ->
                        serviceScope.launch {
                            val targetTier = if (currentlyPinned) ClipboardTier.RECENT else ClipboardTier.PINNED
                            app.repository.setClipboardTier(id, targetTier)
                        }
                    },
                    onSaveClipToVault = { id ->
                        serviceScope.launch {
                            app.repository.setClipboardTier(id, ClipboardTier.SAVED_VAULT)
                        }
                    },
                    onOpenCompanionApp = {
                        val intent = Intent(this@ZeeboardImeService, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startActivity(intent)
                    }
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

        val pkg = info?.packageName ?: "unknown"
        val appLabel = resolveAppLabel(pkg)
        val isPassword = isPasswordField(info)
        isSensitiveField = isPassword
        if (!restarting) lastDeletedQuickRestore = null
        val initialText = readCurrentFieldText() ?: ""

        trackerEngine.startSession(
            packageName = pkg,
            appLabel = appLabel,
            isPassword = isPassword,
            isIncognito = isIncognitoMode,
            initialText = initialText
        )
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onFinishInputView(finishingInput: Boolean) {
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
        trackerEngine.onTextChanged(readCurrentFieldText())
    }

    override fun onDestroy() {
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

    private fun commitAndTrack(text: String) {
        currentInputConnection?.commitText(text, 1)
        trackerEngine.onTextChanged(readCurrentFieldText())
    }

    private fun deleteBackwardAndTrack() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
        trackerEngine.onTextChanged(readCurrentFieldText())
    }

    private fun deleteWordBackwardAndTrack() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(64, 0)?.toString() ?: return
        if (before.isEmpty()) return
        var idx = before.length - 1
        while (idx > 0 && before[idx].isWhitespace()) idx--
        while (idx > 0 && !before[idx - 1].isWhitespace()) idx--
        val deleteCount = before.length - idx
        if (deleteCount > 0) {
            ic.deleteSurroundingText(deleteCount, 0)
            trackerEngine.onTextChanged(readCurrentFieldText())
        }
    }

    private fun moveCursor(delta: Int) {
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
            trackerEngine.onTextChanged(readCurrentFieldText())
        }
    }

    private fun replaceFieldText(newText: String) {
        val ic = currentInputConnection ?: return
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        if (extracted != null) {
            ic.setSelection(0, extracted.text.length)
            ic.commitText(newText, 1)
        } else {
            val beforeLen = ic.getTextBeforeCursor(4000, 0)?.length ?: 0
            val afterLen = ic.getTextAfterCursor(4000, 0)?.length ?: 0
            if (beforeLen > 0 || afterLen > 0) {
                ic.deleteSurroundingText(beforeLen, afterLen)
            }
            ic.commitText(newText, 1)
        }
        trackerEngine.onTextChanged(readCurrentFieldText())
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
