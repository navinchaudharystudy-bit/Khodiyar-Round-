package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object LionImageEditorHelper {
    private const val MAX_DIM = 1280
    private const val JPEG_QUALITY = 82

    private fun photoDir(context: Context): File {
        val dir = File(context.filesDir, "lion_biometrics")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun compressAndSaveFromUri(context: Context, uri: Uri): String? {
        return try {
            val bitmap = decodeScaledBitmapFromUri(context, uri) ?: return null
            val rotated = applyExifRotationIfPossible(context, uri, bitmap)
            if (rotated !== bitmap) bitmap.recycle()
            val path = saveBitmapCompressed(context, rotated, prefix = "lion_")
            rotated.recycle()
            path
        } catch (_: Exception) {
            null
        }
    }

    fun decodeScaledBitmapFromFile(path: String, maxDim: Int = MAX_DIM): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists() || file.length() == 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(path, opts)
        }.getOrNull()
    }

    /**
     * Crops [source] using normalized [cropRect] (0f..1f) and applies brightness (-100f..100f)
     * and contrast (0.5f..2.0f) via ColorMatrix for low-light/night lion identification.
     */
    fun cropAndEnhanceBitmap(
        source: Bitmap,
        cropRect: RectF = RectF(0f, 0f, 1f, 1f),
        brightness: Float = 0f,
        contrast: Float = 1f
    ): Bitmap {
        val left = (cropRect.left.coerceIn(0f, 0.95f) * source.width).toInt()
        val top = (cropRect.top.coerceIn(0f, 0.95f) * source.height).toInt()
        val right = (cropRect.right.coerceIn(cropRect.left + 0.05f, 1f) * source.width).toInt()
        val bottom = (cropRect.bottom.coerceIn(cropRect.top + 0.05f, 1f) * source.height).toInt()
        val w = (right - left).coerceAtLeast(1)
        val h = (bottom - top).coerceAtLeast(1)

        val cropped = Bitmap.createBitmap(source, left, top, w, h)
        if (brightness == 0f && contrast == 1f) {
            return cropped
        }

        val out = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val c = contrast.coerceIn(0.5f, 2.2f)
        val b = brightness.coerceIn(-100f, 120f)
        val translate = (-0.5f * c + 0.5f) * 255f + b

        val cm = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(cropped, 0f, 0f, paint)
        if (cropped !== source) cropped.recycle()
        return out
    }

    /** Computes a quick average luminance-based auto-enhancement preset for dark/night shots. */
    fun suggestAutoEnhancePreset(bitmap: Bitmap): Pair<Float, Float> {
        val sample = Bitmap.createScaledBitmap(bitmap, 24, 24, false)
        var sumLum = 0.0
        val total = sample.width * sample.height
        for (y in 0 until sample.height) {
            for (x in 0 until sample.width) {
                val px = sample.getPixel(x, y)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                sumLum += 0.299 * r + 0.587 * g + 0.114 * b
            }
        }
        if (sample !== bitmap) sample.recycle()
        val avgLum = sumLum / total
        return when {
            avgLum < 70.0 -> 48f to 1.38f // Very dark night frame
            avgLum < 105.0 -> 28f to 1.24f // Low light dusk/shade
            avgLum > 195.0 -> -14f to 1.12f // Overexposed bright sunlight
            else -> 12f to 1.18f // Crisp ear/whisker clarity boost
        }
    }

    fun saveBitmapCompressed(context: Context, bitmap: Bitmap, prefix: String = "lion_edit_"): String? {
        return try {
            val scaled = if (bitmap.width > MAX_DIM || bitmap.height > MAX_DIM) {
                val ratio = minOf(MAX_DIM.toFloat() / bitmap.width, MAX_DIM.toFloat() / bitmap.height)
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * ratio).toInt().coerceAtLeast(1),
                    (bitmap.height * ratio).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
            val file = File(photoDir(context), "$prefix${UUID.randomUUID().toString().take(12)}.jpg")
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
            if (scaled !== bitmap) scaled.recycle()
            file.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeScaledBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIM)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    private fun applyExifRotationIfPossible(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        return runCatching {
            val orientation = context.contentResolver.openInputStream(uri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
            val degrees = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (degrees == 0f) bitmap
            else {
                val matrix = Matrix().apply { postRotate(degrees) }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }
        }.getOrDefault(bitmap)
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        if (width <= 0 || height <= 0) return 1
        while (width / inSampleSize > maxDim || height / inSampleSize > maxDim) {
            inSampleSize *= 2
        }
        return inSampleSize
    }
}
