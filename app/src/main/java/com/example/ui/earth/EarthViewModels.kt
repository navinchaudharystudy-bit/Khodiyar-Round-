package com.example.ui.earth

import android.content.Context
import com.example.util.GpsCoordinate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.math.*

const val GIRNAR_DEFAULT_LAT = 21.5222
const val GIRNAR_DEFAULT_LNG = 70.5280
const val GIRNAR_DEFAULT_ZOOM = 13

enum class EarthLayerType(val key: String, val label: String, val subtitle: String) {
    SATELLITE("satellite", "Satellite Hybrid", "Google Satellite + Labels"),
    TERRAIN("terrain", "Terrain", "Google Terrain & Contours"),
    ROADS("roads", "Normal Map", "OpenStreetMap"),
    HYBRID("hybrid", "Esri Imagery", "Esri World Imagery Fallback")
}

enum class EarthPinCategory(
    val key: String,
    val label: String,
    val emoji: String,
    val colorHex: String
) {
    LION_WILDLIFE("wildlife", "Lion / Wildlife", "🦁", "#D97706"),
    WATERHOLE("waterhole", "Waterhole", "💧", "#0284C7"),
    BOUNDARY_PILLAR("pillar", "Boundary Pillar", "📍", "#FACC15"),
    FIRE_ALERT("fire", "Fire Alert", "🔥", "#DC2626"),
    CAMP_NAKA("camp", "Camp / Naka", "⛺", "#0B3624"),
    CAMERA_TRAP("camera", "Camera Trap", "📷", "#7C3AED");

    companion object {
        fun fromKey(key: String): EarthPinCategory =
            entries.firstOrNull { it.key == key } ?: LION_WILDLIFE
    }
}

data class EarthPin(
    val id: String = UUID.randomUUID().toString(),
    val lat: Double,
    val lng: Double,
    val altitudeMeters: Double? = null,
    val category: EarthPinCategory = EarthPinCategory.LION_WILDLIFE,
    val title: String,
    val note: String = "",
    val timestampMillis: Long = System.currentTimeMillis(),
    val patrolId: String? = null
)

data class EarthTrackPoint(
    val lat: Double,
    val lng: Double,
    val altitudeMeters: Double? = null,
    val speedKmh: Double? = null,
    val accuracyMeters: Float = 0f,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class EarthPatrolTrack(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val beatName: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val elapsedSeconds: Long,
    val distanceMeters: Double,
    val points: List<EarthTrackPoint> = emptyList(),
    val waypointIds: List<String> = emptyList()
)

data class EarthOverlayLayer(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val colorHex: String = "#D4AF37",
    val visible: Boolean = true,
    val polygons: List<List<Pair<Double, Double>>> = emptyList(),
    val lines: List<List<Pair<Double, Double>>> = emptyList()
)

data class EarthSearchResult(
    val label: String,
    val lat: Double,
    val lng: Double,
    val subtitle: String = ""
)

object EarthFormatters {
    fun formatCoord(value: Double?): String =
        if (value == null || value == 0.0) "---" else String.format(Locale.US, "%.5f", value)

    fun formatAltitude(value: Double?): String =
        if (value == null || value == 0.0) "---" else "${String.format(Locale.US, "%.0f", value)} m"

    fun formatSpeed(value: Double?): String =
        if (value == null || value < 0.0) "---" else "${String.format(Locale.US, "%.1f", value)} km/h"

    fun formatAccuracy(value: Float?): String =
        if (value == null || value <= 0f) "---" else "±${String.format(Locale.US, "%.0f", value)} m"

    fun formatDistance(meters: Double): String =
        if (meters >= 1000.0) String.format(Locale.US, "%.2f km", meters / 1000.0)
        else "${String.format(Locale.US, "%.0f", meters)} m"

    fun formatDuration(seconds: Long): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    fun formatTimestamp(millis: Long): String =
        SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(Date(millis))

    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return r * 2 * atan2(sqrt(a), sqrt(1 - a))
    }

    /** Smart GPS jitter filter for clean forest patrol tracks. */
    fun shouldAcceptTrackPoint(last: EarthTrackPoint?, candidate: GpsCoordinate): Boolean {
        if (candidate.accuracyMeters > 45f && last != null) return false
        if (last == null) return true
        val dtSec = ((candidate.timestampMillis - last.timestampMillis) / 1000.0).coerceAtLeast(0.5)
        val distM = haversineMeters(last.lat, last.lng, candidate.latitude, candidate.longitude)
        if (distM < 3.0) return false
        val speedKmh = (distM / dtSec) * 3.6
        return speedKmh <= 120.0
    }
}

/**
 * Local persistent JSON store for Earth View pins, patrol tracks, and imported overlays.
 * Structured cleanly so Firebase/Cloud sync hooks can be attached later with zero refactor.
 */
object EarthViewStore {
    private const val FILE_NAME = "earth_view_data.json"

    data class Snapshot(
        val pins: List<EarthPin> = emptyList(),
        val tracks: List<EarthPatrolTrack> = emptyList(),
        val overlays: List<EarthOverlayLayer> = emptyList()
    )

    private fun storeFile(context: Context): File = File(context.filesDir, FILE_NAME)

    fun load(context: Context): Snapshot {
        val file = storeFile(context)
        if (!file.exists()) return Snapshot()
        return runCatching {
            val root = JSONObject(file.readText())
            val pinsArr = root.optJSONArray("pins") ?: JSONArray()
            val pins = buildList {
                for (i in 0 until pinsArr.length()) {
                    val o = pinsArr.optJSONObject(i) ?: continue
                    add(
                        EarthPin(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            lat = o.optDouble("lat"),
                            lng = o.optDouble("lng"),
                            altitudeMeters = if (o.has("alt") && !o.isNull("alt")) o.optDouble("alt") else null,
                            category = EarthPinCategory.fromKey(o.optString("cat")),
                            title = o.optString("title", "Waypoint"),
                            note = o.optString("note", ""),
                            timestampMillis = o.optLong("ts", System.currentTimeMillis()),
                            patrolId = o.optString("patrolId").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }

            val tracksArr = root.optJSONArray("tracks") ?: JSONArray()
            val tracks = buildList {
                for (i in 0 until tracksArr.length()) {
                    val o = tracksArr.optJSONObject(i) ?: continue
                    val ptsArr = o.optJSONArray("points") ?: JSONArray()
                    val pts = buildList {
                        for (j in 0 until ptsArr.length()) {
                            val p = ptsArr.optJSONObject(j) ?: continue
                            add(
                                EarthTrackPoint(
                                    lat = p.optDouble("lat"),
                                    lng = p.optDouble("lng"),
                                    altitudeMeters = if (p.has("alt") && !p.isNull("alt")) p.optDouble("alt") else null,
                                    speedKmh = if (p.has("spd") && !p.isNull("spd")) p.optDouble("spd") else null,
                                    accuracyMeters = p.optDouble("acc", 0.0).toFloat(),
                                    timestampMillis = p.optLong("ts", 0L)
                                )
                            )
                        }
                    }
                    val wpIds = buildList {
                        val wArr = o.optJSONArray("waypointIds") ?: JSONArray()
                        for (j in 0 until wArr.length()) add(wArr.optString(j))
                    }
                    add(
                        EarthPatrolTrack(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            name = o.optString("name", "Patrol"),
                            beatName = o.optString("beat", "Khodiyar Round"),
                            startTimeMillis = o.optLong("startTs"),
                            endTimeMillis = o.optLong("endTs"),
                            elapsedSeconds = o.optLong("elapsed"),
                            distanceMeters = o.optDouble("distance"),
                            points = pts,
                            waypointIds = wpIds
                        )
                    )
                }
            }

            val ovArr = root.optJSONArray("overlays") ?: JSONArray()
            val overlays = buildList {
                for (i in 0 until ovArr.length()) {
                    val o = ovArr.optJSONObject(i) ?: continue
                    add(
                        EarthOverlayLayer(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            name = o.optString("name", "Overlay"),
                            colorHex = o.optString("color", "#D4AF37"),
                            visible = o.optBoolean("visible", true),
                            polygons = decodePointRings(o.optJSONArray("polygons")),
                            lines = decodePointRings(o.optJSONArray("lines"))
                        )
                    )
                }
            }
            Snapshot(pins = pins, tracks = tracks, overlays = overlays)
        }.getOrDefault(Snapshot())
    }

    fun save(context: Context, snapshot: Snapshot) {
        runCatching {
            val root = JSONObject()
            val pinsArr = JSONArray()
            snapshot.pins.forEach { p ->
                pinsArr.put(JSONObject().apply {
                    put("id", p.id)
                    put("lat", p.lat)
                    put("lng", p.lng)
                    if (p.altitudeMeters != null) put("alt", p.altitudeMeters)
                    put("cat", p.category.key)
                    put("title", p.title)
                    put("note", p.note)
                    put("ts", p.timestampMillis)
                    if (!p.patrolId.isNullOrBlank()) put("patrolId", p.patrolId)
                })
            }
            root.put("pins", pinsArr)

            val tracksArr = JSONArray()
            snapshot.tracks.forEach { t ->
                val ptsArr = JSONArray()
                t.points.forEach { pt ->
                    ptsArr.put(JSONObject().apply {
                        put("lat", pt.lat)
                        put("lng", pt.lng)
                        if (pt.altitudeMeters != null) put("alt", pt.altitudeMeters)
                        if (pt.speedKmh != null) put("spd", pt.speedKmh)
                        put("acc", pt.accuracyMeters.toDouble())
                        put("ts", pt.timestampMillis)
                    })
                }
                tracksArr.put(JSONObject().apply {
                    put("id", t.id)
                    put("name", t.name)
                    put("beat", t.beatName)
                    put("startTs", t.startTimeMillis)
                    put("endTs", t.endTimeMillis)
                    put("elapsed", t.elapsedSeconds)
                    put("distance", t.distanceMeters)
                    put("points", ptsArr)
                    put("waypointIds", JSONArray(t.waypointIds))
                })
            }
            root.put("tracks", tracksArr)

            val ovArr = JSONArray()
            snapshot.overlays.forEach { ov ->
                ovArr.put(JSONObject().apply {
                    put("id", ov.id)
                    put("name", ov.name)
                    put("color", ov.colorHex)
                    put("visible", ov.visible)
                    put("polygons", encodePointRings(ov.polygons))
                    put("lines", encodePointRings(ov.lines))
                })
            }
            root.put("overlays", ovArr)

            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            tmp.writeText(root.toString())
            tmp.renameTo(storeFile(context))
        }
    }

    private fun encodePointRings(rings: List<List<Pair<Double, Double>>>): JSONArray {
        val outer = JSONArray()
        rings.forEach { ring ->
            val inner = JSONArray()
            ring.forEach { (lat, lng) ->
                inner.put(JSONArray().put(lat).put(lng))
            }
            outer.put(inner)
        }
        return outer
    }

    private fun decodePointRings(outer: JSONArray?): List<List<Pair<Double, Double>>> {
        if (outer == null) return emptyList()
        return buildList {
            for (i in 0 until outer.length()) {
                val inner = outer.optJSONArray(i) ?: continue
                val pts = buildList {
                    for (j in 0 until inner.length()) {
                        val pair = inner.optJSONArray(j) ?: continue
                        add(pair.optDouble(0) to pair.optDouble(1))
                    }
                }
                if (pts.isNotEmpty()) add(pts)
            }
        }
    }
}

object EarthExportHelper {
    private fun isoUtc(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(millis))
    }

    private fun escapeXml(value: String): String =
        value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    /** Generates standard GPX 1.1 XML with timestamps, coordinates, and elevation. */
    fun buildGpxXml(track: EarthPatrolTrack, waypoints: List<EarthPin>): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<gpx version="1.1" creator="Khodiyar Round" xmlns="http://www.topografix.com/GPX/1/1">""")
        appendLine("  <metadata>")
        appendLine("    <name>${escapeXml(track.name)}</name>")
        appendLine("    <time>${isoUtc(track.startTimeMillis)}</time>")
        appendLine("  </metadata>")
        waypoints.forEach { wp ->
            appendLine("""  <wpt lat="${wp.lat}" lon="${wp.lng}">""")
            if (wp.altitudeMeters != null) appendLine("    <ele>${String.format(Locale.US, "%.1f", wp.altitudeMeters)}</ele>")
            appendLine("    <time>${isoUtc(wp.timestampMillis)}</time>")
            appendLine("    <name>${escapeXml(wp.title)}</name>")
            if (wp.note.isNotBlank()) appendLine("    <desc>${escapeXml(wp.note)}</desc>")
            appendLine("  </wpt>")
        }
        appendLine("  <trk>")
        appendLine("    <name>${escapeXml("${track.name} (${track.beatName})")}</name>")
        appendLine("    <trkseg>")
        track.points.forEach { pt ->
            appendLine("""      <trkpt lat="${pt.lat}" lon="${pt.lng}">""")
            if (pt.altitudeMeters != null) appendLine("        <ele>${String.format(Locale.US, "%.1f", pt.altitudeMeters)}</ele>")
            appendLine("        <time>${isoUtc(pt.timestampMillis)}</time>")
            appendLine("      </trkpt>")
        }
        appendLine("    </trkseg>")
        appendLine("  </trk>")
        appendLine("</gpx>")
    }

    /** Generates Google Earth compatible KML with styled route line and patrol waypoints. */
    fun buildKmlXml(track: EarthPatrolTrack, waypoints: List<EarthPin>): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<kml xmlns="http://www.opengis.net/kml/2.2">""")
        appendLine("  <Document>")
        appendLine("    <name>${escapeXml(track.name)}</name>")
        appendLine("    <description>${escapeXml("Beat: ${track.beatName} | Distance: ${EarthFormatters.formatDistance(track.distanceMeters)} | Duration: ${EarthFormatters.formatDuration(track.elapsedSeconds)}")}</description>")
        appendLine("""    <Style id="patrolLine"><LineStyle><color>ffffd422</color><width>4</width></LineStyle></Style>""")
        appendLine("    <Placemark>")
        appendLine("      <name>${escapeXml(track.name)}</name>")
        appendLine("      <styleUrl>#patrolLine</styleUrl>")
        appendLine("      <LineString><tessellate>1</tessellate><coordinates>")
        track.points.forEach { pt ->
            val ele = pt.altitudeMeters ?: 0.0
            appendLine("        ${pt.lng},${pt.lat},$ele")
        }
        appendLine("      </coordinates></LineString>")
        appendLine("    </Placemark>")
        waypoints.forEach { wp ->
            appendLine("    <Placemark>")
            appendLine("      <name>${escapeXml("${wp.category.emoji} ${wp.title}")}</name>")
            appendLine("      <description>${escapeXml(wp.note.ifBlank { wp.category.label })}</description>")
            appendLine("      <Point><coordinates>${wp.lng},${wp.lat},${wp.altitudeMeters ?: 0.0}</coordinates></Point>")
            appendLine("    </Placemark>")
        }
        appendLine("  </Document>")
        appendLine("</kml>")
    }
}

object EarthGeoImportAndSearch {
    /** Parses raw lat,lng coordinates or performs free Nominatim landmark search. */
    suspend fun search(query: String, savedPins: List<EarthPin>): List<EarthSearchResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        // 1. Direct Coordinate Match (e.g. "21.5222, 70.5280")
        val coordMatch = Regex("^(-?\\d{1,3}(?:\\.\\d+)?)\\s*[,\\s]+(-?\\d{1,3}(?:\\.\\d+)?)$").find(trimmed)
        if (coordMatch != null) {
            val lat = coordMatch.groupValues[1].toDoubleOrNull()
            val lng = coordMatch.groupValues[2].toDoubleOrNull()
            if (lat != null && lng != null && lat in -90.0..90.0 && lng in -180.0..180.0) {
                return listOf(
                    EarthSearchResult(
                        label = "${String.format(Locale.US, "%.5f", lat)}, ${String.format(Locale.US, "%.5f", lng)}",
                        lat = lat,
                        lng = lng,
                        subtitle = "Custom GPS Coordinates"
                    )
                )
            }
        }

        // 2. Local Saved Pins Match
        val pinMatches = savedPins.filter {
            it.title.contains(trimmed, ignoreCase = true) || it.note.contains(trimmed, ignoreCase = true)
        }.take(4).map {
            EarthSearchResult(it.title, it.lat, it.lng, "${it.category.emoji} ${it.category.label}")
        }

        // 3. Free OpenStreetMap Nominatim Geocoder
        val remoteMatches = withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                val enc = URLEncoder.encode(trimmed, "UTF-8")
                val url = URL("https://nominatim.openstreetmap.org/search?format=json&limit=5&q=$enc")
                conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("User-Agent", "KhodiyarRoundForestApp/1.0 (Android)")
                }
                if (conn.responseCode !in 200..299) return@withContext emptyList()
                val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val lat = o.optString("lat").toDoubleOrNull() ?: continue
                        val lon = o.optString("lon").toDoubleOrNull() ?: continue
                        val display = o.optString("display_name")
                        add(
                            EarthSearchResult(
                                label = display.substringBefore(",").ifBlank { display },
                                lat = lat,
                                lng = lon,
                                subtitle = display
                            )
                        )
                    }
                }
            } catch (_: Throwable) {
                emptyList()
            } finally {
                conn?.disconnect()
            }
        }
        return (pinMatches + remoteMatches).take(7)
    }

    /** Parses simple KML or GeoJSON file content into an EarthOverlayLayer. */
    fun parseOverlayFile(fileName: String, content: String): EarthOverlayLayer? {
        val cleanName = fileName.substringBeforeLast(".").ifBlank { "Imported Layer" }
        val trimmed = content.trim()
        return if (trimmed.startsWith("{")) parseGeoJson(cleanName, trimmed) else parseKml(cleanName, trimmed)
    }

    private fun parseGeoJson(name: String, json: String): EarthOverlayLayer? = runCatching {
        val root = JSONObject(json)
        val polygons = mutableListOf<List<Pair<Double, Double>>>()
        val lines = mutableListOf<List<Pair<Double, Double>>>()

        fun extractGeom(geom: JSONObject?) {
            if (geom == null) return
            when (geom.optString("type")) {
                "Polygon" -> {
                    val rings = geom.optJSONArray("coordinates") ?: return
                    if (rings.length() > 0) readLngLatList(rings.optJSONArray(0))?.let(polygons::add)
                }
                "MultiPolygon" -> {
                    val polys = geom.optJSONArray("coordinates") ?: return
                    for (i in 0 until polys.length()) {
                        val rings = polys.optJSONArray(i) ?: continue
                        if (rings.length() > 0) readLngLatList(rings.optJSONArray(0))?.let(polygons::add)
                    }
                }
                "LineString" -> readLngLatList(geom.optJSONArray("coordinates"))?.let(lines::add)
                "MultiLineString" -> {
                    val arr = geom.optJSONArray("coordinates") ?: return
                    for (i in 0 until arr.length()) readLngLatList(arr.optJSONArray(i))?.let(lines::add)
                }
            }
        }

        when (root.optString("type")) {
            "FeatureCollection" -> {
                val features = root.optJSONArray("features") ?: JSONArray()
                for (i in 0 until features.length()) {
                    extractGeom(features.optJSONObject(i)?.optJSONObject("geometry"))
                }
            }
            "Feature" -> extractGeom(root.optJSONObject("geometry"))
            else -> extractGeom(root)
        }
        if (polygons.isEmpty() && lines.isEmpty()) null
        else EarthOverlayLayer(name = name, polygons = polygons, lines = lines)
    }.getOrNull()

    private fun readLngLatList(arr: JSONArray?): List<Pair<Double, Double>>? {
        if (arr == null) return null
        val out = buildList {
            for (i in 0 until arr.length()) {
                val c = arr.optJSONArray(i) ?: continue
                if (c.length() >= 2) add(c.optDouble(1) to c.optDouble(0))
            }
        }
        return out.takeIf { it.isNotEmpty() }
    }

    private fun parseKml(name: String, xml: String): EarthOverlayLayer? {
        val polygons = mutableListOf<List<Pair<Double, Double>>>()
        val lines = mutableListOf<List<Pair<Double, Double>>>()

        fun extractCoords(block: String): List<Pair<Double, Double>> {
            val m = Regex("<coordinates[^>]*>([\\s\\S]*?)</coordinates>", RegexOption.IGNORE_CASE).find(block)
                ?: return emptyList()
            return m.groupValues[1].trim().split(Regex("\\s+")).mapNotNull { token ->
                val parts = token.split(",")
                if (parts.size >= 2) {
                    val lng = parts[0].toDoubleOrNull()
                    val lat = parts[1].toDoubleOrNull()
                    if (lat != null && lng != null) lat to lng else null
                } else null
            }
        }

        Regex("<Polygon[^>]*>([\\s\\S]*?)</Polygon>", RegexOption.IGNORE_CASE).findAll(xml).forEach { m ->
            val pts = extractCoords(m.groupValues[1])
            if (pts.size >= 3) polygons.add(pts)
        }
        Regex("<LineString[^>]*>([\\s\\S]*?)</LineString>", RegexOption.IGNORE_CASE).findAll(xml).forEach { m ->
            val pts = extractCoords(m.groupValues[1])
            if (pts.size >= 2) lines.add(pts)
        }
        return if (polygons.isEmpty() && lines.isEmpty()) null
        else EarthOverlayLayer(name = name, polygons = polygons, lines = lines)
    }
}
