package com.zeeboard.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ClipboardTier {
    RECENT,
    PINNED,
    SAVED_VAULT
}

@Entity(tableName = "typing_history")
data class TypingHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    val packageName: String,
    val appLabel: String,
    val text: String,
    val textHash: Int,
    val triggerReason: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "deleted_text_vault")
data class DeletedTextEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appLabel: String,
    val deletedText: String,
    val contextBefore: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "clipboard_items")
data class ClipboardItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val tier: ClipboardTier = ClipboardTier.RECENT,
    val timestamp: Long = System.currentTimeMillis()
)

/** One row per typing session: the newest snapshot plus how many versions the session holds. */
data class SessionSummary(
    @Embedded val latest: TypingHistoryEntity,
    val versionCount: Int
)
