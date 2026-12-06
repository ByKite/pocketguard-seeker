package com.pocketguard_seeker.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class DeviceCredentials(
    val deviceId: String,
    val deviceToken: String,
)

class DeviceIdStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadCredentials(): DeviceCredentials? {
        val id = prefs.getString(KEY_DEVICE_ID, null)
        val token = prefs.getString(KEY_DEVICE_TOKEN, null)
        if (id.isNullOrBlank() || token.isNullOrBlank()) return null
        return DeviceCredentials(deviceId = id, deviceToken = token)
    }

    fun saveCredentials(creds: DeviceCredentials) {
        prefs.edit()
            .putString(KEY_DEVICE_ID, creds.deviceId)
            .putString(KEY_DEVICE_TOKEN, creds.deviceToken)
            .apply()
    }

    fun clearCredentials() {
        prefs.edit()
            .remove(KEY_DEVICE_TOKEN)
            .apply()
    }

    fun getLastKnownDeviceId(): String = prefs.getString(KEY_DEVICE_ID, null) ?: "unregistered"

    fun isGuardServiceDesired(): Boolean = prefs.getBoolean(KEY_GUARD_ENABLED, false)

    fun setGuardServiceDesired(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GUARD_ENABLED, enabled).apply()
    }

    fun getPriorityPollingSec(): Int = prefs.getInt(KEY_POLLING_SEC, 25).coerceIn(10, 60)

    fun setPriorityPollingSec(sec: Int) {
        prefs.edit().putInt(KEY_POLLING_SEC, sec.coerceIn(10, 60)).apply()
    }

    fun saveWidgetSummaryRaw(json: String) {
        prefs.edit().putString(KEY_WIDGET_JSON, json).apply()
    }

    fun loadWidgetSummaryRaw(): String? = prefs.getString(KEY_WIDGET_JSON, null)

    fun saveAlertsRaw(alerts: List<GuardAlert>) {
        val arr = JSONArray()
        alerts.take(40).forEach { a ->
            arr.put(
                JSONObject().apply {
                    put("alertId", a.alertId)
                    put("deviceId", a.deviceId)
                    put("createdAt", a.createdAt)
                    put("attribution", a.attribution)
                    put("isTestDrill", a.isTestDrill)
                    put("severity", a.severity.name)
                    put("type", a.type)
                    put("tokenMint", a.tokenMint)
                    if (!a.poolAddress.isNullOrBlank()) put("poolAddress", a.poolAddress)
                    if (!a.imageUrl.isNullOrBlank()) put("imageUrl", a.imageUrl)
                    put("symbol", a.symbol)
                    put("pairLabel", a.pairLabel)
                    put("title", a.title)
                    put("body", a.body)
                    put("deliverySource", a.deliverySource)
                    put(
                        "metrics",
                        JSONObject().apply {
                            put("livePriceUsd", a.metrics.livePriceUsd)
                            put("liveLiquidityUsd", a.metrics.liveLiquidityUsd)
                            a.metrics.simulatedDropPct?.let { put("simulatedDropPct", it) }
                            a.metrics.change5mPct?.let { put("change5mPct", it) }
                            a.metrics.liqDropPct?.let { put("liqDropPct", it) }
                            a.metrics.thresholdLiquidityUsd?.let { put("thresholdLiquidityUsd", it) }
                            a.metrics.whaleSellUsd?.let { put("whaleSellUsd", it) }
                            a.metrics.quoteOutUsdc?.let { put("quoteOutUsdc", it) }
                            a.metrics.priceImpactPct?.let { put("priceImpactPct", it) }
                        }
                    )
                    put(
                        "action",
                        JSONObject().apply {
                            put("type", a.action.type)
                            put("inputMint", a.action.inputMint)
                            put("outputMint", a.action.outputMint)
                            put("amountAtomic", a.action.amountAtomic)
                            put("slippageBps", a.action.slippageBps)
                        }
                    )
                }
            )
        }
        prefs.edit().putString(KEY_ALERTS_JSON, arr.toString()).apply()
    }

    fun loadSavedAlerts(): List<GuardAlert> {
        val raw = prefs.getString(KEY_ALERTS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    add(PocketGuardJsonParser.parseAlert(arr.getJSONObject(i)))
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "pocketguard_prefs"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_DEVICE_TOKEN = "device_token"
        private const val KEY_GUARD_ENABLED = "guard_enabled"
        private const val KEY_POLLING_SEC = "polling_sec"
        private const val KEY_WIDGET_JSON = "widget_summary_json"
        private const val KEY_ALERTS_JSON = "saved_alerts_json"
    }
}
