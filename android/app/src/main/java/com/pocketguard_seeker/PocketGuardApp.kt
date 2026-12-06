package com.pocketguard_seeker

import android.app.Application
import com.pocketguard_seeker.data.AlertBus
import com.pocketguard_seeker.service.GuardNotifications

class PocketGuardApp : Application() {
    override fun onCreate() {
        super.onCreate()
        GuardNotifications.ensureChannels(this)
        AlertBus.hydrate(this)
    }
}
