package com.zeeboard.app.data

import kotlinx.coroutines.flow.Flow

class ZeeboardRepository(
    private val typingDao: TypingHistoryDao,
    private val deletedDao: DeletedTextDao,
    private val clipboardDao: ClipboardDao
) {
    fun observeKeyboardHistory(limit: Int = 40): Flow<List<TypingHistoryEntity>> =
        typingDao.observeRecent(limit)

    fun searchTypingHistory(query: String = "", fromTs: Long? = null, toTs: Long? = null): Flow<List<TypingHistoryEntity>> =
        typingDao.searchHistory(query, fromTs, toTs)

    fun observeSessionTimeline(sessionId: String): Flow<List<TypingHistoryEntity>> =
        typingDao.observeSessionTimeline(sessionId)

    suspend fun saveTypingSnapshot(
        sessionId: String,
        packageName: String,
        appLabel: String,
        text: String,
        triggerReason: String
    ) {
        if (text.isBlank()) return
        typingDao.insert(
            TypingHistoryEntity(
                sessionId = sessionId,
                packageName = packageName,
                appLabel = appLabel,
                text = text,
                textHash = text.hashCode(),
                triggerReason = triggerReason
            )
        )
    }

    fun searchSessions(query: String = "", fromTs: Long? = null, toTs: Long? = null): Flow<List<SessionSummary>> =
        typingDao.searchSessions(query, fromTs, toTs)

    fun observeSessionCount(): Flow<Int> = typingDao.observeSessionCount()

    suspend fun getSnapshotsForSessions(sessionIds: List<String>): List<TypingHistoryEntity> =
        if (sessionIds.isEmpty()) emptyList() else typingDao.getSnapshotsForSessions(sessionIds)

    suspend fun getAllTypingSnapshots(): List<TypingHistoryEntity> = typingDao.getAll()

    suspend fun deleteSessions(sessionIds: List<String>) {
        if (sessionIds.isNotEmpty()) typingDao.deleteSessions(sessionIds)
    }

    suspend fun restoreTypingEntries(entries: List<TypingHistoryEntity>) {
        if (entries.isNotEmpty()) typingDao.insertAll(entries)
    }

    suspend fun deleteHistoryItem(id: Long) = typingDao.deleteById(id)
    suspend fun clearTypingHistory() = typingDao.clearAll()

    fun observeKeyboardDeleted(limit: Int = 40): Flow<List<DeletedTextEntity>> =
        deletedDao.observeRecent(limit)

    fun searchDeletedVault(query: String = "", fromTs: Long? = null, toTs: Long? = null): Flow<List<DeletedTextEntity>> =
        deletedDao.searchDeleted(query, fromTs, toTs)

    suspend fun recordDeletedText(
        packageName: String,
        appLabel: String,
        deletedText: String,
        contextBefore: String
    ) {
        if (deletedText.isBlank()) return
        deletedDao.insert(
            DeletedTextEntity(
                packageName = packageName,
                appLabel = appLabel,
                deletedText = deletedText,
                contextBefore = contextBefore
            )
        )
    }

    fun observeDeletedCount(): Flow<Int> = deletedDao.observeCount()

    suspend fun getDeletedByIds(ids: List<Long>): List<DeletedTextEntity> =
        if (ids.isEmpty()) emptyList() else deletedDao.getByIds(ids)

    suspend fun getAllDeleted(): List<DeletedTextEntity> = deletedDao.getAll()

    suspend fun deleteVaultItems(ids: List<Long>) {
        if (ids.isNotEmpty()) deletedDao.deleteByIds(ids)
    }

    suspend fun restoreVaultItems(items: List<DeletedTextEntity>) {
        if (items.isNotEmpty()) deletedDao.insertAll(items)
    }

    suspend fun deleteVaultItem(id: Long) = deletedDao.deleteById(id)
    suspend fun clearDeletedVault() = deletedDao.clearAll()

    fun observeKeyboardClipboard(): Flow<List<ClipboardItemEntity>> =
        clipboardDao.observeKeyboardClipboard()

    fun searchClipboard(query: String = "", tier: ClipboardTier? = null): Flow<List<ClipboardItemEntity>> =
        clipboardDao.searchAllClipboard(query, tier)

    fun observeKeyboardClipboardPreview(previewChars: Int): Flow<List<ClipboardItemEntity>> =
        clipboardDao.observeKeyboardClipboardPreview(previewChars)

    suspend fun getClipText(id: Long): String? = clipboardDao.getText(id)

    suspend fun getAllClips(): List<ClipboardItemEntity> = clipboardDao.getAll()

    /** Applies the retention rules chosen in Settings. Always call from Dispatchers.IO. */
    suspend fun runRetention(historyDays: Int, vaultMax: Int, clipMax: Int, clipHours: Int) {
        val now = System.currentTimeMillis()
        if (historyDays > 0) {
            val cutoff = now - historyDays * 86_400_000L
            typingDao.deleteOlderThan(cutoff)
            deletedDao.deleteOlderThan(cutoff)
        }
        if (vaultMax > 0) deletedDao.trimTo(vaultMax)
        clipboardDao.pruneExpiredRecent(now - clipHours * 3_600_000L)
        if (clipMax > 0) clipboardDao.pruneRecentOverLimit(clipMax)
    }

    suspend fun wipeAll() {
        typingDao.clearAll()
        deletedDao.clearAll()
        clipboardDao.clearAll()
    }

    suspend fun addClipboardClip(text: String, maxChars: Int = 100_000) {
        val trimmed = text.trim().take(maxChars)
        if (trimmed.isEmpty()) return
        val latest = clipboardDao.getLatestItem()
        if (latest?.text == trimmed) return
        clipboardDao.insert(ClipboardItemEntity(text = trimmed, tier = ClipboardTier.RECENT))
    }

    suspend fun setClipboardTier(id: Long, tier: ClipboardTier) =
        clipboardDao.updateTier(id, tier)

    fun observeClipboardCount(): Flow<Int> = clipboardDao.observeCount()

    suspend fun getClipboardByIds(ids: List<Long>): List<ClipboardItemEntity> =
        if (ids.isEmpty()) emptyList() else clipboardDao.getByIds(ids)

    suspend fun deleteClipboardItems(ids: List<Long>) {
        if (ids.isNotEmpty()) clipboardDao.deleteByIds(ids)
    }

    suspend fun restoreClipboardItems(items: List<ClipboardItemEntity>) {
        if (items.isNotEmpty()) clipboardDao.insertAll(items)
    }

    suspend fun getRecentClips(): List<ClipboardItemEntity> = clipboardDao.getRecent()

    /** Clears only RECENT clips; PINNED and SAVED_VAULT items are preserved. */
    suspend fun clearRecentClipboard() = clipboardDao.clearRecent()

    suspend fun deleteClipboardItem(id: Long) = clipboardDao.deleteById(id)

    suspend fun pruneOldRecentClips(retentionHours: Int = 48) {
        val cutoff = System.currentTimeMillis() - (retentionHours * 3600_000L)
        clipboardDao.pruneExpiredRecent(cutoff)
    }
}
