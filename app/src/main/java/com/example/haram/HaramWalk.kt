package com.example.haram

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** A place on the ground and the way one faces there. Radians: 0 looks along +z, growing to the left. */
data class Stand(val x: Float, val z: Float, val yaw: Float)

/**
 * The ground of assets/haram, in metres. x points out of the side of the Kaaba that has the door,
 * -z out of the side of the Hijr, and the Black Stone is at the corner (+x, +z). Seen from above
 * the tawaf runs against the clock, so the Kaaba is always on the left.
 */
object HaramGround {
    const val STONE_X = 5.02f
    const val STONE_Z = 5.93f
    private const val CENTRE = -3.1f
    private const val ACROSS = 11.5f
    private const val ALONG = 16f
    const val LONG = 120f
    /** Where the walk between the hills turns, and how far from the middle one walks. */
    const val SAFA_Z = 5f
    const val MARWA_Z = LONG - 5f
    const val LANE = 4.3f
    const val GREEN_A = 34f
    const val GREEN_B = 58f

    /** On the oval way around the House, [k] times as wide as the nearest one. It passes outside the Hijr. */
    fun around(angle: Double, k: Float): Stand {
        val x = ACROSS * k * cos(angle)
        val z = CENTRE - ALONG * k * sin(angle)
        return Stand(x.toFloat(), z.toFloat(), atan2(-ACROSS * sin(angle), -ALONG * cos(angle)).toFloat())
    }

    /** How many metres one radian of the way is long at [angle]. */
    fun metresPerRadian(angle: Double, k: Float): Double = k * hypot(ACROSS * sin(angle), ALONG * cos(angle))

    /** Positive once the line that runs outwards from the Black Stone has been passed. */
    fun pastStone(s: Stand): Float = (s.x - STONE_X) - (s.z - STONE_Z)

    /** Between the Yemeni corner and the Black Stone. */
    fun betweenCorners(s: Stand): Boolean = s.z > STONE_Z && (s.x + STONE_X) + (s.z - STONE_Z) > 0 && pastStone(s) < 0

    /** Where the way [k] meets the line of the Black Stone. */
    fun startAngle(k: Float): Double {
        var a = -PI / 2
        var b = 0.0
        repeat(40) { val m = (a + b) / 2; if (pastStone(around(m, k)) < 0) a = m else b = m }
        return (a + b) / 2
    }
}

/** The parts of the umrah that are practised here. */
enum class HaramStage { ARRIVE, TAWAF, MAQAM, SAFA, SAI, DONE }

/** Something that happens on the way, for the screen to say. */
enum class HaramEvent { STONE, LAP, CORNER, TAWAF_DONE, HILL, GREEN, SAI_DONE }

/**
 * Someone who walks through the umrah. Only arithmetic: the screen moves it on with [walk], shows
 * where it stands and says what is due. [lane] is how far out one walks around the House.
 */
class HaramWalk(stage: HaramStage = HaramStage.ARRIVE, laps: Int = 0, private val lane: Float = 1f) {
    var stage = stage
        private set
    /** Finished rounds of the tawaf or of the sa'i. */
    var laps = laps.coerceIn(0, LAPS)
        private set
    private val start = HaramGround.startAngle(lane)
    /** Around the House, growing from round to round. */
    private var angle = start + 2 * PI * this.laps
    /** Metres walked on this stretch: on the way in, or from hill to hill. */
    private var gone = 0f
    private var between = false
    private var green = false

    /** Part of the present round that is done, 0..1. */
    val part: Float
        get() = when (stage) {
            HaramStage.TAWAF -> ((angle - start) / (2 * PI) - laps).toFloat().coerceIn(0f, 1f)
            HaramStage.SAI -> (gone / SPAN).coerceIn(0f, 1f)
            HaramStage.ARRIVE -> (gone / APPROACH).coerceIn(0f, 1f)
            else -> 0f
        }

    /** One can walk on: at the station and on Safa there is something to do first. */
    val moves: Boolean get() = stage == HaramStage.ARRIVE || stage == HaramStage.TAWAF || stage == HaramStage.SAI
    val inMasaa: Boolean get() = stage == HaramStage.SAFA || stage == HaramStage.SAI || stage == HaramStage.DONE

    fun stand(): Stand = when (stage) {
        HaramStage.ARRIVE -> {
            val end = HaramGround.around(HaramGround.startAngle(lane), lane)
            val far = (APPROACH - gone).coerceAtLeast(0f) * 0.70710677f
            Stand(end.x + far, end.z + far, (-3 * PI / 4).toFloat())
        }
        HaramStage.TAWAF -> HaramGround.around(angle, lane)
        // Behind the station, with it between oneself and the House.
        HaramStage.MAQAM -> Stand(20.5f, 2.9f, (-PI / 2).toFloat())
        HaramStage.SAFA -> Stand(-HaramGround.LANE, HaramGround.SAFA_Z + 1.5f, PI.toFloat())
        HaramStage.SAI -> hills()
        HaramStage.DONE -> Stand(-HaramGround.LANE, HaramGround.MARWA_Z, 0f)
    }

    private fun hills(): Stand {
        val out = laps % 2 == 0
        val turn = gone - SPAN
        val s = if (out) 1f else -1f
        val from = if (out) HaramGround.SAFA_Z else HaramGround.MARWA_Z
        // Keep to the right, as everyone does there.
        if (turn <= 0) return Stand(-s * HaramGround.LANE, from + s * gone, if (out) 0f else PI.toFloat())
        // A half circle in front of the hill, to the other side.
        val a = (turn / HaramGround.LANE).coerceAtMost(PI.toFloat())
        val to = from + s * SPAN
        return Stand(-s * HaramGround.LANE * cos(a), to + s * HaramGround.LANE * 0.35f * sin(a), (if (out) 0f else PI.toFloat()) + a)
    }

    /** Walks [metres] and returns what happened on the way. */
    fun walk(metres: Float): List<HaramEvent> {
        val events = ArrayList<HaramEvent>()
        var left = metres
        // In short steps, so that no line is jumped over at a fast pace.
        while (left > 0f && moves) { val m = minOf(left, 0.25f); step(m, events); left -= m }
        return events
    }

    private fun step(m: Float, events: MutableList<HaramEvent>) {
        when (stage) {
            HaramStage.ARRIVE -> { gone += m; if (gone >= APPROACH) { begin(HaramStage.TAWAF); events += HaramEvent.STONE } }
            HaramStage.TAWAF -> {
                angle += m / HaramGround.metresPerRadian(angle, lane)
                val now = stand()
                val corner = HaramGround.betweenCorners(now)
                if (corner && !between) events += HaramEvent.CORNER
                between = corner
                if (angle >= start + 2 * PI * (laps + 1)) {
                    laps++
                    if (laps >= LAPS) { events += HaramEvent.TAWAF_DONE; begin(HaramStage.MAQAM) } else { events += HaramEvent.LAP; events += HaramEvent.STONE }
                }
            }
            HaramStage.SAI -> {
                val was = gone
                gone += m
                val z = stand().z
                val inGreen = gone < SPAN && z > HaramGround.GREEN_A && z < HaramGround.GREEN_B
                if (inGreen && !green) events += HaramEvent.GREEN
                green = inGreen
                if (was < SPAN && gone >= SPAN) {
                    if (laps == LAPS - 1) { laps = LAPS; stage = HaramStage.DONE; gone = 0f; events += HaramEvent.SAI_DONE; return }
                    events += HaramEvent.HILL
                }
                if (gone >= SPAN + PI.toFloat() * HaramGround.LANE) { laps++; gone = 0f }
            }
            else -> {}
        }
    }

    /** The next part, when the present one is finished or skipped. */
    fun next() { if (stage != HaramStage.DONE) begin(HaramStage.entries[stage.ordinal + 1]) }

    private fun begin(s: HaramStage) { stage = s; laps = 0; gone = 0f; between = false; green = false; angle = start }

    /** How many rounds count as walked: on the hills one is complete when the hill is reached. */
    val counted: Int get() = if (stage == HaramStage.SAI && gone >= SPAN) laps + 1 else laps

    companion object {
        const val LAPS = 7
        const val APPROACH = 30f
        const val SPAN = HaramGround.MARWA_Z - HaramGround.SAFA_Z
    }
}

/** The others: each walks the same way at a pace of their own. */
class Pilgrims(count: Int, private val masaa: Boolean, seed: Int = 7) {
    private val r = java.util.Random(seed.toLong())
    val size = count
    /** x, z, a number of their own, where they are in their step, and the way they walk (x, z). */
    val data = FloatArray(count * STRIDE)
    private val lane = FloatArray(count)
    private val at = DoubleArray(count)
    private val pace = FloatArray(count)
    private val ahead = BooleanArray(count)

    init {
        for (i in 0 until count) {
            pace[i] = 0.75f + 0.7f * r.nextFloat()
            data[i * STRIDE + 2] = r.nextFloat()
            data[i * STRIDE + 3] = 6.28f * r.nextFloat()
            if (masaa) { ahead[i] = r.nextBoolean(); lane[i] = 1.4f + 5.6f * r.nextFloat(); at[i] = 2.0 + (HaramGround.LONG - 4.0) * r.nextFloat() }
            else { lane[i] = 0.93f + 1.35f * Math.pow(r.nextDouble(), 1.6).toFloat(); at[i] = 2 * PI * r.nextDouble() }
        }
        move(0f)
    }

    fun move(seconds: Float) {
        for (i in 0 until size) {
            val o = i * STRIDE
            val m = pace[i] * seconds
            data[o + 3] = (data[o + 3] + m * 4.4f) % 6.2831855f
            if (masaa) {
                at[i] += if (ahead[i]) m else -m
                if (at[i] > HaramGround.LONG - 2) ahead[i] = false else if (at[i] < 2) ahead[i] = true
                val s = if (ahead[i]) 1f else -1f
                // Turning at a hill takes them across to the other side.
                val want = -s * lane[i]
                data[o] = if (seconds == 0f) want else data[o] + (want - data[o]).coerceIn(-m * 1.5f - 1e-4f, m * 1.5f + 1e-4f)
                data[o + 1] = at[i].toFloat(); data[o + 4] = 0f; data[o + 5] = s
            } else {
                at[i] += m / HaramGround.metresPerRadian(at[i], lane[i])
                val p = HaramGround.around(at[i], lane[i])
                data[o] = p.x; data[o + 1] = p.z; data[o + 4] = sin(p.yaw); data[o + 5] = cos(p.yaw)
            }
        }
    }

    /** Copies the first [count] into [into], the furthest from ([x], [z]) first, because they are blended over each other. */
    fun farFirst(x: Float, z: Float, into: FloatArray, count: Int = size) {
        val d = FloatArray(count) { hypot(data[it * STRIDE] - x, data[it * STRIDE + 1] - z) }
        (0 until count).sortedByDescending { d[it] }.forEachIndexed { k, i -> data.copyInto(into, k * STRIDE, i * STRIDE, (i + 1) * STRIDE) }
    }

    companion object { const val STRIDE = 6 }
}
