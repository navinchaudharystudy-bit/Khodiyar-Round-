package com.example.util

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Locale
import kotlin.math.*

data class GpsCoordinate(
    val latitude: Double,
    val longitude: Double,
    val timestampMillis: Long = System.currentTimeMillis(),
    val accuracyMeters: Float = 0f,
    val altitudeMeters: Double = 0.0,
    val speedKmh: Float = 0f,
    val isMock: Boolean = false,
    val bearingDegrees: Float = 0f
) {
    fun formatText(): String =
        if (latitude == 0.0 && longitude == 0.0) "GPS ઉપલબ્ધ નથી"
        else String.format(Locale.US, "%.5f, %.5f", latitude, longitude)
}

object LocationHelper {
    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @Suppress("DEPRECATION")
    private fun extractIsMock(location: Location): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                location.isMock
            } else {
                location.isFromMockProvider
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun Location.toGpsCoordinate(): GpsCoordinate = GpsCoordinate(
        latitude = latitude,
        longitude = longitude,
        timestampMillis = if (time > 0L) time else System.currentTimeMillis(),
        accuracyMeters = if (hasAccuracy()) accuracy else 0f,
        altitudeMeters = if (hasAltitude()) altitude else 0.0,
        speedKmh = if (hasSpeed()) (speed * 3.6f).coerceAtLeast(0f) else 0f,
        isMock = extractIsMock(this),
        bearingDegrees = if (hasBearing()) bearing else 0f
    )

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(context: Context): GpsCoordinate? {
        if (!hasLocationPermission(context)) return null
        val client = LocationServices.getFusedLocationProviderClient(context)
        return try {
            val fresh = client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
            val loc = fresh ?: client.lastLocation.await()
            loc?.toGpsCoordinate()
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    fun locationUpdatesFlow(
        context: Context,
        intervalMs: Long = 1_000L,
        minDistanceMeters: Float = 3f,
        lowPowerMode: Boolean = false
    ): Flow<GpsCoordinate> =
        callbackFlow {
            if (!hasLocationPermission(context)) {
                close()
                return@callbackFlow
            }
            val client = LocationServices.getFusedLocationProviderClient(context)
            val priority = if (lowPowerMode) {
                Priority.PRIORITY_BALANCED_POWER_ACCURACY
            } else {
                Priority.PRIORITY_HIGH_ACCURACY
            }
            val request = LocationRequest.Builder(priority, intervalMs)
                .setMinUpdateIntervalMillis(intervalMs)
                .setMinUpdateDistanceMeters(minDistanceMeters)
                .setMaxUpdateAgeMillis(0L)
                .setWaitForAccurateLocation(false)
                .build()

            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val loc: Location = result.lastLocation ?: return
                    trySend(loc.toGpsCoordinate())
                }
            }

            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
            awaitClose {
                client.removeLocationUpdates(callback)
            }
        }

    fun calculateDistanceMeters(a: GpsCoordinate, b: GpsCoordinate): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
        return 2 * r * asin(min(1.0, sqrt(h)))
    }
}
