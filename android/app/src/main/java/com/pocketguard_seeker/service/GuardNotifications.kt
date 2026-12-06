package com.pocketguard_seeker.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.pocketguard_seeker.MainActivity
import com.pocketguard_seeker.R
import com.pocketguard_seeker.data.Formatters
import com.pocketguard_seeker.data.GuardAlert
import com.pocketguard_seeker.data.PocketGuardConstants
import com.pocketguard_seeker.data.TokenAvatarBitmapCache
import com.pocketguard_seeker.wallet.SolanaTxUtils
import java.util.Locale

object GuardNotifications {
    const val CHANNEL_SERVICE = "pocketguard_service"
    const val CHANNEL_ALERTS = "pocketguard_drain_alerts"
    const val SERVICE_NOTIFICATION_ID = 4101
    private const val ALERT_NOTIFICATION_ID = 5000

    fun ensureChannels(context: Context) {
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE,
            "PocketGuard Shield Monitor",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent status notification while Solana liquidity drain monitoring is active."
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val alertChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "Liquidity Drain Red Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "High-priority lock-screen alerts when a watched Solana pool drops below threshold."
            enableLights(true)
            lightColor = Color.RED
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 180, 90, 260, 90, 320)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        mgr.createNotificationChannel(serviceChannel)
        mgr.createNotificationChannel(alertChannel)
    }

    fun buildServiceNotification(context: Context, statusText: String): Notification {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(context, DrainGuardService::class.java).apply {
            action = DrainGuardService.ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            context,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_shield_stat)
            .setColor(0xFF14F195.toInt())
            .setContentTitle("PocketGuard Shield Active")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openPending)
            .addAction(0, "Pause Guard", stopPending)
            .build()
    }

    fun buildExitDeepLinkUri(alert: GuardAlert): Uri = Uri.Builder()
        .scheme("pocketguard")
        .authority("exit")
        .appendQueryParameter("mint", alert.action.inputMint)
        .appendQueryParameter("symbol", alert.symbol)
        .appendQueryParameter("amount", alert.action.amountAtomic)
        .appendQueryParameter("slippage", alert.action.slippageBps.toString())
        .appendQueryParameter("alertId", alert.alertId)
        .appendQueryParameter("title", alert.title)
        .build()

    fun buildAuditDeepLinkUri(tokenMint: String): Uri = Uri.Builder()
        .scheme("pocketguard")
        .authority("token")
        .appendQueryParameter("mint", tokenMint)
        .build()

    @Synchronized
    fun showDrainAlert(context: Context, alert: GuardAlert, largeIcon: Bitmap? = null): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return@runCatching false
        }

        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return@runCatching false
        if (!manager.areNotificationsEnabled() ||
            manager.getNotificationChannel(CHANNEL_ALERTS)?.importance == NotificationManager.IMPORTANCE_NONE
        ) {
            return@runCatching false
        }
        // The live stream can post the drill before the HTTP response reaches the UI.
        if (manager.activeNotifications.any { it.tag == alert.alertId && it.id == ALERT_NOTIFICATION_ID }) {
            return@runCatching true
        }

        val exitUri = buildExitDeepLinkUri(alert)
        val exitIntent = Intent(Intent.ACTION_VIEW, exitUri, context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val reqCode = (alert.alertId.hashCode() and 0x7FFF) + 1000
        val exitPending = PendingIntent.getActivity(
            context,
            reqCode,
            exitIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val auditUri = buildAuditDeepLinkUri(alert.tokenMint)
        val auditIntent = Intent(Intent.ACTION_VIEW, auditUri, context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val auditPending = PendingIntent.getActivity(
            context,
            reqCode + 20000,
            auditIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val liq = Formatters.formatCompactUsd(alert.metrics.liveLiquidityUsd)
        val usdcEst = alert.metrics.quoteOutUsdc
            ?.takeIf { it > 0.0 }
            ?.let { String.format(Locale.US, "$%.2f", it) }
        val compactTitle = when {
            alert.isTestDrill -> {
                val dropVal = alert.metrics.simulatedDropPct ?: alert.metrics.change5mPct ?: -18.4
                val drop = String.format(Locale.US, "%+.1f%%", dropVal)
                "${alert.symbol} Drain Drill ($drop)"
            }
            alert.title.isNotBlank() -> alert.title.take(36)
            else -> "${alert.symbol} Liquidity Alert"
        }
        val compactSubtitle = if (usdcEst != null) {
            "Pool $liq · Est. $usdcEst USDC"
        } else {
            "Pool $liq · Tap for live USDC exit"
        }
        val poolProvenance = buildString {
            alert.poolAddress?.takeIf { it.isNotBlank() }?.let {
                append("Pool ${SolanaTxUtils.truncateAddress(it, 4, 4)} · ")
            }
            append(if (alert.isTestDrill) "TEST DRILL" else "LIVE GUARD")
        }
        val summaryLine = buildString {
            append(alert.body.ifBlank { compactSubtitle })
            append("\n")
            append("$poolProvenance · ${PocketGuardConstants.ATTRIBUTION_TEXT}")
        }

        val tokenBitmap = largeIcon ?: runCatching {
            TokenAvatarBitmapCache.loadCachedOrFallbackBitmap(
                context = context,
                mint = alert.tokenMint,
                symbol = alert.symbol,
                isSeekerNative = alert.tokenMint == PocketGuardConstants.SKR_MINT,
                sizePx = 128,
            )
        }.getOrNull()

        val notif = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_shield_stat)
            .apply { if (tokenBitmap != null) setLargeIcon(tokenBitmap) }
            .setColor(0xFFEF4444.toInt())
            .setColorized(true)
            .setContentTitle(compactTitle)
            .setContentText(compactSubtitle)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(summaryLine)
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_LIGHTS)
            .setVibrate(longArrayOf(0, 180, 90, 260, 90, 320))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(exitPending)
            .addAction(
                R.drawable.ic_shield_stat,
                "Emergency Exit",
                exitPending
            )
            .addAction(
                0,
                "Audit Pool",
                auditPending
            )
            .build()

        manager.notify(alert.alertId, ALERT_NOTIFICATION_ID, notif)
        vibrateEmergencyPulse(context)
        true
    }.getOrDefault(false)

    fun vibrateEmergencyPulse(context: Context) {
        runCatching {
            val pattern = longArrayOf(0, 140, 80, 220)
            val amplitudes = intArrayOf(0, 220, 0, 255)
            val effect = VibrationEffect.createWaveform(pattern, amplitudes, -1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                v?.vibrate(effect)
            }
        }
    }
}
