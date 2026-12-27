package com.example.mosque

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import com.example.data.prefs.SavedPlace
import com.example.util.LocationAndQiblaManager
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

/** Which way a phone held in any way is looking. Radians: clockwise from the sensor's north, and up. */
object HeadPose {
    /**
     * [m] turns the phone's axes into the world's (x east, y north, z up). The heading stays steady
     * also when the phone lies flat, because the top edge of the phone takes over from its back.
     */
    fun of(m: FloatArray): FloatArray {
        val forwardUp = -m[8]
        val topUp = m[7]
        val norm = hypot(forwardUp, topUp).coerceAtLeast(1e-4f)
        val s = forwardUp / norm
        val c = topUp / norm
        val east = -m[2] * c - m[1] * s
        val north = -m[5] * c - m[4] * s
        return floatArrayOf(atan2(east, north), atan2(forwardUp, topUp))
    }

    fun wrap(a: Float): Float { var x = a; while (x > PI) x -= (2 * PI).toFloat(); while (x < -PI) x += (2 * PI).toFloat(); return x }
}

/**
 * Turns the listener's head with the phone. Normally the mihrab is wherever the phone pointed when
 * the mosque was opened; with [trueQibla] it stands in the real direction of the qibla.
 */
class HeadTracker(context: Context, place: SavedPlace, private val trueQibla: Boolean, private val onTurn: (yaw: Float, pitch: Float) -> Unit) : SensorEventListener {
    @Suppress("DEPRECATION")
    private val display = (context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay
    private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val sensor: Sensor? = sensors?.let { s ->
        if (trueQibla) s.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        else s.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) ?: s.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    }
    private val qibla = Math.toRadians(LocationAndQiblaManager.qiblaBearing(place.latitude, place.longitude).toDouble()).toFloat()
    private val declination = Math.toRadians(GeomagneticField(place.latitude.toFloat(), place.longitude.toFloat(), 0f, System.currentTimeMillis()).declination.toDouble()).toFloat()
    private val raw = FloatArray(9)
    private val held = FloatArray(9)
    private var firstYaw: Float? = null
    private var firstPitch = 0f

    val works: Boolean get() = sensor != null

    fun start() { if (sensor != null) sensors?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME) }
    fun stop() { sensors?.unregisterListener(this) }
    /** What the phone points at now becomes straight ahead. */
    fun recentre() { firstYaw = null }

    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(raw, if (event.values.size > 4) event.values.copyOf(4) else event.values)
        val (x, y) = when (display.rotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }
        SensorManager.remapCoordinateSystem(raw, x, y, held)
        val (yaw, pitch) = HeadPose.of(held)
        val from = firstYaw ?: yaw.also { firstYaw = it; firstPitch = pitch }
        onTurn(if (trueQibla) HeadPose.wrap(yaw + declination - qibla) else HeadPose.wrap(yaw - from), pitch - firstPitch)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
