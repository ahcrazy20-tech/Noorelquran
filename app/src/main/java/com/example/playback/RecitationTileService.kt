package com.example.playback

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.data.local.QuranStaticCatalog
import com.example.data.prefs.NoorPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Quick settings tile: play or pause the recitation from anywhere, without opening the app. */
class RecitationTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watching: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        val player = QuranPlayer.get(applicationContext)
        watching?.cancel()
        watching = scope.launch {
            combine(player.isPlaying, player.nowPlaying) { playing, now -> playing to now?.surah }.collect { (playing, surah) -> show(playing, surah) }
        }
    }

    override fun onStopListening() {
        watching?.cancel()
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val app = applicationContext
        // Its own scope: the system may destroy the tile service as soon as the panel closes.
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch { RecitationLauncher.toggle(app) }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun show(playing: Boolean, playingSurah: Int?) {
        val tile = qsTile ?: return
        val surah = playingSurah ?: NoorPreferences.get(applicationContext).current.lastSurah
        val name = QuranStaticCatalog.allSurahs.firstOrNull { it.number == surah }?.nameArabic.orEmpty()
        tile.state = if (playing) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (playing) "إيقاف التلاوة" else "شغّل التلاوة"
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) tile.subtitle = "سورة $name"
        tile.updateTile()
    }
}
