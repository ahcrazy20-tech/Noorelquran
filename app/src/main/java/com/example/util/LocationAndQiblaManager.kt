package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.example.data.prefs.SavedPlace
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.TimeZone
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class CompassReading(
    /** Heading relative to TRUE north (magnetic declination corrected), smoothed. */
    val headingDegrees: Float,
    /** SensorManager accuracy (0..3). Low values mean the compass needs calibration. */
    val accuracy: Int
)

/** Where the back camera points: [headingDegrees] from true north, [pitchDegrees] above the horizon. */
data class CameraAim(val headingDegrees: Float, val pitchDegrees: Float, val accuracy: Int)

class LocationAndQiblaManager(private val context: Context) {

    private val fusedClient by lazy { LocationServices.getFusedLocationProviderClient(context) }

    /** Where the phone was last seen, without switching the GPS on; null without permission or a recent fix. */
    @SuppressLint("MissingPermission")
    suspend fun lastLocation(): Location? = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return@withContext null
        val loc = withTimeoutOrNull(4000L) { runCatching { fusedClient.lastLocation.await() }.getOrNull() }
            ?: runCatching { (context.getSystemService(Context.LOCATION_SERVICE) as LocationManager).getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
        loc?.takeIf { System.currentTimeMillis() - it.time < 6 * 3_600_000L }
    }

    /** Returns the device location, or a failure (never a silent default city). */
    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentPlace(): Result<SavedPlace> = withContext(Dispatchers.IO) {
        runCatching {
            var loc: Location? = withTimeoutOrNull(8000L) {
                try {
                    fusedClient.getCurrentLocation(
                        Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                        CancellationTokenSource().token
                    ).await()
                } catch (_: Exception) {
                    null
                }
            }
            if (loc == null) {
                loc = withTimeoutOrNull(3000L) {
                    try {
                        fusedClient.lastLocation.await()
                    } catch (_: Exception) {
                        null
                    }
                }
            }
            if (loc == null) {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                loc = runCatching {
                    lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                        ?: lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                }.getOrNull()
            }
            val location = loc ?: throw IllegalStateException("تعذر تحديد موقعك. فعّل خدمة الموقع (GPS) أو اختر مدينتك من القائمة.")
            val (name, countryCode) = resolvePlaceName(location.latitude, location.longitude)
            SavedPlace(
                latitude = location.latitude,
                longitude = location.longitude,
                nameArabic = name,
                countryCode = countryCode,
                timeZoneId = TimeZone.getDefault().id
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun resolvePlaceName(lat: Double, lng: Double): Pair<String, String?> {
        val fallback = "موقعي (${String.format(Locale.US, "%.2f", lat)}، ${String.format(Locale.US, "%.2f", lng)})"
        return try {
            val addr = Geocoder(context, Locale("ar")).getFromLocation(lat, lng, 1)?.firstOrNull()
            val city = addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea
            val country = addr?.countryName
            val label = when {
                !city.isNullOrBlank() && !country.isNullOrBlank() -> "$city، $country"
                !city.isNullOrBlank() -> city
                !country.isNullOrBlank() -> country
                else -> fallback
            }
            label to addr?.countryCode
        } catch (_: Exception) {
            fallback to null
        }
    }

    /**
     * Compass heading corrected to true north for the given position, low-pass filtered so the
     * needle does not shake.
     */
    fun observeCompass(latitude: Double, longitude: Double): Flow<CompassReading> = callbackFlow {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotation = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnet = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        if (sensorManager == null || (rotation == null && (accel == null || magnet == null))) {
            close()
            return@callbackFlow
        }
        val declination = GeomagneticField(
            latitude.toFloat(), longitude.toFloat(), 0f, System.currentTimeMillis()
        ).declination

        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        var hasGravity = false
        var hasMagnetic = false
        var smoothedSin = 0.0
        var smoothedCos = 1.0
        var initialized = false
        var accuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH

        fun emitAzimuth(azimuthRad: Float) {
            val trueDeg = Math.toDegrees(azimuthRad.toDouble()) + declination
            val r = Math.toRadians(trueDeg)
            if (!initialized) {
                smoothedSin = sin(r)
                smoothedCos = cos(r)
                initialized = true
            } else {
                val alpha = 0.15
                smoothedSin += alpha * (sin(r) - smoothedSin)
                smoothedCos += alpha * (cos(r) - smoothedCos)
            }
            val deg = ((Math.toDegrees(atan2(smoothedSin, smoothedCos)) + 360.0) % 360.0).toFloat()
            trySend(CompassReading(deg, accuracy))
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val orientation = FloatArray(3)
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        val m = FloatArray(9)
                        SensorManager.getRotationMatrixFromVector(m, event.values)
                        SensorManager.getOrientation(m, orientation)
                        emitAzimuth(orientation[0])
                    }
                    else -> {
                        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                            System.arraycopy(event.values, 0, gravity, 0, 3)
                            hasGravity = true
                        } else if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
                            System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                            hasMagnetic = true
                        }
                        if (hasGravity && hasMagnetic) {
                            val r = FloatArray(9)
                            if (SensorManager.getRotationMatrix(r, null, gravity, geomagnetic)) {
                                SensorManager.getOrientation(r, orientation)
                                emitAzimuth(orientation[0])
                            }
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, acc: Int) {
                if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD || sensor?.type == Sensor.TYPE_ROTATION_VECTOR) {
                    accuracy = acc
                }
            }
        }

        if (rotation != null) {
            sensorManager.registerListener(listener, rotation, SensorManager.SENSOR_DELAY_GAME)
            magnet?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        } else {
            sensorManager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_GAME)
            sensorManager.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_GAME)
        }
        awaitClose { sensorManager.unregisterListener(listener) }
    }

    /** Direction of the back camera, held up in any way, corrected to true north and smoothed. */
    fun observeCamera(latitude: Double, longitude: Double): Flow<CameraAim> = callbackFlow {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotation = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (manager == null || rotation == null) {
            close()
            return@callbackFlow
        }
        val declination = GeomagneticField(latitude.toFloat(), longitude.toFloat(), 0f, System.currentTimeMillis()).declination
        val m = FloatArray(9)
        var east = 0.0
        var north = 0.0
        var up = 0.0
        var started = false
        var accuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
                SensorManager.getRotationMatrixFromVector(m, event.values)
                // The camera looks along the phone's -Z axis; the matrix turns it into east, north and up.
                val k = if (started) 0.2 else 1.0
                started = true
                east += k * (-m[2] - east)
                north += k * (-m[5] - north)
                up += k * (-m[8] - up)
                val heading = ((Math.toDegrees(atan2(east, north)) + declination + 720.0) % 360.0).toFloat()
                trySend(CameraAim(heading, Math.toDegrees(atan2(up, sqrt(east * east + north * north))).toFloat(), accuracy))
            }

            override fun onAccuracyChanged(sensor: Sensor?, acc: Int) { accuracy = acc }
        }
        manager.registerListener(listener, rotation, SensorManager.SENSOR_DELAY_GAME)
        manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let { manager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        awaitClose { manager.unregisterListener(listener) }
    }

    companion object {
        const val KAABA_LAT = 21.422487
        const val KAABA_LNG = 39.826206

        fun qiblaBearing(lat: Double, lng: Double): Float {
            val phiK = Math.toRadians(KAABA_LAT)
            val lambdaK = Math.toRadians(KAABA_LNG)
            val phi = Math.toRadians(lat)
            val lambda = Math.toRadians(lng)
            val deltaLambda = lambdaK - lambda
            val y = sin(deltaLambda)
            val x = cos(phi) * Math.tan(phiK) - sin(phi) * cos(deltaLambda)
            return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
        }

        fun distanceToKaabaKm(lat: Double, lng: Double): Int {
            val r = 6371.0
            val dLat = Math.toRadians(KAABA_LAT - lat)
            val dLon = Math.toRadians(KAABA_LNG - lng)
            val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat)) * cos(Math.toRadians(KAABA_LAT)) * sin(dLon / 2) * sin(dLon / 2)
            return (r * 2 * atan2(sqrt(a), sqrt(1 - a))).roundToInt()
        }
    }
}
