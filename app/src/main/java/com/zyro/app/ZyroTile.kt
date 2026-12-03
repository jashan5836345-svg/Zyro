package com.zyro.app

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** A "Zyro" tile for the quick settings panel: one tap to start or stop listening. */
class ZyroTile : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        unlockAndRun {
            val currentlyActive = isListeningActive()
            if (currentlyActive) {
                ListenService.stop(this)
            } else {
                ListenService.start(this)
            }
            applyTileState(!currentlyActive)
        }
    }

    private fun isListeningActive(): Boolean = try {
        Assistant.get(this).active
    } catch (_: Exception) {
        false
    }

    private fun applyTileState(active: Boolean) {
        val tile = qsTile ?: return
        tile.label = "Zyro"
        tile.contentDescription = if (active) {
            "Zyro is listening. Tap to stop."
        } else {
            "Zyro is idle. Tap to start listening."
        }
        tile.icon = Icon.createWithResource(this, android.R.drawable.ic_btn_speak_now)
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    private fun refresh() {
        applyTileState(isListeningActive())
    }
}