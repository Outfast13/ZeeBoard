package com.zeeboard.app.ime

import com.zeeboard.app.data.ZeeboardRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

class TypingTrackerEngine(
    private val repository: ZeeboardRepository,
    private val scope: CoroutineScope,
    private val persistScope: CoroutineScope,
    private val onLargeDeletionDetected: (deletedChunk: String) -> Unit,
    private val vaultEnabled: () -> Boolean = { true }
) {
    private var currentSessionId: String = UUID.randomUUID().toString()
    private var activePackage: String = ""
    private var activeAppLabel: String = ""
    private var isPasswordField: Boolean = false
    private var isUserIncognito: Boolean = false

    private val isPaused: Boolean
        get() = isPasswordField || isUserIncognito

    private var lastObservedText: String = ""
    private var lastSavedHash: Int = 0
    private var hasUnsavedChangesSince50sTick: Boolean = false
    private var suppressDeletionUntilMs: Long = 0L

    private var burstBaselineText: String = ""
    private var burstAccumulatedDrop: Int = 0
    private var burstResetJob: Job? = null

    private var idleJob: Job? = null
    private var active50sLoopJob: Job? = null

    fun startSession(
        packageName: String,
        appLabel: String,
        isPassword: Boolean,
        isIncognito: Boolean,
        initialText: String
    ) {
        flushSessionEnd()
        currentSessionId = UUID.randomUUID().toString()
        activePackage = packageName
        activeAppLabel = appLabel
        isPasswordField = isPassword
        isUserIncognito = isIncognito
        lastObservedText = initialText
        lastSavedHash = initialText.hashCode()
        hasUnsavedChangesSince50sTick = false
        burstBaselineText = initialText
        burstAccumulatedDrop = 0
        burstResetJob?.cancel()

        start50SecondCheckpointLoop()
    }

    fun setIncognito(incognito: Boolean, currentFieldText: String? = null) {
        isUserIncognito = incognito
        if (!incognito && currentFieldText != null) {
            lastObservedText = currentFieldText
            lastSavedHash = currentFieldText.hashCode()
            burstBaselineText = currentFieldText
            burstAccumulatedDrop = 0
        }
    }

    fun markSendAction() {
        suppressDeletionUntilMs = System.currentTimeMillis() + 1200L
        burstAccumulatedDrop = 0
        burstResetJob?.cancel()
    }

    fun onTextChanged(newText: String?) {
        if (newText == null || isPaused) return
        if (newText == lastObservedText) return

        val now = System.currentTimeMillis()
        val charDrop = lastObservedText.length - newText.length

        if (now > suppressDeletionUntilMs && charDrop > 0) {
            if (burstAccumulatedDrop == 0) {
                burstBaselineText = lastObservedText
            }
            burstAccumulatedDrop += charDrop
            burstResetJob?.cancel()

            if (charDrop >= 10) {
                recordDeletionChunk(lastObservedText, newText)
                burstAccumulatedDrop = 0
            } else {
                val latestText = newText
                val baseline = burstBaselineText
                val totalDrop = burstAccumulatedDrop
                burstResetJob = scope.launch {
                    delay(750L)
                    if (totalDrop >= 10 && baseline.length - latestText.length >= 10) {
                        recordDeletionChunk(baseline, latestText)
                    }
                    burstAccumulatedDrop = 0
                }
            }
        } else if (charDrop <= 0) {
            burstAccumulatedDrop = 0
            burstResetJob?.cancel()
        }

        lastObservedText = newText
        hasUnsavedChangesSince50sTick = true

        idleJob?.cancel()
        idleJob = scope.launch {
            delay(1500L)
            commitSnapshotIfChanged("IDLE_1_5S")
        }
    }

    /** Logs a block removed by the Text Editing panel (selection delete / clear all) to the vault. */
    fun recordManualDeletion(deleted: String, fieldText: String) {
        // The following field read would see the same drop; skip that one so it is not stored twice.
        markSendAction()
        if (isPaused || !vaultEnabled() || deleted.isBlank()) return
        val pkg = activePackage
        val label = activeAppLabel
        persistScope.launch {
            repository.recordDeletedText(
                packageName = pkg,
                appLabel = label,
                deletedText = deleted,
                contextBefore = fieldText.takeLast(4000)
            )
        }
    }

    private fun recordDeletionChunk(oldText: String, newText: String) {
        if (oldText.isBlank() || !vaultEnabled()) return
        val deletedPortion = extractDeletedDifference(oldText, newText)
        if (deletedPortion.isNotBlank()) {
            onLargeDeletionDetected(deletedPortion)
            val pkg = activePackage
            val label = activeAppLabel
            persistScope.launch {
                repository.recordDeletedText(
                    packageName = pkg,
                    appLabel = label,
                    deletedText = deletedPortion,
                    contextBefore = oldText.takeLast(4000)
                )
            }
        }
    }

    private fun start50SecondCheckpointLoop() {
        active50sLoopJob?.cancel()
        active50sLoopJob = scope.launch {
            while (isActive) {
                delay(50_000L)
                // Save after 50 seconds ONLY if there has been a change in text
                if (!isPaused && hasUnsavedChangesSince50sTick) {
                    commitSnapshotIfChanged("ACTIVE_50S")
                    hasUnsavedChangesSince50sTick = false
                }
            }
        }
    }

    fun flushSessionEnd() {
        idleJob?.cancel()
        active50sLoopJob?.cancel()
        burstResetJob?.cancel()
        if (!isPaused && lastObservedText.isNotBlank()) {
            val textToSave = lastObservedText
            val hash = textToSave.hashCode()
            if (hash != lastSavedHash) {
                lastSavedHash = hash
                val session = currentSessionId
                val pkg = activePackage
                val label = activeAppLabel
                persistScope.launch {
                    repository.saveTypingSnapshot(session, pkg, label, textToSave, "SESSION_END")
                }
            }
        }
    }

    /** Runs on the main thread (state is only touched there); only the database write goes to persistScope. */
    private fun commitSnapshotIfChanged(reason: String) {
        if (isPaused) return
        val current = lastObservedText
        if (current.isBlank()) return
        val hash = current.hashCode()
        if (hash == lastSavedHash) return

        lastSavedHash = hash
        hasUnsavedChangesSince50sTick = false
        val session = currentSessionId
        val pkg = activePackage
        val label = activeAppLabel
        persistScope.launch {
            repository.saveTypingSnapshot(
                sessionId = session,
                packageName = pkg,
                appLabel = label,
                text = current,
                triggerReason = reason
            )
        }
    }

    private fun extractDeletedDifference(oldText: String, newText: String): String {
        if (newText.isEmpty()) return oldText
        var prefixLen = 0
        val minLen = minOf(oldText.length, newText.length)
        while (prefixLen < minLen && oldText[prefixLen] == newText[prefixLen]) {
            prefixLen++
        }
        var oldEnd = oldText.length - 1
        var newEnd = newText.length - 1
        while (oldEnd >= prefixLen && newEnd >= prefixLen && oldText[oldEnd] == newText[newEnd]) {
            oldEnd--
            newEnd--
        }
        return if (oldEnd >= prefixLen) oldText.substring(prefixLen, oldEnd + 1) else oldText
    }
}
