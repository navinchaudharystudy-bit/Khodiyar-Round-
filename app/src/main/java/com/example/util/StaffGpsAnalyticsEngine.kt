package com.example.util

import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.GpsDailyReportEntity
import com.example.data.local.StaffGpsLocationEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

data class GpsStoppageEvent(
    val staffId: String,
    val staffName: String,
    val lat: Double,
    val lng: Double,
    val startMillis: Long,
    val endMillis: Long,
    val durationMinutes: Int,
    val pointCount: Int
)

data class GpsOutOfBeatEvent(
    val staffId: String,
    val staffName: String,
    val lat: Double,
    val lng: Double,
    val timestamp: Long,
    val nearestBeatName: String,
    val distanceMeters: Double,
    val zoneStatus: GeoFenceZoneStatus
)

data class GpsMissingInterval(
    val startMillis: Long,
    val endMillis: Long,
    val gapMinutes: Int
)

data class GpsDurationBreakdown(
    val movementMinutes: Int,
    val trackedSpanMinutes: Int
)

/**
 * Pure Kotlin analytics engine for Khodiyar Round 24x7 Smart Staff GPS Tracking.
 * Applies strict drift filtering, never fabricates points, and never treats missing GPS
 * intervals as proof of staff absence.
 */
enum class GpsAccuracyTier {
    EXCELLENT, // <= 15m
    GOOD,      // 16m - 35m
    POOR       // > 35m or missing
}

object StaffGpsAnalyticsEngine {
    const val EXCELLENT_ACCURACY_METERS = 15f
    const val MAX_ACCURACY_METERS = 35f
    const val STATIONARY_SPEED_MPS = 0.5f
    const val MAX_SPEED_KMH = 120f
    const val STOPPAGE_MIN_MINUTES = 20
    const val STOPPAGE_RADIUS_METERS = 30.0
    const val MISSING_GAP_MINUTES = 10
    const val ACTIVE_ONLINE_THRESHOLD_MS = 10 * 60_000L
    const val STALE_THRESHOLD_MS = 60 * 60_000L

    private val IST_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    // Sober, high-contrast route colors distinct against satellite hybrid imagery
    private val ROUTE_PALETTE = listOf(
        "#B48A2D", // Sober Gold (Forester)
        "#1E8E6E", // Deep Emerald
        "#3B82C4", // Calm Cobalt
        "#D97736", // Warm Amber
        "#8B6BAE", // Muted Plum
        "#C85A53", // Sober Terracotta
        "#2C9E9A", // Teal
        "#7E9F35", // Olive Green
        "#5D7399", // Steel Slate
        "#C49B3E", // Brass
        "#6D8B74", // Sage
        "#A36D7E"  // Dusty Rose
    )

    fun pickRouteColorHex(staffId: String): String {
        if (staffId.isBlank()) return ROUTE_PALETTE.first()
        val idx = (staffId.hashCode() and 0x7fffffff) % ROUTE_PALETTE.size
        return ROUTE_PALETTE[idx]
    }

    /**
     * Rejects noisy fixes: accuracy > 35m (lowAccuracy) or speed > 120 km/h.
     */
    fun isDriftPoint(accuracyMeters: Float, speedMetersPerSecond: Float): Boolean {
        if (isLowAccuracy(accuracyMeters)) {
            return true
        }
        val speedKmh = if (speedMetersPerSecond.isFinite() && speedMetersPerSecond >= 0f) {
            speedMetersPerSecond * 3.6f
        } else {
            0f
        }
        return speedKmh > MAX_SPEED_KMH
    }

    fun isLowAccuracy(accuracyMeters: Float): Boolean =
        !accuracyMeters.isFinite() || accuracyMeters <= 0f || accuracyMeters > MAX_ACCURACY_METERS

    fun accuracyTier(accuracyMeters: Float): GpsAccuracyTier = when {
        !accuracyMeters.isFinite() || accuracyMeters <= 0f -> GpsAccuracyTier.POOR
        accuracyMeters <= EXCELLENT_ACCURACY_METERS -> GpsAccuracyTier.EXCELLENT
        accuracyMeters <= MAX_ACCURACY_METERS -> GpsAccuracyTier.GOOD
        else -> GpsAccuracyTier.POOR
    }

    fun accuracyTierBadgeText(accuracyMeters: Float): String {
        if (!accuracyMeters.isFinite() || accuracyMeters <= 0f) return "નબળી • —"
        val rounded = accuracyMeters.toInt()
        return when (accuracyTier(accuracyMeters)) {
            GpsAccuracyTier.EXCELLENT -> "ઉત્તમ • ±${rounded}m"
            GpsAccuracyTier.GOOD -> "સારી • ±${rounded}m"
            GpsAccuracyTier.POOR -> "નબળી • ±${rounded}m — ખુલ્લા આકાશમાં જાઓ"
        }
    }

    fun resolveSignalSource(provider: String?, accuracyMeters: Float): String {
        val clean = provider?.trim().orEmpty()
        return when {
            clean.equals("gps", ignoreCase = true) -> "GPS સેટેલાઇટ"
            clean.equals("network", ignoreCase = true) -> "મોબાઈલ નેટવર્ક (ઓછી ચોકસાઈ)"
            accuracyMeters.isFinite() && accuracyMeters in 0.1f..MAX_ACCURACY_METERS -> "GPS સેટેલાઇટ"
            else -> "મોબાઈલ નેટવર્ક (ઓછી ચોકસાઈ)"
        }
    }

    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    fun calculateDistanceKm(points: List<StaffGpsLocationEntity>): Double {
        val valid = points.filter { !it.isDriftFiltered && !isDriftPoint(it.accuracy, it.speed) }
            .sortedBy { it.timestamp }
        if (valid.size < 2) return 0.0
        var totalMeters = 0.0
        for (i in 1 until valid.size) {
            val prev = valid[i - 1]
            val curr = valid[i]
            val dist = haversineMeters(prev.latitude, prev.longitude, curr.latitude, curr.longitude)
            val dtSec = ((curr.timestamp - prev.timestamp) / 1000.0).coerceAtLeast(1.0)
            val impliedKmh = (dist / dtSec) * 3.6
            // Stationary drift prevention (Kalman-like smoothing):
            // Ignore jumps smaller than average accuracy when moving slower than 0.5 m/s
            val avgAccuracy = ((prev.accuracy + curr.accuracy) / 2.0).coerceAtLeast(5.0)
            val isStationaryJump = dist < avgAccuracy && curr.speed < STATIONARY_SPEED_MPS
            if (dist >= 5.0 && !isStationaryJump && impliedKmh <= MAX_SPEED_KMH) {
                totalMeters += dist
            }
        }
        return totalMeters / 1000.0
    }

    /**
     * Clearly distinguishes actual movement duration from total tracked span.
     */
    fun calculateDurationBreakdown(points: List<StaffGpsLocationEntity>): GpsDurationBreakdown {
        val sorted = points.sortedBy { it.timestamp }
        if (sorted.size < 2) return GpsDurationBreakdown(0, 0)
        val spanMinutes = ((sorted.last().timestamp - sorted.first().timestamp) / 60_000L).toInt().coerceAtLeast(0)
        var moveMs = 0L
        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val curr = sorted[i]
            if (prev.isDriftFiltered || curr.isDriftFiltered) continue
            val dtMs = curr.timestamp - prev.timestamp
            if (dtMs in 1..(MISSING_GAP_MINUTES * 60_000L)) {
                val dist = haversineMeters(prev.latitude, prev.longitude, curr.latitude, curr.longitude)
                if (dist >= 12.0 || curr.speed >= 0.4f) {
                    moveMs += dtMs
                }
            }
        }
        return GpsDurationBreakdown(
            movementMinutes = (moveMs / 60_000L).toInt().coerceAtLeast(0),
            trackedSpanMinutes = spanMinutes
        )
    }

    /**
     * Detects continuous stationary stops (>20 min within 30m radius).
     */
    fun detectStoppages(
        points: List<StaffGpsLocationEntity>,
        minDurationMinutes: Int = STOPPAGE_MIN_MINUTES,
        radiusMeters: Double = STOPPAGE_RADIUS_METERS
    ): List<GpsStoppageEvent> {
        val valid = points.filter { !it.isDriftFiltered }.sortedBy { it.timestamp }
        if (valid.size < 2) return emptyList()
        val results = mutableListOf<GpsStoppageEvent>()
        var anchorIdx = 0
        while (anchorIdx < valid.size) {
            val anchor = valid[anchorIdx]
            var endIdx = anchorIdx
            var sumLat = anchor.latitude
            var sumLng = anchor.longitude
            var count = 1
            for (j in anchorIdx + 1 until valid.size) {
                val cand = valid[j]
                val d = haversineMeters(anchor.latitude, anchor.longitude, cand.latitude, cand.longitude)
                if (d <= radiusMeters) {
                    endIdx = j
                    sumLat += cand.latitude
                    sumLng += cand.longitude
                    count++
                } else {
                    break
                }
            }
            val durationMin = ((valid[endIdx].timestamp - anchor.timestamp) / 60_000L).toInt()
            if (durationMin >= minDurationMinutes && count >= 2) {
                results.add(
                    GpsStoppageEvent(
                        staffId = anchor.staffId,
                        staffName = anchor.staffName,
                        lat = sumLat / count,
                        lng = sumLng / count,
                        startMillis = anchor.timestamp,
                        endMillis = valid[endIdx].timestamp,
                        durationMinutes = durationMin,
                        pointCount = count
                    )
                )
            }
            anchorIdx = if (endIdx > anchorIdx) endIdx + 1 else anchorIdx + 1
        }
        return results
    }

    /**
     * Checks valid GPS points against existing Beat boundaries using GeoFenceAndBoundaryEngine.
     * Collapses consecutive alerts within 10 minutes per staff to avoid clutter.
     */
    fun detectOutOfBeatAlerts(
        points: List<StaffGpsLocationEntity>,
        boundaries: List<BeatBoundaryEntity>
    ): List<GpsOutOfBeatEvent> {
        if (boundaries.isEmpty()) return emptyList()
        val alerts = mutableListOf<GpsOutOfBeatEvent>()
        val lastAlertByStaff = mutableMapOf<String, Long>()
        points.filter { !it.isDriftFiltered }.sortedBy { it.timestamp }.forEach { pt ->
            val eval = GeoFenceAndBoundaryEngine.evaluatePointAgainstBoundaries(
                lat = pt.latitude,
                lng = pt.longitude,
                boundaries = boundaries
            )
            if (eval.status == GeoFenceZoneStatus.REVENUE_OUTSIDE) {
                val lastTs = lastAlertByStaff[pt.staffId] ?: 0L
                if (pt.timestamp - lastTs >= 10 * 60_000L) {
                    lastAlertByStaff[pt.staffId] = pt.timestamp
                    alerts.add(
                        GpsOutOfBeatEvent(
                            staffId = pt.staffId,
                            staffName = pt.staffName,
                            lat = pt.latitude,
                            lng = pt.longitude,
                            timestamp = pt.timestamp,
                            nearestBeatName = eval.nearestBeatName,
                            distanceMeters = eval.distanceMeters,
                            zoneStatus = eval.status
                        )
                    )
                }
            }
        }
        return alerts
    }

    /**
     * Identifies recording gaps >10 minutes. Informational only — never proves absence.
     */
    fun detectMissingIntervals(
        points: List<StaffGpsLocationEntity>,
        gapThresholdMinutes: Int = MISSING_GAP_MINUTES
    ): List<GpsMissingInterval> {
        val sorted = points.sortedBy { it.timestamp }
        if (sorted.size < 2) return emptyList()
        val thresholdMs = gapThresholdMinutes * 60_000L
        val gaps = mutableListOf<GpsMissingInterval>()
        for (i in 1 until sorted.size) {
            val dt = sorted[i].timestamp - sorted[i - 1].timestamp
            if (dt > thresholdMs) {
                gaps.add(
                    GpsMissingInterval(
                        startMillis = sorted[i - 1].timestamp,
                        endMillis = sorted[i].timestamp,
                        gapMinutes = (dt / 60_000L).toInt()
                    )
                )
            }
        }
        return gaps
    }

    fun buildReportEntity(
        id: String,
        ownerUid: String,
        reportDate: String,
        scope: String,
        staffId: String,
        staffName: String,
        designation: String,
        beatId: String,
        startMillis: Long,
        endMillis: Long,
        points: List<StaffGpsLocationEntity>,
        boundaries: List<BeatBoundaryEntity>,
        generatedBy: String
    ): GpsDailyReportEntity {
        val sorted = points.sortedBy { it.timestamp }
        val valid = sorted.filter { !it.isDriftFiltered }
        val first = sorted.firstOrNull()
        val last = sorted.lastOrNull()
        val distanceKm = if (scope == "TEAM") {
            sorted.groupBy { it.staffId }.values.sumOf { calculateDistanceKm(it) }
        } else {
            calculateDistanceKm(sorted)
        }
        val duration = if (scope == "TEAM") {
            val groups = sorted.groupBy { it.staffId }.values
            GpsDurationBreakdown(
                movementMinutes = groups.sumOf { calculateDurationBreakdown(it).movementMinutes },
                trackedSpanMinutes = groups.maxOfOrNull { calculateDurationBreakdown(it).trackedSpanMinutes } ?: 0
            )
        } else {
            calculateDurationBreakdown(sorted)
        }
        val stoppages = if (scope == "TEAM") {
            sorted.groupBy { it.staffId }.values.sumOf { detectStoppages(it).size }
        } else {
            detectStoppages(sorted).size
        }
        val outOfBeat = detectOutOfBeatAlerts(sorted, boundaries).size
        val missingGaps = if (scope == "TEAM") {
            sorted.groupBy { it.staffId }.values.sumOf { detectMissingIntervals(it).size }
        } else {
            detectMissingIntervals(sorted).size
        }
        val avgAccuracy = if (valid.isEmpty()) 0f else valid.map { it.accuracy }.average().toFloat()
        val offlineCount = sorted.count { it.networkStatus.equals("OFFLINE", ignoreCase = true) || it.syncStatus != "SYNCED" }
        val lastSyncAt = sorted.filter { it.syncStatus == "SYNCED" }.maxOfOrNull { it.timestamp } ?: 0L

        return GpsDailyReportEntity(
            id = id,
            ownerUid = ownerUid,
            reportDate = reportDate,
            scope = scope,
            staffId = staffId,
            staffName = staffName,
            designation = designation,
            beatId = beatId,
            startTimeMillis = startMillis,
            endTimeMillis = endMillis,
            totalRecords = sorted.size,
            validRecords = valid.size,
            totalDistanceKm = distanceKm,
            movementDurationMinutes = duration.movementMinutes,
            trackedSpanMinutes = duration.trackedSpanMinutes,
            firstLat = first?.latitude ?: 0.0,
            firstLng = first?.longitude ?: 0.0,
            lastLat = last?.latitude ?: 0.0,
            lastLng = last?.longitude ?: 0.0,
            lastSyncAt = lastSyncAt,
            missingIntervalsCount = missingGaps,
            avgAccuracyMeters = avgAccuracy,
            offlineRecordsCount = offlineCount,
            stoppageCount = stoppages,
            outOfBeatCount = outOfBeat,
            generatedBy = generatedBy,
            createdAtMillis = System.currentTimeMillis(),
            syncStatus = "PENDING"
        )
    }

    fun formatDecimal(lat: Double, lng: Double): String {
        if (lat == 0.0 && lng == 0.0) return "—"
        return String.format(Locale.US, "%.6f, %.6f", lat, lng)
    }

    fun formatDms(lat: Double, lng: Double): String {
        if (lat == 0.0 && lng == 0.0) return "—"
        return "${toDmsPart(lat, 'N', 'S')} ${toDmsPart(lng, 'E', 'W')}"
    }

    private fun toDmsPart(value: Double, pos: Char, neg: Char): String {
        val dir = if (value >= 0) pos else neg
        val absVal = abs(value)
        val deg = floor(absVal).toInt()
        val minFull = (absVal - deg) * 60.0
        val min = floor(minFull).toInt()
        val sec = (minFull - min) * 60.0
        return String.format(Locale.US, "%d°%02d'%04.1f\"%c", deg, min, sec, dir)
    }

    fun formatIstDate(epochMillis: Long): String {
        if (epochMillis <= 0L) return "—"
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = IST_ZONE }.format(Date(epochMillis))
    }

    fun formatIstDisplayDate(epochMillis: Long): String {
        if (epochMillis <= 0L) return "—"
        return SimpleDateFormat("dd/MM/yyyy", Locale.US).apply { timeZone = IST_ZONE }.format(Date(epochMillis))
    }

    fun formatIstTime(epochMillis: Long): String {
        if (epochMillis <= 0L) return "—"
        return SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = IST_ZONE }.format(Date(epochMillis))
    }

    fun formatIstDateTime(epochMillis: Long): String {
        if (epochMillis <= 0L) return "—"
        return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).apply { timeZone = IST_ZONE }.format(Date(epochMillis))
    }

    fun formatDuration(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return if (h > 0) "${h} ક. ${m} મિ." else "${m} મિ."
    }

    /**
     * Removes any raw markdown asterisks so UI, PDF, and WhatsApp exports remain strictly clean.
     */
    fun stripMarkdownStars(text: String): String =
        text.replace("**", "").replace("*", "").trim()
}
