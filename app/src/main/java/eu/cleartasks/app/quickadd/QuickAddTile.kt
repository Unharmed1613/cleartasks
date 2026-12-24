package eu.cleartasks.app.quickadd

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import eu.cleartasks.app.R

/** "New task" among the quick settings. */
class QuickAddTile : TileService() {
    override fun onStartListening() {
        // The one from the manifest is in the language of the device, not of the app.
        qsTile?.apply {
            label = getString(R.string.add_task)
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        // Neither tasks nor the names of lists are for the lock screen.
        if (isLocked) unlockAndRun(::open) else open()
    }

    // The way for the older versions, which know no other.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun open() {
        val intent = quickAddIntent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            startActivityAndCollapse(intent)
        }
    }
}
