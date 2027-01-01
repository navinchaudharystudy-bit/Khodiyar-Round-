package com.example.data.patrol

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.InflaterInputStream
import java.util.zip.ZipInputStream

data class PatrolFileParseResult(
    val fileName: String,
    val fileSizeLabel: String,
    val pageCount: Int,
    val extractedEntries: List<PatrolScheduleEntry>,
    val noteMessage: String
)

/**
 * Offline native parser for uploaded Range Patrol Schedule files (.pdf, .xlsx, .csv, .txt).
 * Extracts real dates & patrol duty types without uploading user files to any cloud server.
 */
object PatrolScheduleFileParser {

    private val isoDateRegex = Regex("""\b(20\d{2})[-/.](0?[1-9]|1[0-2])[-/.](0?[1-9]|[12]\d|3[01])\b""")
    private val dmyDateRegex = Regex("""\b(0?[1-9]|[12]\d|3[01])[-/.](0?[1-9]|1[0-2])[-/.](20\d{2})\b""")

    fun parseUri(
        context: Context,
        uri: Uri,
        targetRound: String
    ): Result<PatrolFileParseResult> = runCatching {
        val (fileName, sizeBytes) = queryFileMeta(context, uri)
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("ફાઈલ વાંચી શકાઈ નથી.")

        val actualSize = if (sizeBytes > 0L) sizeBytes else bytes.size.toLong()
        val sizeLabel = PatrolDateFormatterGu.formatFileSize(actualSize)

        var pageCount = 1
        val extractedText = when (ext) {
            "pdf" -> {
                pageCount = countPdfPagesSafely(context, bytes)
                extractTextFromPdfBytes(bytes)
            }
            "xlsx" -> extractTextFromXlsxBytes(bytes)
            else -> bytes.toString(Charsets.UTF_8)
        }

        val entries = extractEntriesFromText(
            rawText = extractedText,
            targetRound = targetRound,
            sourceLabel = if (ext == "xlsx" || ext == "csv") "EXCEL" else "PDF"
        )

        val note = when {
            entries.isNotEmpty() -> "$fileName માંથી $targetRound માટે ${PatrolDateFormatterGu.toGujaratiDigits(entries.size)} તારીખો મળી."
            ext == "pdf" -> "$fileName અપલોડ થઈ ($pageCount પેજ). સ્કેન કરેલી PDF હોય તો 'તારીખ સેટ કરો' ટેબથી તારીખો ઉમેરો."
            else -> "$fileName અપલોડ થઈ, પરંતુ માન્ય તારીખ ફોર્મેટ (DD/MM/YYYY) મળ્યું નથી."
        }

        PatrolFileParseResult(
            fileName = fileName,
            fileSizeLabel = sizeLabel,
            pageCount = pageCount,
            extractedEntries = entries,
            noteMessage = note
        )
    }

    private fun queryFileMeta(context: Context, uri: Uri): Pair<String, Long> {
        var name = "Patrol_Schedule.pdf"
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }

    private fun countPdfPagesSafely(context: Context, bytes: ByteArray): Int {
        val temp = File(context.cacheDir, "patrol_parse_tmp_${System.currentTimeMillis()}.pdf")
        return try {
            FileOutputStream(temp).use { it.write(bytes) }
            ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer -> renderer.pageCount.coerceAtLeast(1) }
            }
        } catch (_: Exception) {
            1
        } finally {
            runCatching { temp.delete() }
        }
    }

    private fun extractTextFromPdfBytes(bytes: ByteArray): String {
        val sb = StringBuilder()
        val rawLatin = String(bytes, Charsets.ISO_8859_1)
        sb.append(rawLatin).append('\n')

        // Best-effort decompression of FlateDecode streams inside PDF
        var cursor = 0
        var streamCount = 0
        while (streamCount < 40) {
            val startTag = rawLatin.indexOf("stream", cursor)
            if (startTag < 0) break
            var dataStart = startTag + 6
            if (dataStart < bytes.size && bytes[dataStart] == '\r'.code.toByte()) dataStart++
            if (dataStart < bytes.size && bytes[dataStart] == '\n'.code.toByte()) dataStart++
            val endTag = rawLatin.indexOf("endstream", dataStart)
            if (endTag <= dataStart) break
            val sliceLen = (endTag - dataStart).coerceAtMost(512_000)
            if (sliceLen > 8) {
                runCatching {
                    val inflated = InflaterInputStream(
                        ByteArrayInputStream(bytes, dataStart, sliceLen)
                    ).use { it.readBytes() }
                    sb.append(String(inflated, Charsets.UTF_8)).append('\n')
                }
            }
            cursor = endTag + 9
            streamCount++
        }
        return sb.toString()
    }

    private fun extractTextFromXlsxBytes(bytes: ByteArray): String {
        val sharedStrings = mutableListOf<String>()
        val sheetXmls = mutableListOf<String>()
        val xmlTagRegex = Regex("<[^>]+>")

        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val entryName = entry.name.lowercase(Locale.US)
                    if (entryName == "xl/sharedstrings.xml") {
                        val content = zis.readBytes().toString(Charsets.UTF_8)
                        Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL)
                            .findAll(content)
                            .forEach { m -> sharedStrings.add(m.groupValues[1].trim()) }
                    } else if (entryName.startsWith("xl/worksheets/sheet") && entryName.endsWith(".xml")) {
                        sheetXmls.add(zis.readBytes().toString(Charsets.UTF_8))
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }

        val sb = StringBuilder()
        if (sharedStrings.isNotEmpty()) {
            sb.append(sharedStrings.joinToString("\n")).append('\n')
        }
        sheetXmls.forEach { xml ->
            val plain = xml.replace(Regex("</row>"), "\n")
                .replace(Regex("</c>"), " ")
                .replace(xmlTagRegex, "")
            sb.append(plain).append('\n')
        }
        return sb.toString()
    }

    private fun extractEntriesFromText(
        rawText: String,
        targetRound: String,
        sourceLabel: String
    ): List<PatrolScheduleEntry> {
        val roundKeyword = targetRound.replace(" રાઉન્ડ", "").trim()
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotBlank() }

        // If the document contains round-specific lines, filter to lines mentioning the target round
        val hasAnyRoundMention = lines.any { line ->
            RANGE_PATROL_ROUNDS.any { r ->
                val kw = r.replace(" રાઉન્ડ", "").trim()
                line.contains(kw, ignoreCase = true) ||
                    (kw.contains("ખોડિયાર") && line.contains("khodiyar", ignoreCase = true))
            }
        }

        val candidateLines = if (hasAnyRoundMention) {
            lines.filter { line ->
                line.contains(roundKeyword, ignoreCase = true) ||
                    (roundKeyword.contains("ખોડિયાર") && line.contains("khodiyar", ignoreCase = true))
            }
        } else {
            lines
        }

        val foundDates = linkedMapOf<String, String>() // dateIso -> line context
        candidateLines.forEach { line ->
            isoDateRegex.findAll(line).forEach { m ->
                val y = m.groupValues[1].toInt()
                val mo = m.groupValues[2].toInt()
                val d = m.groupValues[3].toInt()
                val iso = String.format(Locale.US, "%04d-%02d-%02d", y, mo, d)
                foundDates.putIfAbsent(iso, line)
            }
            dmyDateRegex.findAll(line).forEach { m ->
                val d = m.groupValues[1].toInt()
                val mo = m.groupValues[2].toInt()
                val y = m.groupValues[3].toInt()
                val iso = String.format(Locale.US, "%04d-%02d-%02d", y, mo, d)
                foundDates.putIfAbsent(iso, line)
            }
        }

        return foundDates.entries.sortedBy { it.key }.take(31).map { (iso, line) ->
            val (display, dow) = PatrolDateFormatterGu.formatDateParts(iso)
            val (typeLabel, isNight) = inferPatrolType(line)
            PatrolScheduleEntry(
                id = UUID.randomUUID().toString(),
                dateIso = iso,
                displayDateGu = display,
                dayOfWeekGu = dow,
                patrolTypeLabel = typeLabel,
                isNight = isNight,
                roundName = targetRound,
                source = sourceLabel
            )
        }
    }

    private fun inferPatrolType(line: String): Pair<String, Boolean> {
        val lower = line.lowercase(Locale.US)
        return when {
            lower.contains("night") || line.contains("નાઈટ") || line.contains("રાત્રિ") || line.contains("ગશ્ત") ->
                "નાઈટ ગશ્ત (Night)" to true
            lower.contains("vehicle") || lower.contains("jeep") || line.contains("વાહન") ->
                "વાહન પેટ્રોલિંગ (Day)" to false
            lower.contains("joint") || line.contains("સંયુક્ત") || line.contains("હદ") ->
                "સંયુક્ત હદ પેટ્રોલિંગ" to false
            else ->
                "પગપાળા બીટ પેટ્રોલિંગ (Day)" to false
        }
    }
}
