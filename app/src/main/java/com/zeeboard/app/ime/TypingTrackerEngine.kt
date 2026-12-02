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
    private val onLargeDeletionDetected: (deletedChunk: String) -> Unit
) {
    private var currentSessionId: String = UUID.randomUUID().toString()
    private var activePackage: String = ""
    private var activeAppLabel: String = ""
    private var isPausedOrIncognito: Boolean = false

    private var lastObservedText: String = ""
    private var lastSavedHash: Int = 0
    private var hasUnsavedChangesSince50sTick: Boolean = false

    private var idleJob: Job? = null
    private var active50sLoopJob: Job? = null

    fun startSession(packageName: String, appLabel: String, isPasswordOrIncognito: Boolean, initialText: String) {
        flushSessionEnd()
        currentSessionId = UUID.randomUUID().toString()
        activePackage = packageName
        activeAppLabel = appLabel
        isPausedOrIncognito = isPasswordOrIncognito
        lastObservedText = initialText
        lastSavedHash = initialText.hashCode()
        hasUnsavedChangesSince50sTick = false

        start50SecondCheckpointLoop()
    }

    fun setIncognito(incognito: Boolean) {
        isPausedOrIncognito = incognito
    }

    fun onTextChanged(newText: String) {
        if (isPausedOrIncognito) return
        if (newText == lastObservedText) return

        val charDrop = lastObservedText.length - newText.length
        if (charDrop >= 10 && lastObservedText.isNotBlank()) {
            val deletedPortion = extractDeletedDifference(lastObservedText, newText)
            if (deletedPortion.isNotBlank()) {
                onLargeDeletionDetected(deletedPortion)
                scope.launch {
                    repository.recordDeletedText(
                        packageName = activePackage,
                        appLabel = activeAppLabel,
                        deletedText = deletedPortion,
                        contextBefore = lastObservedText
                    )
                }
            }
        }

        lastObservedText = newText
        hasUnsavedChangesSince50sTick = true

        idleJob?.cancel()
        idleJob = scope.launch {
            delay(1500L)
            commitSnapshotIfChanged("IDLE_1_5S")
        }
    }

    private fun start50SecondCheckpointLoop() {
        active50sLoopJob?.cancel()
        active50sLoopJob = scope.launch {
            while (isActive) {
                delay(50_000L)
                // Save after 50 seconds ONLY if there has been a change in text
                if (!isPausedOrIncognito && hasUnsavedChangesSince50sTick) {
                    commitSnapshotIfChanged("ACTIVE_50S")
                    hasUnsavedChangesSince50sTick = false
                }
            }
        }
    }

    fun flushSessionEnd() {
        idleJob?.cancel()
        active50sLoopJob?.cancel()
        if (!isPausedOrIncognito && lastObservedText.isNotBlank()) {
            val textToSave = lastObservedText
            val hash = textToSave.hashCode()
            if (hash != lastSavedHash) {
                lastSavedHash = hash
                val session = currentSessionId
                val pkg = activePackage
                val label = activeAppLabel
                scope.launch {
                    repository.saveTypingSnapshot(session, pkg, label, textToSave, "SESSION_END")
                }
            }
        }
    }

    private suspend fun commitSnapshotIfChanged(reason: String) {
        val current = lastObservedText
        if (current.isBlank()) return
        val hash = current.hashCode()
        if (hash == lastSavedHash) return

        lastSavedHash = hash
        hasUnsavedChangesSince50sTick = false
        repository.saveTypingSnapshot(
            sessionId = currentSessionId,
            packageName = activePackage,
            appLabel = activeAppLabel,
            text = current,
            triggerReason = reason
        )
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
