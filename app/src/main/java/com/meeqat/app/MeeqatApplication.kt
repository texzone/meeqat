package com.meeqat.app

import android.app.Application
import com.meeqat.app.platform.notification.NotificationChannelRegistry

class MeeqatApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationChannelRegistry.ensureAll(this)
    }
}
