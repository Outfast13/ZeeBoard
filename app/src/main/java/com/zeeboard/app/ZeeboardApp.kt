package com.zeeboard.app

import android.app.Application
import com.zeeboard.app.data.ZeeboardDatabase
import com.zeeboard.app.data.ZeeboardRepository
import com.zeeboard.app.theme.ThemePreferences

class ZeeboardApp : Application() {
    val database: ZeeboardDatabase by lazy { ZeeboardDatabase.getInstance(this) }
    val repository: ZeeboardRepository by lazy {
        ZeeboardRepository(
            typingDao = database.typingHistoryDao(),
            deletedDao = database.deletedTextDao(),
            clipboardDao = database.clipboardDao()
        )
    }
    val themePreferences: ThemePreferences by lazy { ThemePreferences(this) }
}
