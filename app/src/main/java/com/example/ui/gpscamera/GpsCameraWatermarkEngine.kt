package com.example.ui.gpscamera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.ExifInterface
import android.media.MediaActionSound
import android.media.MediaMetadataRetriever
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

object GpsCameraWatermarkEngine {
    private const val MAX_OUTPUT_DIM = 7680 // 8K UHD max hardware capability
    private const val THUMB_MAX_DIM = 400

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(3000, TimeUnit.MILLISECONDS)
            .build()
    }

    private var shutterSound: MediaActionSound? = null

    fun playShutterSound(silent: Boolean) {
        if (silent) return
        runCatching {
            val s = shutterSound ?: MediaActionSound().also {
                it.load(MediaActionSound.SHUTTER_CLICK)
                shutterSound = it
            }
            s.play(MediaActionSound.SHUTTER_CLICK)
        }
    }

    suspend fun bakeWatermarkedPhoto(
        context: Context,
        rawFile: File,
        settings: GpsCameraSettings,
        fix: GpsCameraFix,
        orientation: GpsOrientationState,
        categoryTag: GpsCaseTag,
        note: String,
        beatName: String,
        timestampMs: Long = System.currentTimeMillis(),
        extraDigitalZoom: Float = 1f
    ): GpsEvidenceItem? = withContext(Dispatchers.IO) {
        try {
            val decodedFull = decodeOrientedBitmapWithFallback(rawFile, MAX_OUTPUT_DIM) ?: return@withContext null
            val decoded = if (extraDigitalZoom > 1.02f) {
                applyDigitalZoomCrop(decodedFull, extraDigitalZoom)
            } else decodedFull
            if (decoded !== decodedFull) decodedFull.recycle()

            val proofCode = GpsCameraStore.generateProofCode(timestampMs)
            val effectiveBeat = settings.beatNameOverride.ifBlank { beatName }.ifBlank { "દુબડી બીટ" }
            val effectiveOfficer = settings.officerName.ifBlank { "N.K. Chaudhari" }
            val headingDeg = orientation.headingDeg ?: fix.bearingDeg

            val baked = drawOfficialWatermark(
                context = context,
                source = decoded,
                settings = settings,
                fix = fix,
                headingDeg = headingDeg,
                categoryTag = categoryTag,
                note = note.trim(),
                beatName = effectiveBeat,
                officerName = effectiveOfficer,
                proofCode = proofCode,
                timestampMs = timestampMs,
                miniMapBitmap = null
            )
            if (baked !== decoded) decoded.recycle()

            val dir = GpsCameraStore.mediaDir(context)
            val outFile = File(dir, "$proofCode.jpg")
            FileOutputStream(outFile).use { out ->
                baked.compress(Bitmap.CompressFormat.JPEG, 98, out)
            }

            val thumbFile = File(dir, "${proofCode}_thumb.jpg")
            val thumbScale = (THUMB_MAX_DIM.toFloat() / maxOf(baked.width, baked.height).toFloat()).coerceAtMost(1f)
            val thumbBmp = Bitmap.createScaledBitmap(
                baked,
                (baked.width * thumbScale).toInt().coerceAtLeast(1),
                (baked.height * thumbScale).toInt().coerceAtLeast(1),
                true
            )
            FileOutputStream(thumbFile).use { out ->
                thumbBmp.compress(Bitmap.CompressFormat.JPEG, 86, out)
            }
            if (thumbBmp !== baked) thumbBmp.recycle()
            baked.recycle()
            runCatching { rawFile.delete() }

            val sha256 = GpsCameraStore.computeSha256(outFile)
            val item = GpsEvidenceItem(
                id = proofCode,
                proofCode = proofCode,
                filePath = outFile.absolutePath,
                thumbnailPath = thumbFile.absolutePath,
                mediaType = GpsMediaType.PHOTO,
                categoryTag = categoryTag,
                note = note.trim(),
                hasGpsFix = fix.hasFix,
                latitude = fix.latitude,
                longitude = fix.longitude,
                accuracyMeters = fix.accuracyMeters,
                altitudeMeters = fix.altitudeMeters,
                headingDeg = headingDeg,
                beatName = effectiveBeat,
                officerName = effectiveOfficer,
                timestampMs = timestampMs,
                dateTimeDisplay = GpsCameraStore.formatDateTimeDisplay(timestampMs),
                sha256Hash = sha256,
                fileSizeBytes = outFile.length()
            )
            GpsCameraStore.saveEvidenceItem(context, item)
            item
        } catch (_: Exception) {
            null
        }
    }

    suspend fun registerVideoEvidence(
        context: Context,
        videoFile: File,
        settings: GpsCameraSettings,
        fix: GpsCameraFix,
        orientation: GpsOrientationState,
        categoryTag: GpsCaseTag,
        note: String,
        beatName: String,
        timestampMs: Long = System.currentTimeMillis()
    ): GpsEvidenceItem? = withContext(Dispatchers.IO) {
        try {
            if (!videoFile.exists() || videoFile.length() == 0L) return@withContext null
            val proofCode = GpsCameraStore.generateProofCode(timestampMs)
            val effectiveBeat = settings.beatNameOverride.ifBlank { beatName }.ifBlank { "ખોડિયાર રાઉન્ડ" }
            val effectiveOfficer = settings.officerName.ifBlank { "N.K. Chaudhari" }
            val headingDeg = orientation.headingDeg ?: fix.bearingDeg

            val dir = GpsCameraStore.mediaDir(context)
            val outFile = File(dir, "$proofCode.mp4")
            val moved = videoFile.renameTo(outFile)
            val finalVideo = if (moved) outFile else videoFile.copyTo(outFile, overwrite = true).also { runCatching { videoFile.delete() } }

            val thumbFile = File(dir, "${proofCode}_thumb.jpg")
            runCatching {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(finalVideo.absolutePath)
                val frame = retriever.getFrameAtTime(0L)
                retriever.release()
                if (frame != null) {
                    val stamped = drawOfficialWatermark(
                        context = context,
                        source = frame,
                        settings = settings,
                        fix = fix,
                        headingDeg = headingDeg,
                        categoryTag = categoryTag,
                        note = note.trim(),
                        beatName = effectiveBeat,
                        officerName = effectiveOfficer,
                        proofCode = proofCode,
                        timestampMs = timestampMs,
                        miniMapBitmap = null
                    )
                    FileOutputStream(thumbFile).use { out ->
                        stamped.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    }
                    if (stamped !== frame) stamped.recycle()
                    frame.recycle()
                }
            }

            val sha256 = GpsCameraStore.computeSha256(finalVideo)
            val item = GpsEvidenceItem(
                id = proofCode,
                proofCode = proofCode,
                filePath = finalVideo.absolutePath,
                thumbnailPath = if (thumbFile.exists()) thumbFile.absolutePath else "",
                mediaType = GpsMediaType.VIDEO,
                categoryTag = categoryTag,
                note = note.trim(),
                hasGpsFix = fix.hasFix,
                latitude = fix.latitude,
                longitude = fix.longitude,
                accuracyMeters = fix.accuracyMeters,
                altitudeMeters = fix.altitudeMeters,
                headingDeg = headingDeg,
                beatName = effectiveBeat,
                officerName = effectiveOfficer,
                timestampMs = timestampMs,
                dateTimeDisplay = GpsCameraStore.formatDateTimeDisplay(timestampMs),
                sha256Hash = sha256,
                fileSizeBytes = finalVideo.length()
            )
            GpsCameraStore.saveEvidenceItem(context, item)
            item
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeOrientedBitmapWithFallback(file: File, targetMaxDim: Int): Bitmap? {
        val candidates = listOf(targetMaxDim, 4096, 2560, 1920)
        for (dim in candidates) {
            try {
                val bmp = decodeOrientedBitmap(file, dim)
                if (bmp != null) return bmp
            } catch (_: OutOfMemoryError) {
                System.gc()
            }
        }
        return null
    }

    private fun applyDigitalZoomCrop(source: Bitmap, zoomFactor: Float): Bitmap {
        val safeZoom = zoomFactor.coerceIn(1f, 25f)
        if (safeZoom <= 1.02f) return source
        val cropW = (source.width / safeZoom).toInt().coerceIn(64, source.width)
        val cropH = (source.height / safeZoom).toInt().coerceIn(64, source.height)
        val left = ((source.width - cropW) / 2).coerceAtLeast(0)
        val top = ((source.height - cropH) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(source, left, top, cropW, cropH)
        val scaled = Bitmap.createScaledBitmap(cropped, source.width, source.height, true)
        if (scaled !== cropped) cropped.recycle()
        return scaled
    }

    private fun decodeOrientedBitmap(file: File, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val rotationDeg = runCatching {
            when (ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)

        if (rotationDeg == 0f) return raw
        val matrix = Matrix().apply { postRotate(rotationDeg) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated !== raw) raw.recycle()
        return rotated
    }

    private fun fetchOsmTileOrNull(lat: Double, lng: Double, zoom: Int = 15): Bitmap? {
        return try {
            val n = 1 shl zoom
            val x = floor((lng + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
            val latRad = lat * PI / 180.0
            val y = floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt().coerceIn(0, n - 1)
            val url = "https://tile.openstreetmap.org/$zoom/$x/$y.png"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "KhodiyarRoundFieldApp/1.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun drawOfficialWatermark(
        context: Context,
        source: Bitmap,
        settings: GpsCameraSettings,
        fix: GpsCameraFix,
        headingDeg: Float?,
        categoryTag: GpsCaseTag,
        note: String,
        beatName: String,
        officerName: String,
        proofCode: String,
        timestampMs: Long,
        miniMapBitmap: Bitmap?
    ): Bitmap {
        val mutable = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(mutable)
        val w = mutable.width.toFloat()
        val h = mutable.height.toFloat()

        val gujaratiFont = runCatching {
            ResourcesCompat.getFont(context, R.font.noto_serif_gujarati) ?: Typeface.SANS_SERIF
        }.getOrDefault(Typeface.SANS_SERIF)

        val sansFont = runCatching {
            ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.SANS_SERIF
        }.getOrDefault(Typeface.SANS_SERIF)

        val baseSize = (w * 0.023f).coerceIn(18f, 128f)
        val padH = (w * 0.026f).coerceIn(16f, 140f)
        val bottomPad = (h * 0.020f).coerceIn(14f, 120f)
        // Uniform tight line spacing so every adjacent line (GPS ↔ Date/Time ↔ Note ↔ Clicked via) has identical spacing
        val lineGap = baseSize * 1.24f
        val shadowRadius = (baseSize * 0.24f).coerceIn(3f, 24f)
        val shadowDy = (baseSize * 0.07f).coerceIn(1f, 8f)
        val shadowColor = Color.argb(217, 0, 0, 0) // rgba(0,0,0,0.85)

        val lines = mutableListOf<Pair<String, Int>>()

        // Line 1: GPS (±accuracy) | Altitude | Heading (individually toggled)
        val telemetryParts = mutableListOf<String>()
        if (settings.showGps) {
            val gpsText = if (fix.hasFix) {
                "GPS: ${fix.formatLatLng(settings.decimalPlaces)} (${fix.formatAccuracy()})"
            } else {
                "GPS: N/A (સિગ્નલ ઉપલબ્ધ નથી)"
            }
            telemetryParts.add(gpsText)
        }
        if (settings.showAltitude) telemetryParts.add("ઊંચાઈ: ${fix.formatAltitude()}")
        if (settings.showHeading) {
            val hStr = headingDeg?.let {
                val norm = ((it % 360f) + 360f) % 360f
                String.format(Locale.US, "%d° (%s)", norm.toInt(), GpsOrientationState.cardinalDirection(norm))
            } ?: "N/A"
            telemetryParts.add("Heading: $hStr")
        }
        if (telemetryParts.isNotEmpty()) {
            lines.add(telemetryParts.joinToString(" | ") to 1)
        }

        // Line 2: Date/Time IST | ID | SHA-256 (individually toggled)
        val timeIdParts = mutableListOf<String>()
        if (settings.showDateTime) timeIdParts.add(GpsCameraStore.formatWatermarkDateTime(timestampMs))
        if (settings.showProofCode) {
            timeIdParts.add("ID: $proofCode")
            timeIdParts.add("SHA-256")
        }
        if (timeIdParts.isNotEmpty()) {
            lines.add(timeIdParts.joinToString(" | ") to 2)
        }

        // Optional Custom Note line (individually toggled)
        if (settings.showCustomNote && note.isNotBlank()) {
            lines.add("નોંધ: $note" to 3)
        }

        // Clicked via... line (individually toggled; NO extra gap before it)
        if (settings.showClickedVia) {
            val footerText = if (officerName.isNotBlank()) {
                "Generated by Khodiyar Round • $officerName"
            } else {
                "Generated by Khodiyar Round"
            }
            lines.add(footerText to 4)
        }

        if (lines.isEmpty()) return mutable

        val textMaxWidth = (w - padH * 2f).coerceAtLeast(w * 0.5f)

        val gpsPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = baseSize * 1.0f
            typeface = Typeface.create(sansFont, Typeface.BOLD)
            fontFeatureSettings = "tnum"
            setShadowLayer(shadowRadius, 0f, shadowDy, shadowColor)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = baseSize * 0.94f
            typeface = Typeface.create(gujaratiFont, Typeface.NORMAL)
            fontFeatureSettings = "tnum"
            setShadowLayer(shadowRadius, 0f, shadowDy, shadowColor)
        }
        val notePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = baseSize * 0.94f
            typeface = Typeface.create(gujaratiFont, Typeface.BOLD)
            setShadowLayer(shadowRadius, 0f, shadowDy, shadowColor)
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = baseSize * 0.86f
            typeface = Typeface.create(sansFont, Typeface.NORMAL)
            setShadowLayer(shadowRadius, 0f, shadowDy, shadowColor)
        }

        // No dark background box & no mini-map box — pure transparent crisp white shadowed text anchored at bottom-left
        var y = (h - bottomPad - (lines.size - 1) * lineGap).coerceAtLeast(baseSize + padH)
        lines.forEach { (rawText, kind) ->
            val paint = when (kind) {
                1 -> gpsPaint
                3 -> notePaint
                4 -> footerPaint
                else -> bodyPaint
            }
            val ellipsized = TextUtils.ellipsize(rawText, paint, textMaxWidth, TextUtils.TruncateAt.END).toString()
            canvas.drawText(ellipsized, padH, y, paint)
            y += lineGap
        }

        return mutable
    }

    /**
     * Draws a crisp, deterministic high-contrast tamper-proof matrix stamp derived from SHA-256
     * of proof metadata (works 100% offline with zero external dependencies).
     */
    private fun drawVerificationMatrix(canvas: Canvas, rect: RectF, seed: String) {
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(11, 54, 36) }
        val gold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(212, 175, 55) }
        canvas.drawRect(rect, bg)

        val digest = runCatching {
            MessageDigest.getInstance("SHA-256").digest(seed.toByteArray())
        }.getOrDefault(ByteArray(32) { it.toByte() })

        val cells = 11
        val pad = rect.width() * 0.08f
        val cellSize = (rect.width() - pad * 2f) / cells

        fun drawFinder(cx: Int, cy: Int) {
            val l = rect.left + pad + cx * cellSize
            val t = rect.top + pad + cy * cellSize
            canvas.drawRect(l, t, l + cellSize * 3, t + cellSize * 3, dark)
            canvas.drawRect(l + cellSize * 0.5f, t + cellSize * 0.5f, l + cellSize * 2.5f, t + cellSize * 2.5f, bg)
            canvas.drawRect(l + cellSize * 1.0f, t + cellSize * 1.0f, l + cellSize * 2.0f, t + cellSize * 2.0f, gold)
        }

        drawFinder(0, 0)
        drawFinder(cells - 3, 0)
        drawFinder(0, cells - 3)

        var bitIdx = 0
        for (r in 0 until cells) {
            for (c in 0 until cells) {
                val inTopLeft = r < 4 && c < 4
                val inTopRight = r < 4 && c >= cells - 4
                val inBottomLeft = r >= cells - 4 && c < 4
                if (inTopLeft || inTopRight || inBottomLeft) continue
                val byteVal = digest[(bitIdx / 8) % digest.size].toInt() and 0xFF
                val bitOn = ((byteVal shr (bitIdx % 8)) and 1) == 1
                bitIdx++
                if (bitOn) {
                    val l = rect.left + pad + c * cellSize
                    val t = rect.top + pad + r * cellSize
                    canvas.drawRect(l, t, l + cellSize * 0.92f, t + cellSize * 0.92f, dark)
                }
            }
        }
    }
}
