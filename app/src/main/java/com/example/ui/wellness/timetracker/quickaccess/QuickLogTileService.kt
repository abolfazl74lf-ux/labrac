package com.example.ui.wellness.timetracker.quickaccess

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.example.R
import com.example.ui.wellness.timetracker.service.TimeTrackerController
import com.example.ui.wellness.timetracker.service.TimeTrackerStateHolder
import com.example.ui.wellness.timetracker.service.TimerStatus

/**
 * Android Quick Settings tile for one-pull access to the Research & Study Time Tracker.
 * Hydrates from [TimeTrackerController] so displayed elapsed time always matches the single
 * persisted source of truth.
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
        val nowWall = System.currentTimeMillis()
        val state = TimeTrackerController.hydrate(this, nowWall)
        val formattedTime = TimeTrackerStateHolder.formatElapsed(state.displayElapsedSeconds(nowWall))
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_labrac_timer)

        when (state.status) {
            TimerStatus.FOCUSING -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = state.taskTitle.ifBlank { getString(R.string.tile_quick_log_label) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = formattedTime
                }
            }
            TimerStatus.POMODORO_BREAK -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = "Break • C${state.pomodoroCycle}"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = formattedTime
                }
            }
            TimerStatus.DISTRACTION -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = state.distractionReason?.takeIf { it.isNotBlank() } ?: "Distraction"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = formattedTime
                }
            }
            TimerStatus.PAUSED -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = state.taskTitle.ifBlank { getString(R.string.tile_quick_log_label) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = if (state.isAwaitingTransition) {
                        if (state.isPomodoroBreak) "Break finished" else "Focus finished"
                    } else {
                        "Paused • $formattedTime"
                    }
                }
            }
            TimerStatus.IDLE -> {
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
