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

    @Query("DELETE FROM clipboard_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM clipboard_items ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestItem(): ClipboardItemEntity?
}
