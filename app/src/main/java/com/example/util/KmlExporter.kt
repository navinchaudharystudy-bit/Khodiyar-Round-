package com.example.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.data.local.BeatBoundaryEntity
import java.io.File

/**
 * Generates Google Earth compatible KML documents for Beat Borders (with 100m buffer)
 * and Completed Patrol Tracks, and opens them directly via Google Earth / FileProvider.
 */
object KmlExporter {

    private fun esc(value: String): String {
        return value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }

    /**
     * Converts #RRGGBB to KML AABBGGRR color string.
     */
    private fun hexToKmlColor(hex: String, alphaHex: String = "ff"): String {
        val clean = hex.trim().removePrefix("#")
        if (clean.length != 6) return "${alphaHex}346516"
        val r = clean.substring(0, 2)
        val g = clean.substring(2, 4)
        val b = clean.substring(4, 6)
        return "$alphaHex$b$g$r".lowercase()
    }

    fun buildBeatBoundaryKml(entity: BeatBoundaryEntity): String {
        val polygons = GeoFenceMultiLayerExtensions.getAllPolygonsForBoundary(entity)
        val lines = GeoFenceMultiLayerExtensions.decodePointListsJson(entity.lineStringsJson)
        val primary = polygons.firstOrNull().orEmpty()
        val buffer = if (primary.size >= 3) {
            GeoFenceAndBoundaryEngine.buildOutwardBufferPolygon(
                primary,
                GeoFenceAndBoundaryEngine.REVENUE_BUFFER_METERS
            )
        } else emptyList()

        val lineColor = hexToKmlColor(entity.colorHex, "ff")
        val fillColor = hexToKmlColor(entity.colorHex, "38")

        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<kml xmlns="http://www.opengis.net/kml/2.2">""")
            appendLine("  <Document>")
            appendLine("    <name>${esc("ગિરનાર - ${entity.beatName}")}</name>")
            appendLine("    <Style id=\"beatStyle\">")
            appendLine("      <LineStyle><color>$lineColor</color><width>4</width></LineStyle>")
            appendLine("      <PolyStyle><color>$fillColor</color></PolyStyle>")
            appendLine("    </Style>")
            appendLine("    <Style id=\"bufferStyle\">")
            appendLine("      <LineStyle><color>ff2626dc</color><width>2.5</width></LineStyle>")
            appendLine("      <PolyStyle><color>1c2626dc</color></PolyStyle>")
            appendLine("    </Style>")

            polygons.forEachIndexed { idx, poly ->
                if (poly.size >= 3) {
                    val closed = if (poly.first() == poly.last()) poly else poly + poly.first()
                    val coords = closed.joinToString(" ") { "${it.lng},${it.lat},0" }
                    appendLine("    <Placemark>")
                    appendLine("      <name>${esc("${entity.beatName} બોર્ડર #${idx + 1}")}</name>")
                    appendLine("      <styleUrl>#beatStyle</styleUrl>")
                    appendLine("      <Polygon><outerBoundaryIs><LinearRing><coordinates>$coords</coordinates></LinearRing></outerBoundaryIs></Polygon>")
                    appendLine("    </Placemark>")
                }
            }

            if (buffer.size >= 3) {
                val closedBuf = if (buffer.first() == buffer.last()) buffer else buffer + buffer.first()
                val bufCoords = closedBuf.joinToString(" ") { "${it.lng},${it.lat},0" }
                appendLine("    <Placemark>")
                appendLine("      <name>${esc("${entity.beatName} - 100m રેવન્યુ બફર ઝોન")}</name>")
                appendLine("      <styleUrl>#bufferStyle</styleUrl>")
                appendLine("      <Polygon><outerBoundaryIs><LinearRing><coordinates>$bufCoords</coordinates></LinearRing></outerBoundaryIs></Polygon>")
                appendLine("    </Placemark>")
            }

            lines.forEachIndexed { idx, ls ->
                if (ls.size >= 2) {
                    val coords = ls.joinToString(" ") { "${it.lng},${it.lat},0" }
                    appendLine("    <Placemark>")
                    appendLine("      <name>${esc("${entity.beatName} લાઇન #${idx + 1}")}</name>")
                    appendLine("      <styleUrl>#beatStyle</styleUrl>")
                    appendLine("      <LineString><tessellate>1</tessellate><coordinates>$coords</coordinates></LineString>")
                    appendLine("    </Placemark>")
                }
            }

            appendLine("  </Document>")
            appendLine("</kml>")
        }
    }

    fun openBeatInGoogleEarth(context: Context, entity: BeatBoundaryEntity): Result<Unit> {
        val safeName = entity.beatName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "beat" }
        val fileName = "girnar_${safeName}_${entity.id}.kml"
        return openKmlInGoogleEarth(context, fileName, buildBeatBoundaryKml(entity))
    }

    fun openPatrolInGoogleEarth(context: Context, record: SmartPatrolRecord): Result<Unit> {
        val fileName = "patrol_${record.patrolId.take(12)}.kml"
        return openKmlInGoogleEarth(context, fileName, SmartPatrolExportEngine.buildKmlXml(record))
    }

    fun openKmlInGoogleEarth(
        context: Context,
        fileName: String,
        kmlContent: String
    ): Result<Unit> {
        return runCatching {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, fileName)
            file.writeText(kmlContent, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

            // Prefer Google Earth directly if installed
            val earthIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.google-earth.kml+xml")
                setPackage("com.google.earth")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val pm = context.packageManager
            if (earthIntent.resolveActivity(pm) != null) {
                context.startActivity(earthIntent)
            } else {
                // Fallback to system viewer chooser, then ACTION_SEND
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.google-earth.kml+xml")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                if (viewIntent.resolveActivity(pm) != null) {
                    context.startActivity(Intent.createChooser(viewIntent, "Google Earth / KML ખોલો"))
                } else {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/vnd.google-earth.kml+xml"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "KML ફાઇલ Google Earth માં શેર કરો"))
                }
            }
        }
    }
}
