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

    suspend fun deleteVaultItem(id: Long) = deletedDao.deleteById(id)
    suspend fun clearDeletedVault() = deletedDao.clearAll()

    fun observeKeyboardClipboard(): Flow<List<ClipboardItemEntity>> =
        clipboardDao.observeKeyboardClipboard()

    fun searchClipboard(query: String = "", tier: ClipboardTier? = null): Flow<List<ClipboardItemEntity>> =
        clipboardDao.searchAllClipboard(query, tier)

    suspend fun addClipboardClip(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val latest = clipboardDao.getLatestItem()
        if (latest?.text == trimmed) return
        clipboardDao.insert(ClipboardItemEntity(text = trimmed, tier = ClipboardTier.RECENT))
    }

    suspend fun setClipboardTier(id: Long, tier: ClipboardTier) =
        clipboardDao.updateTier(id, tier)

    suspend fun deleteClipboardItem(id: Long) = clipboardDao.deleteById(id)

    suspend fun pruneOldRecentClips(retentionHours: Int = 48) {
        val cutoff = System.currentTimeMillis() - (retentionHours * 3600_000L)
        clipboardDao.pruneExpiredRecent(cutoff)
    }
}
