package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.local.ForestDocumentEntity
import com.example.data.local.VaultFolderEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

data class ImportedPdfInfo(
    val localPath: String,
    val displayName: String,
    val sizeBytes: Long
)

data class DocumentAssetSummary(
    val pdfAssetId: String = "",
    val pdfChunks: Int = 0,
    val pdfName: String = "",
    val pdfSizeBytes: Long = 0L,
    val pdfDownloadUrl: String = "",
    val pdfStoragePath: String = "",
    val photoAssets: List<PhotoAssetMeta> = emptyList()
)

data class PhotoAssetMeta(
    val assetId: String,
    val fileName: String,
    val chunks: Int = 0,
    val downloadUrl: String = "",
    val storagePath: String = "",
    val sizeBytes: Long = 0L
)

enum class VaultPrimaryType(val labelGu: String) {
    PDF("PDF"),
    PHOTO("ફોટો"),
    TEXT("લખાણ")
}

object DocumentVaultHelper {
    const val OTHER_CATEGORY = "અન્ય (મારી રીતે લખો)"
    const val LEGACY_OTHER_CATEGORY = "અન્ય દસ્તાવેજ"
    const val ROOT_FOLDER_LABEL = "મુખ્ય"
    const val ROOT_DROPDOWN_LABEL = "મુખ્ય (Root)"
    const val CHUNK_CHAR_SIZE = 450_000
    const val MAX_PHOTO_DIMENSION = 1280
    const val PHOTO_JPEG_QUALITY = 85

    val vaultBeats = listOf(
        "ખોડિયાર રાઉન્ડ",
        "દુબડી બીટ",
        "સામુદ્રી બીટ",
        "વિછૂડા બીટ",
        "નાકા પોસ્ટ"
    )

    fun vaultDir(context: Context): File {
        val dir = File(context.filesDir, "vault_docs")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun cleanPlainText(raw: String): String {
        return raw.replace("*", "").replace("~", "").trim()
    }

    fun displayCategory(doc: ForestDocumentEntity): String {
        return when {
            doc.customCategory.isNotBlank() -> doc.customCategory.trim()
            doc.category == OTHER_CATEGORY || doc.category == LEGACY_OTHER_CATEGORY -> OTHER_CATEGORY
            doc.category.isNotBlank() -> doc.category.trim()
            else -> OTHER_CATEGORY
        }
    }

    fun parsePhotoPaths(json: String): List<String> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val path = arr.optString(i).trim()
                    if (path.isNotBlank()) add(path)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodePhotoPaths(paths: List<String>): String {
        val arr = JSONArray()
        paths.filter { it.isNotBlank() }.distinct().forEach { arr.put(it) }
        return arr.toString()
    }

    fun parseAssetSummary(json: String): DocumentAssetSummary {
        if (json.isBlank()) return DocumentAssetSummary()
        return runCatching {
            val obj = JSONObject(json)
            val photos = buildList {
                val arr = obj.optJSONArray("photoAssets") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val id = item.optString("assetId").trim()
                    val name = item.optString("fileName").trim()
                    val chunks = item.optInt("chunks", 0).coerceAtLeast(0)
                    val dlUrl = item.optString("downloadUrl").trim()
                    val stPath = item.optString("storagePath").trim()
                    val sizeBytes = item.optLong("sizeBytes", 0L).coerceAtLeast(0L)
                    if (id.isNotBlank() || dlUrl.isNotBlank()) {
                        add(
                            PhotoAssetMeta(
                                assetId = id.ifBlank { "photo_$i" },
                                fileName = name,
                                chunks = chunks,
                                downloadUrl = dlUrl,
                                storagePath = stPath,
                                sizeBytes = sizeBytes
                            )
                        )
                    }
                }
            }
            DocumentAssetSummary(
                pdfAssetId = obj.optString("pdfAssetId"),
                pdfChunks = obj.optInt("pdfChunks", 0).coerceAtLeast(0),
                pdfName = obj.optString("pdfName"),
                pdfSizeBytes = obj.optLong("pdfSizeBytes", 0L).coerceAtLeast(0L),
                pdfDownloadUrl = obj.optString("pdfDownloadUrl"),
                pdfStoragePath = obj.optString("pdfStoragePath"),
                photoAssets = photos
            )
        }.getOrDefault(DocumentAssetSummary())
    }

    fun encodeAssetSummary(summary: DocumentAssetSummary): String {
        val photosArr = JSONArray()
        summary.photoAssets.forEach { p ->
            photosArr.put(
                JSONObject()
                    .put("assetId", p.assetId)
                    .put("fileName", p.fileName)
                    .put("chunks", p.chunks)
                    .put("downloadUrl", p.downloadUrl)
                    .put("storagePath", p.storagePath)
                    .put("sizeBytes", p.sizeBytes)
            )
        }
        return JSONObject()
            .put("pdfAssetId", summary.pdfAssetId)
            .put("pdfChunks", summary.pdfChunks)
            .put("pdfName", summary.pdfName)
            .put("pdfSizeBytes", summary.pdfSizeBytes)
            .put("pdfDownloadUrl", summary.pdfDownloadUrl)
            .put("pdfStoragePath", summary.pdfStoragePath)
            .put("photoAssets", photosArr)
            .toString()
    }

    fun mergeRemoteDownloadUrlIntoSummary(
        rawSummaryJson: String,
        topLevelDownloadUrl: String,
        fallbackPdfName: String = "",
        fallbackPdfSize: Long = 0L
    ): String {
        val cleanTopUrl = topLevelDownloadUrl.trim()
        if (cleanTopUrl.isBlank()) return rawSummaryJson
        val parsed = parseAssetSummary(rawSummaryJson)
        if (parsed.pdfDownloadUrl.isNotBlank()) return rawSummaryJson
        return encodeAssetSummary(
            parsed.copy(
                pdfDownloadUrl = cleanTopUrl,
                pdfName = parsed.pdfName.ifBlank { fallbackPdfName },
                pdfSizeBytes = if (parsed.pdfSizeBytes > 0L) parsed.pdfSizeBytes else fallbackPdfSize
            )
        )
    }

    fun resolvePdfDownloadUrl(doc: ForestDocumentEntity): String {
        val summary = parseAssetSummary(doc.assetSummaryJson)
        if (summary.pdfDownloadUrl.isNotBlank()) return summary.pdfDownloadUrl.trim()
        if (doc.filePath.startsWith("http://", ignoreCase = true) ||
            doc.filePath.startsWith("https://", ignoreCase = true)
        ) {
            return doc.filePath.trim()
        }
        return ""
    }

    fun hasPdf(doc: ForestDocumentEntity): Boolean {
        val summary = parseAssetSummary(doc.assetSummaryJson)
        return doc.pdfName.isNotBlank() ||
            (doc.filePath.endsWith(".pdf", ignoreCase = true) && doc.filePath.isNotBlank()) ||
            summary.pdfAssetId.isNotBlank() ||
            resolvePdfDownloadUrl(doc).isNotBlank()
    }

    fun hasPhotos(doc: ForestDocumentEntity): Boolean {
        val localCount = parsePhotoPaths(doc.photoPathsJson).size
        val summary = parseAssetSummary(doc.assetSummaryJson)
        return localCount > 0 || summary.photoAssets.isNotEmpty() ||
            (doc.filePath.isNotBlank() && !doc.filePath.endsWith(".pdf", ignoreCase = true) && File(doc.filePath).exists())
    }

    fun hasText(doc: ForestDocumentEntity): Boolean {
        return doc.notes.trim().isNotBlank()
    }

    fun photoCount(doc: ForestDocumentEntity): Int {
        val localCount = parsePhotoPaths(doc.photoPathsJson).size
        val cloudCount = parseAssetSummary(doc.assetSummaryJson).photoAssets.size
        return maxOf(localCount, cloudCount)
    }

    fun primaryType(doc: ForestDocumentEntity): VaultPrimaryType {
        return when {
            hasPdf(doc) -> VaultPrimaryType.PDF
            hasPhotos(doc) -> VaultPrimaryType.PHOTO
            else -> VaultPrimaryType.TEXT
        }
    }

    fun importPdfFromUri(
        context: Context,
        uri: Uri,
        onProgress: ((Int) -> Unit)? = null
    ): ImportedPdfInfo? {
        return runCatching {
            val resolver = context.contentResolver
            var displayName = "document.pdf"
            var sizeBytes = 0L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !c.isNull(nameIdx)) displayName = c.getString(nameIdx)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeBytes = c.getLong(sizeIdx)
                }
            }
            val safeName = displayName
                .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
                .ifBlank { "document.pdf" }
                .let { if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf" }
            val destFile = File(vaultDir(context), "pdf_${UUID.randomUUID().toString().take(10)}_$safeName")
            onProgress?.invoke(0)
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    var read: Int
                    var lastReported = -1
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        copied += read
                        if (sizeBytes > 0L) {
                            val pct = ((copied * 100L) / sizeBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReported) {
                                lastReported = pct
                                onProgress?.invoke(pct)
                            }
                        }
                    }
                    output.flush()
                }
            } ?: return null
            onProgress?.invoke(100)
            val finalSize = if (destFile.length() > 0L) destFile.length() else sizeBytes
            ImportedPdfInfo(
                localPath = destFile.absolutePath,
                displayName = displayName,
                sizeBytes = finalSize
            )
        }.getOrNull()
    }

    /**
     * Imports any image/document URI directly to app-private persistent storage with NO size limit
     * using streaming 64KB chunks (safe for high-resolution photos & large attachments).
     */
    fun importPhotoOriginalFromUri(
        context: Context,
        uri: Uri,
        onProgress: ((Int) -> Unit)? = null
    ): String? {
        return runCatching {
            val resolver = context.contentResolver
            var displayName = "photo_${UUID.randomUUID().toString().take(10)}.jpg"
            var sizeBytes = 0L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !c.isNull(nameIdx)) displayName = c.getString(nameIdx)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeBytes = c.getLong(sizeIdx)
                }
            }
            val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
                .takeIf { it in setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp") }
                ?: run {
                    val mime = resolver.getType(uri).orEmpty().lowercase(Locale.US)
                    when {
                        mime.contains("png") -> "png"
                        mime.contains("webp") -> "webp"
                        mime.contains("heic") -> "heic"
                        mime.contains("gif") -> "gif"
                        else -> "jpg"
                    }
                }
            val destFile = File(vaultDir(context), "img_${UUID.randomUUID().toString().take(12)}.$ext")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        copied += read
                        if (sizeBytes > 0L) {
                            onProgress?.invoke(((copied * 100L) / sizeBytes).toInt().coerceIn(0, 100))
                        }
                    }
                    output.flush()
                }
            } ?: return null
            if (destFile.exists() && destFile.length() > 0L) {
                onProgress?.invoke(100)
                destFile.absolutePath
            } else {
                runCatching { destFile.delete() }
                null
            }
        }.getOrNull()
    }

    fun compressAndSavePhotoFromUri(context: Context, uri: Uri): String? {
        return runCatching {
            val resolver = context.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_PHOTO_DIMENSION)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                ?: return null
            val rotation = resolver.openInputStream(uri)?.use { stream ->
                runCatching {
                    val exif = ExifInterface(stream)
                    when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                }.getOrDefault(0f)
            } ?: 0f
            val rotated = if (rotation != 0f) {
                val matrix = Matrix().apply { postRotate(rotation) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                    if (it != decoded) decoded.recycle()
                }
            } else decoded
            compressAndSaveBitmap(context, rotated).also {
                if (!rotated.isRecycled) rotated.recycle()
            }
        }.getOrNull()
    }

    fun compressAndSaveBitmap(context: Context, bitmap: Bitmap): String? {
        return runCatching {
            val scaled = scaleDownIfNeeded(bitmap, MAX_PHOTO_DIMENSION)
            val outFile = File(vaultDir(context), "img_${UUID.randomUUID().toString().take(12)}.jpg")
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, PHOTO_JPEG_QUALITY, fos)
            }
            if (scaled !== bitmap) scaled.recycle()
            outFile.absolutePath
        }.getOrNull()
    }

    private fun scaleDownIfNeeded(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxDim && h <= maxDim) return source
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, newW, newH, true)
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqSize: Int): Int {
        var inSampleSize = 1
        if (height > reqSize || width > reqSize) {
            val halfH = height / 2
            val halfW = width / 2
            while ((halfH / inSampleSize) >= reqSize && (halfW / inSampleSize) >= reqSize) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    fun readFileAsBase64Chunks(file: File): List<String> {
        if (!file.exists() || file.length() <= 0L) return emptyList()
        return runCatching {
            val encoded = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
            encoded.chunked(CHUNK_CHAR_SIZE)
        }.getOrDefault(emptyList())
    }

    fun writeBase64ChunksToFile(chunks: List<String>, targetFile: File): Boolean {
        if (chunks.isEmpty()) return false
        return decodeBase64PdfToFile(chunks.joinToString(""), targetFile)
    }

    /**
     * Decodes a Base64 string or `data:application/pdf;base64,...` DataURL cleanly into a local File.
     */
    fun decodeBase64PdfToFile(rawBase64OrDataUrl: String, targetFile: File): Boolean {
        val trimmed = rawBase64OrDataUrl.trim()
        if (trimmed.isEmpty()) return false
        return runCatching {
            val payload = if (trimmed.contains("base64,", ignoreCase = true)) {
                trimmed.substringAfter("base64,", trimmed)
            } else {
                trimmed
            }.replace("\\s".toRegex(), "")
            val bytes = Base64.decode(payload, Base64.DEFAULT)
            if (bytes.isEmpty()) return false
            targetFile.parentFile?.mkdirs()
            targetFile.writeBytes(bytes)
            targetFile.exists() && targetFile.length() > 0L
        }.getOrDefault(false)
    }

    // ---- Nested Folder Tree Helpers ----

    fun buildFolderBreadcrumbs(
        currentFolderId: String?,
        allFolders: List<VaultFolderEntity>
    ): List<VaultFolderEntity> {
        if (currentFolderId.isNullOrBlank()) return emptyList()
        val byId = allFolders.associateBy { it.id }
        val chain = mutableListOf<VaultFolderEntity>()
        val visited = mutableSetOf<String>()
        var cursorId: String? = currentFolderId
        while (!cursorId.isNullOrBlank() && visited.add(cursorId)) {
            val folder = byId[cursorId] ?: break
            chain.add(folder)
            cursorId = folder.parentId
        }
        return chain.reversed()
    }

    fun buildFolderPathLabel(
        folderId: String?,
        allFolders: List<VaultFolderEntity>
    ): String {
        val crumbs = buildFolderBreadcrumbs(folderId, allFolders)
        return if (crumbs.isEmpty()) {
            ROOT_FOLDER_LABEL
        } else {
            buildString {
                append(ROOT_FOLDER_LABEL)
                crumbs.forEach { append(" > ").append(cleanPlainText(it.name)) }
            }
        }
    }

    fun collectDescendantFolderIds(
        rootId: String,
        allFolders: List<VaultFolderEntity>
    ): Set<String> {
        val childrenByParent = allFolders.groupBy { it.parentId }
        val descendants = mutableSetOf<String>()
        val queue = ArrayDeque<String>()
        queue.add(rootId)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            childrenByParent[current].orEmpty().forEach { child ->
                if (child.id != rootId && descendants.add(child.id)) {
                    queue.add(child.id)
                }
            }
        }
        return descendants
    }

    fun countFolderContents(
        folderId: String,
        allFolders: List<VaultFolderEntity>,
        allDocs: List<ForestDocumentEntity>
    ): Pair<Int, Int> {
        val subFolders = allFolders.count { it.parentId == folderId }
        val docs = allDocs.count { it.folderId == folderId }
        return subFolders to docs
    }

    fun countFolderContentsRecursive(
        folderId: String,
        allFolders: List<VaultFolderEntity>,
        allDocs: List<ForestDocumentEntity>
    ): Pair<Int, Int> {
        val descendants = collectDescendantFolderIds(folderId, allFolders)
        val allTargetIds = descendants + folderId
        val docsCount = allDocs.count { it.folderId in allTargetIds }
        return descendants.size to docsCount
    }

    fun sortedFolderOptions(
        allFolders: List<VaultFolderEntity>,
        excludedIds: Set<String> = emptySet()
    ): List<Pair<String?, String>> {
        val folderItems = allFolders
            .filter { it.id !in excludedIds }
            .map { folder -> folder.id to buildFolderPathLabel(folder.id, allFolders) }
            .sortedBy { it.second.lowercase(Locale.getDefault()) }
        return listOf(null to ROOT_DROPDOWN_LABEL) + folderItems
    }

    fun deleteLocalFilesForDoc(doc: ForestDocumentEntity) {
        if (doc.filePath.isNotBlank()) {
            val f = File(doc.filePath)
            if (f.exists() && f.absolutePath.contains("vault_docs")) {
                runCatching { f.delete() }
            }
        }
        parsePhotoPaths(doc.photoPathsJson).forEach { path ->
            val f = File(path)
            if (f.exists() && f.absolutePath.contains("vault_docs")) {
                runCatching { f.delete() }
            }
        }
    }

    fun copyTextToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, cleanPlainText(text)))
    }

    fun fileUriForProvider(context: Context, file: File): Uri? {
        return runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }

    fun openPdfExternally(context: Context, file: File): Boolean {
        if (!file.exists() || file.length() <= 0L) return false
        val uri = fileUriForProvider(context, file) ?: return false
        val viewStarted = runCatching {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                clipData = ClipData.newRawUri("PDF", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(viewIntent, "PDF ખોલો").apply {
                clipData = ClipData.newRawUri("PDF", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
        if (viewStarted) return true
        return runCatching {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri("PDF", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(shareIntent, "PDF અન્ય એપમાં ખોલો / શેર કરો").apply {
                clipData = ClipData.newRawUri("PDF", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun saveFileToDownloads(context: Context, file: File, mimeType: String, displayName: String): Boolean {
        if (!file.exists() || file.length() <= 0L) return false
        val safeName = displayName
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim()
            .ifBlank { file.name }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            var destUri: Uri? = null
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/GujaratForestVault")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                destUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
                val targetUri = destUri!!
                val written = resolver.openOutputStream(targetUri)?.use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    true
                } ?: false
                if (!written) {
                    runCatching { resolver.delete(targetUri, null, null) }
                    return false
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(targetUri, values, null, null)
                true
            }.getOrElse {
                destUri?.let { orphan -> runCatching { resolver.delete(orphan, null, null) } }
                false
            }
        } else {
            val fallbackDir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir,
                "GujaratForestVault"
            )
            val savedLocally = runCatching {
                fallbackDir.mkdirs()
                val outFile = File(fallbackDir, safeName)
                file.inputStream().use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                }
                outFile.exists() && outFile.length() > 0L
            }.getOrDefault(false)
            if (savedLocally) return true
            val uri = fileUriForProvider(context, file) ?: return false
            runCatching {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newRawUri("VaultFile", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(share, "ફાઇલ સાચવો / શેર કરો"))
                true
            }.getOrDefault(false)
        }
    }

    fun buildShareSummaryText(doc: ForestDocumentEntity): String {
        return buildString {
            appendLine("ગુજરાત વન વિભાગ — દસ્તાવેજ વ્યવસ્થાપન")
            appendLine("દસ્તાવેજ: ${cleanPlainText(doc.title)}")
            appendLine("શ્રેણી: ${cleanPlainText(displayCategory(doc))}")
            if (doc.docNumber.isNotBlank()) {
                appendLine("પરિપત્ર / ફાઇલ નંબર: ${cleanPlainText(doc.docNumber)}")
            }
            if (doc.beat.isNotBlank()) {
                appendLine("બીટ / વિસ્તાર: ${cleanPlainText(doc.beat)}")
            }
            if (doc.date.isNotBlank()) {
                appendLine("તારીખ: ${DateTimeHelper.formatDisplayDate(doc.date)}")
            }
            if (doc.pdfName.isNotBlank()) {
                appendLine("PDF ફાઇલ: ${doc.pdfName}${if (doc.pdfSizeBytes > 0L) " (${formatFileSize(doc.pdfSizeBytes)})" else ""}")
            }
            val pCount = photoCount(doc)
            if (pCount > 0) {
                appendLine("જોડેલા ફોટા: $pCount")
            }
            if (doc.notes.isNotBlank()) {
                appendLine()
                appendLine("વિગત:")
                append(cleanPlainText(doc.notes))
            }
        }.trim()
    }

    fun shareDocumentToWhatsApp(context: Context, doc: ForestDocumentEntity) {
        val text = buildShareSummaryText(doc)
        val pdfFile = doc.filePath.takeIf { it.isNotBlank() && it.endsWith(".pdf", ignoreCase = true) }?.let { File(it) }?.takeIf { it.exists() }
        val firstPhotoFile = parsePhotoPaths(doc.photoPathsJson).map { File(it) }.firstOrNull { it.exists() }
        val attachment = pdfFile ?: firstPhotoFile
        val mime = when {
            pdfFile != null -> "application/pdf"
            firstPhotoFile != null -> "image/jpeg"
            else -> "text/plain"
        }

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_TEXT, text)
            if (attachment != null) {
                fileUriForProvider(context, attachment)?.let { uri ->
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        }

        val waIntent = Intent(sendIntent).apply { setPackage("com.whatsapp") }
        val launched = runCatching {
            context.startActivity(waIntent)
            true
        }.getOrDefault(false)

        if (!launched) {
            runCatching {
                context.startActivity(Intent.createChooser(sendIntent, "દસ્તાવેજ શેર કરો"))
            }
        }
    }
}
