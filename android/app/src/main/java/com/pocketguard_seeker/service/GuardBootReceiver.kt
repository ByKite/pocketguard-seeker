package com.pocketguard_seeker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.pocketguard_seeker.data.DeviceIdStore
import com.pocketguard_seeker.widget.PocketGuardWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Restores overnight Drain Guard WorkManager polling and refreshes the Glance widget
 * after device reboot or APK upgrade.
 */
class GuardBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val appCtx = context.applicationContext
        val store = DeviceIdStore(appCtx)
        if (!store.isGuardServiceDesired()) return

        GuardKeepAliveWorker.schedule(appCtx)
        DrainGuardTileService.requestTileUpdate(appCtx)

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // On API 35+, BOOT_COMPLETED cannot always start dataSync FGS; WorkManager guarantees continuity.
                runCatching { DrainGuardService.start(appCtx) }
                runCatching { PocketGuardWidget.refreshAll(appCtx) }
            } finally {
                pending.finish()
            }
        }
    }
}
