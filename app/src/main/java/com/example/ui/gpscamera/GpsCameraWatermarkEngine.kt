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
        extraDigitalZoom: Float = 1f,
        storageGb: String = "",
        resolutionLabel: String = ""
    ): GpsEvidenceItem? = withContext(Dispatchers.IO) {
        try {
            val decodedFull = decodeOrientedBitmapWithFallback(rawFile, MAX_OUTPUT_DIM) ?: return@withContext null
            val decoded = if (extraDigitalZoom > 1.02f) {
                applyDigitalZoomCrop(decodedFull, extraDigitalZoom)
            } else decodedFull
            if (decoded !== decodedFull) decodedFull.recycle()

            val proofCode = GpsCameraStore.generateProofCode(timestampMs)
            val areaOverride = settings.beatNameOverride.trim()
            val metadataBeat = areaOverride.ifBlank { beatName.trim() }
            val effectiveOfficer = settings.officerName.ifBlank { "N.K. Chaudhari" }
            val headingDeg = orientation.headingDeg ?: fix.bearingDeg
            val resolvedStorage = storageGb.ifBlank { GpsCameraStore.availableStorageGb(context) }
            val resolvedResLabel = resolutionLabel.ifBlank {
                val mp = (decoded.width.toLong() * decoded.height.toLong()) / 1_000_000.0
                if (decoded.width >= 7000 || decoded.height >= 7000) "8K UHD"
                else String.format(Locale.US, "%.0fMP MAX", mp.coerceAtLeast(1.0))
            }

            val baked = drawOfficialWatermark(
                context = context,
                source = decoded,
                settings = settings,
                fix = fix,
                headingDeg = headingDeg,
                categoryTag = categoryTag,
                note = note.trim(),
                beatName = areaOverride,
                officerName = effectiveOfficer,
                proofCode = proofCode,
                timestampMs = timestampMs,
                miniMapBitmap = null,
                storageGb = resolvedStorage,
                resolutionLabel = resolvedResLabel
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
                beatName = metadataBeat,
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
        timestampMs: Long = System.currentTimeMillis(),
        storageGb: String = "",
        resolutionLabel: String = ""
    ): GpsEvidenceItem? = withContext(Dispatchers.IO) {
        try {
            if (!videoFile.exists() || videoFile.length() == 0L) return@withContext null
            val proofCode = GpsCameraStore.generateProofCode(timestampMs)
            val areaOverride = settings.beatNameOverride.trim()
            val metadataBeat = areaOverride.ifBlank { beatName.trim() }
            val effectiveOfficer = settings.officerName.ifBlank { "N.K. Chaudhari" }
            val headingDeg = orientation.headingDeg ?: fix.bearingDeg
            val resolvedStorage = storageGb.ifBlank { GpsCameraStore.availableStorageGb(context) }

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
                        beatName = areaOverride,
                        officerName = effectiveOfficer,
                        proofCode = proofCode,
                        timestampMs = timestampMs,
                        miniMapBitmap = null,
                        storageGb = resolvedStorage,
                        resolutionLabel = resolutionLabel.ifBlank { "VIDEO HD" }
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
                beatName = metadataBeat,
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
        miniMapBitmap: Bitmap?,
        storageGb: String = "",
        resolutionLabel: String = ""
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

        val baseSize = (w * 0.0215f).coerceIn(16f, 112f)
        val padH = (w * 0.026f).coerceIn(16f, 132f)
        val bottomPad = (h * 0.020f).coerceIn(14f, 110f)
        val lineGap = baseSize * 1.32f
        val shadowRadius = (baseSize * 0.24f).coerceIn(3f, 22f)
        val shadowDy = (baseSize * 0.07f).coerceIn(1f, 8f)
        val shadowColor = Color.argb(220, 0, 0, 0)

        // Build exact 2-line watermark:
        // Line 1: ● GPS: 21.5050848, 70.4782943 (±3.0m) • Altitude: 86.2 m • Heading: 33° (NE)
        val line1Parts = mutableListOf<String>()
        if (settings.showGps) {
            val gpsText = if (fix.hasFix) {
                "GPS: ${fix.formatLatLng(settings.decimalPlaces)} (${fix.formatAccuracy()})"
            } else {
                "GPS: N/A"
            }
            line1Parts.add(gpsText)
        }
        if (settings.showAltitude) {
            line1Parts.add("Altitude: ${fix.formatAltitude()}")
        }
        if (settings.showHeading) {
            val hStr = headingDeg?.let {
                val norm = ((it % 360f) + 360f) % 360f
                String.format(Locale.US, "%d° (%s)", norm.toInt(), GpsOrientationState.cardinalDirection(norm))
            } ?: "N/A"
            line1Parts.add("Heading: $hStr")
        }
        val line1Text = line1Parts.joinToString(" • ")

        // Line 2: 31/12/2026 12:22:00 | Storage: 157.1 GB • 8MP MAX • વિસ્તાર: દુબડી
        val line2MetaParts = mutableListOf<String>()
        if (storageGb.isNotBlank()) line2MetaParts.add("Storage: $storageGb")
        if (resolutionLabel.isNotBlank()) line2MetaParts.add(resolutionLabel)
        val areaClean = beatName.trim()
        if (areaClean.isNotBlank()) line2MetaParts.add("વિસ્તાર: $areaClean")

        val line2Builder = StringBuilder()
        if (settings.showDateTime) {
            line2Builder.append(GpsCameraStore.formatDateTimeDisplay(timestampMs))
        }
        if (line2MetaParts.isNotEmpty()) {
            if (line2Builder.isNotEmpty()) line2Builder.append(" | ")
            line2Builder.append(line2MetaParts.joinToString(" • "))
        }
        val line2Text = line2Builder.toString()

        val activeLines = mutableListOf<Int>()
        if (line1Text.isNotBlank()) activeLines.add(1)
        if (line2Text.isNotBlank()) activeLines.add(2)
        if (activeLines.isEmpty()) return mutable

        // Subtle dark Forest-tinted gradient scrim behind the 2 lines for high readability on bright frames
        val scrimTop = (h - bottomPad - activeLines.size * lineGap - baseSize * 1.1f).coerceAtLeast(0f)
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                0f, scrimTop, 0f, h,
                Color.TRANSPARENT,
                Color.argb(150, 12, 32, 23),
                android.graphics.Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, scrimTop, w, h, scrimPaint)

        val textMaxWidth = (w - padH * 2f).coerceAtLeast(w * 0.5f)
        val dotRadius = (baseSize * 0.25f).coerceIn(4f, 24f)
        val dotGap = dotRadius * 1.6f
        val dotColor = when (fix.signalQuality) {
            GpsSignalQuality.PERFECT -> Color.rgb(74, 222, 128)
            GpsSignalQuality.FAIR -> Color.rgb(250, 204, 21)
            GpsSignalQuality.WEAK, GpsSignalQuality.SEARCHING -> Color.rgb(239, 68, 68)
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dotColor
            setShadowLayer(shadowRadius * 0.7f, 0f, shadowDy * 0.5f, shadowColor)
        }

        val line1Paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(235, 209, 126)
            textSize = baseSize * 1.0f
            typeface = Typeface.create(sansFont, Typeface.BOLD)
            fontFeatureSettings = "tnum"
            setShadowLayer(shadowRadius, 0f, shadowDy, shadowColor)
        }
        val line2Paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = baseSize * 0.92f
            typeface = Typeface.create(gujaratiFont, Typeface.NORMAL)
            fontFeatureSettings = "tnum"
            setShadowLayer(shadowRadius, 0f, shadowDy, shadowColor)
        }

        var y = (h - bottomPad - (activeLines.size - 1) * lineGap).coerceAtLeast(baseSize + padH)
        activeLines.forEach { kind ->
            if (kind == 1) {
                var x = padH
                val availableW = if (settings.showGps) {
                    canvas.drawCircle(x + dotRadius, y - baseSize * 0.30f, dotRadius, dotPaint)
                    x += dotRadius * 2f + dotGap
                    (textMaxWidth - (dotRadius * 2f + dotGap)).coerceAtLeast(w * 0.4f)
                } else textMaxWidth
                val ellipsized = TextUtils.ellipsize(line1Text, line1Paint, availableW, TextUtils.TruncateAt.END).toString()
                canvas.drawText(ellipsized, x, y, line1Paint)
            } else {
                val ellipsized = TextUtils.ellipsize(line2Text, line2Paint, textMaxWidth, TextUtils.TruncateAt.END).toString()
                canvas.drawText(ellipsized, padH, y, line2Paint)
            }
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
