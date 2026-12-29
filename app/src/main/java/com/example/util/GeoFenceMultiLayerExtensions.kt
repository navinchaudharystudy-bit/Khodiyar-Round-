package com.example.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Xml
import com.example.data.local.BeatBoundaryEntity
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.util.Locale
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ceil

data class KmlGridCell(
    val id: String,
    val points: List<BoundaryPoint>
)

data class KmlPillarPlacemark(
    val name: String,
    val description: String = "",
    val lat: Double,
    val lng: Double
)

data class ParsedBoundaryLayer(
    val sourceType: String, // KML or GEOJSON
    val layerKind: String, // BEAT_BOUNDARY, GRID_2X2, MIXED
    val primaryPoints: List<BoundaryPoint>,
    val polygons: List<List<BoundaryPoint>>,
    val lineStrings: List<List<BoundaryPoint>>,
    val gridCells: List<KmlGridCell>,
    val placemarks: List<KmlPillarPlacemark> = emptyList()
)

object GeoFenceMultiLayerExtensions {
    private const val MAX_FILE_CHARS = 2_500_000
    private const val MAX_FEATURES = 400
    private const val MAX_POINTS_PER_FEATURE = 3_000
    private const val METERS_PER_DEG_LAT = 111_320.0

    fun parseMultiLayerFile(rawContent: String, fileName: String = ""): Result<ParsedBoundaryLayer> {
        if (rawContent.isBlank()) {
            return Result.failure(IllegalArgumentException("ફાઇલ ખાલી છે."))
        }
        val trimmed = rawContent.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        val isJson = fileName.endsWith(".geojson", ignoreCase = true) ||
            fileName.endsWith(".json", ignoreCase = true) ||
            trimmed.startsWith("{")

        val layer = if (isJson) {
            parseGeoJsonMultiLayer(trimmed, fileName)
        } else {
            parseKmlMultiLayer(trimmed, fileName)
        }

        return if (layer.polygons.isNotEmpty() || layer.lineStrings.isNotEmpty() || layer.gridCells.isNotEmpty() || layer.placemarks.isNotEmpty()) {
            Result.success(layer)
        } else {
            // Legacy fallback
            GeoFenceAndBoundaryEngine.parseBoundaryFile(rawContent, fileName).map { pts ->
                ParsedBoundaryLayer(
                    sourceType = if (isJson) "GEOJSON" else "KML",
                    layerKind = "BEAT_BOUNDARY",
                    primaryPoints = pts,
                    polygons = listOf(pts),
                    lineStrings = emptyList(),
                    gridCells = emptyList()
                )
            }
        }
    }

    private fun parseKmlMultiLayer(kmlXml: String, fileName: String): ParsedBoundaryLayer {
        val namedPolygons = mutableListOf<Pair<String, List<BoundaryPoint>>>()
        val lineStrings = mutableListOf<List<BoundaryPoint>>()
        val placemarks = mutableListOf<KmlPillarPlacemark>()

        try {
            val parser = Xml.newPullParser()
            runCatching {
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            }
            parser.setInput(StringReader(kmlXml))

            var event = parser.eventType
            var inPlacemark = false
            var inName = false
            var inDescription = false
            var inPolygon = false
            var inLineString = false
            var inPoint = false
            var inCoordinates = false
            var currentName = ""
            var currentDesc = ""
            val coordBuffer = StringBuilder()

            while (event != XmlPullParser.END_DOCUMENT &&
                (namedPolygons.size + lineStrings.size + placemarks.size) < (MAX_FEATURES * 3)
            ) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name.lowercase(Locale.US)) {
                            "placemark" -> {
                                inPlacemark = true
                                currentName = ""
                                currentDesc = ""
                            }
                            "name" -> if (inPlacemark) inName = true
                            "description" -> if (inPlacemark) inDescription = true
                            "polygon" -> inPolygon = true
                            "linestring" -> inLineString = true
                            "point" -> inPoint = true
                            "coordinates" -> {
                                inCoordinates = true
                                coordBuffer.setLength(0)
                            }
                        }
                    }
                    XmlPullParser.TEXT -> {
                        val txt = parser.text.orEmpty()
                        if (inName) {
                            currentName += txt
                        } else if (inDescription) {
                            currentDesc += txt
                        } else if (inCoordinates) {
                            coordBuffer.append(txt).append(' ')
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        when (parser.name.lowercase(Locale.US)) {
                            "name" -> inName = false
                            "description" -> inDescription = false
                            "coordinates" -> {
                                inCoordinates = false
                                val pts = parseCoordTuples(coordBuffer.toString())
                                if (inPoint && pts.isNotEmpty()) {
                                    val pt = pts.first()
                                    val cleanName = currentName.trim().ifBlank { "Pin ${placemarks.size + 1}" }
                                    placemarks.add(
                                        KmlPillarPlacemark(
                                            name = cleanName,
                                            description = currentDesc.trim().take(300),
                                            lat = pt.lat,
                                            lng = pt.lng
                                        )
                                    )
                                } else if (inPolygon && pts.size >= 3) {
                                    namedPolygons.add(currentName.trim() to pts)
                                } else if (inLineString && pts.size >= 2) {
                                    lineStrings.add(pts)
                                } else if (!inPolygon && !inLineString && !inPoint) {
                                    if (pts.size == 1) {
                                        val pt = pts.first()
                                        placemarks.add(
                                            KmlPillarPlacemark(
                                                name = currentName.trim().ifBlank { "Pin ${placemarks.size + 1}" },
                                                description = currentDesc.trim().take(300),
                                                lat = pt.lat,
                                                lng = pt.lng
                                            )
                                        )
                                    } else if (pts.size >= 3) {
                                        namedPolygons.add(currentName.trim() to pts)
                                    }
                                }
                                coordBuffer.setLength(0)
                            }
                            "polygon" -> inPolygon = false
                            "linestring" -> inLineString = false
                            "point" -> inPoint = false
                            "placemark" -> {
                                inPlacemark = false
                                currentName = ""
                                currentDesc = ""
                            }
                        }
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
            // Safe fallback below
        }

        if (namedPolygons.isEmpty() && lineStrings.isEmpty() && placemarks.isEmpty()) {
            val fallbackPts = GeoFenceAndBoundaryEngine.parseKmlPoints(kmlXml)
            if (fallbackPts.size >= 3) namedPolygons.add("" to fallbackPts)
        }

        return buildLayerFromFeatures("KML", fileName, namedPolygons, lineStrings, placemarks)
    }

    private fun parseGeoJsonMultiLayer(jsonText: String, fileName: String): ParsedBoundaryLayer {
        val namedPolygons = mutableListOf<Pair<String, List<BoundaryPoint>>>()
        val lineStrings = mutableListOf<List<BoundaryPoint>>()
        val placemarks = mutableListOf<KmlPillarPlacemark>()

        runCatching {
            val root = JSONObject(jsonText)
            extractGeoJsonFeatures(root, "", namedPolygons, lineStrings, placemarks)
        }

        return buildLayerFromFeatures("GEOJSON", fileName, namedPolygons, lineStrings, placemarks)
    }

    private fun extractGeoJsonFeatures(
        obj: JSONObject,
        inheritedName: String,
        namedPolygons: MutableList<Pair<String, List<BoundaryPoint>>>,
        lineStrings: MutableList<List<BoundaryPoint>>,
        placemarks: MutableList<KmlPillarPlacemark>
    ) {
        if (namedPolygons.size + lineStrings.size + placemarks.size >= MAX_FEATURES * 3) return
        when (obj.optString("type")) {
            "FeatureCollection" -> {
                val features = obj.optJSONArray("features") ?: return
                for (i in 0 until features.length()) {
                    features.optJSONObject(i)?.let { feat ->
                        extractGeoJsonFeatures(feat, inheritedName, namedPolygons, lineStrings, placemarks)
                    }
                }
            }
            "Feature" -> {
                val props = obj.optJSONObject("properties")
                val name = listOf("grid_id", "GRID_ID", "GridID", "pillar", "pillar_no", "name", "Name", "id", "ID")
                    .firstNotNullOfOrNull { key -> props?.optString(key)?.takeIf { it.isNotBlank() && it != "null" } }
                    ?: inheritedName
                obj.optJSONObject("geometry")?.let { geom ->
                    extractGeoJsonFeatures(geom, name, namedPolygons, lineStrings, placemarks)
                }
            }
            "Point" -> {
                val coords = obj.optJSONArray("coordinates") ?: return
                if (coords.length() >= 2) {
                    val lng = coords.optDouble(0, Double.NaN)
                    val lat = coords.optDouble(1, Double.NaN)
                    if (lat.isFinite() && lng.isFinite() &&
                        lat in -90.0..90.0 && lng in -180.0..180.0 && (lat != 0.0 || lng != 0.0)
                    ) {
                        placemarks.add(
                            KmlPillarPlacemark(
                                name = inheritedName.ifBlank { "Pin ${placemarks.size + 1}" },
                                lat = lat,
                                lng = lng
                            )
                        )
                    }
                }
            }
            "MultiPoint" -> {
                val pts = extractCoordArray(obj.optJSONArray("coordinates") ?: return)
                pts.forEachIndexed { idx, p ->
                    placemarks.add(
                        KmlPillarPlacemark(
                            name = if (inheritedName.isNotBlank()) "${inheritedName}_${idx + 1}" else "Pin ${placemarks.size + 1}",
                            lat = p.lat,
                            lng = p.lng
                        )
                    )
                }
            }
            "Polygon" -> {
                val rings = obj.optJSONArray("coordinates") ?: return
                val outerRing = rings.optJSONArray(0) ?: return
                val pts = extractCoordArray(outerRing)
                if (pts.size >= 3) namedPolygons.add(inheritedName to pts)
            }
            "MultiPolygon" -> {
                val polys = obj.optJSONArray("coordinates") ?: return
                for (i in 0 until polys.length()) {
                    if (namedPolygons.size >= MAX_FEATURES) break
                    val poly = polys.optJSONArray(i) ?: continue
                    val outerRing = poly.optJSONArray(0) ?: continue
                    val pts = extractCoordArray(outerRing)
                    if (pts.size >= 3) {
                        val polyName = if (inheritedName.isNotBlank() && polys.length() > 1) "${inheritedName}_${i + 1}" else inheritedName
                        namedPolygons.add(polyName to pts)
                    }
                }
            }
            "LineString" -> {
                val coords = obj.optJSONArray("coordinates") ?: return
                val pts = extractCoordArray(coords)
                if (pts.size >= 2) lineStrings.add(pts)
            }
            "MultiLineString" -> {
                val lines = obj.optJSONArray("coordinates") ?: return
                for (i in 0 until lines.length()) {
                    val line = lines.optJSONArray(i) ?: continue
                    val pts = extractCoordArray(line)
                    if (pts.size >= 2) lineStrings.add(pts)
                }
            }
        }
    }

    private fun buildLayerFromFeatures(
        sourceType: String,
        fileName: String,
        namedPolygons: List<Pair<String, List<BoundaryPoint>>>,
        lineStrings: List<List<BoundaryPoint>>,
        placemarks: List<KmlPillarPlacemark> = emptyList()
    ): ParsedBoundaryLayer {
        val looksLikeGrid = fileName.contains("grid", ignoreCase = true) ||
            fileName.contains("2x2", ignoreCase = true) ||
            namedPolygons.size >= 4 ||
            namedPolygons.any { (n, _) ->
                n.contains("grid", ignoreCase = true) || Regex("^[A-Za-z]-?\\d+$").matches(n.trim())
            }

        val gridCells = if (looksLikeGrid && namedPolygons.isNotEmpty()) {
            namedPolygons.mapIndexed { idx, (rawName, pts) ->
                val gridId = rawName.ifBlank { String.format(Locale.US, "G-%02d", idx + 1) }.take(24)
                KmlGridCell(id = gridId, points = pts)
            }
        } else {
            emptyList()
        }

        val polygons = namedPolygons.map { it.second }
        val primary = when {
            polygons.isNotEmpty() -> {
                if (looksLikeGrid && polygons.size >= 2) {
                    // Build outer hull bounding polygon around grid cells so 100m buffer covers whole layer
                    val all = polygons.flatten()
                    val minLat = all.minOf { it.lat }
                    val maxLat = all.maxOf { it.lat }
                    val minLng = all.minOf { it.lng }
                    val maxLng = all.maxOf { it.lng }
                    listOf(
                        BoundaryPoint(minLat, minLng),
                        BoundaryPoint(minLat, maxLng),
                        BoundaryPoint(maxLat, maxLng),
                        BoundaryPoint(maxLat, minLng)
                    )
                } else {
                    polygons.maxByOrNull { it.size } ?: polygons.first()
                }
            }
            lineStrings.isNotEmpty() -> lineStrings.first()
            else -> emptyList()
        }

        val kind = when {
            gridCells.isNotEmpty() && polygons.size > gridCells.size -> "MIXED"
            gridCells.isNotEmpty() -> "GRID_2X2"
            else -> "BEAT_BOUNDARY"
        }

        return ParsedBoundaryLayer(
            sourceType = sourceType,
            layerKind = kind,
            primaryPoints = primary,
            polygons = polygons,
            lineStrings = lineStrings,
            gridCells = gridCells,
            placemarks = placemarks
        )
    }

    /**
     * Generates a true 2x2 km patrol grid covering the bounding box of [beatPolygon].
     */
    fun generate2x2KmGridCells(
        beatPolygon: List<BoundaryPoint>,
        prefix: String = "G",
        cellSizeMeters: Double = 2000.0
    ): List<KmlGridCell> {
        if (beatPolygon.size < 3) return emptyList()
        val minLat = beatPolygon.minOf { it.lat }
        val maxLat = beatPolygon.maxOf { it.lat }
        val minLng = beatPolygon.minOf { it.lng }
        val maxLng = beatPolygon.maxOf { it.lng }
        val midLat = (minLat + maxLat) / 2.0
        val cosLat = cos(Math.toRadians(midLat)).coerceAtLeast(0.01)

        val dLat = cellSizeMeters / METERS_PER_DEG_LAT
        val dLng = cellSizeMeters / (METERS_PER_DEG_LAT * cosLat)

        val rows = ceil((maxLat - minLat) / dLat).toInt().coerceIn(1, 10)
        val cols = ceil((maxLng - minLng) / dLng).toInt().coerceIn(1, 10)

        val cells = mutableListOf<KmlGridCell>()
        var idx = 1
        for (r in 0 until rows) {
            val lat0 = minLat + r * dLat
            val lat1 = lat0 + dLat
            for (c in 0 until cols) {
                val lng0 = minLng + c * dLng
                val lng1 = lng0 + dLng
                val cellCenter = BoundaryPoint((lat0 + lat1) / 2.0, (lng0 + lng1) / 2.0)
                val corners = listOf(
                    BoundaryPoint(lat0, lng0),
                    BoundaryPoint(lat0, lng1),
                    BoundaryPoint(lat1, lng1),
                    BoundaryPoint(lat1, lng0)
                )
                val overlaps = GeoFenceAndBoundaryEngine.isPointInsidePolygon(cellCenter, beatPolygon) ||
                    corners.any { GeoFenceAndBoundaryEngine.isPointInsidePolygon(it, beatPolygon) } ||
                    rows * cols <= 4
                if (overlaps) {
                    val rowLetter = ('A' + (r % 26))
                    cells.add(KmlGridCell(id = "$prefix-$rowLetter${c + 1}", points = corners))
                    idx++
                }
            }
        }
        if (cells.isEmpty()) {
            // Fallback single enclosing cell
            cells.add(
                KmlGridCell(
                    id = "$prefix-A1",
                    points = listOf(
                        BoundaryPoint(minLat, minLng),
                        BoundaryPoint(minLat, maxLng),
                        BoundaryPoint(maxLat, maxLng),
                        BoundaryPoint(maxLat, minLng)
                    )
                )
            )
        }
        return cells
    }

    fun getAllGridCellsFromBoundaries(boundaries: List<BeatBoundaryEntity>): List<KmlGridCell> {
        return boundaries.flatMap { decodeGridCellsJson(it.gridCellsJson) }
    }

    fun getAllPolygonsForBoundary(entity: BeatBoundaryEntity): List<List<BoundaryPoint>> {
        val multi = decodePointListsJson(entity.multiPolygonsJson)
        if (multi.isNotEmpty()) return multi
        val single = GeoFenceAndBoundaryEngine.decodePointsJson(entity.pointsJson)
        return if (single.size >= 3) listOf(single) else emptyList()
    }

    fun encodeGridCellsJson(cells: List<KmlGridCell>): String {
        val arr = JSONArray()
        cells.forEach { cell ->
            val obj = JSONObject()
            obj.put("id", cell.id)
            obj.put("points", JSONArray(GeoFenceAndBoundaryEngine.encodePointsJson(cell.points)))
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeGridCellsJson(json: String): List<KmlGridCell> {
        if (json.isBlank() || json == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { "G-${i + 1}" }
                    val ptsArr = obj.optJSONArray("points")?.toString().orEmpty()
                    val pts = GeoFenceAndBoundaryEngine.decodePointsJson(ptsArr)
                    if (pts.size >= 3) add(KmlGridCell(id = id, points = pts))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodePointListsJson(lists: List<List<BoundaryPoint>>): String {
        val arr = JSONArray()
        lists.forEach { pts ->
            if (pts.size >= 2) {
                arr.put(JSONArray(GeoFenceAndBoundaryEngine.encodePointsJson(pts)))
            }
        }
        return arr.toString()
    }

    fun decodePointListsJson(json: String): List<List<BoundaryPoint>> {
        if (json.isBlank() || json == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val inner = arr.optJSONArray(i)?.toString().orEmpty()
                    val pts = GeoFenceAndBoundaryEngine.decodePointsJson(inner)
                    if (pts.size >= 2) add(pts)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseCoordTuples(text: String): List<BoundaryPoint> {
        val out = mutableListOf<BoundaryPoint>()
        text.trim().split(Regex("\\s+")).forEach { token ->
            if (out.size >= MAX_POINTS_PER_FEATURE) return out
            val parts = token.split(",")
            if (parts.size >= 2) {
                val lng = parts[0].toDoubleOrNull()
                val lat = parts[1].toDoubleOrNull()
                if (lat != null && lng != null && lat.isFinite() && lng.isFinite() &&
                    lat in -90.0..90.0 && lng in -180.0..180.0 && (lat != 0.0 || lng != 0.0)
                ) {
                    out.add(BoundaryPoint(lat = lat, lng = lng))
                }
            }
        }
        return out
    }

    private fun extractCoordArray(arr: JSONArray): List<BoundaryPoint> {
        val out = mutableListOf<BoundaryPoint>()
        for (i in 0 until arr.length()) {
            if (out.size >= MAX_POINTS_PER_FEATURE) break
            val pt = arr.optJSONArray(i) ?: continue
            if (pt.length() >= 2) {
                val lng = pt.optDouble(0, Double.NaN)
                val lat = pt.optDouble(1, Double.NaN)
                if (lat.isFinite() && lng.isFinite() &&
                    lat in -90.0..90.0 && lng in -180.0..180.0 && (lat != 0.0 || lng != 0.0)
                ) {
                    out.add(BoundaryPoint(lat = lat, lng = lng))
                }
            }
        }
        return out
    }

    @Suppress("DEPRECATION")
    fun triggerBoundaryAlertVibration(context: Context) {
        runCatching {
            val pattern = longArrayOf(0L, 280L, 120L, 280L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    vib?.vibrate(pattern, -1)
                }
            }
        }
    }
}
