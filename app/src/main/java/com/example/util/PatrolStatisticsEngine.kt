package com.example.util

import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min

enum class PatrolChartMode(val labelEn: String, val labelGu: String) {
    DISTANCE("DISTANCE", "અંતર"),
    DURATION_S("DURATION (S)", "સમય (કુલ)"),
    DURATION_O("DURATION (O)", "સમય (ચાલવાનો)")
}

data class PatrolChartSample(
    val distanceKm: Double,
    val elapsedSec: Double,
    val movingSec: Double,
    val speedKmh: Double,
    val altitudeMeters: Double
)

data class PatrolStatistics(
    val trackLengthKm: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    val avgSpeedKmh: Double = 0.0,
    val avgMovingSpeedKmh: Double = 0.0,
    val recordDurationSeconds: Long = 0L,
    val movementDurationSeconds: Long = 0L,
    val pointCount: Int = 0,
    val altitudeDiffMeters: Double = 0.0,
    val maxAltitudeMeters: Double = 0.0,
    val minAltitudeMeters: Double = 0.0,
    val verticalAscentMeters: Double = 0.0,
    val verticalDistanceMeters: Double = 0.0,
    val verticalSpeedMps: Double = 0.0,
    val maxSlopeDeg: Double = 0.0,
    val minSlopeDeg: Double = 0.0,
    val avgSlopeDeg: Double = 0.0,
    val hasValidAltitude: Boolean = false,
    val samples: List<PatrolChartSample> = emptyList(),
    val elevationSamples: List<PatrolChartSample> = emptyList(),
    val markerCount: Int = 0,
    val visitedMarkersPercent: Int = 0
)

object PatrolStatisticsEngine {
    private const val MOVING_SPEED_THRESHOLD_KMH = 0.5
    private const val MIN_SLOPE_DISTANCE_METERS = 5.0
    private const val MAX_CHART_SAMPLES = 120

    private fun isValidAltitude(alt: Double): Boolean = alt.isFinite() && alt > 0.0

    private fun downsampleSamples(input: List<PatrolChartSample>): List<PatrolChartSample> {
        if (input.size <= MAX_CHART_SAMPLES) return input
        val step = input.size.toDouble() / (MAX_CHART_SAMPLES - 1)
        return List(MAX_CHART_SAMPLES) { idx ->
            val srcIdx = if (idx == MAX_CHART_SAMPLES - 1) input.lastIndex
            else (idx * step).toInt().coerceIn(0, input.lastIndex)
            input[srcIdx]
        }
    }

    private fun smoothElevationSeries(raw: List<PatrolChartSample>): List<PatrolChartSample> {
        if (raw.size < 3) return raw
        return raw.mapIndexed { idx, sample ->
            val prev = raw[(idx - 1).coerceAtLeast(0)].altitudeMeters
            val cur = sample.altitudeMeters
            val next = raw[(idx + 1).coerceAtMost(raw.lastIndex)].altitudeMeters
            val smoothed = (prev + 2.0 * cur + next) / 4.0
            sample.copy(altitudeMeters = smoothed)
        }
    }

    fun computeFromRecord(
        record: SmartPatrolRecord,
        overrideDurationSeconds: Long? = null,
        visitedMarkerIndices: Set<Int> = emptySet()
    ): PatrolStatistics {
        val markerCount = record.observations.size + record.stayPoints.size
        val visitedPct = if (markerCount == 0) 0 else {
            val baseVisited = if (visitedMarkerIndices.isNotEmpty()) {
                visitedMarkerIndices.size.coerceAtMost(markerCount)
            } else {
                // Observations recorded during the patrol are visited by default
                record.observations.size.coerceAtMost(markerCount)
            }
            ((baseVisited.toDouble() / markerCount.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        }
        return computeFromPoints(
            points = record.trackPoints,
            fallbackDistanceKm = record.totalDistanceKm,
            fallbackDurationSeconds = overrideDurationSeconds ?: (record.totalDurationMinutes * 60L),
            markerCount = markerCount,
            visitedMarkersPercent = visitedPct
        )
    }

    fun computeFromPoints(
        points: List<SmartTrackPoint>,
        fallbackDistanceKm: Double = 0.0,
        fallbackDurationSeconds: Long = 0L,
        markerCount: Int = 0,
        visitedMarkersPercent: Int = 0
    ): PatrolStatistics {
        if (points.isEmpty()) {
            // Single Source of Truth: never allow trackLength > 0 when points.size == 0
            return PatrolStatistics(
                trackLengthKm = 0.0,
                recordDurationSeconds = fallbackDurationSeconds.coerceAtLeast(0L),
                pointCount = 0,
                hasValidAltitude = false,
                markerCount = markerCount,
                visitedMarkersPercent = visitedMarkersPercent
            )
        }

        var cumDistMeters = 0.0
        var movingSecAccum = 0.0
        var movingDistMeters = 0.0

        val rawFirstSpeed = points.first().speedKmh.toDouble().coerceAtLeast(0.0)
        val firstSpeed = if (rawFirstSpeed < MOVING_SPEED_THRESHOLD_KMH) 0.0 else rawFirstSpeed
        var maxSpeed = firstSpeed

        val firstAltValid = isValidAltitude(points.first().altitude)
        var hasValidAlt = firstAltValid
        var minAlt = if (firstAltValid) points.first().altitude else Double.POSITIVE_INFINITY
        var maxAlt = if (firstAltValid) points.first().altitude else Double.NEGATIVE_INFINITY
        var lastValidAlt = if (firstAltValid) points.first().altitude else 0.0
        var ascentMeters = 0.0
        var totalVertMeters = 0.0

        // Slope anchor: tracks last valid altitude point and accumulates horizontal distance until >= 5m
        var hasSlopeAnchor = firstAltValid
        var anchorAlt = if (firstAltValid) points.first().altitude else 0.0
        var anchorDistMeters = 0.0
        var lastValidSlopeDeg: Double? = null
        var maxSlope = 0.0
        var minSlope = 0.0
        var slopeSum = 0.0
        var slopeCount = 0

        val rawSamples = mutableListOf<PatrolChartSample>()
        val rawElevationSamples = mutableListOf<PatrolChartSample>()

        val firstSample = PatrolChartSample(
            distanceKm = 0.0,
            elapsedSec = 0.0,
            movingSec = 0.0,
            speedKmh = firstSpeed,
            altitudeMeters = if (firstAltValid) points.first().altitude else 0.0
        )
        rawSamples.add(firstSample)
        if (firstAltValid) {
            rawElevationSamples.add(firstSample)
        }

        val startTs = points.first().timestamp
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val cur = points[i]
            val segMeters = SmartPatrolEngine.haversineMeters(prev.lat, prev.lng, cur.lat, cur.lng)
            val dtSec = ((cur.timestamp - prev.timestamp) / 1000.0).coerceAtLeast(0.0)
            cumDistMeters += segMeters

            val rawSpeedKmh = when {
                cur.speedKmh > 0.1f -> cur.speedKmh.toDouble()
                dtSec >= 0.5 -> (segMeters / dtSec) * 3.6
                else -> 0.0
            }.coerceIn(0.0, 90.0)

            val isMoving = rawSpeedKmh >= MOVING_SPEED_THRESHOLD_KMH
            val effectiveSpeedKmh = if (isMoving) rawSpeedKmh else 0.0

            if (effectiveSpeedKmh > maxSpeed) maxSpeed = effectiveSpeedKmh

            if (isMoving && dtSec > 0.0 && dtSec <= 300.0) {
                movingSecAccum += dtSec
                movingDistMeters += segMeters
            }

            val elapsedSec = if (startTs > 0L && cur.timestamp >= startTs) {
                (cur.timestamp - startTs) / 1000.0
            } else {
                i.toDouble()
            }

            val curAltValid = isValidAltitude(cur.altitude)
            if (curAltValid) {
                val curAlt = cur.altitude
                if (!hasValidAlt) {
                    hasValidAlt = true
                    minAlt = curAlt
                    maxAlt = curAlt
                    lastValidAlt = curAlt
                    hasSlopeAnchor = true
                    anchorAlt = curAlt
                    anchorDistMeters = 0.0
                } else {
                    minAlt = min(minAlt, curAlt)
                    maxAlt = max(maxAlt, curAlt)

                    val dAltFromPrevValid = curAlt - lastValidAlt
                    if (abs(dAltFromPrevValid) >= 0.4) {
                        totalVertMeters += abs(dAltFromPrevValid)
                        if (dAltFromPrevValid > 0.0) ascentMeters += dAltFromPrevValid
                        lastValidAlt = curAlt
                    }

                    // Slope calculation: accumulate distance and only compute when Δdistance >= 5m
                    anchorDistMeters += segMeters
                    if (hasSlopeAnchor && anchorDistMeters >= MIN_SLOPE_DISTANCE_METERS) {
                        val dAltAnchor = curAlt - anchorAlt
                        val slopeDeg = Math.toDegrees(atan2(dAltAnchor, anchorDistMeters)).coerceIn(-60.0, 60.0)
                        lastValidSlopeDeg = slopeDeg
                        if (slopeCount == 0) {
                            maxSlope = slopeDeg
                            minSlope = slopeDeg
                        } else {
                            maxSlope = max(maxSlope, slopeDeg)
                            minSlope = min(minSlope, slopeDeg)
                        }
                        slopeSum += slopeDeg
                        slopeCount++
                        anchorAlt = curAlt
                        anchorDistMeters = 0.0
                    } else if (lastValidSlopeDeg != null) {
                        // Hold previous valid slope when delta < 5m (do not drop to 0.0°)
                        val held = lastValidSlopeDeg!!
                        if (slopeCount == 0) {
                            maxSlope = held
                            minSlope = held
                        }
                    }
                }

                rawElevationSamples.add(
                    PatrolChartSample(
                        distanceKm = cumDistMeters / 1000.0,
                        elapsedSec = elapsedSec,
                        movingSec = movingSecAccum,
                        speedKmh = effectiveSpeedKmh,
                        altitudeMeters = curAlt
                    )
                )
            } else if (hasSlopeAnchor) {
                // Keep accumulating horizontal distance even if a single GPS reading missed altitude
                anchorDistMeters += segMeters
            }

            rawSamples.add(
                PatrolChartSample(
                    distanceKm = cumDistMeters / 1000.0,
                    elapsedSec = elapsedSec,
                    movingSec = movingSecAccum,
                    speedKmh = effectiveSpeedKmh,
                    altitudeMeters = if (curAltValid) cur.altitude else (if (hasValidAlt) lastValidAlt else 0.0)
                )
            )
        }

        // Strictly calculate track length from saved points (Haversine sum)
        val trackKm = cumDistMeters / 1000.0
        val pointsDurationSec = if (points.size >= 2 && points.last().timestamp > points.first().timestamp) {
            ((points.last().timestamp - points.first().timestamp) / 1000L).coerceAtLeast(0L)
        } else 0L
        val recordDurSec = max(pointsDurationSec, fallbackDurationSeconds.coerceAtLeast(0L))
        val movingDurSec = movingSecAccum.toLong().coerceIn(0L, max(recordDurSec, movingSecAccum.toLong()))

        val avgSpeed = if (recordDurSec >= 2L && trackKm > 0.0) {
            trackKm / (recordDurSec / 3600.0)
        } else 0.0
        val avgMovingSpeed = if (movingSecAccum >= 2.0 && movingDistMeters > 0.0) {
            (movingDistMeters / 1000.0) / (movingSecAccum / 3600.0)
        } else 0.0

        val safeMinAlt = if (hasValidAlt && minAlt.isFinite()) minAlt else 0.0
        val safeMaxAlt = if (hasValidAlt && maxAlt.isFinite()) maxAlt else 0.0
        val altDiff = if (hasValidAlt) (safeMaxAlt - safeMinAlt).coerceAtLeast(0.0) else 0.0
        val vertSpeed = if (recordDurSec > 0L && totalVertMeters > 0.0) {
            totalVertMeters / recordDurSec.toDouble()
        } else 0.0

        val avgSlope = if (slopeCount > 0) slopeSum / slopeCount else 0.0
        val downsampledSpeed = downsampleSamples(rawSamples)
        val smoothedElev = smoothElevationSeries(downsampleSamples(rawElevationSamples))

        return PatrolStatistics(
            trackLengthKm = trackKm,
            maxSpeedKmh = maxSpeed,
            avgSpeedKmh = avgSpeed,
            avgMovingSpeedKmh = avgMovingSpeed,
            recordDurationSeconds = recordDurSec,
            movementDurationSeconds = movingDurSec,
            pointCount = points.size,
            altitudeDiffMeters = altDiff,
            maxAltitudeMeters = safeMaxAlt,
            minAltitudeMeters = safeMinAlt,
            verticalAscentMeters = ascentMeters,
            verticalDistanceMeters = totalVertMeters,
            verticalSpeedMps = vertSpeed,
            maxSlopeDeg = maxSlope,
            minSlopeDeg = minSlope,
            avgSlopeDeg = avgSlope,
            hasValidAltitude = hasValidAlt,
            samples = downsampledSpeed,
            elevationSamples = smoothedElev,
            markerCount = markerCount,
            visitedMarkersPercent = visitedMarkersPercent
        )
    }

    fun metersToFeet(m: Double): Double = m * 3.28084

    fun formatDecimal(v: Double, digits: Int = 2): String =
        String.format(Locale.US, "%.${digits}f", v)
}
