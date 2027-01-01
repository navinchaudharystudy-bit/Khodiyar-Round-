package com.example.data.remote

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import com.example.data.patrol.PatrolScheduleFileParser
import com.example.data.preferences.UserSessionPreferences
import com.example.data.task.NightDutyScheduleEntry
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

data class NightDutyParseResult(
    val fileName: String,
    val entries: List<NightDutyScheduleEntry>,
    val usedGemini: Boolean,
    val message: String
)

/**
 * Extracts Monthly Night Duty Roster from BOTH printed PDFs and handwritten/printed photos
 * using the app's existing Gemini REST setup (`GeminiWildlifeAnalyzer.resolveGeminiApiKey`, `BASE_URL`, `httpClient`).
 * Falls back cleanly to offline text parsing when offline or when no API key is configured.
 */
object GeminiNightDutyParser {
    private const val TAG = "GeminiNightDutyParser"
    private const val MAX_INLINE_BYTES = 12 * 1024 * 1024
    private const val TIMEOUT_MS = 60_000L

    suspend fun parseUri(
        context: Context,
        uri: Uri,
        roundName: String = "ખોડિયાર રાઉન્ડ"
    ): Result<NightDutyParseResult> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = queryFileName(context, uri)
            val mime = resolveMimeType(context, uri, fileName)
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("ફાઈલ વાંચી શકાઈ નથી.")

            val analyzer = GeminiWildlifeAnalyzer(
                context = context.applicationContext,
                prefs = UserSessionPreferences(context.applicationContext)
            )
            val apiKey = runCatching { analyzer.resolveGeminiApiKey() }.getOrDefault("").trim()
            val isSupportedGemini = mime == "application/pdf" || mime.startsWith("image/")

            if (isSupportedGemini && apiKey.isNotBlank() && bytes.isNotEmpty() && bytes.size <= MAX_INLINE_BYTES) {
                val aiEntries = runCatching {
                    extractWithGemini(bytes, mime, apiKey, roundName)
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "Gemini night duty parse failed: ${err.message}")
                }.getOrNull()

                if (!aiEntries.isNullOrEmpty()) {
                    val totalDates = aiEntries.sumOf { it.dutyDatesIso.size }
                    return@runCatching NightDutyParseResult(
                        fileName = fileName,
                        entries = aiEntries,
                        usedGemini = true,
                        message = "✓ AI દ્વારા ${aiEntries.size} સ્ટાફની કુલ $totalDates નાઈટ ડ્યુટી તારીખો મળી."
                    )
                }
            }

            // Graceful offline fallback for text-based PDFs
            val offline = PatrolScheduleFileParser.parseUri(context, uri, roundName).getOrNull()
            val offlineDates = offline?.extractedEntries?.map { it.dateIso }?.distinct()?.sorted().orEmpty()
            if (offlineDates.isNotEmpty()) {
                val entry = NightDutyScheduleEntry(
                    id = UUID.randomUUID().toString(),
                    staffName = "ખોડિયાર રાઉન્ડ સ્ટાફ",
                    designation = "",
                    monthYear = offlineDates.first().take(7),
                    dutyDatesIso = offlineDates,
                    dutyTiming = "રાત્રે 11:00 થી 04:00",
                    roundName = roundName,
                    source = "OFFLINE_PDF",
                    updatedAtMillis = System.currentTimeMillis()
                )
                return@runCatching NightDutyParseResult(
                    fileName = fileName,
                    entries = listOf(entry),
                    usedGemini = false,
                    message = "✓ ઓફલાઈન પાર્સરથી ${offlineDates.size} તારીખો મળી. જરૂર મુજબ સ્ટાફ નામ એડિટ કરો."
                )
            }

            NightDutyParseResult(
                fileName = fileName,
                entries = emptyList(),
                usedGemini = false,
                message = if (apiKey.isBlank()) {
                    "Gemini API કી ઉપલબ્ધ નથી; કૃપા કરીને 'મેન્યુઅલ તારીખ ઉમેરો' વાપરો."
                } else {
                    "પત્રકમાંથી સ્પષ્ટ તારીખ મળી નથી. વધુ સ્પષ્ટ ફોટો/PDF અપલોડ કરો અથવા જાતે ઉમેરો."
                }
            )
        }
    }

    private suspend fun extractWithGemini(
        bytes: ByteArray,
        mimeType: String,
        apiKey: String,
        roundName: String
    ): List<NightDutyScheduleEntry> {
        val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val isPhoto = mimeType.startsWith("image/")
        val sourceTag = if (isPhoto) "GEMINI_PHOTO" else "GEMINI_PDF"

        val prompt = """
            You are an expert Gujarat Forest Department clerk who reads BOTH printed PDFs AND handwritten Gujarati/English Monthly Night Duty Roster photos.
            Extract every staff member's Night Duty schedule from this document.
            Tolerate Gujarati handwriting variations, OCR typos, and matra differences (e.g. ખોડીયાર/ખોડિયાર, વિછુડા/વીછુડા, દુબડી/દૂબડી).

            RULES:
            1. Detect the real `monthYear` ("YYYY-MM") from the header/title/dates (NEVER hardcode a month or year).
            2. Convert Gujarati digits (૦-૯) to ASCII digits (0-9).
            3. Return EVERY staff member listed with their exact `dutyDatesIso` array in "YYYY-MM-DD" format.
            4. Extract `designation` (e.g. વનરક્ષક, વનપાલ, રોજમદાર), `dutyTiming` (e.g. રાત્રે 11:00 થી 04:00), and any `notes`.
            5. Return STRICT JSON ONLY:
            {
              "monthYear": "YYYY-MM",
              "staffSchedules": [
                {
                  "staffName": "Exact Name",
                  "designation": "",
                  "monthYear": "YYYY-MM",
                  "dutyDatesIso": ["YYYY-MM-DD"],
                  "dutyTiming": "રાત્રે 11:00 થી 04:00",
                  "notes": ""
                }
              ]
            }
        """.trimIndent()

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
                                        .put("mimeType", mimeType)
                                        .put("data", base64)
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
        val req = Request.Builder()
            .url(url)
            .post(requestJson.toString().toRequestBody(GeminiWildlifeAnalyzer.JSON_MEDIA_TYPE))
            .build()

        val raw = withTimeoutOrNull(TIMEOUT_MS) {
            GeminiWildlifeAnalyzer.httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Gemini HTTP ${resp.code}: ${body.take(160)}")
                body
            }
        } ?: error("Gemini timeout")

        val text = extractText(raw)
        val clean = stripFences(text)
        val root = JSONObject(clean)
        val fallbackMonthYear = normalizeDigits(root.optString("monthYear")).trim()
        val arr = root.optJSONArray("staffSchedules") ?: JSONArray()
        val out = mutableListOf<NightDutyScheduleEntry>()

        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("staffName").trim()
            if (name.isBlank()) continue
            val datesArr = o.optJSONArray("dutyDatesIso") ?: JSONArray()
            val dates = mutableListOf<String>()
            for (j in 0 until datesArr.length()) {
                val iso = normalizeDigits(datesArr.optString(j)).trim()
                if (Regex("""^20\d{2}-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])$""").matches(iso)) {
                    dates.add(iso)
                }
            }
            if (dates.isEmpty()) continue
            val sortedDates = dates.distinct().sorted()
            val my = normalizeDigits(o.optString("monthYear")).trim()
                .ifBlank { fallbackMonthYear }
                .ifBlank { sortedDates.first().take(7) }

            out.add(
                NightDutyScheduleEntry(
                    id = UUID.randomUUID().toString(),
                    staffName = name,
                    designation = o.optString("designation").trim(),
                    monthYear = my,
                    dutyDatesIso = sortedDates,
                    dutyTiming = o.optString("dutyTiming").trim().ifBlank { "રાત્રે 11:00 થી 04:00" },
                    roundName = roundName,
                    notes = o.optString("notes").trim(),
                    source = sourceTag,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
        return out
    }

    private fun extractText(raw: String): String {
        val root = JSONObject(raw)
        val parts = root.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts") ?: error("Empty response")
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            sb.append(parts.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString().trim()
    }

    private fun stripFences(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("```json").removePrefix("```JSON")
            .removePrefix("```").removeSuffix("```").trim()
        val first = trimmed.indexOf('{')
        val last = trimmed.lastIndexOf('}')
        return if (first >= 0 && last > first) trimmed.substring(first, last + 1) else trimmed
    }

    private fun normalizeDigits(input: String): String {
        val gu = "૦૧૨૩૪૫૬૭૮૯"
        return input.map { ch ->
            val idx = gu.indexOf(ch)
            if (idx >= 0) ('0' + idx) else ch
        }.joinToString("")
    }

    private fun resolveMimeType(context: Context, uri: Uri, fileName: String): String {
        val reported = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.US)
        if (reported.contains("pdf")) return "application/pdf"
        if (reported.startsWith("image/")) return reported
        return when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
            "pdf" -> "application/pdf"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "jpg", "jpeg" -> "image/jpeg"
            else -> "application/octet-stream"
        }
    }

    private fun queryFileName(context: Context, uri: Uri): String {
        var name = "Night_Duty_Patrak"
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && !c.isNull(idx)) name = c.getString(idx)
                    }
                }
        }
        return name
    }
}
