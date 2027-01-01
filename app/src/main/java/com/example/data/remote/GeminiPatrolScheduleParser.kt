package com.example.data.remote

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import com.example.data.patrol.DEFAULT_PATROL_ROUND
import com.example.data.patrol.PatrolDateFormatterGu
import com.example.data.patrol.PatrolScheduleEntry
import com.example.data.patrol.PatrolScheduleFileParser
import com.example.data.patrol.PatrolScheduleMergeEngine
import com.example.data.preferences.UserSessionPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID

data class MultiPatrolParseResult(
    val detectedMonthYear: String,
    val fileNames: List<String>,
    val totalSizeLabel: String,
    val extractedEntries: List<PatrolScheduleEntry>,
    val usedGeminiCount: Int,
    val usedOfflineFallbackCount: Int,
    val statusMessage: String
)

private data class SingleDocParseResult(
    val fileName: String,
    val sizeBytes: Long,
    val detectedMonthYear: String,
    val entries: List<PatrolScheduleEntry>,
    val usedGemini: Boolean
)

/**
 * Universal, future-proof parser for 1 or more Range Night/Day Patrolling PDFs (plus Excel/CSV fallback).
 * Reuses the app's existing Gemini REST setup (`GeminiWildlifeAnalyzer.resolveGeminiApiKey`, `BASE_URL`, `httpClient`).
 * Falls back cleanly to offline `PatrolScheduleFileParser` when offline or when no API key is configured.
 */
object GeminiPatrolScheduleParser {
    private const val TAG = "GeminiPatrolParser"
    private const val MAX_INLINE_PDF_BYTES = 12 * 1024 * 1024 // 12 MB safe inline ceiling
    private const val REQUEST_TIMEOUT_MS = 60_000L

    suspend fun parseMultipleUris(
        context: Context,
        uris: List<Uri>,
        targetRound: String = DEFAULT_PATROL_ROUND,
        fallbackUserName: String = ""
    ): Result<MultiPatrolParseResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(uris.isNotEmpty()) { "કૃપા કરીને ઓછામાં ઓછી એક PDF અથવા Excel ફાઈલ પસંદ કરો." }

            val analyzer = GeminiWildlifeAnalyzer(
                context = context.applicationContext,
                prefs = UserSessionPreferences(context.applicationContext)
            )
            val apiKey = runCatching { analyzer.resolveGeminiApiKey() }.getOrDefault("").trim()

            val fileNames = mutableListOf<String>()
            var totalBytes = 0L
            var detectedMonthYear = ""
            var geminiCount = 0
            var offlineCount = 0
            var combinedEntries: List<PatrolScheduleEntry> = emptyList()

            for (uri in uris) {
                val single = parseSingleUri(
                    context = context,
                    uri = uri,
                    targetRound = targetRound,
                    fallbackUserName = fallbackUserName,
                    apiKey = apiKey
                )
                fileNames.add(single.fileName)
                totalBytes += single.sizeBytes
                if (single.detectedMonthYear.isNotBlank() && detectedMonthYear.isBlank()) {
                    detectedMonthYear = single.detectedMonthYear
                }
                if (single.usedGemini) geminiCount++ else offlineCount++

                if (single.entries.isNotEmpty()) {
                    combinedEntries = PatrolScheduleMergeEngine.mergeEntries(
                        existing = combinedEntries,
                        incoming = single.entries,
                        forceOverwriteManual = false
                    ).mergedEntries
                }
            }

            if (detectedMonthYear.isBlank()) {
                detectedMonthYear = combinedEntries.firstOrNull()?.let {
                    PatrolDateFormatterGu.monthYearFromIso(it.dateIso)
                }.orEmpty()
            }

            val countGu = PatrolDateFormatterGu.toGujaratiDigits(combinedEntries.size)
            val fileCountGu = PatrolDateFormatterGu.toGujaratiDigits(fileNames.size)
            val monthSuffix = if (detectedMonthYear.isNotBlank()) {
                " (${PatrolDateFormatterGu.formatMonthLabelFromMonthYear(detectedMonthYear)})"
            } else {
                ""
            }

            val statusMessage = when {
                combinedEntries.isNotEmpty() && geminiCount > 0 && offlineCount == 0 ->
                    "✓ AI દ્વારા $fileCountGu PDF માંથી $targetRound ની $countGu તારીખો મળી$monthSuffix."
                combinedEntries.isNotEmpty() && geminiCount > 0 ->
                    "✓ $fileCountGu ફાઈલોમાંથી $countGu તારીખો મળી ($geminiCount AI, $offlineCount ઓફલાઈન)$monthSuffix."
                combinedEntries.isNotEmpty() ->
                    "✓ ઓફલાઈન પાર્સર દ્વારા $fileCountGu ફાઈલમાંથી $countGu તારીખો મળી$monthSuffix."
                apiKey.isBlank() ->
                    "ફાઈલ અપલોડ થઈ. Gemini API કી ઉપલબ્ધ ન હોવાથી ઓફલાઈન વાંચ્યું; તારીખ ન મળે તો મેન્યુઅલ ઉમેરો."
                else ->
                    "$fileCountGu ફાઈલ વાંચી, પરંતુ $targetRound માટે નવી તારીખ મળી નથી."
            }

            MultiPatrolParseResult(
                detectedMonthYear = detectedMonthYear,
                fileNames = fileNames,
                totalSizeLabel = PatrolDateFormatterGu.formatFileSize(totalBytes),
                extractedEntries = combinedEntries,
                usedGeminiCount = geminiCount,
                usedOfflineFallbackCount = offlineCount,
                statusMessage = statusMessage
            )
        }
    }

    private suspend fun parseSingleUri(
        context: Context,
        uri: Uri,
        targetRound: String,
        fallbackUserName: String,
        apiKey: String
    ): SingleDocParseResult {
        val (fileName, reportedSize) = queryFileMeta(context, uri)
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.US)
        val isPdf = ext == "pdf" || mime.contains("pdf")

        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: ByteArray(0)
        val actualSize = if (reportedSize > 0L) reportedSize else bytes.size.toLong()

        // Try Gemini inline PDF extraction first when PDF, under size ceiling, and API key is available.
        if (isPdf && apiKey.isNotBlank() && bytes.isNotEmpty() && bytes.size <= MAX_INLINE_PDF_BYTES) {
            val geminiResult = runCatching {
                extractWithGeminiPdf(
                    pdfBytes = bytes,
                    apiKey = apiKey,
                    targetRound = targetRound,
                    fallbackUserName = fallbackUserName
                )
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Gemini PDF extraction failed for $fileName, falling back offline: ${err.message}")
            }.getOrNull()

            if (geminiResult != null) {
                val (detectedMonthYear, geminiEntries) = geminiResult
                if (geminiEntries.isNotEmpty()) {
                    return SingleDocParseResult(
                        fileName = fileName,
                        sizeBytes = actualSize,
                        detectedMonthYear = detectedMonthYear,
                        entries = geminiEntries,
                        usedGemini = true
                    )
                }
            }
        }

        // Offline fallback parser (works for XLSX, CSV, TXT, and text-based PDFs when offline).
        val offline = PatrolScheduleFileParser.parseUri(context, uri, targetRound).getOrNull()
        val offlineEntries = offline?.extractedEntries.orEmpty()
        val offlineMonthYear = offlineEntries.firstOrNull()?.let {
            PatrolDateFormatterGu.monthYearFromIso(it.dateIso)
        }.orEmpty()

        return SingleDocParseResult(
            fileName = offline?.fileName ?: fileName,
            sizeBytes = actualSize,
            detectedMonthYear = offlineMonthYear,
            entries = offlineEntries,
            usedGemini = false
        )
    }

    private suspend fun extractWithGeminiPdf(
        pdfBytes: ByteArray,
        apiKey: String,
        targetRound: String,
        fallbackUserName: String
    ): Pair<String, List<PatrolScheduleEntry>> {
        val base64Pdf = Base64.encodeToString(pdfBytes, Base64.NO_WRAP)
        val prompt = buildExtractionPrompt(targetRound, fallbackUserName)

        val requestJson = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray()
                            .put(
                                JSONObject().put(
                                    "inlineData",
                                    JSONObject()
                                        .put("mimeType", "application/pdf")
                                        .put("data", base64Pdf)
                                )
                            )
                            .put(JSONObject().put("text", prompt))
                    )
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.1)
                    .put("responseMimeType", "application/json")
            )

        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val url = "${GeminiWildlifeAnalyzer.BASE_URL}?key=$encodedKey"
        val request = Request.Builder()
            .url(url)
            .post(requestJson.toString().toRequestBody(GeminiWildlifeAnalyzer.JSON_MEDIA_TYPE))
            .build()

        val rawResponse = withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
            GeminiWildlifeAnalyzer.httpClient.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    error("Gemini HTTP ${resp.code}: ${body.take(180)}")
                }
                body
            }
        } ?: error("Gemini PDF request timed out")

        val textPayload = extractCandidateText(rawResponse)
        val cleanJson = stripMarkdownFences(textPayload)
        return parseExtractedJson(cleanJson, targetRound)
    }

    private fun buildExtractionPrompt(targetRound: String, fallbackUserName: String): String {
        val staffHint = if (fallbackUserName.isNotBlank()) fallbackUserName else "એન.કે. ચૌધરી"
        val isKhodiyar = targetRound.contains("ખોડિયાર") || targetRound.contains("ખોડીયાર") ||
            targetRound.contains("khodiyar", ignoreCase = true)

        val matchingHints = if (isKhodiyar) {
            """
            - Round Name variations (tolerate Gujarati OCR/matra typos): "ખોડિયાર", "ખોડીયાર", "ખોડિયાર રાઉન્ડ", "Khodiyar", "Khodiyar Round".
            - Associated Beat Names (tolerate OCR/matra typos): "દુબડી", "દૂબડી", "Dubdi", "સામુદ્રી", "સમુદ્રી", "Samudri", "વિછુડા", "વીછુડા", "વિછુડા રાઉન્ડ", "Vichuda".
            - Team Code: Match whichever team code (e.g., "S-2" or any code assigned in this PDF) corresponds to Khodiyar Round / those beats in THIS PDF (do not assume S-2 is always fixed across future months).
            - Fallback Staff Name if round/beat is illegible: "$staffHint" (or any similar spelling).
            """.trimIndent()
        } else {
            """
            - Target Round Name (tolerate Gujarati OCR/matra typos): "$targetRound".
            - Match any Team Code, Beat Name, or header explicitly mapped to "$targetRound" in THIS PDF.
            - Fallback Staff Name if round is illegible: "$staffHint".
            """.trimIndent()
        }

        return """
            You are an expert Gujarat Forest Department schedule extractor.
            Carefully read the attached Range Night/Day Patrolling PDF (it may be a Detailed Order PDF with staff/time/location/notes, OR a Summary/Tariz PDF listing consolidated dates and team totals, OR both combined; handle any table layout or future month).

            DYNAMIC MATCHING RULES (match ANY of these):
            $matchingHints

            IMPORTANT EXTRACTION RULES:
            1. Dynamically detect `monthYear` in strict "YYYY-MM" format from the PDF header/title/dates (NEVER invent or hardcode a month or year).
            2. Convert Gujarati digits (૦-૯) to standard ASCII digits (0-9) in `dateIso` and `monthYear`.
            3. Extract EVERY matching patrol date row for the target round as a separate object in `entries`.
            4. If the PDF is a Summary/Tariz table that only lists dates under a team code (e.g., S-2 = Khodiyar Round), still extract every date mapped to that team code and leave unavailable fields as empty string "" or empty array [].
            5. Read the ACTUAL staff names printed in THIS uploaded PDF (do not invent or assume old staff names after transfers).
            6. If a row/order mentions a time window (e.g., "રાત્રે 11:00 થી 04:00"), extract it verbatim into `timeWindow`.
            7. If a row/order mentions a starting/ending depot or location (e.g., "પ્લાસવા ડેપો"), extract it into `startEndLocation`.
            8. If there are special instructions (e.g., joint patrolling, vehicle number, range officer order, remarks), put them in `specialNotes`.
            9. Return STRICT JSON ONLY matching this exact schema:
            {
              "monthYear": "YYYY-MM",
              "entries": [
                {
                  "dateIso": "YYYY-MM-DD",
                  "roundName": "$targetRound",
                  "teamCode": "S-2",
                  "patrolType": "નાઈટ ગશ્ત (Night)",
                  "isNight": true,
                  "beats": ["દુબડી", "સામુદ્રી", "વિછુડા"],
                  "staffNames": ["Actual Name 1", "Actual Name 2"],
                  "timeWindow": "રાત્રે 11:00 થી 04:00",
                  "startEndLocation": "પ્લાસવા ડેપો",
                  "specialNotes": ""
                }
              ]
            }
            If no matching entries exist in the PDF, return {"monthYear": "YYYY-MM", "entries": []}.
        """.trimIndent()
    }

    private fun extractCandidateText(rawResponse: String): String {
        val root = JSONObject(rawResponse)
        val candidates = root.optJSONArray("candidates") ?: error("Empty Gemini candidates")
        val first = candidates.optJSONObject(0) ?: error("Missing first Gemini candidate")
        val parts = first.optJSONObject("content")?.optJSONArray("parts") ?: error("Missing parts")
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val txt = parts.optJSONObject(i)?.optString("text").orEmpty()
            if (txt.isNotBlank()) sb.append(txt)
        }
        return sb.toString().trim()
    }

    private fun stripMarkdownFences(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("```json", ignoreCase = true)) {
            text = text.removePrefix("```json").removePrefix("```JSON")
        } else if (text.startsWith("```")) {
            text = text.removePrefix("```")
        }
        if (text.endsWith("```")) {
            text = text.removeSuffix("```")
        }
        val firstBrace = text.indexOf('{')
        val lastBrace = text.lastIndexOf('}')
        return if (firstBrace >= 0 && lastBrace > firstBrace) {
            text.substring(firstBrace, lastBrace + 1).trim()
        } else {
            text.trim()
        }
    }

    private fun parseExtractedJson(
        cleanJson: String,
        targetRound: String
    ): Pair<String, List<PatrolScheduleEntry>> {
        val obj = JSONObject(cleanJson)
        val rawMonthYear = normalizeDigits(obj.optString("monthYear")).trim()
        val monthYear = if (Regex("""^20\d{2}-(0[1-9]|1[0-2])$""").matches(rawMonthYear)) {
            rawMonthYear
        } else {
            ""
        }

        val arr = obj.optJSONArray("entries") ?: JSONArray()
        val parsed = mutableListOf<PatrolScheduleEntry>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val iso = normalizeDigits(item.optString("dateIso")).trim()
            if (!Regex("""^20\d{2}-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])$""").matches(iso)) continue

            val (displayGu, dowGu) = PatrolDateFormatterGu.formatDateParts(iso)
            val rawType = item.optString("patrolType").trim()
            val isNight = item.optBoolean(
                "isNight",
                rawType.contains("night", ignoreCase = true) ||
                    rawType.contains("નાઈટ") ||
                    rawType.contains("રાત્રિ")
            )
            val patrolTypeLabel = rawType.ifBlank {
                if (isNight) "નાઈટ ગશ્ત (Night)" else "પગપાળા બીટ પેટ્રોલિંગ (Day)"
            }
            val beats = readStringArray(item.optJSONArray("beats"))
            val staffNames = readStringArray(item.optJSONArray("staffNames"))

            parsed.add(
                PatrolScheduleEntry(
                    id = UUID.randomUUID().toString(),
                    dateIso = iso,
                    displayDateGu = displayGu,
                    dayOfWeekGu = dowGu,
                    patrolTypeLabel = patrolTypeLabel,
                    isNight = isNight,
                    roundName = targetRound,
                    source = "GEMINI_PDF",
                    teamCode = item.optString("teamCode").trim(),
                    beats = beats,
                    staffNames = staffNames,
                    timeWindow = item.optString("timeWindow").trim(),
                    startEndLocation = item.optString("startEndLocation").trim(),
                    specialNotes = item.optString("specialNotes").trim(),
                    manuallyEdited = false
                )
            )
        }

        val finalMonthYear = monthYear.ifBlank {
            parsed.firstOrNull()?.let { PatrolDateFormatterGu.monthYearFromIso(it.dateIso) }.orEmpty()
        }
        return finalMonthYear to parsed
    }

    private fun readStringArray(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.isNotBlank()) list.add(s)
        }
        return list.distinct()
    }

    private fun normalizeDigits(input: String): String {
        val gu = "૦૧૨૩૪૫૬૭૮૯"
        val sb = StringBuilder(input.length)
        input.forEach { ch ->
            val idx = gu.indexOf(ch)
            sb.append(if (idx >= 0) ('0' + idx) else ch)
        }
        return sb.toString()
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
}
