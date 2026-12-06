package com.zeeboard.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TypingHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: TypingHistoryEntity): Long

    @Query("SELECT * FROM typing_history ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<TypingHistoryEntity>>

    @Query("SELECT * FROM typing_history WHERE sessionId = :sessionId ORDER BY timestamp ASC")
    fun observeSessionTimeline(sessionId: String): Flow<List<TypingHistoryEntity>>

    @Query("""
        SELECT * FROM typing_history 
        WHERE (:query = '' OR text LIKE '%' || :query || '%' OR appLabel LIKE '%' || :query || '%')
          AND (:fromTs IS NULL OR timestamp >= :fromTs)
          AND (:toTs IS NULL OR timestamp <= :toTs)
        ORDER BY timestamp DESC
    """)
    fun searchHistory(query: String, fromTs: Long?, toTs: Long?): Flow<List<TypingHistoryEntity>>

    @Query("""
        SELECT h.*, (SELECT COUNT(*) FROM typing_history c WHERE c.sessionId = h.sessionId) AS versionCount
        FROM typing_history h
        WHERE h.id IN (
            SELECT MAX(m.id) FROM typing_history m
            WHERE (:query = '' OR m.text LIKE '%' || :query || '%' OR m.appLabel LIKE '%' || :query || '%')
              AND (:fromTs IS NULL OR m.timestamp >= :fromTs)
              AND (:toTs IS NULL OR m.timestamp <= :toTs)
            GROUP BY m.sessionId
        )
        ORDER BY h.timestamp DESC
    """)
    fun searchSessions(query: String, fromTs: Long?, toTs: Long?): Flow<List<SessionSummary>>

    @Query("SELECT * FROM typing_history ORDER BY timestamp ASC")
    suspend fun getAll(): List<TypingHistoryEntity>

    @Query("SELECT COUNT(DISTINCT sessionId) FROM typing_history")
    fun observeSessionCount(): Flow<Int>

    @Query("SELECT * FROM typing_history WHERE sessionId IN (:sessionIds) ORDER BY timestamp ASC")
    suspend fun getSnapshotsForSessions(sessionIds: List<String>): List<TypingHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<TypingHistoryEntity>)

    @Query("DELETE FROM typing_history WHERE sessionId IN (:sessionIds)")
    suspend fun deleteSessions(sessionIds: List<String>)

    @Query("DELETE FROM typing_history WHERE timestamp < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query("DELETE FROM typing_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM typing_history")
    suspend fun clearAll()
}

@Dao
interface DeletedTextDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: DeletedTextEntity): Long

    @Query("SELECT * FROM deleted_text_vault ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<DeletedTextEntity>>

    @Query("""
        SELECT * FROM deleted_text_vault 
        WHERE (:query = '' OR deletedText LIKE '%' || :query || '%' OR appLabel LIKE '%' || :query || '%')
          AND (:fromTs IS NULL OR timestamp >= :fromTs)
          AND (:toTs IS NULL OR timestamp <= :toTs)
        ORDER BY timestamp DESC
    """)
    fun searchDeleted(query: String, fromTs: Long?, toTs: Long?): Flow<List<DeletedTextEntity>>

    @Query("SELECT * FROM deleted_text_vault")
    suspend fun getAll(): List<DeletedTextEntity>

    @Query("SELECT COUNT(*) FROM deleted_text_vault")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM deleted_text_vault WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<DeletedTextEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<DeletedTextEntity>)

    @Query("DELETE FROM deleted_text_vault WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM deleted_text_vault WHERE timestamp < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query("DELETE FROM deleted_text_vault WHERE id NOT IN (SELECT id FROM deleted_text_vault ORDER BY timestamp DESC LIMIT :max)")
    suspend fun trimTo(max: Int)

    @Query("DELETE FROM deleted_text_vault WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM deleted_text_vault")
    suspend fun clearAll()
}

@Dao
interface ClipboardDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ClipboardItemEntity): Long

    @Query("SELECT * FROM clipboard_items WHERE tier IN ('PINNED', 'RECENT') ORDER BY CASE WHEN tier = 'PINNED' THEN 0 ELSE 1 END, timestamp DESC")
    fun observeKeyboardClipboard(): Flow<List<ClipboardItemEntity>>

    @Query("""
        SELECT * FROM clipboard_items 
        WHERE (:tier IS NULL OR tier = :tier)
          AND (:query = '' OR text LIKE '%' || :query || '%')
        ORDER BY CASE WHEN tier = 'PINNED' THEN 0 WHEN tier = 'SAVED_VAULT' THEN 1 ELSE 2 END, timestamp DESC
    """)
    fun searchAllClipboard(query: String, tier: ClipboardTier?): Flow<List<ClipboardItemEntity>>

    @Query("UPDATE clipboard_items SET tier = :newTier WHERE id = :id")
    suspend fun updateTier(id: Long, newTier: ClipboardTier)

    @Query("DELETE FROM clipboard_items WHERE tier = 'RECENT' AND timestamp < :cutoffTimestamp")
    suspend fun pruneExpiredRecent(cutoffTimestamp: Long)

    /** Keyboard drawer rows with the text cut in SQL, so huge clips never reach the UI thread. */
    @Query("SELECT id, substr(text, 1, :previewChars) AS text, tier, timestamp FROM clipboard_items WHERE tier IN ('PINNED', 'RECENT') ORDER BY CASE WHEN tier = 'PINNED' THEN 0 ELSE 1 END, timestamp DESC LIMIT 60")
    fun observeKeyboardClipboardPreview(previewChars: Int): Flow<List<ClipboardItemEntity>>

    @Query("SELECT text FROM clipboard_items WHERE id = :id")
    suspend fun getText(id: Long): String?

    @Query("SELECT * FROM clipboard_items")
    suspend fun getAll(): List<ClipboardItemEntity>

    @Query("DELETE FROM clipboard_items")
    suspend fun clearAll()

    @Query("DELETE FROM clipboard_items WHERE tier = 'RECENT' AND id NOT IN (SELECT id FROM clipboard_items WHERE tier = 'RECENT' ORDER BY timestamp DESC LIMIT :limit)")
    suspend fun pruneRecentOverLimit(limit: Int)

    @Query("SELECT COUNT(*) FROM clipboard_items")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM clipboard_items WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<ClipboardItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ClipboardItemEntity>)

    @Query("SELECT * FROM clipboard_items WHERE tier = 'RECENT'")
    suspend fun getRecent(): List<ClipboardItemEntity>

    @Query("DELETE FROM clipboard_items WHERE tier = 'RECENT'")
    suspend fun clearRecent()

    @Query("DELETE FROM clipboard_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM clipboard_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM clipboard_items ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestItem(): ClipboardItemEntity?
}
