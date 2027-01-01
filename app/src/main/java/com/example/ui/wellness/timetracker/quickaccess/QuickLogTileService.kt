package com.example.ui.wellness.timetracker.quickaccess

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.example.R
import com.example.ui.wellness.timetracker.service.TimeTrackerStateHolder
import com.example.ui.wellness.timetracker.service.TimerPhase

/**
 * Android Quick Settings tile for one-pull access to the Research & Study Time Tracker.
 * Displays the active task/elapsed time when running and launches [QuickLogActivity].
 */
@RequiresApi(Build.VERSION_CODES.N)
class QuickLogTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, QuickLogActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    REQ_TILE_LAUNCH,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pendingIntent)
            } else {
                @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
                startActivityAndCollapse(intent)
            }
        } catch (_: Throwable) {
            try {
                startActivity(intent)
            } catch (_: Throwable) {
                // Safe fallback if system restricts launch
            }
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val state = TimeTrackerStateHolder.state.value
        tile.icon = Icon.createWithResource(this, R.drawable.ic_quick_timer)

        when (state.phase) {
            TimerPhase.RUNNING -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = state.taskTitle.ifBlank { getString(R.string.tile_quick_log_label) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = TimeTrackerStateHolder.formatElapsed(state.displayElapsedSeconds)
                }
            }
            TimerPhase.DISTRACTION -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = state.pauseReason ?: "Distraction"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = TimeTrackerStateHolder.formatElapsed(state.displayElapsedSeconds)
                }
            }
            TimerPhase.PAUSED -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = state.taskTitle.ifBlank { getString(R.string.tile_quick_log_label) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Paused • ${TimeTrackerStateHolder.formatElapsed(state.displayElapsedSeconds)}"
                }
            }
            TimerPhase.IDLE -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = getString(R.string.tile_quick_log_label)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.tile_quick_log_subtitle_idle)
                }
            }
        }
        tile.updateTile()
    }

    companion object {
        private const val REQ_TILE_LAUNCH = 4301
    }
}
