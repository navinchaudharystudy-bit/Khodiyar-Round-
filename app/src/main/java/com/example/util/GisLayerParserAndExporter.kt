package com.example.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import com.example.data.local.MapFolderEntity
import com.example.data.local.MapLayerEntity
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.StringReader
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

data class StyledGisPlacemark(
    val id: String = UUID.randomUUID().toString().take(12),
    val name: String,
    val description: String = "",
    val lat: Double,
    val lng: Double,
    val colorHex: String = "#FACC15",
    val iconHint: String = "pin" // pin, water, fire, tree, animal, flag, camp, road
)

data class StyledGisLine(
    val id: String = UUID.randomUUID().toString().take(12),
    val name: String = "",
    val colorHex: String = "#FACC15",
    val width: Double = 3.0,
    val points: List<BoundaryPoint>
)

data class StyledGisPolygon(
    val id: String = UUID.randomUUID().toString().take(12),
    val name: String = "",
    val strokeColorHex: String = "#FACC15",
    val fillColorHex: String = "#FACC15",
    val points: List<BoundaryPoint>
)

data class ParsedGisLayerContent(
    val sourceType: String, // KML, KMZ, GEOJSON, GPX, CSV
    val displayName: String,
    val fileName: String,
    val primaryColorHex: String,
    val placemarks: List<StyledGisPlacemark> = emptyList(),
    val lines: List<StyledGisLine> = emptyList(),
    val polygons: List<StyledGisPolygon> = emptyList()
) {
    fun allPoints(): List<BoundaryPoint> {
        val out = mutableListOf<BoundaryPoint>()
        placemarks.forEach { out.add(BoundaryPoint(it.lat, it.lng)) }
        lines.forEach { out.addAll(it.points) }
        polygons.forEach { out.addAll(it.points) }
        return out
    }

    fun isEmpty(): Boolean = placemarks.isEmpty() && lines.isEmpty() && polygons.isEmpty()

    fun toCompactJson(maxChars: Int = 700_000): String {
        var json = encode(this, stride = 1)
        if (json.length > maxChars) json = encode(this, stride = 2)
        if (json.length > maxChars) json = encode(this, stride = 4)
        if (json.length > maxChars) json = encode(this, stride = 8)
        return json
    }

    private fun encode(content: ParsedGisLayerContent, stride: Int): String {
        val root = JSONObject()
        val pmArr = JSONArray()
        content.placemarks.take(600).forEach { pm ->
            pmArr.put(
                JSONObject()
                    .put("i", pm.id)
                    .put("n", pm.name.take(80))
                    .put("d", pm.description.take(240))
                    .put("la", pm.lat)
                    .put("lo", pm.lng)
                    .put("c", pm.colorHex)
                    .put("ic", pm.iconHint)
            )
        }
        root.put("placemarks", pmArr)

        val lnArr = JSONArray()
        content.lines.take(300).forEach { ln ->
            val sampled = downsample(ln.points, stride)
            if (sampled.size >= 2) {
                lnArr.put(
                    JSONObject()
                        .put("i", ln.id)
                        .put("n", ln.name.take(80))
                        .put("c", ln.colorHex)
                        .put("w", ln.width)
                        .put("p", encodePts(sampled))
                )
            }
        }
        root.put("lines", lnArr)

        val pgArr = JSONArray()
        content.polygons.take(250).forEach { pg ->
            val sampled = downsample(pg.points, stride)
            if (sampled.size >= 3) {
                pgArr.put(
                    JSONObject()
                        .put("i", pg.id)
                        .put("n", pg.name.take(80))
                        .put("sc", pg.strokeColorHex)
                        .put("fc", pg.fillColorHex)
                        .put("p", encodePts(sampled))
                )
            }
        }
        root.put("polygons", pgArr)
        return root.toString()
    }

    private fun downsample(pts: List<BoundaryPoint>, stride: Int): List<BoundaryPoint> {
        if (stride <= 1 || pts.size <= 40) return pts
        val out = mutableListOf<BoundaryPoint>()
        var idx = 0
        while (idx < pts.size) {
            out.add(pts[idx])
            idx += stride
        }
        if (out.lastOrNull() != pts.lastOrNull()) out.add(pts.last())
        return out
    }

    private fun encodePts(pts: List<BoundaryPoint>): JSONArray {
        val arr = JSONArray()
        pts.forEach { p ->
            arr.put(JSONArray().put(round6(p.lat)).put(round6(p.lng)))
        }
        return arr
    }

    private fun round6(v: Double): Double = kotlin.math.round(v * 1_000_000.0) / 1_000_000.0
}

object GisLayerParserAndExporter {

    private const val MAX_FEATURES = 600
    private const val MAX_POINTS_PER_FEATURE = 4000
    private val DEFAULT_GOLD = "#D4AF37"

    fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = c.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "gis_file.kml" } ?: "gis_file.kml"
    }

    fun parseUri(
        context: Context,
        uri: Uri,
        layerId: String,
        fallbackColorHex: String = DEFAULT_GOLD
    ): Result<Pair<ParsedGisLayerContent, String>> {
        return runCatching {
            val fileName = resolveDisplayName(context, uri)
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalArgumentException("ફાઈલ વાંચી શકાઈ નથી: $fileName")
            if (bytes.isEmpty()) throw IllegalArgumentException("ફાઈલ ખાલી છે: $fileName")

            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
            val localDir = File(context.filesDir, "gis_layers").apply { mkdirs() }
            val safeExt = ext.takeIf { it in setOf("kml", "kmz", "geojson", "json", "gpx", "csv") } ?: "kml"
            val savedFile = File(localDir, "$layerId.$safeExt")
            runCatching { savedFile.writeBytes(bytes) }

            val parsed = parseBytes(bytes, fileName, fallbackColorHex).getOrThrow()
            parsed to savedFile.absolutePath
        }
    }

    fun parseBytes(
        bytes: ByteArray,
        fileName: String,
        fallbackColorHex: String = DEFAULT_GOLD
    ): Result<ParsedGisLayerContent> {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val displayName = fileName.substringBeforeLast('.').ifBlank { fileName }

        val parsed = when {
            ext == "kmz" || (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) -> {
                val kmlText = extractKmlFromKmz(bytes)
                    ?: return Result.failure(IllegalArgumentException("KMZ ની અંદર KML ફાઈલ મળી નથી."))
                parseKml(kmlText, displayName, fileName, fallbackColorHex, sourceType = "KMZ")
            }
            ext == "geojson" || ext == "json" -> {
                parseGeoJson(bytes.toString(Charsets.UTF_8), displayName, fileName, fallbackColorHex)
            }
            ext == "gpx" -> {
                parseGpx(bytes.toString(Charsets.UTF_8), displayName, fileName, fallbackColorHex)
            }
            ext == "csv" -> {
                parseCsv(bytes.toString(Charsets.UTF_8), displayName, fileName, fallbackColorHex)
            }
            else -> {
                val raw = bytes.toString(Charsets.UTF_8).trimStart('\uFEFF', ' ', '\n', '\r', '\t')
                when {
                    raw.startsWith("{") -> parseGeoJson(raw, displayName, fileName, fallbackColorHex)
                    raw.contains("<gpx", ignoreCase = true) -> parseGpx(raw, displayName, fileName, fallbackColorHex)
                    raw.contains("<kml", ignoreCase = true) || raw.contains("<Placemark", ignoreCase = true) ->
                        parseKml(raw, displayName, fileName, fallbackColorHex, sourceType = "KML")
                    raw.contains(",") && raw.lines().size >= 2 ->
                        parseCsv(raw, displayName, fileName, fallbackColorHex)
                    else -> parseKml(raw, displayName, fileName, fallbackColorHex, sourceType = "KML")
                }
            }
        }

        return if (parsed.isEmpty()) {
            Result.failure(IllegalArgumentException("$fileName માં માન્ય GPS પોઈન્ટ, લાઈન કે બોર્ડર મળ્યા નથી."))
        } else {
            Result.success(parsed)
        }
    }

    private fun extractKmlFromKmz(bytes: ByteArray): String? {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var fallbackXml: String? = null
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name.endsWith(".kml", ignoreCase = true)) {
                    val content = zis.bufferedReader(Charsets.UTF_8).readText()
                    if (entry.name.equals("doc.kml", ignoreCase = true)) return content
                    if (fallbackXml == null) fallbackXml = content
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
            return fallbackXml
        }
    }

    private data class KmlStyleInfo(
        val iconColor: String? = null,
        val lineColor: String? = null,
        val polyColor: String? = null,
        val lineWidth: Double = 3.0,
        val iconHref: String = ""
    )

    private fun parseKml(
        rawXml: String,
        displayName: String,
        fileName: String,
        fallbackColor: String,
        sourceType: String = "KML"
    ): ParsedGisLayerContent {
        val styleMap = mutableMapOf<String, KmlStyleInfo>()
        val styleAlias = mutableMapOf<String, String>()
        val placemarks = mutableListOf<StyledGisPlacemark>()
        val lines = mutableListOf<StyledGisLine>()
        val polygons = mutableListOf<StyledGisPolygon>()

        runCatching {
            val parser = Xml.newPullParser()
            runCatching {
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            }
            parser.setInput(StringReader(rawXml.trimStart('\uFEFF')))

            var event = parser.eventType
            var currentStyleId: String? = null
            var currentStyleMapId: String? = null
            var inStyleMapPair = false
            var pairKey = ""
            var pairStyleUrl = ""
            var inIconStyle = false
            var inLineStyle = false
            var inPolyStyle = false
            var inIcon = false

            var inPlacemark = false
            var inPolygon = false
            var inLineString = false
            var inPoint = false
            var curName = ""
            var curDesc = ""
            var curStyleUrl = ""
            var curInlineIconColor: String? = null
            var curInlineLineColor: String? = null
            var curInlinePolyColor: String? = null
            var curInlineLineWidth = 3.0
            var curInlineIconHref = ""
            var tagName = ""
            val textBuf = StringBuilder()

            while (event != XmlPullParser.END_DOCUMENT &&
                (placemarks.size + lines.size + polygons.size) < MAX_FEATURES * 3
            ) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val ln = parser.name.lowercase(Locale.US)
                        tagName = ln
                        textBuf.setLength(0)
                        when (ln) {
                            "style" -> {
                                if (!inPlacemark) currentStyleId = parser.getAttributeValue(null, "id")
                            }
                            "stylemap" -> currentStyleMapId = parser.getAttributeValue(null, "id")
                            "pair" -> {
                                inStyleMapPair = true
                                pairKey = ""
                                pairStyleUrl = ""
                            }
                            "iconstyle" -> inIconStyle = true
                            "linestyle" -> inLineStyle = true
                            "polystyle" -> inPolyStyle = true
                            "icon" -> inIcon = true
                            "placemark" -> {
                                inPlacemark = true
                                curName = ""
                                curDesc = ""
                                curStyleUrl = ""
                                curInlineIconColor = null
                                curInlineLineColor = null
                                curInlinePolyColor = null
                                curInlineLineWidth = 3.0
                                curInlineIconHref = ""
                            }
                            "polygon" -> inPolygon = true
                            "linestring" -> inLineString = true
                            "point" -> inPoint = true
                        }
                    }
                    XmlPullParser.TEXT -> {
                        textBuf.append(parser.text.orEmpty())
                    }
                    XmlPullParser.END_TAG -> {
                        val ln = parser.name.lowercase(Locale.US)
                        val txt = textBuf.toString().trim()
                        when (ln) {
                            "key" -> if (inStyleMapPair) pairKey = txt
                            "styleurl" -> {
                                if (inStyleMapPair) pairStyleUrl = txt.removePrefix("#")
                                else if (inPlacemark) curStyleUrl = txt.removePrefix("#")
                            }
                            "pair" -> {
                                val smId = currentStyleMapId
                                if (smId != null && pairStyleUrl.isNotBlank() &&
                                    (pairKey.equals("normal", ignoreCase = true) || smId !in styleAlias)
                                ) {
                                    styleAlias[smId] = pairStyleUrl
                                }
                                inStyleMapPair = false
                            }
                            "stylemap" -> currentStyleMapId = null
                            "color" -> {
                                val hex = kmlColorToHex(txt)
                                if (hex != null) {
                                    if (inPlacemark) {
                                        if (inIconStyle) curInlineIconColor = hex
                                        else if (inLineStyle) curInlineLineColor = hex
                                        else if (inPolyStyle) curInlinePolyColor = hex
                                    } else if (currentStyleId != null) {
                                        val prev = styleMap[currentStyleId] ?: KmlStyleInfo()
                                        styleMap[currentStyleId!!] = when {
                                            inIconStyle -> prev.copy(iconColor = hex)
                                            inLineStyle -> prev.copy(lineColor = hex)
                                            inPolyStyle -> prev.copy(polyColor = hex)
                                            else -> prev
                                        }
                                    }
                                }
                            }
                            "width" -> {
                                val w = txt.toDoubleOrNull()?.coerceIn(1.5, 8.0)
                                if (w != null) {
                                    if (inPlacemark && inLineStyle) curInlineLineWidth = w
                                    else if (currentStyleId != null && inLineStyle) {
                                        val prev = styleMap[currentStyleId] ?: KmlStyleInfo()
                                        styleMap[currentStyleId!!] = prev.copy(lineWidth = w)
                                    }
                                }
                            }
                            "href" -> {
                                if (inIcon && txt.isNotBlank()) {
                                    if (inPlacemark) curInlineIconHref = txt
                                    else if (currentStyleId != null) {
                                        val prev = styleMap[currentStyleId] ?: KmlStyleInfo()
                                        styleMap[currentStyleId!!] = prev.copy(iconHref = txt)
                                    }
                                }
                            }
                            "icon" -> inIcon = false
                            "iconstyle" -> inIconStyle = false
                            "linestyle" -> inLineStyle = false
                            "polystyle" -> inPolyStyle = false
                            "style" -> if (!inPlacemark) currentStyleId = null
                            "name" -> if (inPlacemark && txt.isNotBlank() && curName.isBlank()) curName = txt
                            "description" -> if (inPlacemark && txt.isNotBlank() && curDesc.isBlank()) curDesc = stripHtml(txt).take(260)
                            "coordinates" -> {
                                if (inPlacemark) {
                                    val pts = parseCoordTuples(txt)
                                    val resolvedKey = styleAlias[curStyleUrl] ?: curStyleUrl
                                    val st = styleMap[resolvedKey]
                                    val pColor = curInlineIconColor ?: st?.iconColor ?: curInlineLineColor ?: st?.lineColor ?: fallbackColor
                                    val lColor = curInlineLineColor ?: st?.lineColor ?: curInlinePolyColor ?: st?.polyColor ?: fallbackColor
                                    val fColor = curInlinePolyColor ?: st?.polyColor ?: lColor
                                    val lWidth = st?.lineWidth ?: curInlineLineWidth
                                    val iconHint = inferIconHint(curName, curDesc, curInlineIconHref.ifBlank { st?.iconHref.orEmpty() })

                                    when {
                                        inPoint && pts.isNotEmpty() -> {
                                            placemarks.add(
                                                StyledGisPlacemark(
                                                    name = curName.ifBlank { "Pin ${placemarks.size + 1}" },
                                                    description = curDesc,
                                                    lat = pts.first().lat,
                                                    lng = pts.first().lng,
                                                    colorHex = pColor,
                                                    iconHint = iconHint
                                                )
                                            )
                                        }
                                        inPolygon && pts.size >= 3 -> {
                                            polygons.add(
                                                StyledGisPolygon(
                                                    name = curName.ifBlank { displayName },
                                                    strokeColorHex = lColor,
                                                    fillColorHex = fColor,
                                                    points = pts
                                                )
                                            )
                                        }
                                        inLineString && pts.size >= 2 -> {
                                            lines.add(
                                                StyledGisLine(
                                                    name = curName.ifBlank { displayName },
                                                    colorHex = lColor,
                                                    width = lWidth,
                                                    points = pts
                                                )
                                            )
                                        }
                                        pts.size == 1 -> {
                                            placemarks.add(
                                                StyledGisPlacemark(
                                                    name = curName.ifBlank { "Pin ${placemarks.size + 1}" },
                                                    description = curDesc,
                                                    lat = pts.first().lat,
                                                    lng = pts.first().lng,
                                                    colorHex = pColor,
                                                    iconHint = iconHint
                                                )
                                            )
                                        }
                                        pts.size >= 3 -> {
                                            polygons.add(
                                                StyledGisPolygon(
                                                    name = curName.ifBlank { displayName },
                                                    strokeColorHex = lColor,
                                                    fillColorHex = fColor,
                                                    points = pts
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            "polygon" -> inPolygon = false
                            "linestring" -> inLineString = false
                            "point" -> inPoint = false
                            "placemark" -> inPlacemark = false
                        }
                        if (ln == tagName) textBuf.setLength(0)
                    }
                }
                event = parser.next()
            }
        }

        val primaryColor = polygons.firstOrNull()?.strokeColorHex
            ?: lines.firstOrNull()?.colorHex
            ?: placemarks.firstOrNull()?.colorHex
            ?: fallbackColor

        return ParsedGisLayerContent(
            sourceType = sourceType,
            displayName = displayName,
            fileName = fileName,
            primaryColorHex = primaryColor,
            placemarks = placemarks,
            lines = lines,
            polygons = polygons
        )
    }

    private fun parseGeoJson(
        rawJson: String,
        displayName: String,
        fileName: String,
        fallbackColor: String
    ): ParsedGisLayerContent {
        val placemarks = mutableListOf<StyledGisPlacemark>()
        val lines = mutableListOf<StyledGisLine>()
        val polygons = mutableListOf<StyledGisPolygon>()

        fun extract(obj: JSONObject, inhName: String, inhDesc: String, inhColor: String, inhFill: String, inhIcon: String) {
            if (placemarks.size + lines.size + polygons.size >= MAX_FEATURES * 3) return
            when (obj.optString("type")) {
                "FeatureCollection" -> {
                    val features = obj.optJSONArray("features") ?: return
                    for (i in 0 until features.length()) {
                        features.optJSONObject(i)?.let { extract(it, inhName, inhDesc, inhColor, inhFill, inhIcon) }
                    }
                }
                "Feature" -> {
                    val props = obj.optJSONObject("properties")
                    val name = listOf("name", "Name", "title", "label", "pillar_no", "pillar", "grid_id", "GRID_ID", "id")
                        .firstNotNullOfOrNull { k -> props?.optString(k)?.takeIf { it.isNotBlank() && it != "null" } }
                        ?: inhName
                    val desc = listOf("description", "desc", "notes", "note", "remarks")
                        .firstNotNullOfOrNull { k -> props?.optString(k)?.takeIf { it.isNotBlank() && it != "null" } }
                        ?: inhDesc
                    val stroke = listOf("stroke", "marker-color", "color", "lineColor")
                        .firstNotNullOfOrNull { k -> normalizeHex(props?.optString(k)) }
                        ?: inhColor
                    val fill = listOf("fill", "fillColor", "color", "marker-color")
                        .firstNotNullOfOrNull { k -> normalizeHex(props?.optString(k)) }
                        ?: inhFill
                    val icon = props?.optString("icon").orEmpty().ifBlank { inhIcon }
                    obj.optJSONObject("geometry")?.let { extract(it, name, desc, stroke, fill, icon) }
                }
                "Point" -> {
                    val coords = obj.optJSONArray("coordinates") ?: return
                    if (coords.length() >= 2) {
                        val lng = coords.optDouble(0, Double.NaN)
                        val lat = coords.optDouble(1, Double.NaN)
                        if (isValidLatLng(lat, lng)) {
                            placemarks.add(
                                StyledGisPlacemark(
                                    name = inhName.ifBlank { "Pin ${placemarks.size + 1}" },
                                    description = inhDesc.take(240),
                                    lat = lat,
                                    lng = lng,
                                    colorHex = inhColor,
                                    iconHint = inferIconHint(inhName, inhDesc, inhIcon)
                                )
                            )
                        }
                    }
                }
                "MultiPoint" -> {
                    extractGeoJsonCoords(obj.optJSONArray("coordinates") ?: return).forEachIndexed { idx, p ->
                        placemarks.add(
                            StyledGisPlacemark(
                                name = if (inhName.isNotBlank()) "${inhName}_${idx + 1}" else "Pin ${placemarks.size + 1}",
                                description = inhDesc.take(240),
                                lat = p.lat,
                                lng = p.lng,
                                colorHex = inhColor,
                                iconHint = inferIconHint(inhName, inhDesc, inhIcon)
                            )
                        )
                    }
                }
                "LineString" -> {
                    val pts = extractGeoJsonCoords(obj.optJSONArray("coordinates") ?: return)
                    if (pts.size >= 2) lines.add(StyledGisLine(name = inhName.ifBlank { displayName }, colorHex = inhColor, points = pts))
                }
                "MultiLineString" -> {
                    val arr = obj.optJSONArray("coordinates") ?: return
                    for (i in 0 until arr.length()) {
                        val pts = extractGeoJsonCoords(arr.optJSONArray(i) ?: continue)
                        if (pts.size >= 2) lines.add(StyledGisLine(name = inhName.ifBlank { displayName }, colorHex = inhColor, points = pts))
                    }
                }
                "Polygon" -> {
                    val rings = obj.optJSONArray("coordinates") ?: return
                    val pts = extractGeoJsonCoords(rings.optJSONArray(0) ?: return)
                    if (pts.size >= 3) polygons.add(StyledGisPolygon(name = inhName.ifBlank { displayName }, strokeColorHex = inhColor, fillColorHex = inhFill, points = pts))
                }
                "MultiPolygon" -> {
                    val polys = obj.optJSONArray("coordinates") ?: return
                    for (i in 0 until polys.length()) {
                        val outer = polys.optJSONArray(i)?.optJSONArray(0) ?: continue
                        val pts = extractGeoJsonCoords(outer)
                        if (pts.size >= 3) polygons.add(StyledGisPolygon(name = inhName.ifBlank { displayName }, strokeColorHex = inhColor, fillColorHex = inhFill, points = pts))
                    }
                }
            }
        }

        runCatching { extract(JSONObject(rawJson.trimStart('\uFEFF')), "", "", fallbackColor, fallbackColor, "") }
        val primaryColor = polygons.firstOrNull()?.strokeColorHex ?: lines.firstOrNull()?.colorHex ?: placemarks.firstOrNull()?.colorHex ?: fallbackColor
        return ParsedGisLayerContent("GEOJSON", displayName, fileName, primaryColor, placemarks, lines, polygons)
    }

    private fun parseGpx(
        rawXml: String,
        displayName: String,
        fileName: String,
        fallbackColor: String
    ): ParsedGisLayerContent {
        val placemarks = mutableListOf<StyledGisPlacemark>()
        val lines = mutableListOf<StyledGisLine>()
        runCatching {
            val parser = Xml.newPullParser()
            parser.setInput(StringReader(rawXml.trimStart('\uFEFF')))
            var event = parser.eventType
            var inWpt = false
            var inTrk = false
            var inRte = false
            var wLat = Double.NaN
            var wLng = Double.NaN
            var wName = ""
            var wDesc = ""
            var wSym = ""
            var curLineName = ""
            val curLinePts = mutableListOf<BoundaryPoint>()
            val buf = StringBuilder()

            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val ln = parser.name.lowercase(Locale.US)
                        buf.setLength(0)
                        when (ln) {
                            "wpt" -> {
                                inWpt = true
                                wLat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull() ?: Double.NaN
                                wLng = parser.getAttributeValue(null, "lon")?.toDoubleOrNull() ?: Double.NaN
                                wName = ""
                                wDesc = ""
                                wSym = ""
                            }
                            "trk" -> {
                                inTrk = true
                                curLineName = ""
                                curLinePts.clear()
                            }
                            "rte" -> {
                                inRte = true
                                curLineName = ""
                                curLinePts.clear()
                            }
                            "trkpt", "rtept" -> {
                                val la = parser.getAttributeValue(null, "lat")?.toDoubleOrNull() ?: Double.NaN
                                val lo = parser.getAttributeValue(null, "lon")?.toDoubleOrNull() ?: Double.NaN
                                if (isValidLatLng(la, lo) && curLinePts.size < MAX_POINTS_PER_FEATURE) {
                                    curLinePts.add(BoundaryPoint(la, lo))
                                }
                            }
                        }
                    }
                    XmlPullParser.TEXT -> buf.append(parser.text.orEmpty())
                    XmlPullParser.END_TAG -> {
                        val ln = parser.name.lowercase(Locale.US)
                        val txt = buf.toString().trim()
                        when (ln) {
                            "name" -> {
                                if (inWpt) wName = txt
                                else if ((inTrk || inRte) && curLineName.isBlank()) curLineName = txt
                            }
                            "desc", "cmt" -> if (inWpt && wDesc.isBlank()) wDesc = txt
                            "sym" -> if (inWpt) wSym = txt
                            "wpt" -> {
                                if (isValidLatLng(wLat, wLng)) {
                                    placemarks.add(
                                        StyledGisPlacemark(
                                            name = wName.ifBlank { "WP ${placemarks.size + 1}" },
                                            description = wDesc.take(240),
                                            lat = wLat,
                                            lng = wLng,
                                            colorHex = fallbackColor,
                                            iconHint = inferIconHint(wName, wDesc, wSym)
                                        )
                                    )
                                }
                                inWpt = false
                            }
                            "trk", "rte" -> {
                                if (curLinePts.size >= 2) {
                                    lines.add(
                                        StyledGisLine(
                                            name = curLineName.ifBlank { displayName },
                                            colorHex = fallbackColor,
                                            points = curLinePts.toList()
                                        )
                                    )
                                }
                                curLinePts.clear()
                                inTrk = false
                                inRte = false
                            }
                        }
                    }
                }
                event = parser.next()
            }
        }
        return ParsedGisLayerContent("GPX", displayName, fileName, fallbackColor, placemarks, lines, emptyList())
    }

    private fun parseCsv(
        rawCsv: String,
        displayName: String,
        fileName: String,
        fallbackColor: String
    ): ParsedGisLayerContent {
        val placemarks = mutableListOf<StyledGisPlacemark>()
        val rows = rawCsv.trimStart('\uFEFF').lines().map { it.trim() }.filter { it.isNotBlank() }
        if (rows.size < 2) return ParsedGisLayerContent("CSV", displayName, fileName, fallbackColor)

        val headers = splitCsvRow(rows.first()).map { it.trim().lowercase(Locale.US) }
        val latIdx = headers.indexOfFirst { it in listOf("lat", "latitude", "y", "northing") }
        val lngIdx = headers.indexOfFirst { it in listOf("lng", "lon", "long", "longitude", "x", "easting") }
        val nameIdx = headers.indexOfFirst { it in listOf("name", "title", "label", "pillar", "id", "point") }
        val descIdx = headers.indexOfFirst { it in listOf("desc", "description", "note", "notes", "remarks") }
        val colorIdx = headers.indexOfFirst { it in listOf("color", "colour", "hex") }
        if (latIdx < 0 || lngIdx < 0) return ParsedGisLayerContent("CSV", displayName, fileName, fallbackColor)

        rows.drop(1).take(MAX_FEATURES).forEachIndexed { idx, line ->
            val cols = splitCsvRow(line)
            val lat = cols.getOrNull(latIdx)?.trim()?.toDoubleOrNull() ?: return@forEachIndexed
            val lng = cols.getOrNull(lngIdx)?.trim()?.toDoubleOrNull() ?: return@forEachIndexed
            if (!isValidLatLng(lat, lng)) return@forEachIndexed
            val name = cols.getOrNull(nameIdx)?.trim().orEmpty().ifBlank { "Pin ${idx + 1}" }
            val desc = cols.getOrNull(descIdx)?.trim().orEmpty()
            val color = normalizeHex(cols.getOrNull(colorIdx)) ?: fallbackColor
            placemarks.add(
                StyledGisPlacemark(
                    name = name,
                    description = desc.take(240),
                    lat = lat,
                    lng = lng,
                    colorHex = color,
                    iconHint = inferIconHint(name, desc, "")
                )
            )
        }
        return ParsedGisLayerContent("CSV", displayName, fileName, fallbackColor, placemarks, emptyList(), emptyList())
    }

    private fun splitCsvRow(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        line.forEach { ch ->
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    out.add(cur.toString())
                    cur.setLength(0)
                }
                else -> cur.append(ch)
            }
        }
        out.add(cur.toString())
        return out
    }

    fun decodeLayerFeatures(layer: MapLayerEntity): ParsedGisLayerContent {
        val raw = layer.featuresJson
        if (raw.isBlank() || raw == "{}") {
            return ParsedGisLayerContent(layer.sourceType, layer.name, layer.fileName, layer.colorHex)
        }
        return runCatching {
            val root = JSONObject(raw)
            val placemarks = mutableListOf<StyledGisPlacemark>()
            root.optJSONArray("placemarks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val la = o.optDouble("la", Double.NaN)
                    val lo = o.optDouble("lo", Double.NaN)
                    if (!isValidLatLng(la, lo)) continue
                    placemarks.add(
                        StyledGisPlacemark(
                            id = o.optString("i", "pm_${layer.id}_$i"),
                            name = o.optString("n", "Pin ${i + 1}"),
                            description = o.optString("d"),
                            lat = la,
                            lng = lo,
                            colorHex = o.optString("c", layer.colorHex).ifBlank { layer.colorHex },
                            iconHint = o.optString("ic", "pin")
                        )
                    )
                }
            }
            val lines = mutableListOf<StyledGisLine>()
            root.optJSONArray("lines")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val pts = decodeCompactPts(o.optJSONArray("p"))
                    if (pts.size >= 2) {
                        lines.add(
                            StyledGisLine(
                                id = o.optString("i", "ln_${layer.id}_$i"),
                                name = o.optString("n", layer.name),
                                colorHex = o.optString("c", layer.colorHex).ifBlank { layer.colorHex },
                                width = o.optDouble("w", 3.0),
                                points = pts
                            )
                        )
                    }
                }
            }
            val polygons = mutableListOf<StyledGisPolygon>()
            root.optJSONArray("polygons")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val pts = decodeCompactPts(o.optJSONArray("p"))
                    if (pts.size >= 3) {
                        polygons.add(
                            StyledGisPolygon(
                                id = o.optString("i", "pg_${layer.id}_$i"),
                                name = o.optString("n", layer.name),
                                strokeColorHex = o.optString("sc", layer.colorHex).ifBlank { layer.colorHex },
                                fillColorHex = o.optString("fc", layer.colorHex).ifBlank { layer.colorHex },
                                points = pts
                            )
                        )
                    }
                }
            }
            ParsedGisLayerContent(layer.sourceType, layer.name, layer.fileName, layer.colorHex, placemarks, lines, polygons)
        }.getOrElse {
            ParsedGisLayerContent(layer.sourceType, layer.name, layer.fileName, layer.colorHex)
        }
    }

    private fun decodeCompactPts(arr: JSONArray?): List<BoundaryPoint> {
        if (arr == null) return emptyList()
        val out = mutableListOf<BoundaryPoint>()
        for (i in 0 until arr.length()) {
            val pair = arr.optJSONArray(i) ?: continue
            val la = pair.optDouble(0, Double.NaN)
            val lo = pair.optDouble(1, Double.NaN)
            if (isValidLatLng(la, lo)) out.add(BoundaryPoint(la, lo))
        }
        return out
    }

    /** Export a single layer entity to Google Earth-compatible KML. */
    fun buildLayerKml(layer: MapLayerEntity): String {
        val content = decodeLayerFeatures(layer)
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<kml xmlns="http://www.opengis.net/kml/2.2">""")
            appendLine("  <Document>")
            appendLine("    <name>${esc(layer.name)}</name>")
            appendLayerPlacemarksXml(this, layer.name, layer.colorHex, content, indent = "    ")
            appendLine("  </Document>")
            appendLine("</kml>")
        }
    }

    /** Export a folder and all nested subfolders & layers recursively as a structured Google Earth KML. */
    fun buildFolderKml(
        rootFolder: MapFolderEntity,
        allFolders: List<MapFolderEntity>,
        allLayers: List<MapLayerEntity>,
        extraBeatPoints: Map<String, Pair<String, List<BoundaryPoint>>> = emptyMap()
    ): String {
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<kml xmlns="http://www.opengis.net/kml/2.2">""")
            appendLine("  <Document>")
            appendLine("    <name>${esc(rootFolder.name)}</name>")
            appendFolderXml(this, rootFolder, allFolders, allLayers, extraBeatPoints, indent = "    ", visited = mutableSetOf())
            appendLine("  </Document>")
            appendLine("</kml>")
        }
    }

    private fun appendFolderXml(
        sb: StringBuilder,
        folder: MapFolderEntity,
        allFolders: List<MapFolderEntity>,
        allLayers: List<MapLayerEntity>,
        extraBeatPoints: Map<String, Pair<String, List<BoundaryPoint>>>,
        indent: String,
        visited: MutableSet<String>
    ) {
        if (!visited.add(folder.id)) return
        sb.appendLine("$indent<Folder>")
        sb.appendLine("$indent  <name>${esc(folder.name)}</name>")
        val extra = extraBeatPoints[folder.id]
        if (extra != null && extra.second.size >= 2) {
            val (cHex, pts) = extra
            val lineCol = hexToKmlColor(cHex, "ff")
            val fillCol = hexToKmlColor(cHex, "38")
            val isPoly = pts.size >= 3
            val closed = if (isPoly && pts.first() != pts.last()) pts + pts.first() else pts
            val coords = closed.joinToString(" ") { "${it.lng},${it.lat},0" }
            sb.appendLine("$indent  <Placemark>")
            sb.appendLine("$indent    <name>${esc("${folder.name} બોર્ડર")}</name>")
            sb.appendLine("$indent    <Style><LineStyle><color>$lineCol</color><width>3</width></LineStyle><PolyStyle><color>$fillCol</color></PolyStyle></Style>")
            if (isPoly) {
                sb.appendLine("$indent    <Polygon><outerBoundaryIs><LinearRing><coordinates>$coords</coordinates></LinearRing></outerBoundaryIs></Polygon>")
            } else {
                sb.appendLine("$indent    <LineString><tessellate>1</tessellate><coordinates>$coords</coordinates></LineString>")
            }
            sb.appendLine("$indent  </Placemark>")
        }
        allLayers.filter { it.folderId == folder.id }.forEach { lyr ->
            appendLayerPlacemarksXml(sb, lyr.name, lyr.colorHex, decodeLayerFeatures(lyr), "$indent  ")
        }
        allFolders.filter { it.parentId == folder.id }.forEach { child ->
            appendFolderXml(sb, child, allFolders, allLayers, extraBeatPoints, "$indent  ", visited)
        }
        sb.appendLine("$indent</Folder>")
    }

    private fun appendLayerPlacemarksXml(
        sb: StringBuilder,
        layerName: String,
        fallbackColor: String,
        content: ParsedGisLayerContent,
        indent: String
    ) {
        content.placemarks.forEach { pm ->
            val col = hexToKmlColor(pm.colorHex.ifBlank { fallbackColor }, "ff")
            sb.appendLine("$indent<Placemark>")
            sb.appendLine("$indent  <name>${esc(pm.name)}</name>")
            if (pm.description.isNotBlank()) sb.appendLine("$indent  <description>${esc(pm.description)}</description>")
            sb.appendLine("$indent  <Style><IconStyle><color>$col</color></IconStyle></Style>")
            sb.appendLine("$indent  <Point><coordinates>${pm.lng},${pm.lat},0</coordinates></Point>")
            sb.appendLine("$indent</Placemark>")
        }
        content.lines.forEach { ln ->
            if (ln.points.size >= 2) {
                val col = hexToKmlColor(ln.colorHex.ifBlank { fallbackColor }, "ff")
                val coords = ln.points.joinToString(" ") { "${it.lng},${it.lat},0" }
                sb.appendLine("$indent<Placemark>")
                sb.appendLine("$indent  <name>${esc(ln.name.ifBlank { layerName })}</name>")
                sb.appendLine("$indent  <Style><LineStyle><color>$col</color><width>${ln.width}</width></LineStyle></Style>")
                sb.appendLine("$indent  <LineString><tessellate>1</tessellate><coordinates>$coords</coordinates></LineString>")
                sb.appendLine("$indent</Placemark>")
            }
        }
        content.polygons.forEach { pg ->
            if (pg.points.size >= 3) {
                val sc = hexToKmlColor(pg.strokeColorHex.ifBlank { fallbackColor }, "ff")
                val fc = hexToKmlColor(pg.fillColorHex.ifBlank { fallbackColor }, "40")
                val closed = if (pg.points.first() != pg.points.last()) pg.points + pg.points.first() else pg.points
                val coords = closed.joinToString(" ") { "${it.lng},${it.lat},0" }
                sb.appendLine("$indent<Placemark>")
                sb.appendLine("$indent  <name>${esc(pg.name.ifBlank { layerName })}</name>")
                sb.appendLine("$indent  <Style><LineStyle><color>$sc</color><width>3</width></LineStyle><PolyStyle><color>$fc</color></PolyStyle></Style>")
                sb.appendLine("$indent  <Polygon><outerBoundaryIs><LinearRing><coordinates>$coords</coordinates></LinearRing></outerBoundaryIs></Polygon>")
                sb.appendLine("$indent</Placemark>")
            }
        }
    }

    /** Convert KML AABBGGRR color string to #RRGGBB. */
    private fun kmlColorToHex(raw: String): String? {
        val c = raw.trim().removePrefix("#").lowercase(Locale.US)
        return when (c.length) {
            8 -> {
                val bb = c.substring(2, 4)
                val gg = c.substring(4, 6)
                val rr = c.substring(6, 8)
                "#$rr$gg$bb".uppercase(Locale.US)
            }
            6 -> "#${c.uppercase(Locale.US)}"
            else -> null
        }
    }

    private fun normalizeHex(raw: String?): String? {
        if (raw.isNullOrBlank() || raw == "null") return null
        val c = raw.trim().removePrefix("#")
        return if (c.length == 6 && c.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            "#${c.uppercase(Locale.US)}"
        } else null
    }

    private fun hexToKmlColor(hex: String, alphaHex: String = "ff"): String {
        val clean = hex.trim().removePrefix("#")
        if (clean.length != 6) return "${alphaHex}37afd4"
        return "$alphaHex${clean.substring(4, 6)}${clean.substring(2, 4)}${clean.substring(0, 2)}".lowercase(Locale.US)
    }

    private fun inferIconHint(name: String, desc: String, href: String): String {
        val s = "$name $desc $href".lowercase(Locale.US)
        return when {
            s.contains("water") || s.contains("પાણી") || s.contains("તળાવ") || s.contains("ડૅમ") -> "water"
            s.contains("fire") || s.contains("આગ") || s.contains("ફાયર") -> "fire"
            s.contains("lion") || s.contains("સિંહ") || s.contains("animal") || s.contains("paw") -> "animal"
            s.contains("tree") || s.contains("વૃક્ષ") || s.contains("forest") || s.contains("જંગલ") -> "tree"
            s.contains("camp") || s.contains("naka") || s.contains("નાકા") || s.contains("check") -> "camp"
            s.contains("flag") || s.contains("border") || s.contains("થાંભલો") || s.contains("pillar") -> "flag"
            else -> "pin"
        }
    }

    private fun parseCoordTuples(text: String): List<BoundaryPoint> {
        val out = mutableListOf<BoundaryPoint>()
        text.trim().split(Regex("\\s+")).forEach { token ->
            if (out.size >= MAX_POINTS_PER_FEATURE) return out
            val parts = token.split(",")
            if (parts.size >= 2) {
                val lng = parts[0].toDoubleOrNull()
                val lat = parts[1].toDoubleOrNull()
                if (lat != null && lng != null && isValidLatLng(lat, lng)) {
                    out.add(BoundaryPoint(lat, lng))
                }
            }
        }
        return out
    }

    private fun extractGeoJsonCoords(arr: JSONArray): List<BoundaryPoint> {
        val out = mutableListOf<BoundaryPoint>()
        for (i in 0 until arr.length()) {
            if (out.size >= MAX_POINTS_PER_FEATURE) break
            val pt = arr.optJSONArray(i) ?: continue
            if (pt.length() >= 2) {
                val lng = pt.optDouble(0, Double.NaN)
                val lat = pt.optDouble(1, Double.NaN)
                if (isValidLatLng(lat, lng)) out.add(BoundaryPoint(lat, lng))
            }
        }
        return out
    }

    private fun isValidLatLng(lat: Double, lng: Double): Boolean {
        return lat.isFinite() && lng.isFinite() &&
            lat in -90.0..90.0 && lng in -180.0..180.0 &&
            (lat != 0.0 || lng != 0.0)
    }

    private fun esc(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun stripHtml(raw: String): String = raw
        .replace(Regex("<[^>]*>"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}
