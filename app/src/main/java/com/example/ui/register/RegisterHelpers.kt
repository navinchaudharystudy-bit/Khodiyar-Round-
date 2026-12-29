package com.example.ui.register

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.util.DateTimeHelper
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object RegisterHelpers {

    val DEFAULT_RANGES = listOf("ડુંગર દક્ષિણ રેંજ", "ડુંગર ઉત્તર રેંજ", "ગિરનાર રેંજ")
    val DEFAULT_ROUNDS = listOf("ખોડિયાર રાઉન્ડ", "ભવનાથ રાઉન્ડ", "બોરદેવી રાઉન્ડ")
    val DEFAULT_BEATS = listOf("ખોડિયાર બીટ", "પાતળેશ્વર બીટ", "જાંબુડી બીટ", "હડમતીયા બીટ")
    val DEFAULT_COMPARTMENTS = listOf("કંપાર્ટમેન્ટ 1", "કંપાર્ટમેન્ટ 2", "કંપાર્ટમેન્ટ 3", "સર્વે નં. 12")
    val DEFAULT_BOUNDARY_TYPES = listOf("કાયમી પિલર", "કાચો પિલર", "મેટલ પિલર", "સ્ટોન કેરન")
    val DEFAULT_SPECIES = listOf(
        "એશિયાટીક સિંહ", "દીપડો", "ચિત્તળ", "સાબર", "નીલગાય",
        "જંગલી ભૂંડ", "મોર", "મગર", "અજગર", "કોબ્રા", "શિયાળ", "વરૂ"
    )
    val DEFAULT_LIVESTOCK = listOf("ગાય", "ભેંસ", "બળદ", "બકરી", "ઘેટું", "ગધેડો", "ઘોડો")
    val DEFAULT_BEHAVIORS = listOf(
        "સામાન્ય હલનચલન", "આરામ કરતું", "શિકાર / ભોજન", "પાણી પીતું",
        "બચ્ચા સાથે", "આક્રમક / ચેતવણી", "સમાગમ", "ઇજાગ્રસ્ત"
    )

    fun gujaratiWeekday(isoDate: String): String {
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val d = sdf.parse(isoDate) ?: return ""
            val cal = Calendar.getInstance().apply { time = d }
            when (cal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.SUNDAY -> "રવિવાર"
                Calendar.MONDAY -> "સોમવાર"
                Calendar.TUESDAY -> "મંગળવાર"
                Calendar.WEDNESDAY -> "બુધવાર"
                Calendar.THURSDAY -> "ગુરુવાર"
                Calendar.FRIDAY -> "શુક્રવાર"
                Calendar.SATURDAY -> "શનિવાર"
                else -> ""
            }
        }.getOrDefault("")
    }

    @SuppressLint("MissingPermission")
    fun fetchHighAccuracyGps(
        context: Context,
        onResult: (lat: Double, lng: Double, accuracy: Float) -> Unit,
        onFailure: (String) -> Unit
    ) {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm == null) {
            onFailure("GPS સેવા ઉપલબ્ધ નથી.")
            return
        }
        val gpsEnabled = runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        val netEnabled = runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
        if (!gpsEnabled && !netEnabled) {
            onFailure("કૃપા કરીને ફોનનું GPS ચાલુ કરો.")
            return
        }

        // Fast fresh fix callback with timeout fallback to best last known
        var delivered = false
        val handler = Handler(Looper.getMainLooper())
        lateinit var listener: LocationListener

        val fallbackRunnable = Runnable {
            if (!delivered) {
                runCatching { lm.removeUpdates(listener) }
                val lastGps = runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
                val lastNet = runCatching { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
                val best = listOfNotNull(lastGps, lastNet).minByOrNull { it.accuracy }
                if (best != null) {
                    delivered = true
                    onResult(best.latitude, best.longitude, best.accuracy)
                } else {
                    onFailure("GPS સિગ્નલ મળ્યું નથી. ખુલ્લામાં પ્રયાસ કરો.")
                }
            }
        }

        listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (!delivered) {
                    delivered = true
                    handler.removeCallbacks(fallbackRunnable)
                    runCatching { lm.removeUpdates(this) }
                    onResult(location.latitude, location.longitude, location.accuracy)
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        runCatching {
            if (gpsEnabled) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, listener, Looper.getMainLooper())
            }
            if (netEnabled) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 500L, 0f, listener, Looper.getMainLooper())
            }
        }
        handler.postDelayed(fallbackRunnable, 4500L)
    }

    fun copyUriPhotoToLocal(context: Context, uri: Uri, subFolder: String): String? {
        return runCatching {
            val dir = File(context.filesDir, "register_photos/$subFolder").apply { mkdirs() }
            val out = File(dir, "reg_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (out.exists() && out.length() > 0L) out.absolutePath else null
        }.getOrNull()
    }

    fun writeExcelCsv(outputStream: OutputStream, headers: List<String>, rows: List<List<String>>) {
        fun esc(v: String): String {
            val clean = v.replace("\r", " ").replace("\n", " ")
            return if (clean.contains(",") || clean.contains("\"")) "\"${clean.replace("\"", "\"\"")}\"" else clean
        }
        // UTF-8 BOM so Microsoft Excel renders Gujarati script cleanly
        outputStream.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
        val sb = StringBuilder()
        sb.appendLine(headers.joinToString(",") { esc(it) })
        rows.forEach { r ->
            sb.appendLine(r.joinToString(",") { esc(it) })
        }
        sb.appendLine()
        sb.appendLine(esc("Generated by Khodiyar Round"))
        outputStream.write(sb.toString().toByteArray(Charsets.UTF_8))
    }

    fun writeOfficialRegisterPdf(
        context: Context,
        outputStream: OutputStream,
        registerTitle: String,
        subtitle: String,
        rowsText: List<Pair<String, String>>
    ) {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 32f
        val contentWidth = (pageWidth - margin * 2).toInt()
        val guFont = runCatching {
            ResourcesCompat.getFont(context, R.font.noto_serif_gujarati)
        }.getOrNull() ?: Typeface.SANS_SERIF

        val greenBg = Paint().apply { color = Color.rgb(11, 54, 36) }
        val goldBar = Paint().apply { color = Color.rgb(212, 175, 55) }
        val borderPaint = Paint().apply {
            color = Color.rgb(203, 213, 225)
            strokeWidth = 0.8f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15f
            typeface = Typeface.create(guFont, Typeface.BOLD)
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(235, 209, 126)
            textSize = 9.5f
            typeface = guFont
        }
        val rowTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(11, 54, 36)
            textSize = 10f
            typeface = Typeface.create(guFont, Typeface.BOLD)
        }
        val rowBodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            textSize = 8.8f
            typeface = guFont
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas: Canvas = page.canvas

        fun drawBanner(c: Canvas) {
            c.drawRect(0f, 0f, pageWidth.toFloat(), 76f, greenBg)
            c.drawRect(0f, 73f, pageWidth.toFloat(), 76f, goldBar)
            c.drawText("ગુજરાત વન વિભાગ • ખોડિયાર રાઉન્ડ (ગિરનાર અભયારણ્ય)", margin, 24f, subPaint)
            c.drawText(registerTitle, margin, 48f, titlePaint)
            c.drawText("$subtitle  |  ${DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso())} ${DateTimeHelper.currentTime()}", margin, 66f, subPaint)
        }

        drawBanner(canvas)
        var y = 92f

        fun drawFooter(c: Canvas, num: Int) {
            c.drawLine(margin, pageHeight - 28f, pageWidth - margin, pageHeight - 28f, borderPaint)
            c.drawText("Generated by Khodiyar Round • ગુજરાત વન વિભાગ", margin, pageHeight - 14f, rowBodyPaint)
            val pg = "પાનું $num"
            c.drawText(pg, pageWidth - margin - rowBodyPaint.measureText(pg), pageHeight - 14f, rowBodyPaint)
        }

        fun ensure(h: Float) {
            if (y + h > pageHeight - 40f) {
                drawFooter(canvas, pageNum)
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                drawBanner(canvas)
                y = 92f
            }
        }

        if (rowsText.isEmpty()) {
            canvas.drawText("આ રજિસ્ટરમાં હાલ કોઈ રેકોર્ડ ઉપલબ્ધ નથી.", margin, y + 14f, rowBodyPaint)
        } else {
            rowsText.forEach { (head, body) ->
                val lHead = StaticLayout.Builder.obtain(head, 0, head.length, rowTitlePaint, contentWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
                val lBody = StaticLayout.Builder.obtain(body, 0, body.length, rowBodyPaint, contentWidth - 10)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1.05f).build()
                ensure(lHead.height + lBody.height + 16f)
                canvas.save()
                canvas.translate(margin, y)
                lHead.draw(canvas)
                canvas.restore()
                y += lHead.height + 2f
                canvas.save()
                canvas.translate(margin + 8f, y)
                lBody.draw(canvas)
                canvas.restore()
                y += lBody.height + 6f
                canvas.drawLine(margin, y, pageWidth - margin, y, borderPaint)
                y += 8f
            }
        }

        drawFooter(canvas, pageNum)
        pdf.finishPage(page)
        pdf.writeTo(outputStream)
        pdf.close()
    }

    fun openMapCoords(context: Context, gpsText: String) {
        val parts = gpsText.split(",").mapNotNull { it.trim().toDoubleOrNull() }
        if (parts.size < 2) return
        val uri = Uri.parse("geo:${parts[0]},${parts[1]}?q=${parts[0]},${parts[1]}")
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        }
    }

    fun shareText(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "રિપોર્ટ શેર કરો"))
    }
}
