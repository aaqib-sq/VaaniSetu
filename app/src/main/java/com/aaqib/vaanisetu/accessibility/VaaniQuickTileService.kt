package com.aaqib.vaanisetu.accessibility

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.aaqib.vaanisetu.ShortcutTriggerActivity

/**
 * Quick Settings Tile — bina bubble ke, kisi bhi app se mic toggle karo.
 * Tile ki halat live sunne se judi hai: sun raha ho to ACTIVE + "सुन रहा है...",
 * band ho to INACTIVE + "वाणीसेतु". Tap karne par ShortcutTriggerActivity
 * se toggle hota hai.
 */
class VaaniQuickTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.let { tile ->
            if (VaaniAccessibilityService.isListening()) {
                tile.state = Tile.STATE_ACTIVE
                tile.label = "सुन रहा है..."
            } else {
                tile.state = Tile.STATE_INACTIVE
                tile.label = "वाणीसेतु"
            }
            tile.updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, ShortcutTriggerActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
        // Toggle hone ke baad tile ki halat taaza karo.
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                TileService.requestListeningState(
                    this, ComponentName(this, VaaniQuickTileService::class.java)
                )
            } catch (e: Exception) {
                // Ignore karo.
            }
        }, 600)
    }
}
