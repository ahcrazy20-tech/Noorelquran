package com.example.seerah

import android.content.Context
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos

/** The light of a scene. x is east, y up and z south, in every place of the journey. */
class SeerahLight(val sun: FloatArray, val sunColor: FloatArray, val skyTop: FloatArray, val skyLow: FloatArray, val ambient: FloatArray, val exposure: Float) {
    companion object {
        val MORNING = SeerahLight(unit(0.75f, 0.42f, 0.35f), floatArrayOf(2.4f, 1.95f, 1.45f), floatArrayOf(0.09f, 0.21f, 0.46f), floatArrayOf(0.56f, 0.58f, 0.60f), floatArrayOf(0.28f, 0.33f, 0.41f), 0.85f)
        val EVENING = SeerahLight(unit(-0.8f, 0.30f, 0.45f), floatArrayOf(2.7f, 1.65f, 0.95f), floatArrayOf(0.08f, 0.14f, 0.32f), floatArrayOf(0.72f, 0.50f, 0.34f), floatArrayOf(0.23f, 0.25f, 0.33f), 0.85f)
        val NOON = SeerahLight(unit(0.5f, 0.7f, 0.25f), floatArrayOf(2.5f, 2.15f, 1.75f), floatArrayOf(0.10f, 0.24f, 0.52f), floatArrayOf(0.58f, 0.63f, 0.69f), floatArrayOf(0.36f, 0.41f, 0.48f), 0.85f)
        private fun unit(x: Float, y: Float, z: Float): FloatArray { val l = kotlin.math.sqrt(x * x + y * y + z * z); return floatArrayOf(x / l, y / l, z / l) }
    }
}

/** Kilometres in one degree of latitude. */
private const val PER_LAT = 110.8

/**
 * A piece of the earth with its measured heights: between which longitudes and latitudes, how many metres a
 * step of the file is, and how much larger than life the heights are drawn.
 */
enum class Land(
    val file: String, val west: Double, val east: Double, val south: Double, val north: Double,
    val step: Float, val tall: Float, val fine: Float, val haze: Float, val lava: FloatArray, val light: SeerahLight
) {
    ROAD("road", 38.4, 40.4, 21.1, 24.8, 1f, 3f, 0.12f, 0.006f, floatArrayOf(0f, 0f, 0f), SeerahLight.MORNING),
    THAWR("thawr", 39.79, 39.91, 21.33, 21.45, 0.5f, 1.25f, 2.5f, 0.035f, floatArrayOf(0f, 0f, 0f), SeerahLight.EVENING),
    MADINAH("madinah", 39.50, 39.72, 24.34, 24.56, 0.5f, 1.5f, 2f, 0.03f, floatArrayOf(1f, -2.9f, 3.1f), SeerahLight.MORNING);

    private val perLon = 111.32 * cos((south + north) / 2 * PI / 180)
    /** Kilometres from west to east, and from north to south. */
    val wide = ((east - west) * perLon).toFloat()
    val long = ((north - south) * PER_LAT).toFloat()
    fun x(lon: Double) = ((lon - (west + east) / 2) * perLon).toFloat()
    fun z(lat: Double) = (-(lat - (south + north) / 2) * PER_LAT).toFloat()
}

/** Where the eye is. On the land it looks at a point of the road from a distance; in the mosque it stands. Degrees; [head] goes clockwise from north. */
data class SeerahCamera(val at: Float = 0f, val far: Float = 0f, val x: Float = 0f, val z: Float = 0f, val head: Float, val pitch: Float)

/** One stop. [land] is null inside the mosque. The [note] says no more than its sources do. */
class SeerahStop(val key: String, val title: String, val note: String, val hadith: List<String>, val land: Land?, val camera: SeerahCamera, val ayah: Pair<Int, Int>? = null)

class SeerahHadith(val number: Int, val text: String)

object Seerah {
    /**
     * The road, by latitude and longitude. Al-Bukhari only tells that it went below Makkah and along the coast,
     * so the line between the known places is a guess, and the page says so.
     */
    val ROAD = listOf(
        21.4225 to 39.8262, 21.377 to 39.849, 21.36 to 39.70, 21.55 to 39.45, 21.90 to 39.28, 22.32 to 39.25, 22.70 to 39.15,
        23.10 to 39.12, 23.45 to 39.25, 23.78 to 39.42, 24.10 to 39.50, 24.4393 to 39.6173, 24.4672 to 39.6112
    )
    const val THAWR = 1f / 12
    const val QUBA = 11f / 12

    /** A place of the road at [t] from 0 to 1: latitude and longitude, on a smooth line through all the points. */
    fun road(t: Float): Pair<Double, Double> {
        val s = t.coerceIn(0f, 1f) * (ROAD.size - 1)
        val i = s.toInt().coerceAtMost(ROAD.size - 2)
        val f = (s - i).toDouble()
        val a = ROAD[(i - 1).coerceAtLeast(0)]; val b = ROAD[i]; val c = ROAD[i + 1]; val d = ROAD[(i + 2).coerceAtMost(ROAD.size - 1)]
        fun mix(a: Double, b: Double, c: Double, d: Double) = 0.5 * (2 * b + (c - a) * f + (2 * a - 5 * b + 4 * c - d) * f * f + (3 * b - a - 3 * c + d) * f * f * f)
        return mix(a.first, b.first, c.first, d.first) to mix(a.second, b.second, c.second, d.second)
    }

    val stops = listOf(
        SeerahStop("makkah", "الإذن بالهجرة", "مكة. وقت الضهر، في بيت أبي بكر رضي الله عنه.", listOf("dream", "permission"), Land.ROAD, SeerahCamera(at = 0.01f, far = 40f, head = -20f, pitch = -21f)),
        SeerahStop("thawr", "غار ثور", "جبل ثور جنوب مكة. ده شكله الحقيقي بارتفاعه.", listOf("cave", "two"), Land.THAWR, SeerahCamera(at = THAWR, far = 2.9f, head = 62f, pitch = -13f), ayah = 9 to 40),
        SeerahStop("guide", "طريق الساحل", "بعد تلات ليالي خرجوا من الغار مع دليل خبير بالطرق.", listOf("guide"), Land.ROAD, SeerahCamera(at = 0.20f, far = 34f, head = -48f, pitch = -20f)),
        SeerahStop("rock", "الراحة في الضهر", "أبو بكر رضي الله عنه بيحكي عن أول يوم في الطريق. المكان نفسه مش معروف.", listOf("rock"), Land.ROAD, SeerahCamera(at = 0.31f, far = 26f, head = 8f, pitch = -15f)),
        SeerahStop("suraqa", "سراقة بن مالك", "خرج يطلبهم، ورجع يرد عنهم الناس.", listOf("suraqa", "loyal"), Land.ROAD, SeerahCamera(at = 0.44f, far = 30f, head = 28f, pitch = -15f)),
        SeerahStop("wait", "المدينة مستنية", "كل يوم الصبح يطلعوا للحرّة، وهي الأرض السودا اللي حوالين المدينة.", listOf("wait"), Land.MADINAH, SeerahCamera(at = 0.95f, far = 4.6f, head = 148f, pitch = -15f)),
        SeerahStop("quba", "قباء", "أول ما نزل ﷺ، نزل في بني عمرو بن عوف في قباء.", listOf("quba", "saturday"), Land.MADINAH, SeerahCamera(at = QUBA, far = 3.2f, head = 6f, pitch = -17f), ayah = 9 to 108),
        SeerahStop("joy", "فرحة المدينة", "البراء بن عازب رضي الله عنه بيوصف اليوم ده.", listOf("joy"), Land.MADINAH, SeerahCamera(at = 0.965f, far = 3.4f, head = -6f, pitch = -14f)),
        SeerahStop("place", "هنا المنزل", "بركت الناقة عند مكان المسجد.", listOf("place"), Land.MADINAH, SeerahCamera(at = 1f, far = 2.0f, head = -24f, pitch = -19f)),
        SeerahStop("build", "بناء المسجد", "بنوه بإيديهم، والنبي ﷺ معاهم.", listOf("build"), null, SeerahCamera(x = 5f, z = -5.5f, head = 200f, pitch = 1f)),
        SeerahStop("brick", "لبن وجريد وجذوع نخل", "الحيطان طوب لبن، والسقف جريد، والأعمدة جذوع نخل.", listOf("brick"), null, SeerahCamera(x = 6.6f, z = 7.6f, head = 238f, pitch = 5f)),
        SeerahStop("minbar", "المنبر والجذع", "المنبر من خشب الأثل، وجنبه الجذع اللي كان ﷺ يخطب عليه.", listOf("trunk", "minbar"), null, SeerahCamera(x = -2.6f, z = 9.2f, head = 206f, pitch = -14f)),
        SeerahStop("rawdah", "الروضة", "انت واقف ناحية بيته ﷺ، والمنبر قدامك على الشمال.", listOf("rawdah"), null, SeerahCamera(x = 6.8f, z = 10.6f, head = 256f, pitch = -2f)),
        SeerahStop("suffa", "أهل الصفة", "مكان مظلل في آخر المسجد، كان بيت للي مالهمش بيت.", listOf("suffa"), null, SeerahCamera(x = 2.6f, z = -3.4f, head = -16f, pitch = 1f)),
        SeerahStop("prayer", "الصلاة فيه", "ربنا يكتبلنا زيارته.", listOf("prayer"), null, SeerahCamera(x = -9.5f, z = -8.2f, head = 142f, pitch = 3f))
    )

    @Volatile private var hadith: Map<String, SeerahHadith>? = null

    /** The words of al-Bukhari, each cut from his book without a change in between. */
    fun hadith(context: Context): Map<String, SeerahHadith> = hadith ?: run {
        val o = JSONObject(context.assets.open("seerah/hadith.json").bufferedReader().use { it.readText() })
        o.keys().asSequence().associateWith { k -> o.getJSONObject(k).let { SeerahHadith(it.getInt("n"), it.getString("t")) } }.also { hadith = it }
    }
}
