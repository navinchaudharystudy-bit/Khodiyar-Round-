package com.example.ui.forreport

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class ExportedForPngResult(
    val page1Uri: Uri,
    val page2Uri: Uri,
    val page1Name: String,
    val page2Name: String
)

/**
 * Exact A4 (210mm x 297mm) Official Government of Gujarat FOR Renderer & Export Engine.
 * Produces razor-sharp high-resolution bitmaps matching the printed register verbatim:
 *  - Page 1: Points (૧) to (૬) with ref numbers, emblem, bordered 4-col checkbox table, law table, dotted lines
 *  - Page 2: Points (૭) to (૧૧), suspect photo thumbnail, signature image & officer name/designation
 *
 * Exports:
 *  1. 2-page A4 Portrait PDF (`FOR_<guNaNo>_<date>.pdf`)
 *  2. 2 separate crisp PNG files (`FOR_Page1_<guNaNo>.png`, `FOR_Page2_<guNaNo>.png`)
 */
object OfficialForExportEngine {

    // A4 Portrait at 150 DPI (equivalent to crisp scale-2 browser canvas export)
    const val A4_WIDTH_PX = 1240
    const val A4_HEIGHT_PX = 1754
    private const val PDF_PAGE_W = 595
    private const val PDF_PAGE_H = 842
    private const val MARGIN_X = 76f

    private fun gujaratiTypeface(context: Context, bold: Boolean = false): Typeface {
        val base = runCatching { ResourcesCompat.getFont(context, R.font.noto_sans_gujarati) }.getOrNull()
            ?: Typeface.DEFAULT
        return if (bold) Typeface.create(base, Typeface.BOLD) else Typeface.create(base, Typeface.NORMAL)
    }

    private fun makePaint(
        context: Context,
        sizePx: Float,
        color: Int = Color.BLACK,
        bold: Boolean = false,
        align: Paint.Align = Paint.Align.LEFT
    ): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        this.textSize = sizePx
        this.typeface = gujaratiTypeface(context, bold)
        this.textAlign = align
    }

    private fun dottedPaint(strokePx: Float = 2f, color: Int = Color.parseColor("#334155")): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.style = Paint.Style.STROKE
            this.strokeWidth = strokePx
            this.pathEffect = DashPathEffect(floatArrayOf(3f, 5f), 0f)
        }

    private fun borderPaint(strokePx: Float = 2.2f, color: Int = Color.BLACK): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.style = Paint.Style.STROKE
            this.strokeWidth = strokePx
        }

    private fun drawEmblem(context: Context, canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val raw = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.img_gfd_official_logo)
        }.getOrNull()
        if (raw != null) {
            val dest = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
            val clipPath = android.graphics.Path().apply { addOval(dest, android.graphics.Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawBitmap(raw, null, dest, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
            canvas.drawOval(dest, borderPaint(2f, Color.parseColor("#B58D31")))
        }
    }

    private fun drawDottedFieldLine(
        canvas: Canvas,
        label: String,
        value: String,
        xStart: Float,
        xEnd: Float,
        baselineY: Float,
        labelPaint: TextPaint,
        valuePaint: TextPaint,
        dotPaint: Paint
    ) {
        canvas.drawText(label, xStart, baselineY, labelPaint)
        val lw = labelPaint.measureText(label)
        val vxStart = xStart + lw + 10f
        if (vxStart < xEnd - 10f) {
            canvas.drawLine(vxStart, baselineY + 5f, xEnd, baselineY + 5f, dotPaint)
            if (value.isNotBlank()) {
                val avail = (xEnd - vxStart - 8f).coerceAtLeast(10f)
                val trimmed = android.text.TextUtils.ellipsize(
                    value.trim(),
                    valuePaint,
                    avail,
                    android.text.TextUtils.TruncateAt.END
                ).toString()
                canvas.drawText(trimmed, vxStart + 6f, baselineY - 2f, valuePaint)
            }
        }
    }

    private fun drawDottedMultilineSection(
        canvas: Canvas,
        heading: String,
        bodyText: String,
        startY: Float,
        lineCount: Int,
        lineSpacing: Float,
        rightX: Float,
        headingPaint: TextPaint,
        bodyPaint: TextPaint,
        dotPaint: Paint,
        indentX: Float = MARGIN_X + 66f
    ): Float {
        canvas.drawText(heading, MARGIN_X, startY, headingPaint)
        var y = startY + 34f
        val textWidth = (rightX - indentX - 8f).toInt().coerceAtLeast(100)
        val lines = if (bodyText.isNotBlank()) {
            val layout = StaticLayout.Builder.obtain(bodyText.trim(), 0, bodyText.trim().length, bodyPaint, textWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .build()
            List(layout.lineCount) { i ->
                bodyText.trim().substring(layout.getLineStart(i), layout.getLineEnd(i)).trim()
            }
        } else {
            emptyList()
        }

        val totalRows = maxOf(lineCount, lines.size)
        for (i in 0 until totalRows) {
            canvas.drawLine(indentX, y + 6f, rightX, y + 6f, dotPaint)
            val txt = lines.getOrNull(i).orEmpty()
            if (txt.isNotBlank()) {
                canvas.drawText(txt, indentX + 4f, y - 2f, bodyPaint)
            }
            y += lineSpacing
        }
        return y
    }

    /**
     * Renders exact A4 Page 1 (મુદ્દા ૧ થી ૬).
     */
    fun renderPage1Bitmap(context: Context, rec: OfficialForRecord): Bitmap {
        val bmp = Bitmap.createBitmap(A4_WIDTH_PX, A4_HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val rightX = A4_WIDTH_PX - MARGIN_X
        val outerBorder = borderPaint(2.6f, Color.parseColor("#111827"))
        val thinBorder = borderPaint(1.8f, Color.parseColor("#111827"))
        val dotPaint = dottedPaint(1.9f, Color.parseColor("#374151"))

        val refPaint = makePaint(context, 16f, Color.parseColor("#1F2937"))
        val labelBold = makePaint(context, 21f, Color.BLACK, bold = true)
        val labelNormal = makePaint(context, 20f, Color.BLACK)
        val valuePaint = makePaint(context, 20f, Color.parseColor("#0F172A"), bold = false)
        val titlePaint = makePaint(context, 31f, Color.BLACK, bold = true, align = Paint.Align.CENTER)
        val subTitlePaint = makePaint(context, 20f, Color.parseColor("#1F2937"), align = Paint.Align.CENTER)
        val tableHeaderPaint = makePaint(context, 19f, Color.BLACK, bold = true, align = Paint.Align.CENTER)
        val tableCellPaint = makePaint(context, 19f, Color.BLACK, align = Paint.Align.LEFT)
        val smallStampPaint = makePaint(context, 15f, Color.parseColor("#143627"), bold = true)

        // Subtle outer frame
        canvas.drawRect(36f, 36f, A4_WIDTH_PX - 36f, A4_HEIGHT_PX - 36f, outerBorder)

        // Top Reference Lines & Official Emblem
        canvas.drawText(FOR_REF_LINE_1, MARGIN_X, 82f, refPaint)
        canvas.drawText(FOR_REF_LINE_2, MARGIN_X, 106f, refPaint)
        drawEmblem(context, canvas, rightX - 42f, 94f, 40f)

        // Top Metadata Strip: બીટ / રાઉન્ડ / રેંજ / વિભાગ
        var y = 160f
        val colW = (rightX - MARGIN_X - 104f) / 4f
        drawDottedFieldLine(canvas, "બીટ", rec.headerBeat.ifBlank { rec.beatName }, MARGIN_X, MARGIN_X + colW, y, labelNormal, valuePaint, dotPaint)
        drawDottedFieldLine(canvas, "/રાઉન્ડ", rec.headerRound.ifBlank { rec.roundName }, MARGIN_X + colW + 4f, MARGIN_X + colW * 2 + 4f, y, labelNormal, valuePaint, dotPaint)
        drawDottedFieldLine(canvas, "/રેંજ", rec.headerRange.ifBlank { rec.rangeName }, MARGIN_X + colW * 2 + 8f, MARGIN_X + colW * 3 + 8f, y, labelNormal, valuePaint, dotPaint)
        drawDottedFieldLine(canvas, "/વિભાગ", rec.headerDivision.ifBlank { rec.divisionName }, MARGIN_X + colW * 3 + 12f, rightX - 96f, y, labelNormal, valuePaint, dotPaint)

        // ગુના નંબર strip
        y += 42f
        val gnoX = MARGIN_X + 24f
        drawDottedFieldLine(canvas, "ગુના નંબર:-", rec.displayGunaNo(), gnoX, MARGIN_X + 540f, y, labelBold, valuePaint, dotPaint)
        if (rec.isOfficialFor) {
            val badgeRect = RectF(rightX - 240f, y - 28f, rightX, y + 10f)
            canvas.drawRoundRect(badgeRect, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#143627") })
            val bPaint = makePaint(context, 16f, Color.WHITE, bold = true, align = Paint.Align.CENTER)
            canvas.drawText("મંડળી અધિકૃત FOR", badgeRect.centerX(), badgeRect.centerY() + 6f, bPaint)
        } else {
            val badgeRect = RectF(rightX - 240f, y - 28f, rightX, y + 10f)
            canvas.drawRoundRect(badgeRect, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FEF3C7") })
            canvas.drawRoundRect(badgeRect, 18f, 18f, borderPaint(1.5f, Color.parseColor("#B45309")))
            val bPaint = makePaint(context, 15f, Color.parseColor("#92400E"), bold = true, align = Paint.Align.CENTER)
            canvas.drawText("પ્રાથમિક ઘટના", badgeRect.centerX(), badgeRect.centerY() + 5f, bPaint)
        }

        // Center Official Title
        y += 62f
        canvas.drawText("વન ગુનાનો પ્રથમ અહેવાલ", A4_WIDTH_PX / 2f, y, titlePaint)
        canvas.drawLine(A4_WIDTH_PX / 2f - 190f, y + 8f, A4_WIDTH_PX / 2f + 190f, y + 8f, thinBorder)
        y += 32f
        canvas.drawText("(સ્થળ પ્રત)", A4_WIDTH_PX / 2f, y, subTitlePaint)

        // (૧) અ.નં. | તારીખ | ગુનો બન્યાનો સમય
        y += 62f
        drawDottedFieldLine(canvas, "(૧)  અ.નં.", rec.serialNo, MARGIN_X, MARGIN_X + 270f, y, labelBold, valuePaint, dotPaint)
        drawDottedFieldLine(canvas, "તારીખ", rec.dateDmy, MARGIN_X + 286f, MARGIN_X + 640f, y, labelBold, valuePaint, dotPaint)
        drawDottedFieldLine(canvas, "ગુનો બન્યાનો સમય", rec.offenceTime, MARGIN_X + 656f, rightX, y, labelBold, valuePaint, dotPaint)

        // (૨) સ્થાનિક ગુના નંબર અને વિસ્તારની વિગત (2-column grid)
        y += 58f
        val midX = MARGIN_X + 520f
        drawDottedFieldLine(canvas, "(૨)  જિલ્લો:-", rec.district, MARGIN_X, midX - 18f, y, labelBold, valuePaint, dotPaint)
        drawDottedFieldLine(canvas, "બીટનું નામ:-", rec.beatName, midX + 8f, rightX, y, labelBold, valuePaint, dotPaint)

        y += 48f
        drawDottedFieldLine(canvas, "      રાઉન્ડનું નામ:-", rec.roundName, MARGIN_X, midX - 18f, y, labelNormal, valuePaint, dotPaint)
        drawDottedFieldLine(canvas, "રાઉન્ડ ગુના નંબર:-", rec.roundGunaNo, midX + 8f, rightX, y, labelNormal, valuePaint, dotPaint)

        y += 48f
        drawDottedFieldLine(canvas, "      રેંજનું નામ:-", rec.rangeName, MARGIN_X, midX - 18f, y, labelNormal, valuePaint, dotPaint)
        drawDottedFieldLine(canvas, "રેંજ ગુના નંબર:-", rec.rangeGunaNo, midX + 8f, rightX, y, labelNormal, valuePaint, dotPaint)

        y += 48f
        drawDottedFieldLine(canvas, "      વિભાગનું નામ:-", rec.divisionName, MARGIN_X, midX - 18f, y, labelNormal, valuePaint, dotPaint)
        drawDottedFieldLine(canvas, "વિભાગીય ગુના નંબર:-", rec.divisionalGunaNo, midX + 8f, rightX, y, labelNormal, valuePaint, dotPaint)

        // (૩) ગુનાનું સ્થળ
        y += 58f
        val locColW = (rightX - MARGIN_X) / 4f
        drawDottedFieldLine(canvas, "(૩)  ગુનાનું સ્થળ:- કં.નં./સર્વે નં.", rec.compSurveyNo, MARGIN_X, MARGIN_X + locColW * 1.48f, y, labelBold, valuePaint, dotPaint)
        drawDottedFieldLine(canvas, "બીટ", rec.locBeat, MARGIN_X + locColW * 1.5f, MARGIN_X + locColW * 2.4f, y, labelNormal, valuePaint, dotPaint)
        drawDottedFieldLine(canvas, "રાઉન્ડ", rec.locRound, MARGIN_X + locColW * 2.42f, MARGIN_X + locColW * 3.25f, y, labelNormal, valuePaint, dotPaint)
        drawDottedFieldLine(canvas, "રેંજ", rec.locRange, MARGIN_X + locColW * 3.27f, rightX, y, labelNormal, valuePaint, dotPaint)

        y += 46f
        val latText = if (rec.latitude != 0.0) String.format(Locale.US, "%.6f", rec.latitude) else ""
        val lngText = if (rec.longitude != 0.0) String.format(Locale.US, "%.6f", rec.longitude) else ""
        drawDottedFieldLine(canvas, "      G.P.S પોઈન્ટ:", rec.gpsPoint, MARGIN_X, MARGIN_X + 380f, y, labelNormal, valuePaint, dotPaint)
        drawDottedFieldLine(canvas, "અક્ષાંસ (Lat):", latText, MARGIN_X + 396f, MARGIN_X + 745f, y, labelNormal, valuePaint, dotPaint)
        drawDottedFieldLine(canvas, "રેખાંશ (Lng):", lngText, MARGIN_X + 760f, rightX, y, labelNormal, valuePaint, dotPaint)

        // (૪) ગુનાની ટૂંકમાં વિગત (Bordered 4-column table with checkboxes)
        y += 60f
        canvas.drawText("(૪)  ગુનાની ટૂંકમાં વિગત:-", MARGIN_X, y, labelBold)
        y += 22f
        val tableW = rightX - MARGIN_X
        val cellW = tableW / 4f
        val rowH = 54f
        val tableTop = y
        val tableBottom = tableTop + rowH * 3

        canvas.drawRect(MARGIN_X, tableTop, rightX, tableBottom, outerBorder)
        for (c in 1..3) {
            val cx = MARGIN_X + cellW * c
            canvas.drawLine(cx, tableTop, cx, tableBottom, thinBorder)
        }
        for (r in 1..2) {
            val ry = tableTop + rowH * r
            canvas.drawLine(MARGIN_X, ry, rightX, ry, thinBorder)
        }

        val checkFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#143627") }
        val checkTick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeWidth = 3f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        FOR_OFFENCE_GRID_ROWS.forEachIndexed { rIdx, items ->
            val ry = tableTop + rIdx * rowH
            items.forEachIndexed { cIdx, item ->
                val cx = MARGIN_X + cIdx * cellW
                val selected = rec.offenceTypes.contains(item)
                val boxSize = 24f
                val bx = cx + 14f
                val by = ry + (rowH - boxSize) / 2f
                val boxRect = RectF(bx, by, bx + boxSize, by + boxSize)
                if (selected) {
                    canvas.drawRoundRect(boxRect, 4f, 4f, checkFill)
                    val path = android.graphics.Path().apply {
                        moveTo(bx + 5f, by + 12f)
                        lineTo(bx + 10f, by + 18f)
                        lineTo(bx + 19f, by + 6f)
                    }
                    canvas.drawPath(path, checkTick)
                } else {
                    canvas.drawRoundRect(boxRect, 4f, 4f, borderPaint(1.8f, Color.parseColor("#334155")))
                }
                canvas.drawText(item, bx + boxSize + 12f, ry + rowH / 2f + 7f, tableCellPaint)
            }
        }
        y = tableBottom + 54f

        // (૫) કાયદો અને કલમ/નિયમ (Bordered 2-column table)
        canvas.drawText("(૫)  કાયદો અને કલમ/નિયમ:-", MARGIN_X, y, labelBold)
        y += 22f
        val lawColSplit = MARGIN_X + 310f
        val lawHeaderH = 44f
        val lawRowH = 56f
        val lawRows = listOf(
            "ભા.વ.અ. - ૧૯૨૭" to rec.lawIfa1927Section,
            "વ.પ્રા.સં.અ. - ૧૯૭૨" to rec.lawWpa1972Section,
            "અન્ય" to rec.lawOtherSection
        )
        val lawTableTop = y
        val lawTableBottom = lawTableTop + lawHeaderH + lawRowH * lawRows.size

        // Subtle header shading
        canvas.drawRect(
            MARGIN_X,
            lawTableTop,
            rightX,
            lawTableTop + lawHeaderH,
            Paint().apply { color = Color.parseColor("#F1F5F2") }
        )
        canvas.drawRect(MARGIN_X, lawTableTop, rightX, lawTableBottom, outerBorder)
        canvas.drawLine(lawColSplit, lawTableTop, lawColSplit, lawTableBottom, thinBorder)
        canvas.drawLine(MARGIN_X, lawTableTop + lawHeaderH, rightX, lawTableTop + lawHeaderH, thinBorder)

        canvas.drawText("કાયદો", (MARGIN_X + lawColSplit) / 2f, lawTableTop + 29f, tableHeaderPaint)
        canvas.drawText("કલમ અને નિયમ", (lawColSplit + rightX) / 2f, lawTableTop + 29f, tableHeaderPaint)

        lawRows.forEachIndexed { idx, (lawLabel, secValue) ->
            val rTop = lawTableTop + lawHeaderH + idx * lawRowH
            if (idx > 0) canvas.drawLine(MARGIN_X, rTop, rightX, rTop, thinBorder)
            canvas.drawText(lawLabel, MARGIN_X + 18f, rTop + 36f, labelBold)
            if (secValue.isNotBlank()) {
                val maxW = (rightX - lawColSplit - 24f).coerceAtLeast(60f)
                val ell = android.text.TextUtils.ellipsize(secValue, valuePaint, maxW, android.text.TextUtils.TruncateAt.END).toString()
                canvas.drawText(ell, lawColSplit + 16f, rTop + 36f, valuePaint)
            }
        }
        y = lawTableBottom + 56f

        // (૬) ગુનાનું વર્ણન
        y = drawDottedMultilineSection(
            canvas = canvas,
            heading = "(૬)  ગુનાનું વર્ણન:-",
            bodyText = rec.description,
            startY = y,
            lineCount = 8,
            lineSpacing = 44f,
            rightX = rightX,
            headingPaint = labelBold,
            bodyPaint = valuePaint,
            dotPaint = dotPaint,
            indentX = MARGIN_X + 24f
        )

        // Bottom Page Footer & Approval Stamp
        val footerY = A4_HEIGHT_PX - 62f
        if (rec.isOfficialFor && rec.approvedBy.isNotBlank()) {
            canvas.drawText("મંજૂર / રૂપાંતરિત: ${rec.approvedBy} (${rec.approvedAt})", MARGIN_X, footerY, smallStampPaint)
        }
        canvas.drawText("પાનું ૧ / ૨", rightX, footerY, makePaint(context, 16f, Color.parseColor("#334155"), align = Paint.Align.RIGHT))
        return bmp
    }

    /**
     * Renders exact A4 Page 2 (મુદ્દા ૭ થી ૧૧ અને સહી).
     */
    fun renderPage2Bitmap(context: Context, rec: OfficialForRecord): Bitmap {
        val bmp = Bitmap.createBitmap(A4_WIDTH_PX, A4_HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val rightX = A4_WIDTH_PX - MARGIN_X
        val outerBorder = borderPaint(2.6f, Color.parseColor("#111827"))
        val dotPaint = dottedPaint(1.9f, Color.parseColor("#374151"))

        val refPaint = makePaint(context, 16f, Color.parseColor("#334155"))
        val labelBold = makePaint(context, 21f, Color.BLACK, bold = true)
        val valuePaint = makePaint(context, 20f, Color.parseColor("#0F172A"))
        val smallStampPaint = makePaint(context, 15f, Color.parseColor("#143627"), bold = true)

        canvas.drawRect(36f, 36f, A4_WIDTH_PX - 36f, A4_HEIGHT_PX - 36f, outerBorder)

        // Subtle Page 2 top bar
        canvas.drawText("વન ગુનાનો પ્રથમ અહેવાલ (સ્થળ પ્રત) — પાનું ૨ / ૨", MARGIN_X, 82f, makePaint(context, 18f, Color.parseColor("#143627"), bold = true))
        canvas.drawText("ગુના નંબર: ${rec.displayGunaNo()}  |  તા. ${rec.dateDmy}", rightX, 82f, makePaint(context, 17f, Color.parseColor("#334155"), align = Paint.Align.RIGHT))
        canvas.drawLine(MARGIN_X, 98f, rightX, 98f, borderPaint(1.4f, Color.parseColor("#B58D31")))

        var y = 148f

        // (૭) માહિતી કેવી રીતે મળી
        y = drawDottedMultilineSection(
            canvas = canvas,
            heading = "(૭)  માહિતી કેવી રીતે મળી:-",
            bodyText = rec.howInfoReceived,
            startY = y,
            lineCount = 3,
            lineSpacing = 44f,
            rightX = rightX,
            headingPaint = labelBold,
            bodyPaint = valuePaint,
            dotPaint = dotPaint,
            indentX = MARGIN_X + 24f
        ) + 22f

        // (૮) તહોમતદારનું નામ/સરનામુ/ફોટોગ્રાફ (શક્ય હોય તો)
        val suspectPhotoBmp = loadSafeBitmap(rec.suspectPhotoPath)
        val textRightFor8 = if (suspectPhotoBmp != null) rightX - 210f else rightX
        val combinedSuspect = buildString {
            if (rec.suspectName.isNotBlank()) append("નામ: ${rec.suspectName.trim()}\n")
            if (rec.suspectAddress.isNotBlank()) append("સરનામું: ${rec.suspectAddress.trim()}")
        }.trim()
        val section8Top = y
        y = drawDottedMultilineSection(
            canvas = canvas,
            heading = "(૮)  તહોમતદારનું નામ/સરનામુ/ફોટોગ્રાફ (શક્ય હોય તો):-",
            bodyText = combinedSuspect,
            startY = y,
            lineCount = 4,
            lineSpacing = 44f,
            rightX = textRightFor8,
            headingPaint = labelBold,
            bodyPaint = valuePaint,
            dotPaint = dotPaint,
            indentX = MARGIN_X + 24f
        )
        if (suspectPhotoBmp != null) {
            val photoBox = RectF(rightX - 186f, section8Top + 14f, rightX, section8Top + 198f)
            canvas.drawRect(photoBox, borderPaint(1.8f, Color.parseColor("#334155")))
            drawCenterCroppedBitmap(canvas, suspectPhotoBmp, photoBox)
            canvas.drawText("તહોમતદાર ફોટો", photoBox.centerX(), photoBox.bottom + 20f, makePaint(context, 14f, Color.parseColor("#334155"), align = Paint.Align.CENTER))
            y = maxOf(y, photoBox.bottom + 36f)
        }
        y += 22f

        // (૯) તહોમતદારની વ્યવસ્થા શું થઈ
        y = drawDottedMultilineSection(
            canvas = canvas,
            heading = "(૯)  તહોમતદારની વ્યવસ્થા શું થઈ:-",
            bodyText = rec.suspectArrangement,
            startY = y,
            lineCount = 4,
            lineSpacing = 44f,
            rightX = rightX,
            headingPaint = labelBold,
            bodyPaint = valuePaint,
            dotPaint = dotPaint,
            indentX = MARGIN_X + 24f
        ) + 22f

        // (૧૦) મુદ્દામાલ હોય તો વ્યવસ્થા શું થઈ
        y = drawDottedMultilineSection(
            canvas = canvas,
            heading = "(૧૦) મુદ્દામાલ હોય તો વ્યવસ્થા શું થઈ:-",
            bodyText = rec.muddamalArrangement,
            startY = y,
            lineCount = 4,
            lineSpacing = 44f,
            rightX = rightX,
            headingPaint = labelBold,
            bodyPaint = valuePaint,
            dotPaint = dotPaint,
            indentX = MARGIN_X + 24f
        ) + 22f

        // (૧૧) ગુનો નોંધ્યા પછી કરેલ કાર્યવાહી
        y = drawDottedMultilineSection(
            canvas = canvas,
            heading = "(૧૧) ગુનો નોંધ્યા પછી કરેલ કાર્યવાહી:-",
            bodyText = rec.actionAfterRegistration,
            startY = y,
            lineCount = 6,
            lineSpacing = 44f,
            rightX = rightX,
            headingPaint = labelBold,
            bodyPaint = valuePaint,
            dotPaint = dotPaint,
            indentX = MARGIN_X + 24f
        )

        // Signature Block (Bottom Right matching printed form)
        val sigBlockTop = maxOf(y + 42f, A4_HEIGHT_PX - 265f)
        val sigX = rightX - 380f
        val sigBmp = loadSafeBitmap(rec.signaturePath)
        if (sigBmp != null) {
            val sigDest = RectF(sigX + 60f, sigBlockTop - 54f, rightX - 10f, sigBlockTop + 34f)
            drawFitBitmap(canvas, sigBmp, sigDest)
        }
        drawDottedFieldLine(
            canvas = canvas,
            label = "ગુનો નોંધનાર સહી:-",
            value = "",
            xStart = sigX,
            xEnd = rightX,
            baselineY = sigBlockTop + 56f,
            labelPaint = labelBold,
            valuePaint = valuePaint,
            dotPaint = dotPaint
        )
        drawDottedFieldLine(
            canvas = canvas,
            label = "નામ / હોદ્દો:-",
            value = rec.officerNameDesignation,
            xStart = sigX,
            xEnd = rightX,
            baselineY = sigBlockTop + 106f,
            labelPaint = labelBold,
            valuePaint = valuePaint,
            dotPaint = dotPaint
        )

        // Bottom Left Approval / Conversion Seal (if Official FOR)
        if (rec.isOfficialFor && rec.approvedBy.isNotBlank()) {
            val sealBox = RectF(MARGIN_X, sigBlockTop + 14f, MARGIN_X + 410f, sigBlockTop + 114f)
            canvas.drawRoundRect(sealBox, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#ECFDF5") })
            canvas.drawRoundRect(sealBox, 10f, 10f, borderPaint(2f, Color.parseColor("#143627")))
            canvas.drawText("મંજૂર / રૂપાંતરિત — મંડળી અધિકૃત FOR", sealBox.left + 16f, sealBox.top + 36f, smallStampPaint)
            canvas.drawText("મંજૂર કરનાર: ${rec.approvedBy}", sealBox.left + 16f, sealBox.top + 66f, refPaint)
            canvas.drawText("તારીખ / સમય: ${rec.approvedAt}", sealBox.left + 16f, sealBox.top + 94f, refPaint)
        }

        // Bottom Footer
        canvas.drawText("પાનું ૨ / ૨", rightX, A4_HEIGHT_PX - 62f, makePaint(context, 16f, Color.parseColor("#334155"), align = Paint.Align.RIGHT))
        return bmp
    }

    /**
     * Generates and saves a crisp 2-page A4 Portrait PDF (`FOR_<guNaNo>_<date>.pdf`)
     * to app files + MediaStore Downloads (API 29+), returning shareable URI.
     */
    fun exportTwoPagePdf(
        context: Context,
        rec: OfficialForRecord,
        shareNow: Boolean = true
    ): Result<Uri> = runCatching {
        val page1 = renderPage1Bitmap(context, rec)
        val page2 = renderPage2Bitmap(context, rec)
        val dateSlug = rec.dateDmy.replace("/", "-")
        val fileName = "FOR_${rec.safeFileSlug()}_${dateSlug}.pdf"

        val pdf = PdfDocument()
        try {
            val info1 = PdfDocument.PageInfo.Builder(PDF_PAGE_W, PDF_PAGE_H, 1).create()
            val p1 = pdf.startPage(info1)
            p1.canvas.drawBitmap(page1, null, Rect(0, 0, PDF_PAGE_W, PDF_PAGE_H), Paint(Paint.FILTER_BITMAP_FLAG))
            pdf.finishPage(p1)

            val info2 = PdfDocument.PageInfo.Builder(PDF_PAGE_W, PDF_PAGE_H, 2).create()
            val p2 = pdf.startPage(info2)
            p2.canvas.drawBitmap(page2, null, Rect(0, 0, PDF_PAGE_W, PDF_PAGE_H), Paint(Paint.FILTER_BITMAP_FLAG))
            pdf.finishPage(p2)

            val outDir = File(context.cacheDir, "for_exports").apply { mkdirs() }
            val outFile = File(outDir, fileName)
            FileOutputStream(outFile).use { pdf.writeTo(it) }

            // Also mirror copy to public Downloads on Android 10+ (zero permission)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/KhodiyarRound")
                    }
                    val destUri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    if (destUri != null) {
                        context.contentResolver.openOutputStream(destUri)?.use { out ->
                            outFile.inputStream().use { inp -> inp.copyTo(out) }
                        }
                    }
                }
            }

            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            if (shareNow) {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, shareUri)
                    putExtra(Intent.EXTRA_SUBJECT, "મંડળી અધિકૃત FOR - ${rec.displayGunaNo()}")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(intent, "FOR PDF શેર / સેવ કરો").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
            shareUri
        } finally {
            pdf.close()
            page1.recycle()
            page2.recycle()
        }
    }

    /**
     * Generates and saves 2 separate crisp high-resolution PNG files:
     *  - `FOR_Page1_<guNaNo>.png`
     *  - `FOR_Page2_<guNaNo>.png`
     */
    fun exportTwoPngImages(
        context: Context,
        rec: OfficialForRecord,
        shareNow: Boolean = true
    ): Result<ExportedForPngResult> = runCatching {
        val page1 = renderPage1Bitmap(context, rec)
        val page2 = renderPage2Bitmap(context, rec)
        val slug = rec.safeFileSlug()
        val name1 = "FOR_Page1_${slug}.png"
        val name2 = "FOR_Page2_${slug}.png"

        try {
            val outDir = File(context.cacheDir, "for_exports").apply { mkdirs() }
            val file1 = File(outDir, name1)
            val file2 = File(outDir, name2)
            FileOutputStream(file1).use { page1.compress(Bitmap.CompressFormat.PNG, 100, it) }
            FileOutputStream(file2).use { page2.compress(Bitmap.CompressFormat.PNG, 100, it) }

            // Also save both PNGs directly into Pictures/KhodiyarRound on Android 10+ (zero permission)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                savePngToGallery(context, name1, file1)
                savePngToGallery(context, name2, file2)
            }

            val uri1 = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file1)
            val uri2 = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file2)

            if (shareNow) {
                val shareIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "image/png"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(uri1, uri2))
                    putExtra(Intent.EXTRA_SUBJECT, "FOR 2 પાનાં PNG - ${rec.displayGunaNo()}")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(shareIntent, "2 અલગ PNG ફોટો શેર / સેવ કરો").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }

            ExportedForPngResult(uri1, uri2, name1, name2)
        } finally {
            page1.recycle()
            page2.recycle()
        }
    }

    private fun savePngToGallery(context: Context, fileName: String, source: File) {
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/KhodiyarRound")
            }
            val destUri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (destUri != null) {
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    source.inputStream().use { inp -> inp.copyTo(out) }
                }
            }
        }
    }

    private fun loadSafeBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        val f = File(path)
        if (!f.exists() || !f.canRead()) return null
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            var sample = 1
            while (opts.outWidth / sample > 800 || opts.outHeight / sample > 800) sample *= 2
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()
    }

    private fun drawCenterCroppedBitmap(canvas: Canvas, bmp: Bitmap, dst: RectF) {
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        if (bw <= 0f || bh <= 0f) return
        val scale = maxOf(dst.width() / bw, dst.height() / bh)
        val srcW = dst.width() / scale
        val srcH = dst.height() / scale
        val left = ((bw - srcW) / 2f).toInt().coerceAtLeast(0)
        val top = ((bh - srcH) / 2f).toInt().coerceAtLeast(0)
        val srcRect = Rect(left, top, (left + srcW).toInt().coerceAtMost(bmp.width), (top + srcH).toInt().coerceAtMost(bmp.height))
        canvas.drawBitmap(bmp, srcRect, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    private fun drawFitBitmap(canvas: Canvas, bmp: Bitmap, dst: RectF) {
        val bw = bmp.width.toFloat()
        val bh = bmp.height.toFloat()
        if (bw <= 0f || bh <= 0f) return
        val scale = minOf(dst.width() / bw, dst.height() / bh)
        val dw = bw * scale
        val dh = bh * scale
        val left = dst.centerX() - dw / 2f
        val top = dst.centerY() - dh / 2f
        canvas.drawBitmap(bmp, null, RectF(left, top, left + dw, top + dh), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }
}
