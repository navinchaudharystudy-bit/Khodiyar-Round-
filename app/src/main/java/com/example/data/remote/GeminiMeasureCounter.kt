package com.example.data.remote

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URLEncoder

data class CountedDotItem(
    val id: Int,
    /** Normalized X in 0f..1f */
    val x: Float,
    /** Normalized Y in 0f..1f */
    val y: Float,
    val label: String
)

data class AiCountResult(
    val totalCount: Int,
    val items: List<CountedDotItem>,
    val confidencePercent: Int,
    val warnings: String
)

/**
 * Uses the project's existing GeminiWildlifeAnalyzer transport & API key resolver
 * to perform strict JSON object counting with normalized coordinates.
 */
object GeminiMeasureCounter {

    suspend fun countObjectsInBitmap(
        analyzer: GeminiWildlifeAnalyzer,
        bitmap: Bitmap,
        targetHint: String
    ): Result<AiCountResult> = withContext(Dispatchers.IO) {
        try {
            val apiKey = analyzer.resolveGeminiApiKey()
            if (apiKey.isBlank()) {
                return@withContext Result.failure(
                    MissingGeminiApiKeyException("Gemini API Key સેટ કરેલી નથી. સેટિંગ્સમાં કી ઉમેરો અથવા મેન્યુઅલ ટેપ કરીને ગણતરી કરો.")
                )
            }

            val scaled = analyzer.scaleBitmapSafely(bitmap, maxDim = 1280)
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 86, baos)
            val base64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

            val prompt = buildString {
                append("Count every clearly visible target object in this image. ")
                if (targetHint.isNotBlank()) {
                    append("Target object hint: '$targetHint'. ")
                } else {
                    append("Identify the dominant repeatable objects (e.g., seedlings, logs, rocks, animals, birds, vehicles, sacks). ")
                }
                append(
                    "Return strict JSON matching the schema with: " +
                        "totalCount (exact count of items array), " +
                        "items (each with sequential id starting at 1, normalized center coordinates x and y from 0 to 1000, and short Gujarati label), " +
                        "confidencePercent (integer 0 to 100), " +
                        "warnings (Gujarati note about occlusion, blur, overlap, or empty string if clear)."
                )
            }

            val itemSchema = JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("id", JSONObject().put("type", "INTEGER"))
                        .put("x", JSONObject().put("type", "NUMBER").put("description", "Normalized X coordinate 0 to 1000"))
                        .put("y", JSONObject().put("type", "NUMBER").put("description", "Normalized Y coordinate 0 to 1000"))
                        .put("label", JSONObject().put("type", "STRING"))
                )
                .put("required", JSONArray(listOf("id", "x", "y", "label")))

            val responseSchema = JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("totalCount", JSONObject().put("type", "INTEGER"))
                        .put("items", JSONObject().put("type", "ARRAY").put("items", itemSchema))
                        .put("confidencePercent", JSONObject().put("type", "INTEGER"))
                        .put("warnings", JSONObject().put("type", "STRING"))
                )
                .put("required", JSONArray(listOf("totalCount", "items", "confidencePercent", "warnings")))

            val bodyJson = JSONObject()
                .put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put(
                                "parts",
                                JSONArray()
                                    .put(
                                        JSONObject().put(
                                            "inlineData",
                                            JSONObject().put("mimeType", "image/jpeg").put("data", base64)
                                        )
                                    )
                                    .put(JSONObject().put("text", prompt))
                            )
                    )
                )
                .put(
                    "generationConfig",
                    JSONObject()
                        .put("responseMimeType", "application/json")
                        .put("responseSchema", responseSchema)
                        .put("temperature", 0.1)
                        .put("maxOutputTokens", 4096)
                )
                .toString()

            val url = "${GeminiWildlifeAnalyzer.BASE_URL}?key=${URLEncoder.encode(apiKey, "UTF-8")}"
            val req = Request.Builder()
                .url(url)
                .post(bodyJson.toRequestBody(GeminiWildlifeAnalyzer.JSON_MEDIA_TYPE))
                .build()

            GeminiWildlifeAnalyzer.httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("AI ગણતરી નિષ્ફળ (HTTP ${resp.code}).")
                    )
                }
                val text = GeminiWildlifeAnalyzer.extractCandidateText(raw)
                    .trim()
                    .removePrefix("```json")
                    .removePrefix("```")
                    .removeSuffix("```")
                    .trim()
                val parsed = parseAiCountJson(text)
                Result.success(parsed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun parseAiCountJson(jsonText: String): AiCountResult {
        val obj = JSONObject(jsonText)
        val arr = obj.optJSONArray("items") ?: JSONArray()
        val parsedItems = mutableListOf<CountedDotItem>()
        for (i in 0 until arr.length()) {
            val it = arr.optJSONObject(i) ?: continue
            val rawX = it.optDouble("x", 500.0)
            val rawY = it.optDouble("y", 500.0)
            // Support 0..1, 0..100, or 0..1000 normalized ranges automatically
            val nx = when {
                rawX > 100.0 -> (rawX / 1000.0)
                rawX > 1.0 -> (rawX / 100.0)
                else -> rawX
            }.toFloat().coerceIn(0.02f, 0.98f)
            val ny = when {
                rawY > 100.0 -> (rawY / 1000.0)
                rawY > 1.0 -> (rawY / 100.0)
                else -> rawY
            }.toFloat().coerceIn(0.02f, 0.98f)
            parsedItems.add(
                CountedDotItem(
                    id = parsedItems.size + 1,
                    x = nx,
                    y = ny,
                    label = it.optString("label", "વસ્તુ").ifBlank { "વસ્તુ" }
                )
            )
        }
        val confidence = obj.optInt("confidencePercent", 80).coerceIn(0, 100)
        val warning = obj.optString("warnings", "").trim()
        val total = if (parsedItems.isNotEmpty()) parsedItems.size else obj.optInt("totalCount", 0).coerceAtLeast(0)
        return AiCountResult(
            totalCount = total,
            items = parsedItems,
            confidencePercent = confidence,
            warnings = warning
        )
    }
}
