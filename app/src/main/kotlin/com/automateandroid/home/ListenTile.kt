package com.automateandroid.home

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** The Quick Settings button that opens Jarvis already listening. */
class ListenTile : TileService() {
    override fun onStartListening() {
        // It is a button, not a switch, so it always looks ready and never "on".
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() = unlockAndRun {
        val open = Intent(this, CallUpActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE))
        } else {
            openOnOlderPhones(open)
        }
    }

    // The newer way does not exist before Android 14.
    @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
    private fun openOnOlderPhones(open: Intent) = startActivityAndCollapse(open)
}
