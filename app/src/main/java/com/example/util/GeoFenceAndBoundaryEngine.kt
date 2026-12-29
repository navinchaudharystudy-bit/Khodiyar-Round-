package com.example.util

import android.content.Context
import android.util.Xml
import com.example.data.local.BeatBoundaryEntity
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.StringReader
import java.util.Locale
import kotlin.math.*

data class BoundaryPoint(
    val lat: Double,
    val lng: Double
)

enum class GeoFenceZoneStatus {
    NO_BOUNDARY,
    INSIDE_SAFE,
    BORDER_BUFFER_100M,
    REVENUE_OUTSIDE
}

data class GeoFenceEvaluation(
    val status: GeoFenceZoneStatus,
    val nearestBeatName: String = "",
    val distanceMeters: Double = 0.0,
    val isRevenueAlert: Boolean = false,
    val alertTitle: String = "",
    val alertMessage: String = ""
)

data class OfflineMapCacheStats(
    val cachedAtMillis: Long = 0L,
    val boundaryCount: Int = 0,
    val markerCount: Int = 0,
    val sizeKb: Long = 0L
)

object GeoFenceAndBoundaryEngine {
    const val REVENUE_BUFFER_METERS = 100.0
    private const val MAX_FILE_CHARS = 2_000_000
    private const val MAX_POINTS_PER_BEAT = 5_000
    private const val METERS_PER_DEG_LAT = 111_320.0

    fun parseBoundaryFile(rawContent: String, fileName: String = ""): Result<List<BoundaryPoint>> {
        if (rawContent.isBlank()) {
            return Result.failure(IllegalArgumentException("ફાઇલ ખાલી છે."))
        }
        val trimmed = rawContent.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        val isJson = fileName.endsWith(".geojson", ignoreCase = true) ||
            fileName.endsWith(".json", ignoreCase = true) ||
            trimmed.startsWith("{")
        val points = if (isJson) {
            parseGeoJsonPoints(trimmed)
        } else {
            parseKmlPoints(trimmed)
        }
        return if (points.size >= 3) {
            Result.success(points.take(MAX_POINTS_PER_BEAT))
        } else {
            Result.failure(IllegalArgumentException("KML/GeoJSON ફાઇલમાં ઓછામાં ઓછા 3 માન્ય GPS બોર્ડર પોઈન્ટ્સ મળ્યા નથી."))
        }
    }

    internal fun parseKmlPoints(kmlXml: String): List<BoundaryPoint> {
        val result = mutableListOf<BoundaryPoint>()
        try {
            val parser = Xml.newPullParser()
            runCatching {
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            }
            parser.setInput(StringReader(kmlXml))
            var event = parser.eventType
            var insideCoordinates = false
            while (event != XmlPullParser.END_DOCUMENT && result.size < MAX_POINTS_PER_BEAT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        if (parser.name.equals("coordinates", ignoreCase = true)) {
                            insideCoordinates = true
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (insideCoordinates) {
                            parseCoordinateTupleList(parser.text.orEmpty(), result)
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name.equals("coordinates", ignoreCase = true)) {
                            insideCoordinates = false
                        }
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
            // Safe fallback regex extraction ONLY on <coordinates> blocks if non-standard XML namespace is present
            val regex = Regex("<coordinates[^>]*>(.*?)</coordinates>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            regex.findAll(kmlXml).forEach { match ->
                parseCoordinateTupleList(match.groupValues[1], result)
            }
        }
        return result
    }

    private fun parseCoordinateTupleList(text: String, out: MutableList<BoundaryPoint>) {
        text.trim().split(Regex("\\s+")).forEach { token ->
            if (out.size >= MAX_POINTS_PER_BEAT) return
            val parts = token.split(",")
            if (parts.size >= 2) {
                val lng = parts[0].toDoubleOrNull()
                val lat = parts[1].toDoubleOrNull()
                if (lat != null && lng != null && isValidCoord(lat, lng)) {
                    out.add(BoundaryPoint(lat = lat, lng = lng))
                }
            }
        }
    }

    private val pointObjRegex = Regex(
        """\{\s*"lat"\s*:\s*([+-]?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)\s*,\s*"lng"\s*:\s*([+-]?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)\s*\}"""
    )
    private val geoJsonPairRegex = Regex(
        """\[\s*([+-]?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)\s*,\s*([+-]?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)(?:\s*,\s*[+-]?\d+(?:\.\d+)?)?\s*\]"""
    )

    internal fun parseGeoJsonPoints(jsonText: String): List<BoundaryPoint> {
        val result = mutableListOf<BoundaryPoint>()
        try {
            val root = JSONObject(jsonText)
            extractGeoJsonGeometry(root, result)
        } catch (_: Throwable) {
            // Fall back to pure-Kotlin coordinate extraction when org.json is stubbed on JVM
        }
        if (result.size < 3 && jsonText.contains("\"coordinates\"")) {
            result.clear()
            val coordStart = jsonText.indexOf("\"coordinates\"")
            val slice = if (coordStart >= 0) jsonText.substring(coordStart) else jsonText
            for (m in geoJsonPairRegex.findAll(slice)) {
                if (result.size >= MAX_POINTS_PER_BEAT) break
                val lng = m.groupValues[1].toDoubleOrNull() ?: continue
                val lat = m.groupValues[2].toDoubleOrNull() ?: continue
                if (isValidCoord(lat, lng)) {
                    result.add(BoundaryPoint(lat = lat, lng = lng))
                }
            }
        }
        return result
    }

    private fun extractGeoJsonGeometry(obj: JSONObject, out: MutableList<BoundaryPoint>) {
        if (out.size >= MAX_POINTS_PER_BEAT) return
        when (obj.optString("type")) {
            "FeatureCollection" -> {
                val features = obj.optJSONArray("features") ?: return
                for (i in 0 until features.length()) {
                    features.optJSONObject(i)?.let { extractGeoJsonGeometry(it, out) }
                    if (out.size >= 3) break // Load first primary boundary ring cleanly
                }
            }
            "Feature" -> {
                obj.optJSONObject("geometry")?.let { extractGeoJsonGeometry(it, out) }
            }
            "Polygon" -> {
                val rings = obj.optJSONArray("coordinates") ?: return
                val outerRing = rings.optJSONArray(0) ?: return
                extractCoordArray(outerRing, out)
            }
            "MultiPolygon" -> {
                val polys = obj.optJSONArray("coordinates") ?: return
                val firstPoly = polys.optJSONArray(0) ?: return
                val outerRing = firstPoly.optJSONArray(0) ?: return
                extractCoordArray(outerRing, out)
            }
            "LineString" -> {
                val coords = obj.optJSONArray("coordinates") ?: return
                extractCoordArray(coords, out)
            }
        }
    }

    private fun extractCoordArray(arr: JSONArray, out: MutableList<BoundaryPoint>) {
        for (i in 0 until arr.length()) {
            if (out.size >= MAX_POINTS_PER_BEAT) break
            val pt = arr.optJSONArray(i) ?: continue
            if (pt.length() >= 2) {
                val lng = pt.optDouble(0, Double.NaN)
                val lat = pt.optDouble(1, Double.NaN)
                if (isValidCoord(lat, lng)) {
                    out.add(BoundaryPoint(lat = lat, lng = lng))
                }
            }
        }
    }

    private fun isValidCoord(lat: Double, lng: Double): Boolean =
        lat.isFinite() && lng.isFinite() && lat in -90.0..90.0 && lng in -180.0..180.0 && (lat != 0.0 || lng != 0.0)

    fun encodePointsJson(points: List<BoundaryPoint>): String {
        return points.take(MAX_POINTS_PER_BEAT)
            .filter { isValidCoord(it.lat, it.lng) }
            .joinToString(separator = ",", prefix = "[", postfix = "]") { p ->
                """{"lat":${p.lat},"lng":${p.lng}}"""
            }
    }

    fun decodePointsJson(json: String): List<BoundaryPoint> {
        if (json.isBlank()) return emptyList()
        val parsed = runCatching {
            val arr = JSONArray(json)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val lat = o.optDouble("lat", Double.NaN)
                    val lng = o.optDouble("lng", Double.NaN)
                    if (isValidCoord(lat, lng)) add(BoundaryPoint(lat, lng))
                }
            }
        }.getOrDefault(emptyList())
        if (parsed.isNotEmpty()) return parsed

        return pointObjRegex.findAll(json).mapNotNull { m ->
            val lat = m.groupValues[1].toDoubleOrNull() ?: return@mapNotNull null
            val lng = m.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
            if (isValidCoord(lat, lng)) BoundaryPoint(lat, lng) else null
        }.take(MAX_POINTS_PER_BEAT).toList()
    }

    /**
     * Evaluates a wildlife/lion GPS coordinate against all uploaded/marked Beat boundaries.
     * Triggers Revenue Area Alert if the point is within 100m of any beat border OR outside all beat polygons (revenue area).
     */
    fun evaluatePointAgainstBoundaries(
        lat: Double,
        lng: Double,
        boundaries: List<BeatBoundaryEntity>
    ): GeoFenceEvaluation {
        if (!isValidCoord(lat, lng)) {
            return GeoFenceEvaluation(GeoFenceZoneStatus.NO_BOUNDARY)
        }
        val validPolygons = boundaries.mapNotNull { entity ->
            val pts = decodePointsJson(entity.pointsJson)
            if (pts.size >= 3) entity.beatName to pts else null
        }
        if (validPolygons.isEmpty()) {
            return GeoFenceEvaluation(GeoFenceZoneStatus.NO_BOUNDARY)
        }

        val testPt = BoundaryPoint(lat, lng)
        var containingBeat: String? = null
        var minEdgeDistInside = Double.MAX_VALUE
        var nearestBeatOverall = validPolygons.first().first
        var minEdgeDistOverall = Double.MAX_VALUE

        validPolygons.forEach { (beatName, polygon) ->
            val edgeDist = distanceToPolygonEdgeMeters(testPt, polygon)
            if (edgeDist < minEdgeDistOverall) {
                minEdgeDistOverall = edgeDist
                nearestBeatOverall = beatName
            }
            if (isPointInsidePolygon(testPt, polygon)) {
                containingBeat = beatName
                if (edgeDist < minEdgeDistInside) {
                    minEdgeDistInside = edgeDist
                }
            }
        }

        val matchedBeat = containingBeat
        return when {
            matchedBeat != null && minEdgeDistInside > REVENUE_BUFFER_METERS -> {
                GeoFenceEvaluation(
                    status = GeoFenceZoneStatus.INSIDE_SAFE,
                    nearestBeatName = matchedBeat,
                    distanceMeters = minEdgeDistInside,
                    isRevenueAlert = false,
                    alertTitle = "અભયારણ્ય વિસ્તારની અંદર ($matchedBeat)",
                    alertMessage = "$matchedBeat ની બોર્ડરથી ${minEdgeDistInside.roundToInt()} મીટર અંદર (સુરક્ષિત વન વિસ્તાર)."
                )
            }
            matchedBeat != null && minEdgeDistInside <= REVENUE_BUFFER_METERS -> {
                GeoFenceEvaluation(
                    status = GeoFenceZoneStatus.BORDER_BUFFER_100M,
                    nearestBeatName = matchedBeat,
                    distanceMeters = minEdgeDistInside,
                    isRevenueAlert = true,
                    alertTitle = "રેવન્યુ એરિયા એલર્ટ (૧૦૦ મીટર સરહદ બફર ઝોન)",
                    alertMessage = "ચેતવણી! આ લોકેશન $matchedBeat ની બોર્ડરથી માત્ર ${minEdgeDistInside.roundToInt()} મીટર અંદર છે (૧૦૦ મીટર રેવન્યુ બફર ઝોન). વન્યજીવ રેવન્યુ વિસ્તારમાં પ્રવેશી શકે છે!"
                )
            }
            else -> {
                val distRounded = minEdgeDistOverall.roundToInt()
                val zoneDesc = if (minEdgeDistOverall <= REVENUE_BUFFER_METERS) {
                    "બોર્ડરથી $distRounded મીટર બહાર (૧૦૦ મીટર રેવન્યુ બફર ઝોન)"
                } else {
                    "બોર્ડરથી $distRounded મીટર બહાર (રેવન્યુ વિસ્તાર)"
                }
                GeoFenceEvaluation(
                    status = GeoFenceZoneStatus.REVENUE_OUTSIDE,
                    nearestBeatName = nearestBeatOverall,
                    distanceMeters = minEdgeDistOverall,
                    isRevenueAlert = true,
                    alertTitle = "રેવન્યુ એરિયા એલર્ટ (અભયારણ્ય બોર્ડરની બહાર)",
                    alertMessage = "તાત્કાલિક ચેતવણી! આ વન્યજીવ લોકેશન $nearestBeatOverall ની $zoneDesc માં નોંધાયું છે. માનવ-વન્યજીવ સુરક્ષા માટે તકેદારી રાખો."
                )
            }
        }
    }

    /** Ray-casting point-in-polygon check */
    fun isPointInsidePolygon(point: BoundaryPoint, polygon: List<BoundaryPoint>): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val xi = polygon[i].lng
            val yi = polygon[i].lat
            val xj = polygon[j].lng
            val yj = polygon[j].lat
            val intersect = ((yi > point.lat) != (yj > point.lat)) &&
                (point.lng < (xj - xi) * (point.lat - yi) / ((yj - yi).takeIf { abs(it) > 1e-12 } ?: 1e-12) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    /** Shortest distance in meters from a point to any edge of a closed polygon */
    fun distanceToPolygonEdgeMeters(point: BoundaryPoint, polygon: List<BoundaryPoint>): Double {
        if (polygon.size < 2) return Double.MAX_VALUE
        var minDist = Double.MAX_VALUE
        val cosLat = cos(Math.toRadians(point.lat)).coerceAtLeast(0.01)
        val px = point.lng * METERS_PER_DEG_LAT * cosLat
        val py = point.lat * METERS_PER_DEG_LAT

        for (i in polygon.indices) {
            val a = polygon[i]
            val b = polygon[(i + 1) % polygon.size]
            val ax = a.lng * METERS_PER_DEG_LAT * cosLat
            val ay = a.lat * METERS_PER_DEG_LAT
            val bx = b.lng * METERS_PER_DEG_LAT * cosLat
            val by = b.lat * METERS_PER_DEG_LAT

            val dx = bx - ax
            val dy = by - ay
            val lenSq = dx * dx + dy * dy
            val t = if (lenSq < 1e-9) 0.0 else (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0.0, 1.0)
            val projX = ax + t * dx
            val projY = ay + t * dy
            val dist = hypot(px - projX, py - projY)
            if (dist < minDist) minDist = dist
        }
        return minDist
    }

    /**
     * Generates an outward-expanded polygon at [bufferMeters] (default 100m) for visual dotted red buffer rendering.
     */
    fun buildOutwardBufferPolygon(
        polygon: List<BoundaryPoint>,
        bufferMeters: Double = REVENUE_BUFFER_METERS
    ): List<BoundaryPoint> {
        if (polygon.size < 3) return polygon
        val centroidLat = polygon.map { it.lat }.average()
        val centroidLng = polygon.map { it.lng }.average()
        val cosLat = cos(Math.toRadians(centroidLat)).coerceAtLeast(0.01)
        val metersPerDegLng = METERS_PER_DEG_LAT * cosLat

        return polygon.map { pt ->
            val dxMeters = (pt.lng - centroidLng) * metersPerDegLng
            val dyMeters = (pt.lat - centroidLat) * METERS_PER_DEG_LAT
            val len = hypot(dxMeters, dyMeters)
            if (len < 1e-3) {
                pt
            } else {
                val scale = (len + bufferMeters) / len
                val newLng = centroidLng + (dxMeters * scale) / metersPerDegLng
                val newLat = centroidLat + (dyMeters * scale) / METERS_PER_DEG_LAT
                BoundaryPoint(lat = newLat, lng = newLng)
            }
        }
    }

    // --- Offline Map Caching ---
    private const val OFFLINE_CACHE_FILE = "khodiyar_offline_map_cache.json"

    fun saveOfflineMapCache(
        context: Context,
        boundaries: List<BeatBoundaryEntity>,
        markerCount: Int
    ): OfflineMapCacheStats {
        val now = System.currentTimeMillis()
        val file = File(context.filesDir, OFFLINE_CACHE_FILE)
        val root = JSONObject().apply {
            put("cachedAtMillis", now)
            put("boundaryCount", boundaries.size)
            put("markerCount", markerCount)
            put("sanctuaryCenterLat", 21.5222)
            put("sanctuaryCenterLng", 70.5280)
            val arr = JSONArray()
            boundaries.forEach { b ->
                arr.put(JSONObject().apply {
                    put("beatName", b.beatName)
                    put("colorHex", b.colorHex)
                    put("sourceType", b.sourceType)
                    put("pointsJson", b.pointsJson)
                })
            }
            put("boundaries", arr)
        }
        runCatching { file.writeText(root.toString(), Charsets.UTF_8) }
        return OfflineMapCacheStats(
            cachedAtMillis = now,
            boundaryCount = boundaries.size,
            markerCount = markerCount,
            sizeKb = (file.length() / 1024L).coerceAtLeast(1L)
        )
    }

    fun readOfflineMapCacheStats(context: Context): OfflineMapCacheStats {
        val file = File(context.filesDir, OFFLINE_CACHE_FILE)
        if (!file.exists()) return OfflineMapCacheStats()
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            OfflineMapCacheStats(
                cachedAtMillis = root.optLong("cachedAtMillis", file.lastModified()),
                boundaryCount = root.optInt("boundaryCount", 0),
                markerCount = root.optInt("markerCount", 0),
                sizeKb = (file.length() / 1024L).coerceAtLeast(1L)
            )
        }.getOrDefault(OfflineMapCacheStats())
    }

    fun formatMetersGujarati(meters: Double): String =
        if (meters >= 1000.0) String.format(Locale.US, "%.2f કિ.મી.", meters / 1000.0)
        else "${meters.roundToInt()} મીટર"
}
