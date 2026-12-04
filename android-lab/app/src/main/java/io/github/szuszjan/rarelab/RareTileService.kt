package io.github.szuszjan.rarelab

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Kafelek szybkich ustawień: każde dotknięcie zmienia stan i zwiększa licznik. */
class RareTileService : TileService() {
    override fun onStartListening() = refresh()

    override fun onClick() {
        val p = getSharedPreferences("tile", MODE_PRIVATE)
        p.edit().putInt("n", p.getInt("n", 0) + 1).apply()
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val n = getSharedPreferences("tile", MODE_PRIVATE).getInt("n", 0)
        tile.state = if (n % 2 == 1) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Rare Lab"
        tile.subtitle = "kliknięć: $n"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile)
        tile.updateTile()
    }
}
