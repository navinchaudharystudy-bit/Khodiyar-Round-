package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.local.GpsDailyReportEntity
import com.example.data.local.StaffGpsLocationEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Official Gujarat Forest Department export & sharing suite for 24x7 Staff GPS Tracking:
 * PDF (A4 + Vanpal signature), Excel (.xlsx), CSV (UTF-8 BOM), KML, GeoJSON, and WhatsApp.
 * Strictly strips raw markdown asterisks from all outputs.
 */
object StaffGpsExportEngine {

    private const val COLOR_PRIMARY = 0xFF14452F.toInt()
    private const val COLOR_GOLD = 0xFFB48A2D.toInt()
    private const val COLOR_BG = 0xFFF8FAFC.toInt()
    private const val COLOR_BORDER = 0xFFD9E2DE.toInt()
    private const val COLOR_SLATE = 0xFF334155.toInt()
    private const val COLOR_MUTED = 0xFF64748B.toInt()

    private fun exportDir(context: Context): File =
        File(context.cacheDir, "gps_exports").apply { mkdirs() }

    private fun safeFileName(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(50).ifBlank { "khodiyar_gps" }

    fun exportAndSharePdf(
        context: Context,
        report: GpsDailyReportEntity,
        points: List<StaffGpsLocationEntity>,
        officerName: String
    ): Result<File> = runCatching {
        val file = File(exportDir(context), "Khodiyar_GPS_${safeFileName(report.staffId)}_${report.reportDate}.pdf")
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 32f

        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = doc.startPage(pageInfo)
        val c: Canvas = page.canvas

        val bgPaint = Paint().apply { color = Color.WHITE }
        c.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), bgPaint)

        // Official header bar
        val headerPaint = Paint().apply { color = COLOR_PRIMARY }
        c.drawRect(0f, 0f, pageWidth.toFloat(), 96f, headerPaint)
        val goldPaint = Paint().apply { color = COLOR_GOLD }
        c.drawRect(0f, 96f, pageWidth.toFloat(), 101f, goldPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE2EDE7.toInt()
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        c.drawText("ગુજરાત વન વિભાગ — જૂનાગઢ ડિવિઝન, ડુંગર દક્ષિણ રેન્જ", margin, 36f, titlePaint)
        c.drawText("ખોડિયાર રાઉન્ડ, ગિરનાર અભયારણ્ય • 24x7 સ્ટાફ GPS ટ્રેકિંગ રિપોર્ટ", margin, 58f, subPaint)
        c.drawText("રિપોર્ટ તારીખ: ${report.reportDate}  |  વિસ્તાર: ${StaffGpsAnalyticsEngine.stripMarkdownStars(report.beatId)}", margin, 78f, subPaint)

        var y = 128f
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_SLATE
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY
            textSize = 11.5f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val cardPaint = Paint().apply { color = COLOR_BG }
        val strokePaint = Paint().apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }

        // Staff / Scope info box
        c.drawRoundRect(margin, y, pageWidth - margin, y + 72f, 10f, 10f, cardPaint)
        c.drawRoundRect(margin, y, pageWidth - margin, y + 72f, 10f, 10f, strokePaint)
        val scopeLabel = if (report.scope == "TEAM") "સંયુક્ત ટીમ રિપોર્ટ" else "વ્યક્તિગત સ્ટાફ રિપોર્ટ"
        c.drawText("$scopeLabel — ${StaffGpsAnalyticsEngine.stripMarkdownStars(report.staffName)}", margin + 12f, y + 22f, boldPaint)
        c.drawText("હોદ્દો: ${StaffGpsAnalyticsEngine.stripMarkdownStars(report.designation)}   |   બીટ: ${StaffGpsAnalyticsEngine.stripMarkdownStars(report.beatId)}", margin + 12f, y + 42f, bodyPaint)
        c.drawText("સમયગાળો: ${StaffGpsAnalyticsEngine.formatIstDateTime(report.startTimeMillis)} થી ${StaffGpsAnalyticsEngine.formatIstDateTime(report.endTimeMillis)} (IST)", margin + 12f, y + 60f, bodyPaint)

        y += 92f
        c.drawText("મુખ્ય GPS સારાંશ (Drift Filter: ચોકસાઈ <= 50m, ઝડપ <= 120 km/h)", margin, y, boldPaint)
        y += 12f

        val rows = listOf(
            "કુલ GPS રેકોર્ડ્સ (માન્ય)" to "${report.totalRecords} (${report.validRecords} માન્ય)",
            "કુલ અંતર (km)" to String.format(Locale.US, "%.2f km", report.totalDistanceKm),
            "હલનચલન સમય (Movement)" to StaffGpsAnalyticsEngine.formatDuration(report.movementDurationMinutes),
            "ટ્રેક કરેલ કુલ ગાળો (Tracked Span)" to StaffGpsAnalyticsEngine.formatDuration(report.trackedSpanMinutes),
            "પ્રથમ લોકેશન (Decimal)" to StaffGpsAnalyticsEngine.formatDecimal(report.firstLat, report.firstLng),
            "પ્રથમ લોકેશન (DMS)" to StaffGpsAnalyticsEngine.formatDms(report.firstLat, report.firstLng),
            "છેલ્લું લોકેશન (Decimal)" to StaffGpsAnalyticsEngine.formatDecimal(report.lastLat, report.lastLng),
            "છેલ્લું લોકેશન (DMS)" to StaffGpsAnalyticsEngine.formatDms(report.lastLat, report.lastLng),
            "છેલ્લો સિંક સમય" to StaffGpsAnalyticsEngine.formatIstDateTime(report.lastSyncAt),
            "સરેરાશ ચોકસાઈ" to String.format(Locale.US, "%.1f m", report.avgAccuracyMeters),
            "ઓફલાઇન રેકોર્ડ્સ" to "${report.offlineRecordsCount}",
            "ખૂટતા અંતરાલ (>10 મિ.)" to "${report.missingIntervalsCount}",
            "સ્ટોપેજ (>20 મિ. / 30m)" to "${report.stoppageCount}",
            "બીટ બહાર એલર્ટ" to "${report.outOfBeatCount}"
        )

        rows.forEachIndexed { idx, (label, value) ->
            if (idx % 2 == 0) {
                c.drawRect(margin, y, pageWidth - margin, y + 22f, cardPaint)
            }
            c.drawRect(margin, y, pageWidth - margin, y + 22f, strokePaint)
            c.drawText(label, margin + 8f, y + 15f, bodyPaint)
            c.drawText(StaffGpsAnalyticsEngine.stripMarkdownStars(value), 255f, y + 15f, boldPaint.apply { textSize = 10f })
            y += 22f
        }

        // Honest disclaimer note
        y += 16f
        val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 8.8f
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        }
        c.drawText("નોંધ: 'ટ્રેક કરેલ ગાળો' એ GPS સિગ્નલ મળ્યાનો સમય છે, તેને સીધી ફરજની અવધિ ન ગણવી.", margin, y, notePaint)
        c.drawText("ખૂટતા GPS અંતરાલ નેટવર્ક અથવા બેટરીના કારણે હોઈ શકે છે; તે ગેરહાજરીનો પુરાવો નથી.", margin, y + 14f, notePaint)

        // Compact recent coordinates preview table
        val samplePoints = points.sortedByDescending { it.timestamp }.take(12)
        if (samplePoints.isNotEmpty() && y + 40f < 730f) {
            y += 32f
            boldPaint.textSize = 10.5f
            c.drawText("તાજેતરના GPS પોઈન્ટ્સ (મહત્તમ 12)", margin, y, boldPaint)
            y += 10f
            samplePoints.forEach { pt ->
                if (y > 745f) return@forEach
                val line = "${StaffGpsAnalyticsEngine.formatIstTime(pt.timestamp)}  |  ${StaffGpsAnalyticsEngine.stripMarkdownStars(pt.staffName).take(14)}  |  ${String.format(Locale.US, "%.5f, %.5f", pt.latitude, pt.longitude)}  |  ±${pt.accuracy.toInt()}m  |  ${pt.batteryLevel}%"
                c.drawText(line, margin + 4f, y + 12f, bodyPaint.apply { textSize = 8.5f })
                y += 15f
            }
        }

        // Official signature footer
        c.drawLine(margin, 770f, pageWidth - margin, 770f, goldPaint)
        bodyPaint.textSize = 9.5f
        c.drawText("તૈયાર કરનાર: ${officerName.ifBlank { "વનપાલશ્રી" }}", margin, 792f, bodyPaint)
        c.drawText("વનપાલશ્રીની સહી: ________________________", pageWidth - margin - 210f, 792f, bodyPaint)
        c.drawText("ખોડિયાર રાઉન્ડ, ગિરનાર અભયારણ્ય (જૂનાગઢ) • જનરેટ સમય: ${StaffGpsAnalyticsEngine.formatIstDateTime(System.currentTimeMillis())} IST", margin, 814f, notePaint)

        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        shareFile(context, file, "application/pdf", "PDF રિપોર્ટ શેર કરો")
        file
    }

    fun exportAndShareXlsx(
        context: Context,
        report: GpsDailyReportEntity,
        points: List<StaffGpsLocationEntity>
    ): Result<File> = runCatching {
        val file = File(exportDir(context), "Khodiyar_GPS_${safeFileName(report.staffId)}_${report.reportDate}.xlsx")
        val headers = listOf("સમય (IST)", "સ્ટાફ", "હોદ્દો", "બીટ", "Latitude", "Longitude", "DMS", "ચોકસાઈ(m)", "ઝડપ(km/h)", "બેટરી%", "નેટવર્ક", "સિંક", "Drift")
        val dataRows = points.sortedBy { it.timestamp }.map { p ->
            listOf(
                StaffGpsAnalyticsEngine.formatIstDateTime(p.timestamp),
                StaffGpsAnalyticsEngine.stripMarkdownStars(p.staffName),
                StaffGpsAnalyticsEngine.stripMarkdownStars(p.designation),
                StaffGpsAnalyticsEngine.stripMarkdownStars(p.beatId),
                String.format(Locale.US, "%.6f", p.latitude),
                String.format(Locale.US, "%.6f", p.longitude),
                StaffGpsAnalyticsEngine.formatDms(p.latitude, p.longitude),
                String.format(Locale.US, "%.1f", p.accuracy),
                String.format(Locale.US, "%.1f", p.speed * 3.6f),
                p.batteryLevel.toString(),
                p.networkStatus,
                p.syncStatus,
                if (p.isDriftFiltered) "YES" else "NO"
            )
        }
        val allRows = listOf(
            listOf("ગુજરાત વન વિભાગ — ખોડિયાર રાઉન્ડ, ગિરનાર અભયારણ્ય • 24x7 સ્ટાફ GPS રિપોર્ટ"),
            listOf("તારીખ: ${report.reportDate}", "સ્ટાફ/ટીમ: ${report.staffName}", "અંતર: ${String.format(Locale.US, "%.2f", report.totalDistanceKm)} km", "રેકોર્ડ્સ: ${report.totalRecords}"),
            emptyList(),
            headers
        ) + dataRows + listOf(
            emptyList(),
            listOf("નોંધ: ખૂટતા GPS અંતરાલ એ ગેરહાજરીનો પુરાવો નથી."),
            listOf("વનપાલશ્રીની સહી: ________________________")
        )
        writeMinimalXlsx(file, allRows)
        shareFile(context, file, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Excel (.xlsx) શેર કરો")
        file
    }

    fun exportAndShareCsv(
        context: Context,
        report: GpsDailyReportEntity,
        points: List<StaffGpsLocationEntity>
    ): Result<File> = runCatching {
        val file = File(exportDir(context), "Khodiyar_GPS_${safeFileName(report.staffId)}_${report.reportDate}.csv")
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("Timestamp_IST,StaffName,Designation,Beat,Latitude,Longitude,DMS,Accuracy_m,Speed_kmh,Heading,Altitude_m,Battery_Pct,Network,SyncStatus,DriftFiltered")
        points.sortedBy { it.timestamp }.forEach { p ->
            fun esc(v: String) = "\"" + v.replace("\"", "\"\"") + "\""
            sb.appendLine(
                listOf(
                    esc(StaffGpsAnalyticsEngine.formatIstDateTime(p.timestamp)),
                    esc(StaffGpsAnalyticsEngine.stripMarkdownStars(p.staffName)),
                    esc(StaffGpsAnalyticsEngine.stripMarkdownStars(p.designation)),
                    esc(StaffGpsAnalyticsEngine.stripMarkdownStars(p.beatId)),
                    String.format(Locale.US, "%.6f", p.latitude),
                    String.format(Locale.US, "%.6f", p.longitude),
                    esc(StaffGpsAnalyticsEngine.formatDms(p.latitude, p.longitude)),
                    String.format(Locale.US, "%.1f", p.accuracy),
                    String.format(Locale.US, "%.1f", p.speed * 3.6f),
                    String.format(Locale.US, "%.1f", p.heading),
                    String.format(Locale.US, "%.1f", p.altitude),
                    p.batteryLevel.toString(),
                    p.networkStatus,
                    p.syncStatus,
                    if (p.isDriftFiltered) "YES" else "NO"
                ).joinToString(",")
            )
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        shareFile(context, file, "text/csv", "CSV ફાઇલ શેર કરો")
        file
    }

    fun exportAndShareKml(
        context: Context,
        report: GpsDailyReportEntity,
        points: List<StaffGpsLocationEntity>
    ): Result<File> = runCatching {
        val file = File(exportDir(context), "Khodiyar_GPS_${safeFileName(report.staffId)}_${report.reportDate}.kml")
        val grouped = points.filter { !it.isDriftFiltered }.sortedBy { it.timestamp }.groupBy { it.staffId }
        val kml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?>""")
            append("""<kml xmlns="http://www.opengis.net/kml/2.2"><Document>""")
            append("<name>${xmlEsc("Khodiyar Round GPS - ${report.reportDate}")}</name>")
            grouped.forEach { (sid, list) ->
                if (list.isEmpty()) return@forEach
                val name = StaffGpsAnalyticsEngine.stripMarkdownStars(list.first().staffName.ifBlank { sid })
                val coords = list.joinToString(" ") { "${it.longitude},${it.latitude},${it.altitude}" }
                append("<Placemark><name>${xmlEsc(name)}</name>")
                append("<LineString><tessellate>1</tessellate><coordinates>$coords</coordinates></LineString></Placemark>")
                val first = list.first()
                append("<Placemark><name>${xmlEsc("Start: $name")}</name><Point><coordinates>${first.longitude},${first.latitude},${first.altitude}</coordinates></Point></Placemark>")
                val last = list.last()
                append("<Placemark><name>${xmlEsc("End: $name")}</name><Point><coordinates>${last.longitude},${last.latitude},${last.altitude}</coordinates></Point></Placemark>")
            }
            append("</Document></kml>")
        }
        file.writeText(kml, Charsets.UTF_8)
        shareFile(context, file, "application/vnd.google-earth.kml+xml", "Google Earth KML શેર કરો")
        file
    }

    fun exportAndShareGeoJson(
        context: Context,
        report: GpsDailyReportEntity,
        points: List<StaffGpsLocationEntity>
    ): Result<File> = runCatching {
        val file = File(exportDir(context), "Khodiyar_GPS_${safeFileName(report.staffId)}_${report.reportDate}.geojson")
        val features = JSONArray()
        points.filter { !it.isDriftFiltered }.sortedBy { it.timestamp }.groupBy { it.staffId }.forEach { (sid, list) ->
            if (list.size >= 2) {
                val coords = JSONArray()
                list.forEach { p -> coords.put(JSONArray().put(p.longitude).put(p.latitude).put(p.altitude)) }
                features.put(
                    JSONObject()
                        .put("type", "Feature")
                        .put("properties", JSONObject()
                            .put("staffId", sid)
                            .put("staffName", StaffGpsAnalyticsEngine.stripMarkdownStars(list.first().staffName))
                            .put("beatId", list.first().beatId)
                            .put("reportDate", report.reportDate))
                        .put("geometry", JSONObject().put("type", "LineString").put("coordinates", coords))
                )
            }
        }
        val fc = JSONObject().put("type", "FeatureCollection").put("features", features)
        file.writeText(fc.toString(2), Charsets.UTF_8)
        shareFile(context, file, "application/geo+json", "GeoJSON શેર કરો")
        file
    }

    fun shareWhatsAppSummary(context: Context, report: GpsDailyReportEntity) {
        val raw = buildString {
            appendLine("ગુજરાત વન વિભાગ — ખોડિયાર રાઉન્ડ")
            appendLine("24x7 સ્ટાફ GPS ટ્રેકિંગ રિપોર્ટ")
            appendLine("તારીખ: ${report.reportDate}")
            appendLine("સ્ટાફ/ટીમ: ${report.staffName}")
            appendLine("હોદ્દો: ${report.designation}")
            appendLine("બીટ: ${report.beatId}")
            appendLine("સમયગાળો: ${StaffGpsAnalyticsEngine.formatIstDateTime(report.startTimeMillis)} થી ${StaffGpsAnalyticsEngine.formatIstDateTime(report.endTimeMillis)}")
            appendLine("કુલ GPS રેકોર્ડ્સ: ${report.totalRecords} (માન્ય: ${report.validRecords})")
            appendLine("કુલ અંતર: ${String.format(Locale.US, "%.2f", report.totalDistanceKm)} km")
            appendLine("હલનચલન સમય: ${StaffGpsAnalyticsEngine.formatDuration(report.movementDurationMinutes)}")
            appendLine("ટ્રેક કરેલ ગાળો: ${StaffGpsAnalyticsEngine.formatDuration(report.trackedSpanMinutes)}")
            appendLine("છેલ્લું લોકેશન: ${StaffGpsAnalyticsEngine.formatDecimal(report.lastLat, report.lastLng)}")
            appendLine("સરેરાશ ચોકસાઈ: ${String.format(Locale.US, "%.1f", report.avgAccuracyMeters)} m")
            appendLine("સ્ટોપેજ (>20 મિ.): ${report.stoppageCount} | બીટ બહાર: ${report.outOfBeatCount}")
            appendLine("ખૂટતા અંતરાલ (>10 મિ.): ${report.missingIntervalsCount} (ગેરહાજરીનો પુરાવો નથી)")
        }
        val cleanText = StaffGpsAnalyticsEngine.stripMarkdownStars(raw)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, cleanText)
            setPackage("com.whatsapp")
        }
        val fallback = Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, cleanText)
            },
            "WhatsApp સારાંશ શેર કરો"
        )
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching { context.startActivity(fallback) }
        }
    }

    private fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        }
    }

    private fun xmlEsc(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun writeMinimalXlsx(file: File, rows: List<List<String>>) {
        fun colRef(i: Int): String {
            var n = i
            val b = StringBuilder()
            while (n >= 0) { b.insert(0, ('A'.code + (n % 26)).toChar()); n = n / 26 - 1 }
            return b.toString()
        }
        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            rows.forEachIndexed { rIdx, cols ->
                val r = rIdx + 1
                append("""<row r="$r">""")
                cols.forEachIndexed { cIdx, v ->
                    if (v.isNotEmpty()) {
                        val safe = if (v.first() in listOf('=', '+', '-', '@')) "'$v" else v
                        append("""<c r="${colRef(cIdx)}$r" t="inlineStr"><is><t>${xmlEsc(safe)}</t></is></c>""")
                    }
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }
        val contentTypes = """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>"""
        val rels = """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""
        val wb = """<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="GPS_Report" sheetId="1" r:id="rId1"/></sheets></workbook>"""
        val wbRels = """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>"""

        ZipOutputStream(FileOutputStream(file)).use { zip ->
            fun add(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            add("[Content_Types].xml", contentTypes)
            add("_rels/.rels", rels)
            add("xl/workbook.xml", wb)
            add("xl/_rels/workbook.xml.rels", wbRels)
            add("xl/worksheets/sheet1.xml", sheetXml)
        }
    }
}
