package app.hearth.heat

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Quick Settings tile: one tap boosts the Lounge for an hour.
 * Change BOOST_ZONE below to whichever room you want the tile to warm.
 */
class BoostTileService : TileService() {

    private val scope = CoroutineScope(Dispatchers.Main)

    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = getString(R.string.tile_boost)
            icon = Icon.createWithResource(this@BoostTileService, R.drawable.ic_flame)
            updateTile()
        }
    }

    override fun onClick() {
        if (!Prefs.hasCredentials(this)) {
            Toast.makeText(this, "Open Hearth and set up the hub first", Toast.LENGTH_SHORT).show()
            return
        }
        qsTile?.apply { state = Tile.STATE_ACTIVE; updateTile() }
        scope.launch {
            val ok = HubClient(this@BoostTileService).boost(BOOST_ZONE, 22.0, 60).getOrDefault(false)
            Toast.makeText(this@BoostTileService,
                if (ok) "Boosting the Lounge for 1 hour" else "Couldn't reach the hub",
                Toast.LENGTH_SHORT).show()
            withContext(Dispatchers.Main) {
                qsTile?.apply { state = Tile.STATE_INACTIVE; updateTile() }
            }
        }
    }

    companion object { const val BOOST_ZONE = 3 } // Lounge
}
