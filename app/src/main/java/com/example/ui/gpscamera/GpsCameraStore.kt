package com.example.ui.gpscamera

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object GpsCameraStore {
    private const val PREFS_NAME = "khodiyar_gps_camera_prefs"
    private const val DIR_NAME = "gps_camera"
    private const val INDEX_FILE = "evidence_index.json"

    fun mediaDir(context: Context): File {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun pdfCacheDir(context: Context): File {
        val dir = File(context.cacheDir, "gps_camera_pdfs")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun createTempCaptureFile(context: Context, extension: String = "jpg"): File {
        return File(mediaDir(context), "raw_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$extension")
    }

    fun generateProofCode(timestampMs: Long = System.currentTimeMillis()): String {
        val tsPart = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(timestampMs))
        val suffix = UUID.randomUUID().toString().replace("-", "").take(4).uppercase(Locale.US)
        return "KRD-$tsPart-$suffix"
    }

    fun formatDateTimeDisplay(timestampMs: Long = System.currentTimeMillis()): String {
        return SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(Date(timestampMs))
    }

    fun formatWatermarkDateTime(timestampMs: Long = System.currentTimeMillis()): String {
        return SimpleDateFormat("dd/MM/yyyy | HH:mm:ss", Locale.US).format(Date(timestampMs)) + " IST"
    }

    fun computeSha256(file: File): String {
        return try {
            val md = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buffer = ByteArray(8192)
                var read = input.read(buffer)
                while (read != -1) {
                    md.update(buffer, 0, read)
                    read = input.read(buffer)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            ""
        }
    }

    fun availableStorageGb(context: Context): String {
        return try {
            val stat = StatFs(context.filesDir.absolutePath)
            val freeBytes = stat.availableBlocksLong * stat.blockSizeLong
            val freeGb = freeBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
            String.format(Locale.US, "%.1f GB", freeGb)
        } catch (_: Exception) {
            "-- GB"
        }
    }

    fun loadSettings(context: Context, defaultOfficerName: String): GpsCameraSettings {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedOfficer = p.getString("officer_name", null)
        return GpsCameraSettings(
            showGps = p.getBoolean("show_gps", true),
            showAltitude = p.getBoolean("show_altitude", true),
            showHeading = p.getBoolean("show_heading", true),
            showDateTime = p.getBoolean("show_datetime", true),
            showBeatName = p.getBoolean("show_beat", false),
            showMiniMapQr = p.getBoolean("show_minimap_qr", false),
            showProofCode = p.getBoolean("show_proof_code", true),
            showOfficerName = p.getBoolean("show_officer_name", true),
            showClickedVia = p.getBoolean("show_clicked_via", true),
            showCustomNote = p.getBoolean("show_custom_note", true),
            officerName = savedOfficer?.takeIf { it.isNotBlank() } ?: defaultOfficerName.ifBlank { "N.K. Chaudhari" },
            beatNameOverride = p.getString("beat_override", "").orEmpty(),
            silentShutter = p.getBoolean("silent_shutter", false),
            decimalPlaces = p.getInt("decimal_places", 7).coerceIn(5, 8)
        )
    }

    fun saveSettings(context: Context, settings: GpsCameraSettings) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
            putBoolean("show_gps", settings.showGps)
            putBoolean("show_altitude", settings.showAltitude)
            putBoolean("show_heading", settings.showHeading)
            putBoolean("show_datetime", settings.showDateTime)
            putBoolean("show_beat", settings.showBeatName)
            putBoolean("show_minimap_qr", settings.showMiniMapQr)
            putBoolean("show_proof_code", settings.showProofCode)
            putBoolean("show_officer_name", settings.showOfficerName)
            putBoolean("show_clicked_via", settings.showClickedVia)
            putBoolean("show_custom_note", settings.showCustomNote)
            putString("officer_name", settings.officerName.trim())
            putString("beat_override", settings.beatNameOverride.trim())
            putBoolean("silent_shutter", settings.silentShutter)
            putInt("decimal_places", settings.decimalPlaces.coerceIn(5, 8))
            apply()
        }
    }

    @Synchronized
    fun loadEvidenceList(context: Context): List<GpsEvidenceItem> {
        return try {
            val file = File(mediaDir(context), INDEX_FILE)
            if (!file.exists()) return emptyList()
            val arr = JSONArray(file.readText())
            val result = mutableListOf<GpsEvidenceItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val mediaPath = obj.optString("filePath")
                if (mediaPath.isBlank() || !File(mediaPath).exists()) continue
                val thumbPath = obj.optString("thumbnailPath").ifBlank { mediaPath }
                result.add(
                    GpsEvidenceItem(
                        id = obj.optString("id"),
                        proofCode = obj.optString("proofCode"),
                        filePath = mediaPath,
                        thumbnailPath = thumbPath,
                        mediaType = if (obj.optString("mediaType") == GpsMediaType.VIDEO.name) GpsMediaType.VIDEO else GpsMediaType.PHOTO,
                        categoryTag = GpsCaseTag.fromName(obj.optString("categoryTag")),
                        note = obj.optString("note"),
                        hasGpsFix = obj.optBoolean("hasGpsFix", false),
                        latitude = obj.optDouble("latitude", 0.0),
                        longitude = obj.optDouble("longitude", 0.0),
                        accuracyMeters = obj.optDouble("accuracyMeters", 0.0).toFloat(),
                        altitudeMeters = if (obj.has("altitudeMeters") && !obj.isNull("altitudeMeters")) obj.optDouble("altitudeMeters") else null,
                        headingDeg = if (obj.has("headingDeg") && !obj.isNull("headingDeg")) obj.optDouble("headingDeg").toFloat() else null,
                        beatName = obj.optString("beatName"),
                        officerName = obj.optString("officerName"),
                        timestampMs = obj.optLong("timestampMs", 0L),
                        dateTimeDisplay = obj.optString("dateTimeDisplay"),
                        sha256Hash = obj.optString("sha256Hash"),
                        fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
                        attachedTo = obj.optString("attachedTo")
                    )
                )
            }
            result.sortedByDescending { it.timestampMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun saveEvidenceItem(context: Context, item: GpsEvidenceItem): List<GpsEvidenceItem> {
        val current = loadEvidenceList(context).filterNot { it.id == item.id }.toMutableList()
        current.add(0, item)
        persistList(context, current)
        return current
    }

    @Synchronized
    fun deleteEvidenceItem(context: Context, item: GpsEvidenceItem): List<GpsEvidenceItem> {
        runCatching { File(item.filePath).delete() }
        if (item.thumbnailPath != item.filePath) {
            runCatching { File(item.thumbnailPath).delete() }
        }
        val updated = loadEvidenceList(context).filterNot { it.id == item.id }
        persistList(context, updated)
        return updated
    }

    @Synchronized
    fun markEvidenceAttached(context: Context, itemId: String, targetLabel: String): List<GpsEvidenceItem> {
        val updated = loadEvidenceList(context).map {
            if (it.id == itemId) {
                val merged = if (it.attachedTo.isBlank()) targetLabel
                else if (it.attachedTo.contains(targetLabel)) it.attachedTo
                else "${it.attachedTo}, $targetLabel"
                it.copy(attachedTo = merged)
            } else it
        }
        persistList(context, updated)
        return updated
    }

    private fun persistList(context: Context, items: List<GpsEvidenceItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("proofCode", item.proofCode)
                put("filePath", item.filePath)
                put("thumbnailPath", item.thumbnailPath)
                put("mediaType", item.mediaType.name)
                put("categoryTag", item.categoryTag.name)
                put("note", item.note)
                put("hasGpsFix", item.hasGpsFix)
                put("latitude", item.latitude)
                put("longitude", item.longitude)
                put("accuracyMeters", item.accuracyMeters.toDouble())
                if (item.altitudeMeters != null) put("altitudeMeters", item.altitudeMeters) else put("altitudeMeters", JSONObject.NULL)
                if (item.headingDeg != null) put("headingDeg", item.headingDeg.toDouble()) else put("headingDeg", JSONObject.NULL)
                put("beatName", item.beatName)
                put("officerName", item.officerName)
                put("timestampMs", item.timestampMs)
                put("dateTimeDisplay", item.dateTimeDisplay)
                put("sha256Hash", item.sha256Hash)
                put("fileSizeBytes", item.fileSizeBytes)
                put("attachedTo", item.attachedTo)
            }
            arr.put(obj)
        }
        File(mediaDir(context), INDEX_FILE).writeText(arr.toString())
    }

    fun getShareUri(context: Context, filePath: String): Uri {
        val file = File(filePath)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun buildEvidenceCaption(item: GpsEvidenceItem, decimals: Int = 7): String {
        return buildString {
            appendLine("ગુજરાત વન વિભાગ | ${item.beatName} (ખોડિયાર રાઉન્ડ)")
            appendLine("કેટેગરી: ${item.categoryTag.labelGu}")
            appendLine("GPS: ${item.formatLatLng(decimals)} (${if (item.hasGpsFix) String.format(Locale.US, "±%.1fm", item.accuracyMeters) else "N/A"})")
            appendLine("ઊંચાઈ: ${item.formatAltitude()} | Heading: ${item.formatHeading()}")
            appendLine("સમય: ${item.dateTimeDisplay} | ID: ${item.proofCode}")
            if (item.note.isNotBlank()) appendLine("નોંધ: ${item.note}")
            append("SHA-256: ${item.shortSha256} • ${item.officerName}")
        }
    }

    fun shareToWhatsAppOrChooser(context: Context, item: GpsEvidenceItem, decimals: Int = 7, preferWhatsApp: Boolean = true) {
        val uri = getShareUri(context, item.filePath)
        val mime = if (item.mediaType == GpsMediaType.VIDEO) "video/mp4" else "image/jpeg"
        val caption = buildEvidenceCaption(item, decimals)
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (preferWhatsApp) {
            val waIntent = Intent(baseIntent).setPackage("com.whatsapp")
            try {
                context.startActivity(waIntent)
                return
            } catch (_: Exception) {
                // Fall back to system chooser
            }
        }
        context.startActivity(Intent.createChooser(baseIntent, "પુરાવો શેર કરો"))
    }

    fun sharePdfFile(context: Context, pdfFile: File, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "A4 પુરાવા PDF શેર કરો"))
    }

    /**
     * Zero-permission MediaStore export for Android 10+ (API 29+).
     * On API < 29, keeps the file safely in app-private storage without requesting broad storage permissions.
     */
    fun exportCopyToGallery(context: Context, item: GpsEvidenceItem): Boolean {
        val src = File(item.filePath)
        if (!src.exists()) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
        return try {
            val isVideo = item.mediaType == GpsMediaType.VIDEO
            val collection = if (isVideo) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val displayName = "${item.proofCode}.${if (isVideo) "mp4" else "jpg"}"
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, if (isVideo) "video/mp4" else "image/jpeg")
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    if (isVideo) "${Environment.DIRECTORY_MOVIES}/KhodiyarGPSCamera"
                    else "${Environment.DIRECTORY_PICTURES}/KhodiyarGPSCamera"
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val inserted = resolver.insert(collection, values) ?: return false
            resolver.openOutputStream(inserted)?.use { out ->
                FileInputStream(src).use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(inserted, values, null, null)
            true
        } catch (_: Exception) {
            false
        }
    }
}
