package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.LionCatalogs
import com.example.data.local.LionProfileEntity
import com.example.data.local.LionSightingEntity
import java.io.OutputStream
import java.util.Locale

object LionDossierPdfExporter {

    fun buildWhatsAppLionShareText(
        profile: LionProfileEntity,
        latestSighting: LionSightingEntity?
    ): String = buildString {
        appendLine("🦁 *સિંહની વ્યક્તિગત ઓળખ અને બાયોમેટ્રિક રિપોર્ટ*")
        appendLine("ગુજરાત વન વિભાગ • ગિરનાર અભયારણ્ય (ખોડિયાર રાઉન્ડ)")
        appendLine("━━━━━━━━━━━━━━━━━━━━")
        appendLine("• યુનિક ID: *${profile.id}*")
        appendLine("• સ્થાનિક નામ: *${profile.localName.ifBlank { "અનામી" }}*")
        appendLine("• પ્રાઈડ/ગ્રુપ: ${profile.prideId.ifBlank { "-" }} | લિંગ: ${profile.sex}")
        appendLine("• તંદુરસ્તી: *${profile.healthStatus}*")
        if (profile.radioCollarId.isNotBlank()) {
            val bat = if (profile.collarBatteryPercent >= 0) " (${profile.collarBatteryPercent}%)" else ""
            appendLine("• કોલર/માઈક્રોચિપ ID: ${profile.radioCollarId}$bat")
        }
        appendLine("• ડાબો કાન: ${LionCatalogs.formatEarNotchesGujarati(profile.leftEarNotchMap)}")
        appendLine("• જમણો કાન: ${LionCatalogs.formatEarNotchesGujarati(profile.rightEarNotchMap)}")
        appendLine("• મૂછના ટપકાં (A/B): ડાબી ${profile.whiskerLeftRowA}/${profile.whiskerLeftRowB} | જમણી ${profile.whiskerRightRowA}/${profile.whiskerRightRowB}")
        if (latestSighting != null) {
            appendLine("• છેલ્લું અવલોકન: ${DateTimeHelper.formatDisplayDate(latestSighting.date)} ${latestSighting.time}")
            appendLine("• બીટ: *${latestSighting.beat}* | વર્તણૂક: ${latestSighting.behaviour}")
            if (latestSighting.predationType.isNotBlank() && latestSighting.predationType != "કોઈ નહીં") {
                appendLine("• શિકાર નોંધ: ${latestSighting.predationType}")
            }
            if (latestSighting.isRevenueAlert) {
                appendLine("🚨 *૧૦૦ મીટર રેવન્યુ એરિયા એલર્ટ!*")
            }
            if (latestSighting.latitude != 0.0 || latestSighting.longitude != 0.0) {
                val latStr = String.format(Locale.US, "%.6f", latestSighting.latitude)
                val lngStr = String.format(Locale.US, "%.6f", latestSighting.longitude)
                appendLine("📍 GPS: $latStr, $lngStr")
                appendLine("🗺️ Google Maps: https://maps.google.com/?q=$latStr,$lngStr")
            }
        } else {
            appendLine("• મુખ્ય વિસ્તાર: ${profile.coreTerritory}")
        }
        appendLine("━━━━━━━━━━━━━━━━━━━━")
        append("અધિકૃત વન વિભાગ સંશોધન નોંધ.")
    }

    fun writeOfficialLionDossierPdf(
        context: Context,
        outputStream: OutputStream,
        profile: LionProfileEntity,
        sightings: List<LionSightingEntity>,
        officerName: String
    ) {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 32f
        val contentWidth = (pageWidth - margin * 2).toInt()

        val gujTypeface = try {
            ResourcesCompat.getFont(context, R.font.noto_serif_gujarati) ?: Typeface.SANS_SERIF
        } catch (_: Exception) {
            Typeface.SANS_SERIF
        }

        val headerBg = Paint().apply { color = Color.rgb(20, 59, 39) }
        val accentGold = Paint().apply { color = Color.rgb(200, 125, 30) }
        val cardBg = Paint().apply { color = Color.rgb(244, 248, 244) }
        val alertBg = Paint().apply { color = Color.rgb(255, 218, 214) }
        val borderPaint = Paint().apply {
            color = Color.rgb(183, 214, 191)
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 14.5f
            typeface = Typeface.create(gujTypeface, Typeface.BOLD)
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(252, 233, 200)
            textSize = 9.5f
            typeface = gujTypeface
        }
        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 59, 39)
            textSize = 11.5f
            typeface = Typeface.create(gujTypeface, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(23, 33, 26)
            textSize = 9.5f
            typeface = gujTypeface
        }
        val alertTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(198, 40, 40)
            textSize = 9.5f
            typeface = Typeface.create(gujTypeface, Typeface.BOLD)
        }
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(71, 84, 74)
            textSize = 8.2f
            typeface = gujTypeface
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        fun drawHeader(c: Canvas) {
            c.drawRect(0f, 0f, pageWidth.toFloat(), 84f, headerBg)
            c.drawRect(0f, 84f, pageWidth.toFloat(), 88f, accentGold)
            c.drawText("ગુજરાત વન વિભાગ • ગિરનાર વન્યજીવ અભયારણ્ય (ખોડિયાર રાઉન્ડ)", margin, 26f, subPaint)
            c.drawText("સિંહ ડિજિટલ ઓળખપત્ર અને બાયોમેટ્રિક ડોઝિયર (Official Dossier)", margin, 48f, titlePaint)
            c.drawText(
                "ID: ${profile.id} • ${profile.localName.ifBlank { "અનામી" }} • તારીખ: ${DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso())} • અધિકારી: $officerName",
                margin,
                69f,
                subPaint
            )
        }

        fun drawFooter(c: Canvas, num: Int) {
            c.drawText("Generated by Khodiyar Round • ગુજરાત વન વિભાગ (પાનું $num)", margin, pageHeight - 16f, mutedPaint)
        }

        fun drawWrapped(c: Canvas, text: String, x: Float, y: Float, width: Int, paint: TextPaint): Float {
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.0f)
                .build()
            c.save()
            c.translate(x, y)
            layout.draw(c)
            c.restore()
            return layout.height.toFloat()
        }

        fun startNextPage(): Float {
            drawFooter(canvas, pageNum)
            pdf.finishPage(page)
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            drawHeader(canvas)
            return 104f
        }

        drawHeader(canvas)
        var y = 104f

        // 1. Identity Summary Box
        val identityText = buildString {
            appendLine("યુનિક ID: ${profile.id}    |    સ્થાનિક નામ: ${profile.localName.ifBlank { "-" }}    |    પ્રાઈડ/ગ્રુપ ID: ${profile.prideId.ifBlank { "-" }}")
            appendLine("લિંગ: ${profile.sex}    |    અંદાજિત ઉંમર: ${profile.estimatedAge.ifBlank { "-" }}    |    મુખ્ય વિસ્તાર: ${profile.coreTerritory}")
            val collarInfo = if (profile.radioCollarId.isNotBlank()) {
                val bat = if (profile.collarBatteryPercent >= 0) " (${profile.collarBatteryPercent}%)" else ""
                "${profile.radioCollarId}$bat"
            } else {
                "લાગેલ નથી"
            }
            appendLine("તંદુરસ્તી: ${profile.healthStatus}    |    રેડિયો કોલર/માઈક્રોચિપ: $collarInfo")
            val familyLine = listOfNotNull(
                profile.parentIdsCsv.takeIf { it.isNotBlank() }?.let { "માતા-પિતા: $it" },
                profile.cubIdsCsv.takeIf { it.isNotBlank() }?.let { "બચ્ચા: $it" },
                profile.associatedIdsCsv.takeIf { it.isNotBlank() }?.let { "સાથીદારો: $it" }
            ).joinToString("  |  ").ifBlank { "કોઈ લિંક કરેલ સભ્ય નથી" }
            append("પરિવાર/સાથીદારો: $familyLine")
        }

        val idBoxHeight = 92f
        val boxBg = if (LionCatalogs.isVetAlertHealth(profile.healthStatus)) alertBg else cardBg
        canvas.drawRoundRect(margin, y, pageWidth - margin, y + idBoxHeight, 8f, 8f, boxBg)
        canvas.drawRoundRect(margin, y, pageWidth - margin, y + idBoxHeight, 8f, 8f, borderPaint)
        canvas.drawText("૧. ઓળખ અને આરોગ્ય સારાંશ", margin + 10f, y + 18f, sectionPaint)
        drawWrapped(
            canvas,
            identityText,
            margin + 10f,
            y + 26f,
            contentWidth - 20,
            if (LionCatalogs.isVetAlertHealth(profile.healthStatus)) alertTextPaint else bodyPaint
        )
        y += idBoxHeight + 14f

        // 2. Scientific Biometric Matrix
        canvas.drawText("૨. વૈજ્ઞાનિક બાયોમેટ્રિક મેટ્રિક્સ", margin, y + 12f, sectionPaint)
        y += 18f
        val bioText = buildString {
            appendLine("• ડાબા કાનના કટ: ${LionCatalogs.formatEarNotchesGujarati(profile.leftEarNotchMap)}")
            appendLine("• જમણા કાનના કટ: ${LionCatalogs.formatEarNotchesGujarati(profile.rightEarNotchMap)}")
            appendLine("• મૂછના ટપકાં (Row A / Row B): ડાબી બાજુ = ${profile.whiskerLeftRowA}/${profile.whiskerLeftRowB}  |  જમણી બાજુ = ${profile.whiskerRightRowA}/${profile.whiskerRightRowB}")
            if (profile.whiskerNotes.isNotBlank()) appendLine("• મૂછ પોઝિશન નોંધ: ${profile.whiskerNotes}")
            appendLine("• કાયમી ડાઘ (Scars): ${profile.scarsDesc.ifBlank { "-" }}")
            appendLine("• કેશવાળી (Mane): ${profile.maneDesc.ifBlank { "-" }}    |    પૂંછડી ગુચ્છો: ${profile.tailTuftDesc.ifBlank { "-" }}")
            if (profile.notes.isNotBlank()) append("• વિશેષ નોંધ: ${profile.notes}")
        }
        val bioHeight = drawWrapped(canvas, bioText, margin + 10f, y + 8f, contentWidth - 20, bodyPaint)
        canvas.drawRoundRect(margin, y, pageWidth - margin, y + bioHeight + 16f, 8f, 8f, borderPaint)
        y += bioHeight + 28f

        // 3. Reference Photos Grid (6 slots)
        val photoSlots = profile.allPhotoPaths().filter { it.second.isNotBlank() }
        if (photoSlots.isNotEmpty()) {
            if (y + 190f > pageHeight - 40f) y = startNextPage()
            canvas.drawText("૩. રેફરન્સ ફોટાની ગેલેરી (${photoSlots.size}/6)", margin, y + 12f, sectionPaint)
            y += 18f
            val cols = 3
            val gap = 10f
            val cellW = (contentWidth - gap * (cols - 1)) / cols
            val cellH = 122f

            photoSlots.chunked(cols).forEach { rowSlots ->
                if (y + cellH + 22f > pageHeight - 40f) y = startNextPage()
                rowSlots.forEachIndexed { idx, (label, path) ->
                    val left = margin + idx * (cellW + gap)
                    val destRect = RectF(left, y, left + cellW, y + cellH)
                    canvas.drawRect(destRect, cardBg)
                    canvas.drawRect(destRect, borderPaint)
                    val bmp = LionImageEditorHelper.decodeScaledBitmapFromFile(path, maxDim = 480)
                    if (bmp != null) {
                        val srcRect = centerCropSrcRect(bmp, cellW / cellH)
                        canvas.drawBitmap(bmp, srcRect, destRect, null)
                        bmp.recycle()
                    }
                    canvas.drawText(label, left + 4f, y + cellH + 12f, mutedPaint)
                }
                y += cellH + 24f
            }
        }

        // 4. Sightings & Movement History Table
        if (y + 80f > pageHeight - 40f) y = startNextPage()
        canvas.drawText("૪. અવલોકન અને મૂવમેન્ટ ઇતિહાસ (${sightings.size} નોંધ)", margin, y + 12f, sectionPaint)
        y += 20f
        if (sightings.isEmpty()) {
            canvas.drawText("આ સિંહ માટે હજુ સુધી કોઈ અવલોકન નોંધાયેલ નથી.", margin, y + 12f, mutedPaint)
        } else {
            sightings.take(40).forEachIndexed { index, s ->
                val line = buildString {
                    append("${index + 1}. ${DateTimeHelper.formatDisplayDate(s.date)} ${s.time} | ${s.beat} | વર્તણૂક: ${s.behaviour}")
                    if (s.predationType.isNotBlank() && s.predationType != "કોઈ નહીં") append(" | શિકાર: ${s.predationType}")
                    if (s.latitude != 0.0 || s.longitude != 0.0) {
                        append(String.format(Locale.US, " | GPS: %.5f, %.5f", s.latitude, s.longitude))
                    }
                    if (s.isRevenueAlert) append(" | [૧૦૦m રેવન્યુ એલર્ટ]")
                    if (s.vetAlertFlag) append(" | [વેટ એલર્ટ: ${s.healthAtSighting}]")
                    if (s.aiMatchScore > 0) append(" | AI: ${s.aiMatchScore}%")
                }
                val h = StaticLayout.Builder.obtain(line, 0, line.length, bodyPaint, contentWidth - 16)
                    .build().height.toFloat()
                if (y + h + 14f > pageHeight - 36f) y = startNextPage()
                val bg = if (s.isRevenueAlert || s.vetAlertFlag) alertBg else cardBg
                canvas.drawRoundRect(margin, y, pageWidth - margin, y + h + 10f, 5f, 5f, bg)
                drawWrapped(canvas, line, margin + 8f, y + 5f, contentWidth - 16, bodyPaint)
                y += h + 14f
            }
        }

        drawFooter(canvas, pageNum)
        pdf.finishPage(page)
        pdf.writeTo(outputStream)
        pdf.close()
    }

    private fun centerCropSrcRect(bitmap: Bitmap, targetAspect: Float): Rect {
        val bw = bitmap.width
        val bh = bitmap.height
        val srcAspect = bw.toFloat() / bh.toFloat().coerceAtLeast(1f)
        return if (srcAspect > targetAspect) {
            val cropW = (bh * targetAspect).toInt().coerceIn(1, bw)
            val left = (bw - cropW) / 2
            Rect(left, 0, left + cropW, bh)
        } else {
            val cropH = (bw / targetAspect).toInt().coerceIn(1, bh)
            val top = (bh - cropH) / 2
            Rect(0, top, bw, top + cropH)
        }
    }
}
