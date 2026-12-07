package com.ldrwidget.app

import android.app.Application
import com.ldrwidget.app.di.AppContainer
import com.ldrwidget.app.util.NotificationHelper
import com.ldrwidget.app.worker.PeriodicSyncWorker

class LdrApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(applicationContext)
        NotificationHelper.createNotificationChannels(this)
        PeriodicSyncWorker.schedule(this)
    }
}
