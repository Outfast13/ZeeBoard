package com.zeeboard.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "typing_history",
    indices = [Index(value = ["sessionId"]), Index(value = ["timestamp"]), Index(value = ["packageName"])]
)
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

@Entity(
    tableName = "deleted_text_vault",
    indices = [Index(value = ["timestamp"]), Index(value = ["packageName"])]
)
data class DeletedTextEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appLabel: String,
    val deletedText: String,
    val contextBefore: String,
    val timestamp: Long = System.currentTimeMillis()
)

enum class ClipboardTier {
    RECENT,
    PINNED,
    SAVED_VAULT
}

@Entity(
    tableName = "clipboard_items",
    indices = [Index(value = ["tier"]), Index(value = ["timestamp"])]
)
data class ClipboardItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val tier: ClipboardTier = ClipboardTier.RECENT,
    val timestamp: Long = System.currentTimeMillis()
)
