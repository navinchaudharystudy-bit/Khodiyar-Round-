package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.DailyDiaryEntity
import com.example.data.local.PatrolSessionEntity
import com.example.data.local.SyncStatus
import com.example.data.model.DiaryWorkflowStatus
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class SmartTrackPoint(
    val lat: Double,
    val lng: Double,
    val timestamp: Long,
    val accuracy: Float = 0f,
    val altitude: Double = 0.0,
    val speedKmh: Float = 0f,
    val bearing: Float = 0f
)

data class PatrolSegment(
    val kmlName: String,
    val entryTime: String,
    val exitTime: String,
    val entryTimestampMs: Long = 0L,
    val exitTimestampMs: Long = 0L,
    val durationMinutes: Int = 0,
    val distanceKm: Double = 0.0,
    val gridIdsCovered: List<String> = emptyList()
)

data class PatrolStayPoint(
    val lat: Double,
    val lng: Double,
    val startTime: String,
    val endTime: String,
    val startTimestampMs: Long = 0L,
    val durationMinutes: Int = 0,
    val note: String = "સ્થળ રોકાણ (Stay Point)"
)

data class PatrolObservation(
    val lat: Double,
    val lng: Double,
    val timestamp: String,
    val category: String,
    val note: String,
    val photoBase64: String = "",
    val photoPath: String = ""
)

data class BoundaryAlertEvent(
    val timestamp: String,
    val kmlName: String,
    val status: String,
    val distanceMeters: Double,
    val message: String
)

data class SmartPatrolRecord(
    val patrolId: String,
    val date: String, // DD/MM/YYYY
    val staffName: String,
    val role: String,
    val beatName: String,
    val segments: List<PatrolSegment> = emptyList(),
    val stayPoints: List<PatrolStayPoint> = emptyList(),
    val observations: List<PatrolObservation> = emptyList(),
    val trackPoints: List<SmartTrackPoint> = emptyList(),
    val totalDistanceKm: Double = 0.0,
    val totalDurationMinutes: Int = 0,
    val coveragePercent: Double = 0.0,
    val coveredGridIds: List<String> = emptyList(),
    val unpatrolledGridIds: List<String> = emptyList(),
    val boundaryAlerts: List<BoundaryAlertEvent> = emptyList(),
    val integrityFlag: Boolean = false,
    val integrityReason: String = "",
    val syncStatus: String = "pending" // "pending" | "synced"
)

data class ActivePatrolRecoveryState(
    val patrolId: String,
    val ownerUid: String,
    val beat: String,
    val staffName: String,
    val role: String,
    val dateIso: String,
    val startTime: String,
    val startedAtMillis: Long,
    val pausedTotalMillis: Long,
    val pauseStartedAtMillis: Long,
    val isPaused: Boolean,
    val lowPowerMode: Boolean,
    val distanceMeters: Double,
    val points: List<SmartTrackPoint>,
    val segments: List<PatrolSegment>,
    val stayPoints: List<PatrolStayPoint>,
    val observations: List<PatrolObservation>,
    val boundaryAlerts: List<BoundaryAlertEvent>,
    val coveredGridIds: List<String>,
    val integrityFlag: Boolean,
    val integrityReason: String,
    val currentKmlName: String,
    val currentZoneStatus: GeoFenceZoneStatus,
    val stayAnchorLat: Double,
    val stayAnchorLng: Double,
    val stayAnchorStartMs: Long
)

object SmartPatrolEngine {
    const val MAX_ACCEPTABLE_ACCURACY_METERS = 150f
    const val MAX_WALKING_SPEED_KMH = 60.0
    const val MIN_SAMPLE_DISTANCE_METERS = 2.5
    const val MIN_SAMPLE_INTERVAL_MS = 1_000L
    const val STAY_POINT_RADIUS_METERS = 30.0
    const val STAY_POINT_MIN_DURATION_MS = 5 * 60_000L // 5 minutes
    private const val RECOVERY_FILE_NAME = "active_patrol_recovery.json"
    private const val DIARY_TAG_PREFIX = "[PATROL_ID:"

    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lng2 - lng1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val h = sin(dLat / 2).pow(2) + cos(rLat1) * cos(rLat2) * sin(dLon / 2).pow(2)
        return 2.0 * r * asin(min(1.0, sqrt(h)))
    }

    fun formatTimeHHmm(millis: Long): String =
        SimpleDateFormat("HH:mm", Locale.US).format(Date(millis))

    fun formatDurationGujarati(totalMinutes: Int): String {
        val mins = totalMinutes.coerceAtLeast(0)
        val h = mins / 60
        val m = mins % 60
        return when {
            h > 0 && m > 0 -> "$h કલાક $m મિનિટ"
            h > 0 -> "$h કલાક"
            else -> "$m મિનિટ"
        }
    }

    fun formatTimerHHmmss(elapsedSeconds: Long): String {
        val s = elapsedSeconds.coerceAtLeast(0L)
        val h = s / 3600L
        val m = (s % 3600L) / 60L
        val sec = s % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, sec)
    }

    fun formatDms(lat: Double, lng: Double): String {
        if (lat == 0.0 && lng == 0.0) return "—"
        fun toDms(value: Double, pos: Char, neg: Char): String {
            val hemi = if (value >= 0) pos else neg
            val absVal = kotlin.math.abs(value)
            val deg = absVal.toInt()
            val minFull = (absVal - deg) * 60.0
            val min = minFull.toInt()
            val sec = (minFull - min) * 60.0
            return String.format(Locale.US, "%d°%02d'%04.1f\"%c", deg, min, sec, hemi)
        }
        return "${toDms(lat, 'N', 'S')}  ${toDms(lng, 'E', 'W')}"
    }

    fun shouldAcceptSample(
        previous: SmartTrackPoint?,
        candidate: SmartTrackPoint,
        lowPowerMode: Boolean
    ): Boolean {
        // Always accept the first valid point so recording never gets stuck at Points: 0
        if (previous == null) return candidate.lat != 0.0 && candidate.lng != 0.0
        if (candidate.lat == 0.0 && candidate.lng == 0.0) return false
        if (candidate.accuracy > 0f && candidate.accuracy > MAX_ACCEPTABLE_ACCURACY_METERS) return false
        val dist = haversineMeters(previous.lat, previous.lng, candidate.lat, candidate.lng)
        val elapsed = (candidate.timestamp - previous.timestamp).coerceAtLeast(0L)
        // Discard wild impossible GPS jumps (> 500m in < 3s or > 180 km/h)
        if (dist > 500.0 && elapsed < 3_000L) return false
        if (elapsed >= 1_000L && (dist / (elapsed / 1000.0)) * 3.6 > 180.0 && dist > 120.0) return false
        val minDist = if (lowPowerMode) 20.0 else MIN_SAMPLE_DISTANCE_METERS
        val minInterval = if (lowPowerMode) 15_000L else 2_500L
        return dist >= minDist || elapsed >= minInterval
    }

    /**
     * Checks integrity for Mock/Fake GPS or abnormal speed > 60 km/h on foot patrol.
     */
    fun checkIntegrityAnomaly(
        previous: SmartTrackPoint?,
        candidate: SmartTrackPoint,
        isMock: Boolean
    ): String? {
        if (isMock) return "Fake/Mock GPS લોકેશન મળ્યું"
        if (previous != null) {
            val elapsedHours = ((candidate.timestamp - previous.timestamp).coerceAtLeast(1000L)) / 3_600_000.0
            val distKm = haversineMeters(previous.lat, previous.lng, candidate.lat, candidate.lng) / 1000.0
            val calcSpeed = distKm / elapsedHours
            if (calcSpeed > MAX_WALKING_SPEED_KMH && distKm > 0.1) {
                return "અસામાન્ય ઝડપ: ${calcSpeed.roundToInt()} km/h (> 60 km/h)"
            }
        }
        if (candidate.speedKmh > MAX_WALKING_SPEED_KMH) {
            return "અસામાન્ય GPS ઝડપ: ${candidate.speedKmh.roundToInt()} km/h"
        }
        return null
    }

    /** Finds which KML beat polygon contains the point using ray-casting. */
    fun findContainingKmlName(
        lat: Double,
        lng: Double,
        boundaries: List<BeatBoundaryEntity>
    ): String? {
        val pt = BoundaryPoint(lat, lng)
        for (entity in boundaries) {
            val polygons = GeoFenceMultiLayerExtensions.getAllPolygonsForBoundary(entity)
            if (polygons.any { GeoFenceAndBoundaryEngine.isPointInsidePolygon(pt, it) }) {
                return entity.beatName
            }
        }
        return null
    }

    /** Finds all grid cell IDs containing this point. */
    fun findContainingGridIds(
        lat: Double,
        lng: Double,
        gridCells: List<KmlGridCell>
    ): List<String> {
        val pt = BoundaryPoint(lat, lng)
        return gridCells.filter { GeoFenceAndBoundaryEngine.isPointInsidePolygon(pt, it.points) }
            .map { it.id }
    }

    fun computeGridCoverage(
        coveredIds: Collection<String>,
        allGridCells: List<KmlGridCell>
    ): Triple<Double, List<String>, List<String>> {
        if (allGridCells.isEmpty()) return Triple(0.0, coveredIds.distinct(), emptyList())
        val allIds = allGridCells.map { it.id }.distinct()
        val coveredSet = coveredIds.toSet()
        val covered = allIds.filter { it in coveredSet }
        val unpatrolled = allIds.filter { it !in coveredSet }
        val pct = if (allIds.isNotEmpty()) (covered.size.toDouble() / allIds.size.toDouble()) * 100.0 else 0.0
        return Triple(String.format(Locale.US, "%.1f", pct).toDoubleOrNull() ?: pct, covered, unpatrolled)
    }

    /**
     * Encodes the exact sanitized JSON schema requested by the user.
     * No undefined/null values: missing strings become "", missing numbers become 0.
     * Optionally downsamples trackPoints for Firestore 50,000-char limit while preserving metadata.
     */
    fun encodeSmartPatrolJson(record: SmartPatrolRecord, maxChars: Int = Int.MAX_VALUE): String {
        val basePts = record.trackPoints
        var step = 1
        while (true) {
            val sampledPts = if (step == 1 || basePts.size <= 2) {
                basePts
            } else {
                basePts.filterIndexed { idx, _ -> idx == 0 || idx == basePts.lastIndex || idx % step == 0 }
            }
            val json = buildSmartPatrolJsonObject(record.copy(trackPoints = sampledPts), includeBase64 = maxChars == Int.MAX_VALUE).toString()
            if (json.length <= maxChars || sampledPts.size <= 2) {
                return if (json.length <= maxChars) json else json.take(maxChars)
            }
            step *= 2
        }
    }

    private fun buildSmartPatrolJsonObject(record: SmartPatrolRecord, includeBase64: Boolean): JSONObject {
        return JSONObject().apply {
            put("schemaVersion", 2)
            put("patrolId", record.patrolId)
            put("date", record.date)
            put("staffName", record.staffName)
            put("role", record.role)
            put("beatName", record.beatName)
            put("totalDistanceKm", String.format(Locale.US, "%.3f", record.totalDistanceKm).toDoubleOrNull() ?: 0.0)
            put("totalDurationMinutes", record.totalDurationMinutes.coerceAtLeast(0))
            put("coveragePercent", String.format(Locale.US, "%.1f", record.coveragePercent).toDoubleOrNull() ?: 0.0)
            put("integrityFlag", record.integrityFlag)
            put("integrityReason", record.integrityReason)
            put("syncStatus", if (record.syncStatus.equals("SYNCED", true)) "synced" else "pending")

            put("coveredGridIds", JSONArray(record.coveredGridIds))
            put("unpatrolledGridIds", JSONArray(record.unpatrolledGridIds))

            val segArr = JSONArray()
            record.segments.forEach { s ->
                segArr.put(JSONObject().apply {
                    put("kmlName", s.kmlName)
                    put("entryTime", s.entryTime)
                    put("exitTime", s.exitTime)
                    put("entryTimestampMs", s.entryTimestampMs)
                    put("exitTimestampMs", s.exitTimestampMs)
                    put("durationMinutes", s.durationMinutes.coerceAtLeast(0))
                    put("distanceKm", String.format(Locale.US, "%.3f", s.distanceKm).toDoubleOrNull() ?: 0.0)
                    put("gridIdsCovered", JSONArray(s.gridIdsCovered))
                })
            }
            put("segments", segArr)

            val stayArr = JSONArray()
            record.stayPoints.forEach { st ->
                stayArr.put(JSONObject().apply {
                    put("lat", st.lat)
                    put("lng", st.lng)
                    put("startTime", st.startTime)
                    put("endTime", st.endTime)
                    put("startTimestampMs", st.startTimestampMs)
                    put("durationMinutes", st.durationMinutes.coerceAtLeast(0))
                    put("note", st.note)
                })
            }
            put("stayPoints", stayArr)

            val obsArr = JSONArray()
            record.observations.forEach { o ->
                obsArr.put(JSONObject().apply {
                    put("lat", o.lat)
                    put("lng", o.lng)
                    put("timestamp", o.timestamp)
                    put("category", o.category)
                    put("note", o.note)
                    put("photoBase64", if (includeBase64) o.photoBase64 else "")
                    put("photoPath", o.photoPath)
                })
            }
            put("observations", obsArr)

            val alertArr = JSONArray()
            record.boundaryAlerts.takeLast(40).forEach { a ->
                alertArr.put(JSONObject().apply {
                    put("timestamp", a.timestamp)
                    put("kmlName", a.kmlName)
                    put("status", a.status)
                    put("distanceMeters", a.distanceMeters.roundToInt())
                    put("message", a.message)
                })
            }
            put("boundaryAlerts", alertArr)

            val ptsArr = JSONArray()
            record.trackPoints.forEach { p ->
                ptsArr.put(JSONObject().apply {
                    put("lat", p.lat)
                    put("lng", p.lng)
                    put("timestamp", p.timestamp)
                    put("accuracy", p.accuracy.toDouble())
                    put("altitude", p.altitude)
                    put("speedKmh", p.speedKmh.toDouble())
                    put("bearing", p.bearing.toDouble())
                })
            }
            put("trackPoints", ptsArr)
        }
    }

    /**
     * Decodes a PatrolSessionEntity into a SmartPatrolRecord, seamlessly supporting both
     * the new v2 JSON envelope and legacy routePoints arrays.
     */
    fun decodePatrolEntity(entity: PatrolSessionEntity): SmartPatrolRecord {
        val raw = entity.smartDataJson.ifBlank { entity.routePoints }.trim()
        if (raw.startsWith("{")) {
            runCatching {
                val obj = JSONObject(raw)
                val segArr = obj.optJSONArray("segments") ?: JSONArray()
                val segments = buildList {
                    for (i in 0 until segArr.length()) {
                        val s = segArr.optJSONObject(i) ?: continue
                        val grids = s.optJSONArray("gridIdsCovered")
                        val gridList = if (grids != null) List(grids.length()) { grids.optString(it) }.filter { it.isNotBlank() } else emptyList()
                        add(
                            PatrolSegment(
                                kmlName = s.optString("kmlName", entity.beat),
                                entryTime = s.optString("entryTime", ""),
                                exitTime = s.optString("exitTime", ""),
                                entryTimestampMs = s.optLong("entryTimestampMs", 0L),
                                exitTimestampMs = s.optLong("exitTimestampMs", 0L),
                                durationMinutes = s.optInt("durationMinutes", 0),
                                distanceKm = s.optDouble("distanceKm", 0.0),
                                gridIdsCovered = gridList
                            )
                        )
                    }
                }
                val stayArr = obj.optJSONArray("stayPoints") ?: JSONArray()
                val stayPoints = buildList {
                    for (i in 0 until stayArr.length()) {
                        val st = stayArr.optJSONObject(i) ?: continue
                        add(
                            PatrolStayPoint(
                                lat = st.optDouble("lat", 0.0),
                                lng = st.optDouble("lng", 0.0),
                                startTime = st.optString("startTime", ""),
                                endTime = st.optString("endTime", ""),
                                startTimestampMs = st.optLong("startTimestampMs", 0L),
                                durationMinutes = st.optInt("durationMinutes", 0),
                                note = st.optString("note", "સ્થળ રોકાણ")
                            )
                        )
                    }
                }
                val obsArr = obj.optJSONArray("observations") ?: JSONArray()
                val observations = buildList {
                    for (i in 0 until obsArr.length()) {
                        val o = obsArr.optJSONObject(i) ?: continue
                        add(
                            PatrolObservation(
                                lat = o.optDouble("lat", 0.0),
                                lng = o.optDouble("lng", 0.0),
                                timestamp = o.optString("timestamp", ""),
                                category = o.optString("category", "અવલોકન"),
                                note = o.optString("note", ""),
                                photoBase64 = o.optString("photoBase64", ""),
                                photoPath = o.optString("photoPath", "")
                            )
                        )
                    }
                }
                val alertArr = obj.optJSONArray("boundaryAlerts") ?: JSONArray()
                val alerts = buildList {
                    for (i in 0 until alertArr.length()) {
                        val a = alertArr.optJSONObject(i) ?: continue
                        add(
                            BoundaryAlertEvent(
                                timestamp = a.optString("timestamp", ""),
                                kmlName = a.optString("kmlName", ""),
                                status = a.optString("status", ""),
                                distanceMeters = a.optDouble("distanceMeters", 0.0),
                                message = a.optString("message", "")
                            )
                        )
                    }
                }
                val ptsArr = obj.optJSONArray("trackPoints") ?: JSONArray()
                val points = buildList {
                    for (i in 0 until ptsArr.length()) {
                        val p = ptsArr.optJSONObject(i) ?: continue
                        add(
                            SmartTrackPoint(
                                lat = p.optDouble("lat", 0.0),
                                lng = p.optDouble("lng", 0.0),
                                timestamp = p.optLong("timestamp", p.optLong("ts", 0L)),
                                accuracy = p.optDouble("accuracy", 0.0).toFloat(),
                                altitude = p.optDouble("altitude", 0.0),
                                speedKmh = p.optDouble("speedKmh", 0.0).toFloat(),
                                bearing = p.optDouble("bearing", 0.0).toFloat()
                            )
                        )
                    }
                }
                val covArr = obj.optJSONArray("coveredGridIds")
                val unpArr = obj.optJSONArray("unpatrolledGridIds")
                return SmartPatrolRecord(
                    patrolId = obj.optString("patrolId", entity.id).ifBlank { entity.id },
                    date = obj.optString("date", DateTimeHelper.formatDisplayDate(entity.date)),
                    staffName = obj.optString("staffName", entity.employeeName),
                    role = obj.optString("role", entity.role),
                    beatName = obj.optString("beatName", entity.beat),
                    segments = segments,
                    stayPoints = stayPoints,
                    observations = observations,
                    trackPoints = points,
                    totalDistanceKm = obj.optDouble("totalDistanceKm", entity.distanceKm),
                    totalDurationMinutes = obj.optInt("totalDurationMinutes", entity.totalDurationMinutes),
                    coveragePercent = obj.optDouble("coveragePercent", entity.coveragePercent),
                    coveredGridIds = if (covArr != null) List(covArr.length()) { covArr.optString(it) }.filter { it.isNotBlank() } else emptyList(),
                    unpatrolledGridIds = if (unpArr != null) List(unpArr.length()) { unpArr.optString(it) }.filter { it.isNotBlank() } else emptyList(),
                    boundaryAlerts = alerts,
                    integrityFlag = obj.optBoolean("integrityFlag", entity.integrityFlag),
                    integrityReason = obj.optString("integrityReason", entity.integrityReason),
                    syncStatus = if (entity.syncStatus == SyncStatus.SYNCED) "synced" else "pending"
                )
            }
        }

        // Legacy JSONArray [{lat, lng, ts}] fallback
        val legacyPts = runCatching {
            val arr = JSONArray(entity.routePoints)
            buildList {
                for (i in 0 until arr.length()) {
                    val p = arr.optJSONObject(i) ?: continue
                    add(
                        SmartTrackPoint(
                            lat = p.optDouble("lat", 0.0),
                            lng = p.optDouble("lng", 0.0),
                            timestamp = p.optLong("ts", p.optLong("timestamp", 0L))
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())

        return SmartPatrolRecord(
            patrolId = entity.id,
            date = DateTimeHelper.formatDisplayDate(entity.date),
            staffName = entity.employeeName,
            role = entity.role,
            beatName = entity.beat,
            segments = listOf(
                PatrolSegment(
                    kmlName = entity.beat,
                    entryTime = entity.startTime,
                    exitTime = entity.endTime,
                    durationMinutes = entity.totalDurationMinutes,
                    distanceKm = entity.distanceKm
                )
            ),
            trackPoints = legacyPts,
            totalDistanceKm = entity.distanceKm,
            totalDurationMinutes = entity.totalDurationMinutes,
            coveragePercent = entity.coveragePercent,
            integrityFlag = entity.integrityFlag,
            integrityReason = entity.integrityReason,
            syncStatus = if (entity.syncStatus == SyncStatus.SYNCED) "synced" else "pending"
        )
    }

    /** Creates a compact thumbnail base64 string (max ~24KB) for embedding in offline patrol observation records. */
    fun encodeThumbnailBase64(photoPath: String): String {
        if (photoPath.isBlank()) return ""
        return runCatching {
            val file = File(photoPath)
            if (!file.exists()) return ""
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            val sample = (maxOf(opts.outWidth, opts.outHeight) / 280).coerceAtLeast(1)
            val bmp = BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return ""
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 55, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrDefault("")
    }

    // --- Auto-Diary Integration ---
    fun buildDiaryPatrolTag(patrolId: String): String = "$DIARY_TAG_PREFIX$patrolId]"

    fun extractPatrolIdFromDiary(diary: DailyDiaryEntity): String? {
        val text = "${diary.otherNotes} ${diary.patrolRoute} ${diary.dayWork}"
        val idx = text.indexOf(DIARY_TAG_PREFIX)
        if (idx < 0) return null
        val start = idx + DIARY_TAG_PREFIX.length
        val end = text.indexOf(']', start)
        if (end <= start) return null
        return text.substring(start, end).trim().takeIf { it.isNotBlank() }
    }

    fun buildAutoDiaryEntity(
        ownerUid: String,
        dateIso: String,
        record: SmartPatrolRecord,
        userNotes: String
    ): DailyDiaryEntity {
        val firstPt = record.trackPoints.firstOrNull()
        val lastPt = record.trackPoints.lastOrNull()
        val routeSummary = if (record.segments.isNotEmpty()) {
            record.segments.joinToString(" → ") { "${it.kmlName} (${it.entryTime}-${it.exitTime})" }
        } else {
            record.beatName
        }
        val firstEntry = record.segments.firstOrNull()?.entryTime.orEmpty()
        val lastExit = record.segments.lastOrNull()?.exitTime.orEmpty()

        val dayWorkSummary = buildString {
            appendLine("🛰️ ઓટો-પેટ્રોલિંગ ડાયરી (Forest Smart Patrol GIS)")
            appendLine("બીટ/KML: ${record.beatName} | કુલ સમય: ${formatDurationGujarati(record.totalDurationMinutes)} | અંતર: ${String.format(Locale.US, "%.2f", record.totalDistanceKm)} km")
            if (record.segments.isNotEmpty()) {
                appendLine("સેગમેન્ટ્સ (${record.segments.size}):")
                record.segments.forEach { seg ->
                    val grids = if (seg.gridIdsCovered.isNotEmpty()) " [ગ્રીડ: ${seg.gridIdsCovered.joinToString(",")}]" else ""
                    appendLine("• ${seg.kmlName}: ${seg.entryTime}–${seg.exitTime} (${seg.durationMinutes} મિ., ${String.format(Locale.US, "%.2f", seg.distanceKm)} km)$grids")
                }
            }
            if (record.coveredGridIds.isNotEmpty() || record.coveragePercent > 0.0) {
                appendLine("ગ્રીડ કવરેજ: ${String.format(Locale.US, "%.1f", record.coveragePercent)}% (${record.coveredGridIds.joinToString(", ").ifBlank { "-" }})")
            }
            if (record.stayPoints.isNotEmpty()) {
                appendLine("સ્ટે પોઈન્ટ્સ (${record.stayPoints.size}): " +
                    record.stayPoints.joinToString("; ") { "${it.startTime}-${it.endTime} (${it.durationMinutes} મિ.)" })
            }
            if (record.boundaryAlerts.isNotEmpty()) {
                appendLine("⚠️ બોર્ડર એલર્ટ્સ: ${record.boundaryAlerts.size}")
            }
            if (record.integrityFlag) {
                appendLine("🚩 Integrity Flag: ${record.integrityReason}")
            }
            if (userNotes.isNotBlank()) {
                appendLine("કર્મચારી નોંધ: $userNotes")
            }
        }.trim().take(1950)

        val wildlifeObsText = record.observations
            .joinToString(" | ") { "[${it.timestamp}] ${it.category}: ${it.note}" }
            .take(1950)

        val firstPhotoPath = record.observations.firstOrNull { it.photoPath.isNotBlank() }?.photoPath.orEmpty()
        val otherNotesText = buildString {
            append(buildDiaryPatrolTag(record.patrolId))
            if (record.stayPoints.isNotEmpty()) append(" [STAY:${record.stayPoints.size}]")
            if (record.coveredGridIds.isNotEmpty()) append(" [GRIDS:${record.coveredGridIds.size}]")
            if (record.observations.isNotEmpty()) append(" [OBS:${record.observations.size}]")
            if (record.coveragePercent > 0.0) append(" [COV:${String.format(Locale.US, "%.0f", record.coveragePercent)}%]")
            if (record.integrityFlag) append(" [FLAG]")
        }.take(980)

        return DailyDiaryEntity(
            id = "",
            ownerUid = ownerUid,
            date = dateIso,
            post = record.beatName.take(98),
            employeeName = record.staffName.ifBlank { "વન કર્મચારી" },
            dutyTime = if (firstEntry.isNotBlank() && lastExit.isNotBlank()) "$firstEntry થી $lastExit" else "",
            patrolRoute = routeSummary.take(290),
            patrolStartTime = firstEntry,
            patrolEndTime = lastExit,
            startGps = firstPt?.let { String.format(Locale.US, "%.5f, %.5f", it.lat, it.lng) }.orEmpty(),
            endGps = lastPt?.let { String.format(Locale.US, "%.5f, %.5f", it.lat, it.lng) }.orEmpty(),
            patrolDistanceKm = String.format(Locale.US, "%.3f", record.totalDistanceKm).toDoubleOrNull() ?: record.totalDistanceKm,
            dayWork = dayWorkSummary,
            wildlifeObservation = wildlifeObsText,
            waterPointStatus = record.observations.filter { it.category.contains("વોટર") || it.category.contains("પાણી") }
                .joinToString("; ") { it.note }.take(980),
            otherNotes = otherNotesText,
            photoPath = firstPhotoPath,
            workflowStatus = DiaryWorkflowStatus.SUBMITTED.name
        )
    }

    // --- Crash-Proof Auto-Resume Persistence ---
    fun saveRecoveryState(context: Context, state: ActivePatrolRecoveryState) {
        runCatching {
            val file = File(context.filesDir, RECOVERY_FILE_NAME)
            val tmp = File(context.filesDir, "$RECOVERY_FILE_NAME.tmp")
            val json = JSONObject().apply {
                put("patrolId", state.patrolId)
                put("ownerUid", state.ownerUid)
                put("beat", state.beat)
                put("staffName", state.staffName)
                put("role", state.role)
                put("dateIso", state.dateIso)
                put("startTime", state.startTime)
                put("startedAtMillis", state.startedAtMillis)
                put("pausedTotalMillis", state.pausedTotalMillis)
                put("pauseStartedAtMillis", state.pauseStartedAtMillis)
                put("isPaused", state.isPaused)
                put("lowPowerMode", state.lowPowerMode)
                put("distanceMeters", state.distanceMeters)
                put("integrityFlag", state.integrityFlag)
                put("integrityReason", state.integrityReason)
                put("currentKmlName", state.currentKmlName)
                put("currentZoneStatus", state.currentZoneStatus.name)
                put("stayAnchorLat", state.stayAnchorLat)
                put("stayAnchorLng", state.stayAnchorLng)
                put("stayAnchorStartMs", state.stayAnchorStartMs)
                put("coveredGridIds", JSONArray(state.coveredGridIds))

                val ptsArr = JSONArray()
                state.points.forEach { p ->
                    ptsArr.put(JSONObject().apply {
                        put("lat", p.lat); put("lng", p.lng); put("timestamp", p.timestamp)
                        put("accuracy", p.accuracy.toDouble()); put("altitude", p.altitude)
                        put("speedKmh", p.speedKmh.toDouble()); put("bearing", p.bearing.toDouble())
                    })
                }
                put("points", ptsArr)

                val segArr = JSONArray()
                state.segments.forEach { s ->
                    segArr.put(JSONObject().apply {
                        put("kmlName", s.kmlName); put("entryTime", s.entryTime); put("exitTime", s.exitTime)
                        put("entryTimestampMs", s.entryTimestampMs); put("exitTimestampMs", s.exitTimestampMs)
                        put("durationMinutes", s.durationMinutes); put("distanceKm", s.distanceKm)
                        put("gridIdsCovered", JSONArray(s.gridIdsCovered))
                    })
                }
                put("segments", segArr)

                val stayArr = JSONArray()
                state.stayPoints.forEach { st ->
                    stayArr.put(JSONObject().apply {
                        put("lat", st.lat); put("lng", st.lng); put("startTime", st.startTime)
                        put("endTime", st.endTime); put("startTimestampMs", st.startTimestampMs)
                        put("durationMinutes", st.durationMinutes); put("note", st.note)
                    })
                }
                put("stayPoints", stayArr)

                val obsArr = JSONArray()
                state.observations.forEach { o ->
                    obsArr.put(JSONObject().apply {
                        put("lat", o.lat); put("lng", o.lng); put("timestamp", o.timestamp)
                        put("category", o.category); put("note", o.note)
                        put("photoBase64", o.photoBase64); put("photoPath", o.photoPath)
                    })
                }
                put("observations", obsArr)

                val alertArr = JSONArray()
                state.boundaryAlerts.forEach { a ->
                    alertArr.put(JSONObject().apply {
                        put("timestamp", a.timestamp); put("kmlName", a.kmlName); put("status", a.status)
                        put("distanceMeters", a.distanceMeters); put("message", a.message)
                    })
                }
                put("boundaryAlerts", alertArr)
            }
            tmp.writeText(json.toString(), Charsets.UTF_8)
            tmp.renameTo(file)
        }
    }

    fun loadRecoveryState(context: Context, expectedUid: String): ActivePatrolRecoveryState? {
        val file = File(context.filesDir, RECOVERY_FILE_NAME)
        if (!file.exists()) return null
        return runCatching {
            val obj = JSONObject(file.readText(Charsets.UTF_8))
            val ownerUid = obj.optString("ownerUid")
            if (ownerUid != expectedUid) return null

            val ptsArr = obj.optJSONArray("points") ?: JSONArray()
            val points = List(ptsArr.length()) { i ->
                val p = ptsArr.getJSONObject(i)
                SmartTrackPoint(
                    lat = p.optDouble("lat", 0.0),
                    lng = p.optDouble("lng", 0.0),
                    timestamp = p.optLong("timestamp", 0L),
                    accuracy = p.optDouble("accuracy", 0.0).toFloat(),
                    altitude = p.optDouble("altitude", 0.0),
                    speedKmh = p.optDouble("speedKmh", 0.0).toFloat(),
                    bearing = p.optDouble("bearing", 0.0).toFloat()
                )
            }
            val segArr = obj.optJSONArray("segments") ?: JSONArray()
            val segments = List(segArr.length()) { i ->
                val s = segArr.getJSONObject(i)
                val g = s.optJSONArray("gridIdsCovered")
                PatrolSegment(
                    kmlName = s.optString("kmlName"),
                    entryTime = s.optString("entryTime"),
                    exitTime = s.optString("exitTime"),
                    entryTimestampMs = s.optLong("entryTimestampMs"),
                    exitTimestampMs = s.optLong("exitTimestampMs"),
                    durationMinutes = s.optInt("durationMinutes"),
                    distanceKm = s.optDouble("distanceKm"),
                    gridIdsCovered = if (g != null) List(g.length()) { g.optString(it) } else emptyList()
                )
            }
            val stayArr = obj.optJSONArray("stayPoints") ?: JSONArray()
            val stayPoints = List(stayArr.length()) { i ->
                val st = stayArr.getJSONObject(i)
                PatrolStayPoint(
                    lat = st.optDouble("lat"), lng = st.optDouble("lng"),
                    startTime = st.optString("startTime"), endTime = st.optString("endTime"),
                    startTimestampMs = st.optLong("startTimestampMs"),
                    durationMinutes = st.optInt("durationMinutes"),
                    note = st.optString("note", "સ્થળ રોકાણ")
                )
            }
            val obsArr = obj.optJSONArray("observations") ?: JSONArray()
            val observations = List(obsArr.length()) { i ->
                val o = obsArr.getJSONObject(i)
                PatrolObservation(
                    lat = o.optDouble("lat"), lng = o.optDouble("lng"),
                    timestamp = o.optString("timestamp"), category = o.optString("category"),
                    note = o.optString("note"), photoBase64 = o.optString("photoBase64"),
                    photoPath = o.optString("photoPath")
                )
            }
            val alertArr = obj.optJSONArray("boundaryAlerts") ?: JSONArray()
            val alerts = List(alertArr.length()) { i ->
                val a = alertArr.getJSONObject(i)
                BoundaryAlertEvent(
                    timestamp = a.optString("timestamp"), kmlName = a.optString("kmlName"),
                    status = a.optString("status"), distanceMeters = a.optDouble("distanceMeters"),
                    message = a.optString("message")
                )
            }
            val covArr = obj.optJSONArray("coveredGridIds")
            ActivePatrolRecoveryState(
                patrolId = obj.optString("patrolId"),
                ownerUid = ownerUid,
                beat = obj.optString("beat", "દુબડી બીટ"),
                staffName = obj.optString("staffName"),
                role = obj.optString("role"),
                dateIso = obj.optString("dateIso", DateTimeHelper.todayIso()),
                startTime = obj.optString("startTime"),
                startedAtMillis = obj.optLong("startedAtMillis", System.currentTimeMillis()),
                pausedTotalMillis = obj.optLong("pausedTotalMillis", 0L),
                pauseStartedAtMillis = obj.optLong("pauseStartedAtMillis", 0L),
                isPaused = obj.optBoolean("isPaused", false),
                lowPowerMode = obj.optBoolean("lowPowerMode", false),
                distanceMeters = obj.optDouble("distanceMeters", 0.0),
                points = points,
                segments = segments,
                stayPoints = stayPoints,
                observations = observations,
                boundaryAlerts = alerts,
                coveredGridIds = if (covArr != null) List(covArr.length()) { covArr.optString(it) } else emptyList(),
                integrityFlag = obj.optBoolean("integrityFlag", false),
                integrityReason = obj.optString("integrityReason"),
                currentKmlName = obj.optString("currentKmlName"),
                currentZoneStatus = runCatching { GeoFenceZoneStatus.valueOf(obj.optString("currentZoneStatus")) }
                    .getOrDefault(GeoFenceZoneStatus.NO_BOUNDARY),
                stayAnchorLat = obj.optDouble("stayAnchorLat", 0.0),
                stayAnchorLng = obj.optDouble("stayAnchorLng", 0.0),
                stayAnchorStartMs = obj.optLong("stayAnchorStartMs", 0L)
            )
        }.getOrNull()
    }

    fun clearRecoveryState(context: Context) {
        runCatching {
            File(context.filesDir, RECOVERY_FILE_NAME).delete()
            File(context.filesDir, "$RECOVERY_FILE_NAME.tmp").delete()
        }
    }
}
