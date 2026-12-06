package com.pocketguard_seeker.data

import android.content.Context
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class StreamState(val label: String) {
    STANDBY("STANDBY"),
    CONNECTING("CONNECTING"),
    LIVE_SSE("LIVE SSE"),
    RECONNECTING("RECONNECTING"),
}

object AlertBus {
    private val _alerts = MutableStateFlow<List<GuardAlert>>(emptyList())
    val alerts: StateFlow<List<GuardAlert>> = _alerts.asStateFlow()

    private val _incoming = MutableSharedFlow<GuardAlert>(extraBufferCapacity = 16)
    val incoming: SharedFlow<GuardAlert> = _incoming.asSharedFlow()

    private val _serviceRunning = MutableStateFlow(false)
    val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

    private val _streamState = MutableStateFlow(StreamState.STANDBY)
    val streamState: StateFlow<StreamState> = _streamState.asStateFlow()

    private val seenIds = LinkedHashSet<String>()

    fun hydrate(context: Context) {
        val saved = DeviceIdStore(context).loadSavedAlerts()
        if (saved.isNotEmpty() && _alerts.value.isEmpty()) {
            synchronized(seenIds) {
                saved.forEach { seenIds.add(it.alertId) }
            }
            _alerts.value = saved
        }
    }

    /**
     * Records an alert and returns true if it is newly seen (so notification fires once per alertId).
     */
    fun publishAlert(context: Context, alert: GuardAlert): Boolean {
        val isNew = synchronized(seenIds) {
            seenIds.add(alert.alertId)
        }
        _alerts.update { current ->
            val merged = (listOf(alert) + current.filterNot { it.alertId == alert.alertId }).take(40)
            DeviceIdStore(context).saveAlertsRaw(merged)
            merged
        }
        if (isNew) {
            _incoming.tryEmit(alert)
        }
        return isNew
    }

    fun mergeHistory(context: Context, list: List<GuardAlert>): List<GuardAlert> {
        val newlySeen = mutableListOf<GuardAlert>()
        synchronized(seenIds) {
            for (a in list) {
                if (seenIds.add(a.alertId)) {
                    newlySeen.add(a)
                }
            }
        }
        if (list.isNotEmpty()) {
            _alerts.update { current ->
                val byId = LinkedHashMap<String, GuardAlert>()
                list.forEach { byId[it.alertId] = it }
                current.forEach { if (!byId.containsKey(it.alertId)) byId[it.alertId] = it }
                val merged = byId.values.sortedByDescending { it.createdAt }.take(40)
                DeviceIdStore(context).saveAlertsRaw(merged)
                merged
            }
        }
        return newlySeen
    }

    fun setServiceRunning(running: Boolean) {
        _serviceRunning.value = running
        if (!running) _streamState.value = StreamState.STANDBY
    }

    fun setStreamState(state: StreamState) {
        _streamState.value = state
    }
}
