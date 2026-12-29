package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object SmartPatrolExportEngine {

    fun buildPatrolWhatsAppSummary(record: SmartPatrolRecord): String = buildString {
        val firstEntry = record.segments.firstOrNull()?.entryTime.orEmpty().ifBlank { "-" }
        val lastExit = record.segments.lastOrNull()?.exitTime.orEmpty().ifBlank { "-" }
        appendLine("🇮🇳 ગુજરાત વન વિભાગ — સ્માર્ટ પેટ્રોલિંગ રિપોર્ટ")
        appendLine("🌿 ખોડિયાર રાઉન્ડ - ગિરનાર અભયારણ્ય, જુનાગઢ")
        appendLine("━━━━━━━━━━━━━━━━━━━━")
        appendLine("📅 તારીખ: ${record.date}")
        appendLine("👮 કર્મચારી: ${record.staffName} (${record.role.ifBlank { "વન સ્ટાફ" }})")
        appendLine("📍 બીટ/KML: ${record.beatName}")
        appendLine("🕐 Entry / Exit સમય: $firstEntry થી $lastExit")
        appendLine("⏱ કુલ સમય: ${SmartPatrolEngine.formatDurationGujarati(record.totalDurationMinutes)}")
        appendLine("🥾 કુલ અંતર: ${String.format(Locale.US, "%.2f", record.totalDistanceKm)} km")
        if (record.segments.size > 1) {
            appendLine()
            appendLine("🔀 મલ્ટી-બીટ સેગમેન્ટ્સ:")
            record.segments.forEach { s ->
                appendLine("• ${s.kmlName}: ${s.entryTime}–${s.exitTime} (${s.durationMinutes} મિ., ${String.format(Locale.US, "%.2f", s.distanceKm)} km)")
            }
        }
        if (record.coveredGridIds.isNotEmpty() || record.coveragePercent > 0.0) {
            appendLine("🟩 ગ્રીડ કવરેજ: ${String.format(Locale.US, "%.1f", record.coveragePercent)}% (${record.coveredGridIds.joinToString(", ")})")
        }
        if (record.unpatrolledGridIds.isNotEmpty()) {
            appendLine("⬜ બાકી ગ્રીડ: ${record.unpatrolledGridIds.joinToString(", ")}")
        }
        if (record.stayPoints.isNotEmpty()) {
            appendLine("📌 સ્ટે પોઈન્ટ્સ: ${record.stayPoints.size} (રોકાણ સ્થળ)")
        }
        if (record.observations.isNotEmpty()) {
            appendLine("📷 અવલોકનો / ફોટા: ${record.observations.size}")
        }
        if (record.boundaryAlerts.isNotEmpty()) {
            appendLine("⚠️ બોર્ડર એલર્ટ્સ: ${record.boundaryAlerts.size}")
        }
        if (record.integrityFlag) {
            appendLine("🚩 Integrity Flag: ${record.integrityReason}")
        }
        appendLine("━━━━━━━━━━━━━━━━━━━━")
        append("પ્રતિ: માન. વનપાલશ્રી / RFO શ્રી, ખોડિયાર રાઉન્ડ.")
    }

    fun writePatrolPdfReport(
        context: Context,
        outputStream: OutputStream,
        record: SmartPatrolRecord
    ) {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 34f
        val contentWidth = (pageWidth - margin * 2).toInt()

        val gujaratiTypeface = try {
            ResourcesCompat.getFont(context, R.font.noto_serif_gujarati) ?: Typeface.SANS_SERIF
        } catch (_: Exception) {
            Typeface.SANS_SERIF
        }

        val bannerPaint = Paint().apply { color = Color.rgb(20, 59, 39) }
        val cardBgPaint = Paint().apply { color = Color.rgb(240, 247, 242) }
        val alertBgPaint = Paint().apply { color = Color.rgb(255, 238, 238) }
        val linePaint = Paint().apply { color = Color.rgb(185, 208, 190); strokeWidth = 0.8f }
        val signLinePaint = Paint().apply { color = Color.rgb(30, 55, 40); strokeWidth = 1f }

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 14.5f; typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(216, 243, 220); textSize = 9.5f; typeface = gujaratiTypeface
        }
        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 59, 39); textSize = 11f; typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(25, 35, 28); textSize = 9.5f; typeface = gujaratiTypeface
        }
        val alertTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(180, 30, 30); textSize = 9.5f; typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas: Canvas = page.canvas

        fun drawBanner(c: Canvas) {
            c.drawRect(0f, 0f, pageWidth.toFloat(), 76f, bannerPaint)
            c.drawText("ગુજરાત વન વિભાગ • ખોડિયાર રાઉન્ડ (ગિરનાર અભયારણ્ય, જુનાગઢ)", margin, 25f, subPaint)
            c.drawText("સત્તાવાર સ્માર્ટ પેટ્રોલિંગ GIS રિપોર્ટ", margin, 47f, titlePaint)
            c.drawText("Patrol ID: ${record.patrolId}  •  તારીખ: ${record.date}  •  સિંક: ${record.syncStatus}", margin, 65f, subPaint)
        }

        drawBanner(canvas)
        var y = 92f

        fun ensureSpace(height: Float) {
            if (y + height > pageHeight - 90f) {
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                drawBanner(canvas)
                y = 92f
            }
        }

        fun drawParagraph(text: String, paint: TextPaint = bodyPaint) {
            if (text.isBlank()) return
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2.5f, 1f).build()
            ensureSpace(layout.height + 6f)
            canvas.save()
            canvas.translate(margin, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 6f
        }

        // Summary box
        canvas.drawRect(margin, y, pageWidth - margin, y + 66f, cardBgPaint)
        val firstEntry = record.segments.firstOrNull()?.entryTime.orEmpty().ifBlank { "-" }
        val lastExit = record.segments.lastOrNull()?.exitTime.orEmpty().ifBlank { "-" }
        canvas.drawText("કર્મચારી: ${record.staffName} (${record.role.ifBlank { "-" }})", margin + 10f, y + 18f, headingPaint)
        canvas.drawText("બીટ / KML: ${record.beatName}   |   Entry/Exit: $firstEntry થી $lastExit", margin + 10f, y + 36f, bodyPaint)
        canvas.drawText(
            "કુલ અંતર: ${String.format(Locale.US, "%.2f", record.totalDistanceKm)} km   |   કુલ સમય: ${SmartPatrolEngine.formatDurationGujarati(record.totalDurationMinutes)}   |   ગ્રીડ કવરેજ: ${String.format(Locale.US, "%.1f", record.coveragePercent)}%",
            margin + 10f,
            y + 54f,
            bodyPaint
        )
        y += 78f

        if (record.integrityFlag) {
            ensureSpace(32f)
            canvas.drawRect(margin, y, pageWidth - margin, y + 26f, alertBgPaint)
            canvas.drawText("🚩 Integrity Flag: ${record.integrityReason}", margin + 10f, y + 17f, alertTextPaint)
            y += 34f
        }

        // Multi-beat segments
        drawParagraph("૧. બીટ / KML સેગમેન્ટ્સ (${record.segments.size})", headingPaint)
        if (record.segments.isEmpty()) {
            drawParagraph("• કોઈ સેગમેન્ટ નોંધ નથી.")
        } else {
            record.segments.forEachIndexed { i, seg ->
                val grids = if (seg.gridIdsCovered.isNotEmpty()) " | ગ્રીડ: ${seg.gridIdsCovered.joinToString(", ")}" else ""
                drawParagraph("${i + 1}. ${seg.kmlName} — ${seg.entryTime} થી ${seg.exitTime} (${seg.durationMinutes} મિનિટ, ${String.format(Locale.US, "%.2f", seg.distanceKm)} km)$grids")
            }
        }
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint); y += 10f

        // Grid coverage
        drawParagraph("૨. 2x2 કિ.મી. ગ્રીડ કવરેજ", headingPaint)
        drawParagraph("• કવર થયેલી ગ્રીડ (${record.coveredGridIds.size}): ${record.coveredGridIds.joinToString(", ").ifBlank { "કોઈ ગ્રીડ નથી" }}")
        drawParagraph("• બાકી / અણ-કવર થયેલી ગ્રીડ (${record.unpatrolledGridIds.size}): ${record.unpatrolledGridIds.joinToString(", ").ifBlank { "-" }}")
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint); y += 10f

        // Stay points
        drawParagraph("૩. સ્ટે પોઈન્ટ્સ (${record.stayPoints.size})", headingPaint)
        if (record.stayPoints.isEmpty()) {
            drawParagraph("• કોઈ 5+ મિનિટનું રોકાણ નોંધાયું નથી.")
        } else {
            record.stayPoints.forEachIndexed { i, st ->
                drawParagraph("${i + 1}. ${st.startTime}–${st.endTime} (${st.durationMinutes} મિનિટ) • GPS: ${String.format(Locale.US, "%.5f, %.5f", st.lat, st.lng)} • ${st.note}")
            }
        }
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint); y += 10f

        // Observations
        drawParagraph("૪. ફિલ્ડ અવલોકનો / ફોટા (${record.observations.size})", headingPaint)
        if (record.observations.isEmpty()) {
            drawParagraph("• કોઈ અવલોકન નોંધાયું નથી.")
        } else {
            record.observations.forEachIndexed { i, obs ->
                drawParagraph("${i + 1}. [${obs.timestamp}] ${obs.category}: ${obs.note} (GPS: ${String.format(Locale.US, "%.5f, %.5f", obs.lat, obs.lng)})")
            }
        }

        if (record.boundaryAlerts.isNotEmpty()) {
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint); y += 10f
            drawParagraph("૫. રેવન્યુ બોર્ડર એલર્ટ્સ (${record.boundaryAlerts.size})", headingPaint)
            record.boundaryAlerts.take(10).forEach { a ->
                drawParagraph("• [${a.timestamp}] ${a.kmlName}: ${a.message}")
            }
        }

        // Official Signature Block (Forester & RFO)
        val signY = (pageHeight - 54f).coerceAtLeast(y + 34f)
        canvas.drawLine(margin, signY, margin + 175f, signY, signLinePaint)
        canvas.drawText("વનપાલશ્રીની સહી (Forester)", margin + 12f, signY + 15f, headingPaint)

        canvas.drawLine(pageWidth - margin - 175f, signY, pageWidth - margin, signY, signLinePaint)
        canvas.drawText("RFO શ્રીની સહી (Range Officer)", pageWidth - margin - 165f, signY + 15f, headingPaint)

        canvas.drawText("Generated by Khodiyar Round • પાનું $pageNum", margin, pageHeight - 18f, bodyPaint)

        pdf.finishPage(page)
        pdf.writeTo(outputStream)
        pdf.close()
    }

    fun buildGpxXml(record: SmartPatrolRecord): String {
        val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<gpx version="1.1" creator="Khodiyar Round Forest Smart Patrol GIS" xmlns="http://www.topografix.com/GPX/1/1">""")
            appendLine("  <metadata>")
            appendLine("    <name>${esc("${record.beatName} - ${record.staffName} (${record.date})")}</name>")
            appendLine("  </metadata>")

            record.stayPoints.forEachIndexed { i, st ->
                appendLine("""  <wpt lat="${st.lat}" lon="${st.lng}">""")
                appendLine("    <name>${esc("Stay #${i + 1} (${st.durationMinutes} min)")}</name>")
                appendLine("    <desc>${esc("${st.startTime}-${st.endTime} ${st.note}")}</desc>")
                appendLine("  </wpt>")
            }
            record.observations.forEachIndexed { i, obs ->
                appendLine("""  <wpt lat="${obs.lat}" lon="${obs.lng}">""")
                appendLine("    <name>${esc("${obs.category} #${i + 1}")}</name>")
                appendLine("    <desc>${esc("[${obs.timestamp}] ${obs.note}")}</desc>")
                appendLine("  </wpt>")
            }

            appendLine("  <trk>")
            appendLine("    <name>${esc("${record.beatName} (${String.format(Locale.US, "%.2f", record.totalDistanceKm)} km)")}</name>")
            appendLine("    <trkseg>")
            record.trackPoints.forEach { pt ->
                appendLine("""      <trkpt lat="${pt.lat}" lon="${pt.lng}">""")
                if (pt.altitude != 0.0) appendLine("        <ele>${String.format(Locale.US, "%.1f", pt.altitude)}</ele>")
                if (pt.timestamp > 0L) appendLine("        <time>${isoFmt.format(Date(pt.timestamp))}</time>")
                appendLine("      </trkpt>")
            }
            appendLine("    </trkseg>")
            appendLine("  </trk>")
            appendLine("</gpx>")
        }
    }

    fun buildKmlXml(record: SmartPatrolRecord): String {
        fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<kml xmlns="http://www.opengis.net/kml/2.2">""")
            appendLine("  <Document>")
            appendLine("    <name>${esc("ખોડિયાર રાઉન્ડ - ${record.beatName} (${record.date})")}</name>")
            appendLine("""    <Style id="trackStyle"><LineStyle><color>ff00894d</color><width>4</width></LineStyle></Style>""")
            appendLine("    <Placemark>")
            appendLine("      <name>${esc("${record.staffName} - ${record.beatName}")}</name>")
            appendLine("      <styleUrl>#trackStyle</styleUrl>")
            appendLine("      <LineString><tessellate>1</tessellate><coordinates>")
            appendLine(
                record.trackPoints.joinToString(" ") { p ->
                    String.format(Locale.US, "%.6f,%.6f,%.1f", p.lng, p.lat, p.altitude)
                }
            )
            appendLine("      </coordinates></LineString>")
            appendLine("    </Placemark>")

            record.trackPoints.firstOrNull()?.let { start ->
                appendLine("    <Placemark><name>START / ENTRY</name><Point><coordinates>${start.lng},${start.lat},0</coordinates></Point></Placemark>")
            }
            record.trackPoints.lastOrNull()?.let { end ->
                appendLine("    <Placemark><name>END / EXIT</name><Point><coordinates>${end.lng},${end.lat},0</coordinates></Point></Placemark>")
            }
            record.stayPoints.forEachIndexed { i, st ->
                appendLine("    <Placemark><name>${esc("Stay #${i + 1} (${st.durationMinutes} min)")}</name><description>${esc("${st.startTime}-${st.endTime} ${st.note}")}</description><Point><coordinates>${st.lng},${st.lat},0</coordinates></Point></Placemark>")
            }
            record.observations.forEachIndexed { i, o ->
                appendLine("    <Placemark><name>${esc("${o.category} #${i + 1}")}</name><description>${esc("[${o.timestamp}] ${o.note}")}</description><Point><coordinates>${o.lng},${o.lat},0</coordinates></Point></Placemark>")
            }
            appendLine("  </Document>")
            appendLine("</kml>")
        }
    }

    fun shareExportFile(
        context: Context,
        fileName: String,
        content: String,
        mimeType: String,
        chooserTitle: String
    ): Result<Unit> {
        return runCatching {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, fileName)
            file.writeText(content, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        }
    }
}
