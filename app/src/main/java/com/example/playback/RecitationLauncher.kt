package com.example.playback

import android.content.Context
import com.example.data.local.QuranStaticCatalog
import com.example.data.prefs.NoorPreferences
import com.example.data.quran.QuranTextStore
import com.example.data.remote.AudioDownloadManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Starts the recitation without opening the app: used by the quick settings tile. */
object RecitationLauncher {

    /** Pauses, resumes, or continues the surah from the last ayah the user reached. */
    suspend fun toggle(context: Context) = withContext(Dispatchers.Main) {
        val app = context.applicationContext
        val player = QuranPlayer.get(app)
        when {
            player.isPlaying.value -> player.pause()
            player.nowPlaying.value != null || player.stream.value != null -> player.resume()
            else -> {
                val s = NoorPreferences.get(app).current
                playSurah(app, s.lastSurah, s.lastAyah)
            }
        }
    }

    suspend fun playSurah(context: Context, surah: Int, ayah: Int = 1) = playSurahs(context, listOf(surah), null, ayah)

    /** Plays [surahs] one after the other. [reciterId] is for this time only; null = the user's own. */
    suspend fun playSurahs(context: Context, surahs: List<Int>, reciterId: String?, ayah: Int = 1) {
        val app = context.applicationContext
        val store = QuranTextStore.get(app)
        store.ensureLoaded()
        val verses = surahs.flatMap { store.surah(it) }
        if (verses.isEmpty()) return
        val s = NoorPreferences.get(app).current
        val reciter = com.example.data.local.Reciters.byId(reciterId ?: s.reciterId)?.takeIf { r -> surahs.all { r.has(it) } } ?: QuranStaticCatalog.worldReciters.first()
        val files = AudioDownloadManager(app)
        val items = verses.map { v ->
            AyahAudio(
                surah = v.surah,
                ayah = v.ayah,
                globalNumber = v.globalNumber,
                surahNameArabic = QuranStaticCatalog.allSurahs[v.surah - 1].nameArabic,
                reciterNameArabic = reciter.nameArabic,
                url = if (reciter.hasAyahFiles) files.ayahUrl(reciter, v.globalNumber) else "",
                localFile = files.ayahFile(reciter.id, v.surah, v.ayah),
                qdcId = reciter.qdcId,
                surahFile = files.surahFile(reciter.id, v.surah),
                reciterId = reciter.id
            )
        }
        withContext(Dispatchers.Main) {
            QuranPlayer.get(app).play(
                items = items,
                startIndex = (ayah - 1).coerceIn(0, verses.lastIndex),
                repeatEach = s.ayahRepeatCount,
                speed = s.playbackSpeed,
                shadowing = false
            )
        }
    }
}
