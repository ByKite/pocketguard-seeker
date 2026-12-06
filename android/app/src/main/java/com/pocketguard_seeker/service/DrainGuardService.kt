package com.pocketguard_seeker.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.pocketguard_seeker.data.AlertBus
import com.pocketguard_seeker.data.DeviceIdStore
import com.pocketguard_seeker.data.PocketGuardApi
import com.pocketguard_seeker.data.StreamState
import com.pocketguard_seeker.widget.PocketGuardWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import kotlin.math.min

class DrainGuardService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var sseJob: Job? = null
    private var pollJob: Job? = null
    @Volatile
    private var activeSseCall: Call? = null
    private var lastAlertIso: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            DeviceIdStore(this).setGuardServiceDesired(false)
            stopSelf()
            return START_NOT_STICKY
        }
        return runCatching { startGuardForeground() }
            .onFailure { stopSelf() }
            .fold(onSuccess = { START_STICKY }, onFailure = { START_NOT_STICKY })
    }

    private fun startGuardForeground() {
        GuardNotifications.ensureChannels(this)
        val initialNotif = GuardNotifications.buildServiceNotification(
            this,
            "Connecting to Solana liquidity stream · Data by CoinGecko API"
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                GuardNotifications.SERVICE_NOTIFICATION_ID,
                initialNotif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(GuardNotifications.SERVICE_NOTIFICATION_ID, initialNotif)
        }
        AlertBus.setServiceRunning(true)
        DeviceIdStore(this).setGuardServiceDesired(true)

        if (sseJob?.isActive != true) {
            startSseLoop()
        }
        if (pollJob?.isActive != true) {
            startFallbackPollLoop()
        }
    }

    private fun updateServiceNotification(status: String) {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        mgr.notify(
            GuardNotifications.SERVICE_NOTIFICATION_ID,
            GuardNotifications.buildServiceNotification(this, status)
        )
    }

    private fun startSseLoop() {
        sseJob = serviceScope.launch {
            var backoffMs = 2_000L
            while (isActive) {
                AlertBus.setStreamState(if (backoffMs == 2_000L) StreamState.CONNECTING else StreamState.RECONNECTING)
                try {
                    PocketGuardApi.streamAlerts(
                        context = applicationContext,
                        onConnected = {
                            backoffMs = 2_000L
                            AlertBus.setStreamState(StreamState.LIVE_SSE)
                            updateServiceNotification("SSE live · Data by CoinGecko API")
                        },
                        onAlert = { alert ->
                            lastAlertIso = alert.createdAt
                            val isNew = AlertBus.publishAlert(applicationContext, alert)
                            if (isNew) {
                                GuardNotifications.showDrainAlert(applicationContext, alert)
                                serviceScope.launch {
                                    PocketGuardWidget.refreshAll(applicationContext)
                                }
                            }
                        },
                        onCallCreated = { activeSseCall = it }
                    )
                } catch (_: Exception) {
                    AlertBus.setStreamState(StreamState.RECONNECTING)
                    updateServiceNotification("Reconnecting stream (poll fallback active) · CoinGecko")
                }
                if (!isActive) break
                delay(backoffMs)
                backoffMs = min(backoffMs * 2, 15_000L)
            }
        }
    }

    private fun startFallbackPollLoop() {
        val store = DeviceIdStore(this)
        pollJob = serviceScope.launch {
            while (isActive) {
                val intervalSec = store.getPriorityPollingSec()
                delay(intervalSec * 1000L)
                runCatching {
                    val alerts = PocketGuardApi.pollAlerts(applicationContext, lastAlertIso)
                    val newlySeen = AlertBus.mergeHistory(applicationContext, alerts)
                    if (newlySeen.isNotEmpty()) {
                        lastAlertIso = newlySeen.maxOf { it.createdAt }
                        newlySeen.firstOrNull()?.let { latest ->
                            GuardNotifications.showDrainAlert(applicationContext, latest)
                        }
                        PocketGuardWidget.refreshAll(applicationContext)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        activeSseCall?.cancel()
        sseJob?.cancel()
        pollJob?.cancel()
        serviceScope.cancel()
        AlertBus.setServiceRunning(false)
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.pocketguard_seeker.action.START_GUARD"
        const val ACTION_STOP = "com.pocketguard_seeker.action.STOP_GUARD"

        fun start(context: Context): Boolean = runCatching {
            val intent = Intent(context, DrainGuardService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
            true
        }.getOrDefault(false)

        fun stop(context: Context) {
            context.stopService(Intent(context, DrainGuardService::class.java))
            DeviceIdStore(context).setGuardServiceDesired(false)
            AlertBus.setServiceRunning(false)
        }
    }
}
