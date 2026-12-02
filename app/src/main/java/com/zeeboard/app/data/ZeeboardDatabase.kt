package com.zeeboard.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class Converters {
    @TypeConverter
    fun fromTier(tier: ClipboardTier): String = tier.name

    @TypeConverter
    fun toTier(value: String): ClipboardTier = ClipboardTier.valueOf(value)
}

@Database(
    entities = [
        TypingHistoryEntity::class,
        DeletedTextEntity::class,
        ClipboardItemEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class ZeeboardDatabase : RoomDatabase() {
    abstract fun typingHistoryDao(): TypingHistoryDao
    abstract fun deletedTextDao(): DeletedTextDao
    abstract fun clipboardDao(): ClipboardDao

    companion object {
        @Volatile
        private var INSTANCE: ZeeboardDatabase? = null

        fun getInstance(context: Context): ZeeboardDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    ZeeboardDatabase::class.java,
                    "zeeboard_local.db"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
