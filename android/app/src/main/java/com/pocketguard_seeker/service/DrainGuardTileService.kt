package com.pocketguard_seeker.service

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.pocketguard_seeker.data.AlertBus
import com.pocketguard_seeker.data.DeviceIdStore
import com.pocketguard_seeker.data.StreamState

/**
 * Native Android Quick Settings tile allowing Seeker owners to arm or pause PocketGuard Drain Guard
 * straight from the system shade without opening the app.
 */
class DrainGuardTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        val store = DeviceIdStore(applicationContext)
        val currentlyArmed = AlertBus.serviceRunning.value || store.isGuardServiceDesired()
        if (currentlyArmed) {
            DrainGuardService.stop(applicationContext)
        } else {
            store.setGuardServiceDesired(true)
            GuardKeepAliveWorker.schedule(applicationContext)
            DrainGuardService.start(applicationContext)
        }
        syncTileState()
    }

    private fun syncTileState() {
        val tile = qsTile ?: return
        val store = DeviceIdStore(applicationContext)
        val liveRunning = AlertBus.serviceRunning.value
        val armed = liveRunning || store.isGuardServiceDesired()

        tile.state = if (armed) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "PocketGuard"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                liveRunning && AlertBus.streamState.value == StreamState.LIVE_SSE -> "Live SSE"
                liveRunning -> "Shield Active"
                armed -> "Overnight Guard"
                else -> "Paused"
            }
        }
        tile.updateTile()
    }

    companion object {
        fun requestTileUpdate(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, DrainGuardTileService::class.java),
                )
            }
        }
    }
}
