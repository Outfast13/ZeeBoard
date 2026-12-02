package com.zeeboard.app.ime

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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

    private lateinit var trackerEngine: TypingTrackerEngine
    private var clipboardManager: ClipboardManager? = null

    private var lastDeletedQuickRestore by mutableStateOf<String?>(null)
    private var isIncognitoMode by mutableStateOf(false)

    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        val text = clipboardManager?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        if (!text.isNullOrBlank() && !isIncognitoMode) {
            val app = application as ZeeboardApp
            serviceScope.launch {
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
            onLargeDeletionDetected = { deletedChunk ->
                lastDeletedQuickRestore = deletedChunk
            }
        )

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
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(this@ZeeboardImeService)
            setViewTreeViewModelStoreOwner(this@ZeeboardImeService)
            setViewTreeSavedStateRegistryOwner(this@ZeeboardImeService)

            setContent {
                val themeConfig by app.themePreferences.themeFlow.collectAsState(initial = KeyboardThemeConfig())
                val typingHistory by app.repository.searchTypingHistory().collectAsState(initial = emptyList())
                val deletedVault by app.repository.searchDeletedVault().collectAsState(initial = emptyList())
                val clipboardItems by app.repository.observeKeyboardClipboard().collectAsState(initial = emptyList())

                ZeeboardKeyboardView(
                    theme = themeConfig,
                    typingHistory = typingHistory,
                    deletedVault = deletedVault,
                    clipboardItems = clipboardItems,
                    quickRestoreDeleted = lastDeletedQuickRestore,
                    isIncognito = isIncognitoMode,
                    onToggleIncognito = {
                        isIncognitoMode = !isIncognitoMode
                        trackerEngine.setIncognito(isIncognitoMode)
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
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        val pkg = info?.packageName ?: "unknown"
        val appLabel = resolveAppLabel(pkg)
        val isPassword = isPasswordField(info)
        val initialText = readCurrentFieldText()

        trackerEngine.startSession(
            packageName = pkg,
            appLabel = appLabel,
            isPasswordOrIncognito = isPassword || isIncognitoMode,
            initialText = initialText
        )
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        trackerEngine.flushSessionEnd()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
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
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        serviceScope.cancel()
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
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0) ?: return
        val newPos = (extracted.selectionEnd + delta).coerceIn(0, extracted.text.length)
        ic.setSelection(newPos, newPos)
    }

    private fun performEnterAction() {
        trackerEngine.flushSessionEnd()
        val ic = currentInputConnection ?: return
        val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
        if (action != null && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }

    private fun replaceFieldText(newText: String) {
        val ic = currentInputConnection ?: return
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        if (extracted != null) {
            ic.setSelection(0, extracted.text.length)
            ic.commitText(newText, 1)
        } else {
            ic.commitText(newText, 1)
        }
        trackerEngine.onTextChanged(readCurrentFieldText())
    }

    private fun readCurrentFieldText(): String {
        val ic = currentInputConnection ?: return ""
        return ic.getExtractedText(ExtractedTextRequest(), 0)?.text?.toString() ?: ""
    }

    private fun isPasswordField(info: EditorInfo?): Boolean {
        val inputType = info?.inputType ?: return false
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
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
