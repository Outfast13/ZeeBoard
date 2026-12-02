package com.zeeboard.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TypingHistoryEntity::class,
        DeletedTextEntity::class,
        ClipboardItemEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ZeeboardDatabase : RoomDatabase() {
    abstract fun typingHistoryDao(): TypingHistoryDao
    abstract fun deletedTextDao(): DeletedTextDao
    abstract fun clipboardDao(): ClipboardDao

    companion object {
        @Volatile
        private var INSTANCE: ZeeboardDatabase? = null

        fun getInstance(context: Context): ZeeboardDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ZeeboardDatabase::class.java,
                    "zeeboard_local.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
