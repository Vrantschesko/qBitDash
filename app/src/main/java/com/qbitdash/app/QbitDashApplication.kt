package com.qbitdash.app

import android.app.Application
import com.qbitdash.app.data.QbitRepository
import com.qbitdash.app.data.SettingsRepository
import com.qbitdash.app.service.NotificationHelper

class QbitDashApplication : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var repository: QbitRepository
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannelsCreated(this)
        settingsRepository = SettingsRepository(this)
        repository = QbitRepository(
            appContext = this,
            settingsRepository = settingsRepository
        )
    }
}
