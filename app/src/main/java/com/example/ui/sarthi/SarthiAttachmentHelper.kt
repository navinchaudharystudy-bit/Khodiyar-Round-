package com.example.ui.sarthi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

/**
 * Safely reads user-selected attachments for Sarthi AI:
 * - Images (scaled JPEG base64)
 * - PDF (base64 inline data up to 6 MB)
 * - Word (.docx) & Excel (.xlsx) (pure Kotlin ZIP/XML text extraction)
 * - Text / CSV
 */
object SarthiAttachmentHelper {
    private const val MAX_PDF_BYTES = 6L * 1024L * 1024L
    private const val MAX_OFFICE_BYTES = 8L * 1024L * 1024L
    private const val MAX_EXTRACTED_CHARS = 28_000

    suspend fun loadFromUri(context: Context, uri: Uri): Result<SarthiAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri).orEmpty().lowercase()
            val (name, size) = queryNameAndSize(context, uri)
            val lowerName = name.lowercase()

            when {
                mime.startsWith("image/") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".png") || lowerName.endsWith(".webp") -> {
                    val bitmap = resolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    } ?: error("ફોટો વાંચી શકાયો નથી.")
                    val scaled = scaleBitmap(bitmap, maxDim = 1280)
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    val bytes = out.toByteArray()
                    SarthiAttachment(
                        displayName = name.ifBlank { "photo.jpg" },
                        mimeType = "image/jpeg",
                        kind = SarthiAttachmentKind.IMAGE,
                        sizeBytes = bytes.size.toLong(),
                        inlineBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                        previewUri = uri.toString()
                    )
                }

                mime == "application/pdf" || lowerName.endsWith(".pdf") -> {
                    val bytes = readBytesLimited(resolver.openInputStream(uri), MAX_PDF_BYTES)
                        ?: error("PDF ફાઈલ 6 MB કરતાં મોટી છે. નાની PDF પસંદ કરો.")
                    SarthiAttachment(
                        displayName = name.ifBlank { "document.pdf" },
                        mimeType = "application/pdf",
                        kind = SarthiAttachmentKind.PDF,
                        sizeBytes = bytes.size.toLong(),
                        inlineBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                        previewUri = uri.toString()
                    )
                }

                mime.contains("wordprocessingml") || lowerName.endsWith(".docx") -> {
                    val bytes = readBytesLimited(resolver.openInputStream(uri), MAX_OFFICE_BYTES)
                        ?: error("Word (.docx) ફાઈલ 8 MB કરતાં મોટી છે.")
                    val text = extractDocxText(bytes).ifBlank { "(આ .docx ફાઈલમાં વાંચવા યોગ્ય ટેક્સ્ટ મળી નથી.)" }
                    SarthiAttachment(
                        displayName = name.ifBlank { "document.docx" },
                        mimeType = mime.ifBlank { "application/vnd.openxmlformats-officedocument.wordprocessingml.document" },
                        kind = SarthiAttachmentKind.DOCX,
                        sizeBytes = size.takeIf { it > 0 } ?: bytes.size.toLong(),
                        extractedText = text,
                        previewUri = uri.toString()
                    )
                }

                mime.contains("spreadsheetml") || lowerName.endsWith(".xlsx") -> {
                    val bytes = readBytesLimited(resolver.openInputStream(uri), MAX_OFFICE_BYTES)
                        ?: error("Excel (.xlsx) ફાઈલ 8 MB કરતાં મોટી છે.")
                    val text = extractXlsxText(bytes).ifBlank { "(આ .xlsx ફાઈલમાં વાંચવા યોગ્ય ટેક્સ્ટ/ડેટા મળ્યો નથી.)" }
                    SarthiAttachment(
                        displayName = name.ifBlank { "sheet.xlsx" },
                        mimeType = mime.ifBlank { "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" },
                        kind = SarthiAttachmentKind.XLSX,
                        sizeBytes = size.takeIf { it > 0 } ?: bytes.size.toLong(),
                        extractedText = text,
                        previewUri = uri.toString()
                    )
                }

                else -> {
                    val bytes = readBytesLimited(resolver.openInputStream(uri), 1024L * 1024L)
                        ?: error("આ ફાઈલ 1 MB કરતાં મોટી છે અથવા સપોર્ટેડ નથી.")
                    val text = String(bytes, Charsets.UTF_8).take(MAX_EXTRACTED_CHARS)
                    SarthiAttachment(
                        displayName = name.ifBlank { "file.txt" },
                        mimeType = mime.ifBlank { "text/plain" },
                        kind = SarthiAttachmentKind.TEXT,
                        sizeBytes = bytes.size.toLong(),
                        extractedText = text,
                        previewUri = uri.toString()
                    )
                }
            }
        }
    }

    private fun queryNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = ""
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) name = cursor.getString(nameIdx).orEmpty()
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                    }
                }
        }
        return name to size
    }

    private fun readBytesLimited(stream: java.io.InputStream?, maxBytes: Long): ByteArray? {
        if (stream == null) return null
        return stream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0L
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return@use null
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
    }

    private fun scaleBitmap(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxDim && h <= maxDim) return source
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        return Bitmap.createScaledBitmap(
            source,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    private fun extractDocxText(bytes: ByteArray): String {
        val sb = StringBuilder()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    val xml = zis.bufferedReader(Charsets.UTF_8).readText()
                    val clean = xml
                        .replace(Regex("</w:p>"), "\n")
                        .replace(Regex("</w:tr>"), "\n")
                        .replace(Regex("<w:tab/>"), "\t")
                        .replace(Regex("<[^>]+>"), "")
                        .replace("&amp;", "&")
                        .replace("&lt;", "<")
                        .replace("&gt;", ">")
                        .replace("&quot;", "\"")
                        .replace("&apos;", "'")
                    sb.append(clean)
                    break
                }
                entry = zis.nextEntry
            }
        }
        return sb.toString().lines().map { it.trimEnd() }.filter { it.isNotBlank() }.joinToString("\n").take(MAX_EXTRACTED_CHARS)
    }

    private fun extractXlsxText(bytes: ByteArray): String {
        val sharedStrings = mutableListOf<String>()
        val sheetTexts = mutableListOf<Pair<String, String>>()

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                when {
                    entry.name == "xl/sharedStrings.xml" -> {
                        val xml = zis.bufferedReader(Charsets.UTF_8).readText()
                        Regex("<si>(.*?)</si>", RegexOption.DOT_MATCHES_ALL).findAll(xml).forEach { m ->
                            val t = m.groupValues[1]
                                .replace(Regex("<[^>]+>"), "")
                                .replace("&amp;", "&")
                                .replace("&lt;", "<")
                                .replace("&gt;", ">")
                                .trim()
                            sharedStrings.add(t)
                        }
                    }
                    entry.name.startsWith("xl/worksheets/sheet") && entry.name.endsWith(".xml") -> {
                        val xml = zis.bufferedReader(Charsets.UTF_8).readText()
                        sheetTexts.add(entry.name to xml)
                    }
                }
                entry = zis.nextEntry
            }
        }

        val sb = StringBuilder()
        sheetTexts.sortedBy { it.first }.take(4).forEach { (sheetName, xml) ->
            sb.appendLine("--- ${sheetName.substringAfterLast('/').removeSuffix(".xml")} ---")
            Regex("<row[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL).findAll(xml).take(200).forEach { rowMatch ->
                val cells = mutableListOf<String>()
                Regex("<c([^>]*)>(.*?)</c>", RegexOption.DOT_MATCHES_ALL).findAll(rowMatch.groupValues[1]).forEach { cellMatch ->
                    val attrs = cellMatch.groupValues[1]
                    val body = cellMatch.groupValues[2]
                    val isShared = attrs.contains("t=\"s\"")
                    val vText = Regex("<v>(.*?)</v>").find(body)?.groupValues?.get(1).orEmpty()
                    val inlineText = Regex("<t[^>]*>(.*?)</t>").find(body)?.groupValues?.get(1).orEmpty()
                    val cellVal = when {
                        inlineText.isNotBlank() -> inlineText
                        isShared -> vText.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                        else -> vText
                    }.trim()
                    if (cellVal.isNotBlank()) cells.add(cellVal)
                }
                if (cells.isNotEmpty()) sb.appendLine(cells.joinToString(" | "))
            }
        }
        return sb.toString().take(MAX_EXTRACTED_CHARS)
    }

    fun formatSize(bytes: Long): String = when {
        bytes <= 0L -> ""
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024f * 1024f))
    }
}
