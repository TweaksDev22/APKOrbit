package com.apkorbit.store.widget

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.apkorbit.store.OrbitApp
import com.apkorbit.store.R
import com.apkorbit.store.data.settings.AppSettings
import com.apkorbit.store.notify.UpdateCheckWorker

/** Quick Settings tile: shows how many updates wait, and installs them all on tap. */
class UpdateAllTile : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val pending = (application as OrbitApp).graph.local.pendingUpdates().size
        val text = AppSettings.localized(this)
        qsTile?.apply {
            label = text.getString(R.string.shortcut_update_all)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                subtitle = if (pending > 0) text.getString(R.string.tile_pending, pending) else text.getString(R.string.updates_none)
            }
            icon = Icon.createWithResource(this@UpdateAllTile, R.drawable.ic_notif_orbit)
            state = if (pending > 0) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        WorkManager.getInstance(this).enqueue(
            OneTimeWorkRequestBuilder<UpdateCheckWorker>().setInputData(workDataOf(UpdateCheckWorker.KEY_INSTALL_ALL to true)).build(),
        )
        qsTile?.apply {
            state = Tile.STATE_UNAVAILABLE
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) subtitle = AppSettings.localized(this@UpdateAllTile).getString(R.string.downloads_downloading)
            updateTile()
        }
    }
}
