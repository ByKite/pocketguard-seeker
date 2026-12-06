package com.pocketguard_seeker.service

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.pocketguard_seeker.data.AlertBus
import com.pocketguard_seeker.data.DeviceIdStore
import com.pocketguard_seeker.data.PocketGuardApi
import com.pocketguard_seeker.data.PocketGuardConstants
import com.pocketguard_seeker.data.TokenAvatarBitmapCache
import com.pocketguard_seeker.widget.PocketGuardWidget
import java.util.concurrent.TimeUnit

/**
 * Overnight reliability fallback for Android 15+ (API 35) 6-hour dataSync foreground service limits
 * and post-reboot continuity. Polls live guard alerts and refreshes the 4x2 Glance widget even
 * when the SSE foreground service is paused by OS timeout or Doze mode.
 */
class GuardKeepAliveWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val store = DeviceIdStore(applicationContext)
        if (!store.isGuardServiceDesired()) {
            cancel(applicationContext)
            return Result.success()
        }

        val ok = runCatching {
            val alerts = PocketGuardApi.pollAlerts(applicationContext)
            val newlySeen = AlertBus.mergeHistory(applicationContext, alerts)
            newlySeen.firstOrNull()?.let { latest ->
                val largeIcon = TokenAvatarBitmapCache.loadOrFetchCircularBitmap(
                    context = applicationContext,
                    mint = latest.tokenMint,
                    symbol = latest.symbol,
                    imageUrl = latest.imageUrl,
                    isSeekerNative = latest.tokenMint == PocketGuardConstants.SKR_MINT,
                )
                GuardNotifications.showDrainAlert(applicationContext, latest, largeIcon = largeIcon)
            }
            PocketGuardWidget.refreshAll(applicationContext)
            true
        }.getOrDefault(false)

        return if (ok) Result.success() else Result.retry()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "pocketguard_overnight_keepalive"

        fun schedule(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val req = PeriodicWorkRequestBuilder<GuardKeepAliveWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    req,
                )
            }
        }

        fun cancel(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
            }
        }
    }
}
