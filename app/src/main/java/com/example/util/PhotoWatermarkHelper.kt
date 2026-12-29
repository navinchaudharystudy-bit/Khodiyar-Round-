package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

data class PhotoWatermarkMeta(
    val date: String = DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso()),
    val time: String = DateTimeHelper.currentTime(),
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val beatName: String = "",
    val staffName: String = ""
)

object PhotoWatermarkHelper {
    private const val MAX_DIM = 1600

    fun createCameraCaptureFile(context: Context): Pair<File, Uri> {
        val dir = File(context.filesDir, "field_photos")
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, "cam_${UUID.randomUUID().toString().take(12)}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    fun saveWatermarkedPhotoFromUri(
        context: Context,
        sourceUri: Uri,
        meta: PhotoWatermarkMeta
    ): String? {
        return try {
            val bitmap = decodeScaledBitmapFromUri(context, sourceUri) ?: return null
            val watermarked = applyWatermarkToBitmap(context, bitmap, meta)
            if (watermarked !== bitmap) bitmap.recycle()
            val dir = File(context.filesDir, "field_photos")
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, "geo_${UUID.randomUUID().toString().take(12)}.jpg")
            FileOutputStream(outFile).use { out ->
                watermarked.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            watermarked.recycle()
            outFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun saveCleanPhotoFromUri(
        context: Context,
        sourceUri: Uri
    ): String? {
        return try {
            val bitmap = decodeScaledBitmapFromUri(context, sourceUri) ?: return null
            val dir = File(context.filesDir, "field_photos")
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, "ref_${UUID.randomUUID().toString().take(12)}.jpg")
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            bitmap.recycle()
            outFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun stampWatermarkOnExistingFile(
        context: Context,
        filePath: String,
        meta: PhotoWatermarkMeta
    ): String? {
        return try {
            val srcFile = File(filePath)
            if (!srcFile.exists() || srcFile.length() == 0L) return null
            val bitmap = decodeScaledBitmapFromFile(filePath) ?: return null
            val watermarked = applyWatermarkToBitmap(context, bitmap, meta)
            if (watermarked !== bitmap) bitmap.recycle()
            FileOutputStream(srcFile).use { out ->
                watermarked.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            watermarked.recycle()
            srcFile.absolutePath
        } catch (_: Exception) {
            filePath
        }
    }

    private fun decodeScaledBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_DIM)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
    }

    private fun decodeScaledBitmapFromFile(path: String): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, boundsOpts)
        val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_DIM)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(path, decodeOpts)
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        if (width <= 0 || height <= 0) return 1
        while (width / inSampleSize > maxDim || height / inSampleSize > maxDim) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    internal fun applyWatermarkToBitmap(
        context: Context,
        source: Bitmap,
        meta: PhotoWatermarkMeta
    ): Bitmap {
        val mutable = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(mutable)
        val w = mutable.width.toFloat()
        val h = mutable.height.toFloat()

        val gujaratiTypeface = try {
            ResourcesCompat.getFont(context, R.font.noto_serif_gujarati) ?: Typeface.SANS_SERIF
        } catch (_: Exception) {
            Typeface.SANS_SERIF
        }

        val textSize = (w * 0.028f).coerceIn(18f, 38f)
        val headerSize = (textSize * 1.05f).coerceIn(20f, 40f)
        val padH = (w * 0.028f).coerceIn(16f, 36f)
        val padV = (textSize * 0.65f).coerceIn(12f, 24f)
        val lineGap = textSize * 1.38f
        val barHeight = padV * 2 + headerSize + lineGap * 2.2f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(198, 12, 36, 23)
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(225, 165, 58)
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(252, 233, 200)
            this.textSize = headerSize
            typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.textSize = textSize
            typeface = gujaratiTypeface
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(183, 228, 199)
            this.textSize = textSize * 0.94f
            typeface = gujaratiTypeface
        }

        val top = (h - barHeight).coerceAtLeast(0f)
        canvas.drawRect(RectF(0f, top, w, h), bgPaint)
        canvas.drawRect(RectF(0f, top, w, top + 5f), accentPaint)

        val gpsStr = if (meta.latitude != 0.0 || meta.longitude != 0.0) {
            String.format(Locale.US, "%.5f° N, %.5f° E", meta.latitude, meta.longitude)
        } else {
            "GPS ઉપલબ્ધ નથી"
        }

        val line1 = "ગુજરાત વન વિભાગ • ખોડિયાર રાઉન્ડ (ગિરનાર અભયારણ્ય)"
        val line2 = "તારીખ: ${meta.date}  |  સમય: ${meta.time}  |  GPS: $gpsStr"
        val line3 = "બીટ: ${meta.beatName.ifBlank { "ખોડિયાર રાઉન્ડ" }}  |  કર્મચારી: ${meta.staffName.ifBlank { "વન સ્ટાફ" }}  |  Generated by Khodiyar Round"

        var y = top + padV + headerSize
        canvas.drawText(line1, padH, y, titlePaint)
        y += lineGap
        canvas.drawText(line2, padH, y, bodyPaint)
        y += lineGap
        canvas.drawText(line3, padH, y, subPaint)

        return mutable
    }
}
