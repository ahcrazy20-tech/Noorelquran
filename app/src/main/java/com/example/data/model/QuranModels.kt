package com.example.data.model

data class SurahMeta(
    val number: Int,
    val nameArabic: String,
    val nameEnglish: String,
    val revelationType: String, // "مكية" or "مدنية"
    val ayahCount: Int,
    val startPage: Int,
    val juzNumber: Int
)

data class AyahItem(
    val surahNumber: Int,
    val numberInSurah: Int,
    val globalNumber: Int,
    val textUthmani: String,
    val page: Int,
    val juz: Int,
    val hizbQuarter: Int,
    val sajda: Boolean,
    /** Tafsir of the selected source, or null when not downloaded yet. */
    val tafsir: String? = null
)

data class ReciterInfo(
    val id: String,
    val nameArabic: String,
    val titleArabic: String,
    val style: String,
    val country: String,
    val surahAudioBaseUrl: String,
    /** Per-ayah files; empty for reciters that only have full-surah recordings. */
    val ayahAudioBaseUrl: String,
    /** Quran.com audio id: full-surah recording with ayah and word timings (continuous playback). */
    val qdcId: Int? = null,
    /** The surahs that were recorded, or null when all of them were. */
    val surahs: Set<Int>? = null
) {
    fun has(surah: Int): Boolean = surahs == null || surah in surahs
    /** Timed word by word, not only ayah by ayah. */
    val timesWords: Boolean get() = qdcId != null && qdcId < com.example.data.remote.RecitationTimings.MP3QURAN
    val hasAyahFiles: Boolean get() = ayahAudioBaseUrl.isNotBlank()
}

data class DownloadedSurahAudio(
    val reciterId: String,
    val surahNumber: Int,
    val ayahFiles: Int,
    val fileSizeBytes: Long,
    val isComplete: Boolean
)

data class ZekrItem(
    val id: String,
    val category: String,
    val arabicText: String,
    val virtue: String,
    val targetCount: Int
)
