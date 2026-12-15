package com.metroreader.app

import android.app.Application
import com.metroreader.data.MetroDatabase
import com.metroreader.data.MetroRepository
import com.metroreader.data.SettingsRepository

class MetroApplication : Application() {
    val database: MetroDatabase by lazy { MetroDatabase.create(this) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(this) }
    val repository: MetroRepository by lazy {
        MetroRepository(
            context = this,
            db = database,
            settings = settingsRepository
        )
    }
}
