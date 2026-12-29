package com.example.ui.gpscamera

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.view.Display
import android.view.Surface
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Dual-engine high-accuracy GPS stream (offline satellite GPS_PROVIDER + FusedLocationProviderClient)
 * delivering zero-guesswork coordinates, real altitude (null if unavailable), and accuracy.
 */
object GpsCameraSensorEngine {

    @SuppressLint("MissingPermission")
    fun highAccuracyGpsFlow(context: Context): Flow<GpsCameraFix> = callbackFlow {
        val appContext = context.applicationContext
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val fused = runCatching { LocationServices.getFusedLocationProviderClient(appContext) }.getOrNull()

        var bestLocation: Location? = null

        fun emitIfBetter(loc: Location) {
            val now = System.currentTimeMillis()
            val prev = bestLocation
            val ageMs = now - loc.time
            val accept = when {
                prev == null -> true
                loc.provider == LocationManager.GPS_PROVIDER && prev.provider != LocationManager.GPS_PROVIDER -> true
                (now - prev.time) > 8_000L -> true
                loc.hasAccuracy() && (!prev.hasAccuracy() || loc.accuracy <= prev.accuracy + 3f) -> true
                ageMs < 2_000L -> true
                else -> false
            }
            if (!accept) return
            bestLocation = loc
            val alt = if (loc.hasAltitude()) loc.altitude else null
            val bearing = if (loc.hasBearing() && loc.bearing > 0f) loc.bearing else null
            trySend(
                GpsCameraFix(
                    hasFix = true,
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else 99f,
                    altitudeMeters = alt,
                    bearingDeg = bearing,
                    provider = loc.provider.orEmpty(),
                    timestampMs = if (loc.time > 0L) loc.time else now
                )
            )
        }

        val lmListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                emitIfBetter(location)
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }

        if (lm != null) {
            runCatching {
                val lastGps = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                if (lastGps != null && (System.currentTimeMillis() - lastGps.time) < 120_000L) {
                    emitIfBetter(lastGps)
                }
            }
            runCatching {
                if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    lm.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        800L,
                        0f,
                        lmListener,
                        Looper.getMainLooper()
                    )
                }
            }
            runCatching {
                if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    lm.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER,
                        1500L,
                        0f,
                        lmListener,
                        Looper.getMainLooper()
                    )
                }
            }
        }

        val fusedCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { emitIfBetter(it) }
            }
        }

        if (fused != null) {
            runCatching {
                fused.lastLocation.addOnSuccessListener { loc ->
                    if (loc != null && (System.currentTimeMillis() - loc.time) < 120_000L) {
                        emitIfBetter(loc)
                    }
                }
            }
            runCatching {
                val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
                    .setMinUpdateIntervalMillis(500L)
                    .setMinUpdateDistanceMeters(0f)
                    .setWaitForAccurateLocation(false)
                    .build()
                fused.requestLocationUpdates(req, fusedCallback, Looper.getMainLooper())
            }
        }

        awaitClose {
            runCatching { lm?.removeUpdates(lmListener) }
            runCatching { fused?.removeLocationUpdates(fusedCallback) }
        }
    }

    /**
     * Live compass heading (0..360°) + camera roll/pitch level angles
     * remapped cleanly with DisplayManager default display rotation.
     */
    fun orientationFlow(context: Context): Flow<GpsOrientationState> = callbackFlow {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        if (sm == null) {
            close()
            return@callbackFlow
        }
        val dm = context.getSystemService(DisplayManager::class.java)
        val rotationVector = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val mag = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        val rotMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        var hasGravity = false
        var hasMag = false
        var lastEmitMs = 0L
        var smoothRoll = 0f
        var smoothPitch = 0f
        var smoothHeading: Float? = null

        fun currentDisplayRotation(): Int {
            return dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        }

        fun emitHeadingAndTilt() {
            val now = System.currentTimeMillis()
            if (now - lastEmitMs < 80L) return

            val rotation = currentDisplayRotation()
            val (axisX, axisY) = when (rotation) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Z
            }
            SensorManager.remapCoordinateSystem(rotMatrix, axisX, axisY, remappedMatrix)
            SensorManager.getOrientation(remappedMatrix, orientation)

            val rawHeading = ((Math.toDegrees(orientation[0].toDouble()).toFloat()) + 360f) % 360f
            val prevH = smoothHeading
            smoothHeading = if (prevH == null) {
                rawHeading
            } else {
                var diff = rawHeading - prevH
                if (diff > 180f) diff -= 360f
                if (diff < -180f) diff += 360f
                ((prevH + diff * 0.25f) + 360f) % 360f
            }

            // Compute camera horizon roll directly from gravity when available, else orientation matrix
            val rawRoll: Float
            val rawPitch: Float
            if (hasGravity) {
                val gx = gravity[0]
                val gy = gravity[1]
                val gz = gravity[2]
                val norm = sqrt((gx * gx + gy * gy + gz * gz).toDouble()).toFloat().coerceAtLeast(0.01f)
                val horiz = sqrt((gx * gx + gy * gy).toDouble()).toFloat()
                rawRoll = Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()
                rawPitch = Math.toDegrees(atan2(-gz.toDouble(), horiz.toDouble())).toFloat() * (norm / norm)
            } else {
                rawRoll = Math.toDegrees(orientation[2].toDouble()).toFloat()
                rawPitch = Math.toDegrees(orientation[1].toDouble()).toFloat()
            }

            smoothRoll += (rawRoll - smoothRoll) * 0.25f
            smoothPitch += (rawPitch - smoothPitch) * 0.25f

            val shouldEmit = abs(rawRoll - smoothRoll) > 0.1f || (now - lastEmitMs) >= 120L
            if (shouldEmit) {
                lastEmitMs = now
                trySend(
                    GpsOrientationState(
                        headingDeg = smoothHeading,
                        rollDeg = smoothRoll.coerceIn(-45f, 45f),
                        pitchDeg = smoothPitch.coerceIn(-90f, 90f)
                    )
                )
            }
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                        emitHeadingAndTilt()
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        System.arraycopy(event.values, 0, gravity, 0, 3)
                        hasGravity = true
                        if (rotationVector == null && hasMag &&
                            SensorManager.getRotationMatrix(rotMatrix, null, gravity, geomagnetic)
                        ) {
                            emitHeadingAndTilt()
                        }
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                        hasMag = true
                        if (rotationVector == null && hasGravity &&
                            SensorManager.getRotationMatrix(rotMatrix, null, gravity, geomagnetic)
                        ) {
                            emitHeadingAndTilt()
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (rotationVector != null) {
            sm.registerListener(listener, rotationVector, SensorManager.SENSOR_DELAY_UI)
        }
        if (accel != null) {
            sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
        }
        if (rotationVector == null && mag != null) {
            sm.registerListener(listener, mag, SensorManager.SENSOR_DELAY_UI)
        }

        awaitClose {
            sm.unregisterListener(listener)
        }
    }
}
