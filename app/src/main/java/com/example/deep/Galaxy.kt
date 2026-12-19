package com.example.deep

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.DataInputStream

/**
 * "The Quran galaxy": every ayah is a star placed by meaning. Positions were computed once from the
 * ayah text and its Tafsir al-Muyassar (TF-IDF → SVD → UMAP), and ayat were grouped into topics
 * (k-means). Bundled as assets/deep/galaxy.bin (x, y in 0..65535 and a topic id per ayah, in
 * mushaf order) and galaxy_topics.json (topic names).
 */
class GalaxyMap(
    /** 0..1 coordinates, index = global ayah number - 1. */
    val x: FloatArray,
    val y: FloatArray,
    val topic: ByteArray,
    val topicNames: List<String>
) {
    val size: Int get() = x.size

    /** Centre of each topic, for its label. */
    val topicCenters: List<Pair<Float, Float>> by lazy {
        topicNames.indices.map { t ->
            var sx = 0f; var sy = 0f; var n = 0
            for (i in 0 until size) if (topic[i].toInt() == t) { sx += x[i]; sy += y[i]; n++ }
            if (n == 0) 0.5f to 0.5f else (sx / n) to (sy / n)
        }
    }

    fun nearest(px: Float, py: Float, maxDist: Float): Int? {
        var best = -1
        var bestD = maxDist * maxDist
        for (i in 0 until size) {
            val dx = x[i] - px
            val dy = y[i] - py
            val d = dx * dx + dy * dy
            if (d < bestD) { bestD = d; best = i }
        }
        return best.takeIf { it >= 0 }
    }

    companion object {
        @Volatile private var cached: GalaxyMap? = null

        suspend fun load(context: Context): GalaxyMap = cached ?: withContext(Dispatchers.IO) {
            val names = context.assets.open("deep/galaxy_topics.json").bufferedReader().use { r ->
                val arr = JSONArray(r.readText())
                List(arr.length()) { arr.getString(it) }
            }
            DataInputStream(context.assets.open("deep/galaxy.bin").buffered()).use { input ->
                val n = input.readUnsignedShort()
                input.readUnsignedShort()
                val xs = FloatArray(n)
                val ys = FloatArray(n)
                val ts = ByteArray(n)
                for (i in 0 until n) {
                    xs[i] = input.readUnsignedShort() / 65535f
                    ys[i] = input.readUnsignedShort() / 65535f
                    ts[i] = input.readUnsignedByte().toByte()
                }
                GalaxyMap(xs, ys, ts, names).also { cached = it }
            }
        }
    }
}
