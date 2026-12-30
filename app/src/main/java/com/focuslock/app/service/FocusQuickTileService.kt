package com.focuslock.app.service

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.focuslock.app.data.FocusPrefs
import com.focuslock.app.data.LockMode
import com.focuslock.app.util.PermissionHelper

class FocusQuickTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val prefs = FocusPrefs(this)
        if (prefs.isFocusSessionActive()) {
            val mins = (prefs.remainingSeconds() / 60L).coerceAtLeast(1L)
            Toast.makeText(this, "FocusLock Active ($mins min left)", Toast.LENGTH_SHORT).show()
        } else {
            if (!PermissionHelper.isAccessibilityEnabled(this)) {
                Toast.makeText(this, "पहले FocusLock ऐप में Accessibility चालू करें", Toast.LENGTH_LONG).show()
                return
            }
            prefs.startFocusSession(
                minutes = 50,
                mode = LockMode.STRICT,
                profileName = "Quick Tile Lock",
                subject = prefs.activeSubject
            )
            FocusMonitorService.start(this)
            Toast.makeText(this, "50m Strict Focus Started!", Toast.LENGTH_SHORT).show()
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val prefs = FocusPrefs(this)
        val active = prefs.isFocusSessionActive()
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "FocusLock"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (active) {
                val mins = (prefs.remainingSeconds() / 60L).coerceAtLeast(1L)
                if (prefs.isBreakPhase) "Break ${mins}m" else "${mins}m left"
            } else {
                "Tap for 50m"
            }
        }
        tile.updateTile()
    }
}
