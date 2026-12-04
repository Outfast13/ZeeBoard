package com.zeeboard.app

import android.app.Application
import java.io.File
import com.zeeboard.app.data.ZeeboardDatabase
import com.zeeboard.app.data.ZeeboardRepository
import com.zeeboard.app.gif.GifStore
import com.zeeboard.app.ime.LearnedWords
import com.zeeboard.app.settings.KeyboardSettingsStore
import com.zeeboard.app.theme.ThemePreferences

class ZeeboardApp : Application() {
    val database by lazy { ZeeboardDatabase.getInstance(this) }
    val repository by lazy {
        ZeeboardRepository(
            typingDao = database.typingHistoryDao(),
            deletedDao = database.deletedTextDao(),
            clipboardDao = database.clipboardDao()
        )
    }
    val themePreferences by lazy { ThemePreferences(this) }
    val settingsStore by lazy { KeyboardSettingsStore(this) }
    val gifStore by lazy { GifStore(this) }
    val learnedWords by lazy { LearnedWords(File(filesDir, "learned_words.txt")) }
}
