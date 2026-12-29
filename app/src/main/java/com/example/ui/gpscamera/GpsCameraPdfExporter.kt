package com.example.ui.gpscamera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates an official Gujarat Forest Department A4 print-ready evidence PDF
 * from 2, 4, or 6 selected GPS Camera items.
 */
object GpsCameraPdfExporter {
    private const val A4_WIDTH_PT = 595
    private const val A4_HEIGHT_PT = 842

    suspend fun generateEvidencePdf(
        context: Context,
        items: List<GpsEvidenceItem>,
        beatName: String,
        officerName: String,
        decimals: Int = 7
    ): File? = withContext(Dispatchers.IO) {
        val selected = items.filter { File(it.filePath).exists() || File(it.thumbnailPath).exists() }.take(6)
        if (selected.isEmpty()) return@withContext null

        val pdf = PdfDocument()
        try {
            val gujaratiFont = runCatching {
                ResourcesCompat.getFont(context, R.font.noto_serif_gujarati) ?: Typeface.SANS_SERIF
            }.getOrDefault(Typeface.SANS_SERIF)

            val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, 1).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas

            // Page background
            canvas.drawColor(Color.WHITE)

            val margin = 24f
            val headerH = 74f
            val footerH = 38f

            // Official Header (#0B3624 + #D4AF37 border)
            val headerBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(11, 54, 36) }
            val goldLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(212, 175, 55) }
            canvas.drawRect(0f, 0f, A4_WIDTH_PT.toFloat(), headerH, headerBg)
            canvas.drawRect(0f, headerH - 3f, A4_WIDTH_PT.toFloat(), headerH, goldLine)

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(250, 204, 21)
                textSize = 15f
                typeface = Typeface.create(gujaratiFont, Typeface.BOLD)
            }
            val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 10.5f
                typeface = gujaratiFont
            }
            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(209, 250, 229)
                textSize = 8.5f
                typeface = gujaratiFont
                fontFeatureSettings = "tnum"
            }

            val dateNow = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(Date())
            canvas.drawText("ગુજરાત વન વિભાગ — સત્તાવાર GPS પુરાવા અહેવાલ", margin, 26f, titlePaint)
            canvas.drawText("જૂનાગઢ વન વિભાગ • ડુંગર સાઉથ રેન્જ • ખોડિયાર રાઉન્ડ (${beatName.ifBlank { "ખોડિયાર" }})", margin, 44f, subtitlePaint)
            canvas.drawText("અધિકારી: ${officerName.ifBlank { "N.K. Chaudhari" }}   |   તારીખ: $dateNow   |   કુલ પુરાવા ફોટા: ${selected.size}", margin, 60f, metaPaint)

            // Layout grid: 2-up (1x2), 4-up (2x2), or 6-up (2x3)
            val cols = if (selected.size <= 2) 1 else 2
            val rows = when {
                selected.size <= 2 -> 2
                selected.size <= 4 -> 2
                else -> 3
            }

            val gap = 12f
            val contentTop = headerH + 14f
            val contentBottom = A4_HEIGHT_PT - footerH - 10f
            val availW = A4_WIDTH_PT - margin * 2f
            val availH = contentBottom - contentTop
            val cardW = (availW - gap * (cols - 1)) / cols
            val cardH = (availH - gap * (rows - 1)) / rows

            val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(248, 250, 252) }
            val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(203, 213, 225)
                style = Paint.Style.STROKE
                strokeWidth = 1f
            }
            val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(11, 54, 36)
                textSize = if (rows == 3) 8f else 8.8f
                typeface = Typeface.create(gujaratiFont, Typeface.BOLD)
                fontFeatureSettings = "tnum"
            }
            val detailPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 41, 59)
                textSize = if (rows == 3) 7.1f else 7.8f
                typeface = gujaratiFont
                fontFeatureSettings = "tnum"
            }

            selected.forEachIndexed { idx, item ->
                val col = idx % cols
                val row = idx / cols
                val left = margin + col * (cardW + gap)
                val top = contentTop + row * (cardH + gap)
                val cardRect = RectF(left, top, left + cardW, top + cardH)

                canvas.drawRoundRect(cardRect, 6f, 6f, cardBg)
                canvas.drawRoundRect(cardRect, 6f, 6f, cardBorder)

                val metaBoxH = if (rows == 3) 56f else 64f
                val imgPad = 6f
                val imgRect = RectF(
                    left + imgPad,
                    top + imgPad,
                    left + cardW - imgPad,
                    top + cardH - metaBoxH - 4f
                )

                val imgPath = if (item.mediaType == GpsMediaType.VIDEO && item.thumbnailPath.isNotBlank()) {
                    item.thumbnailPath
                } else {
                    item.filePath
                }
                val bmp = decodeForPdf(imgPath, 900)
                if (bmp != null) {
                    drawBitmapCenterFit(canvas, bmp, imgRect)
                    bmp.recycle()
                } else {
                    val emptyPaint = Paint().apply { color = Color.rgb(226, 232, 240) }
                    canvas.drawRect(imgRect, emptyPaint)
                }

                var ty = imgRect.bottom + 12f
                val maxTextW = cardW - 14f
                val tx = left + 7f

                val l1 = "#${idx + 1} [${item.categoryTag.labelGu}]  •  ID: ${item.proofCode}"
                canvas.drawText(TextUtils.ellipsize(l1, labelPaint, maxTextW, TextUtils.TruncateAt.END).toString(), tx, ty, labelPaint)
                ty += if (rows == 3) 10.5f else 12f

                val l2 = "GPS: ${item.formatLatLng(decimals)}  (${if (item.hasGpsFix) String.format(Locale.US, "±%.1fm", item.accuracyMeters) else "N/A"})"
                canvas.drawText(TextUtils.ellipsize(l2, detailPaint, maxTextW, TextUtils.TruncateAt.END).toString(), tx, ty, detailPaint)
                ty += if (rows == 3) 10f else 11.5f

                val l3 = "ઊંચાઈ: ${item.formatAltitude()}  |  Heading: ${item.formatHeading()}  |  ${item.dateTimeDisplay}"
                canvas.drawText(TextUtils.ellipsize(l3, detailPaint, maxTextW, TextUtils.TruncateAt.END).toString(), tx, ty, detailPaint)
                ty += if (rows == 3) 10f else 11.5f

                val l4 = if (item.note.isNotBlank()) {
                    "નોંધ: ${item.note}  |  SHA: ${item.shortSha256}"
                } else {
                    "બીટ: ${item.beatName}  |  SHA-256: ${item.shortSha256}"
                }
                canvas.drawText(TextUtils.ellipsize(l4, detailPaint, maxTextW, TextUtils.TruncateAt.END).toString(), tx, ty, detailPaint)
            }

            // Official Footer
            val footerTop = A4_HEIGHT_PT - footerH
            canvas.drawRect(0f, footerTop, A4_WIDTH_PT.toFloat(), footerTop + 1.5f, goldLine)
            val footerTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(71, 85, 105)
                textSize = 8f
                typeface = gujaratiFont
            }
            canvas.drawText(
                "Generated by Khodiyar Round • Tamper-Evident GPS Evidence Sheet • સત્તાવાર વન વિભાગ રેકોર્ડ",
                margin,
                footerTop + 21f,
                footerTextPaint
            )

            pdf.finishPage(page)

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(GpsCameraStore.pdfCacheDir(context), "GFD_Evidence_$stamp.pdf")
            FileOutputStream(outFile).use { pdf.writeTo(it) }
            outFile
        } catch (_: Exception) {
            null
        } finally {
            pdf.close()
        }
    }

    private fun decodeForPdf(path: String, maxDim: Int): Bitmap? {
        val f = File(path)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(path, opts)
    }

    private fun drawBitmapCenterFit(canvas: Canvas, bmp: Bitmap, dst: RectF) {
        val scale = minOf(dst.width() / bmp.width, dst.height() / bmp.height)
        val drawW = bmp.width * scale
        val drawH = bmp.height * scale
        val dx = dst.left + (dst.width() - drawW) / 2f
        val dy = dst.top + (dst.height() - drawH) / 2f
        val target = RectF(dx, dy, dx + drawW, dy + drawH)
        canvas.drawBitmap(bmp, Rect(0, 0, bmp.width, bmp.height), target, null)
    }
}
