package com.zeeboard.app

import android.app.Application
import com.zeeboard.app.data.ZeeboardDatabase
import com.zeeboard.app.data.ZeeboardRepository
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
}
