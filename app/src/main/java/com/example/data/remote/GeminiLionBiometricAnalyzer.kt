package com.example.data.remote

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.local.LionCatalogs
import com.example.data.local.LionProfileEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URLEncoder

data class LionAiMatchCandidate(
    val id: String,
    val name: String,
    val confidenceScore: Int,
    val matchedFeatures: String,
    val mismatchNotes: String,
    val gujaratiReasoning: String
)

data class LionAiDetectedSubject(
    val lionLabel: String,
    val earNotchesDetected: String,
    val whiskerAndScarNotes: String,
    val healthStatusAssessment: String,
    val vetAlertRequired: Boolean,
    val vetAlertReason: String,
    val topMatches: List<LionAiMatchCandidate>
)

data class LionAiIdentificationResult(
    val detectedLionsCount: Int,
    val overallSummaryGujarati: String,
    val lions: List<LionAiDetectedSubject>
)

class GeminiLionBiometricAnalyzer(
    private val wildlifeAnalyzer: GeminiWildlifeAnalyzer
) {
    companion object {
        private const val TAG = "GeminiLionBiometric"

        private const val SYSTEM_INSTRUCTION =
            "તમે ગુજરાત વન વિભાગ, ગિરનાર અભયારણ્ય (ખોડિયાર રાઉન્ડ) ના વૈજ્ઞાનિક એશિયાટિક સિંહ વ્યક્તિગત ઓળખ (Individual Lion ID & Biometric) વિશ્લેષક છો. " +
                "ફોટામાં કેટલા સિંહ/સિંહણ છે તે ગણો (multi-lion detection: સિંહ #1, સિંહ #2...). " +
                "દરેક સિંહના કાનના કટ (Ear Notches: Top/Middle/Bottom/Tip - V-cut/Round-cut/Tear/Missing), " +
                "મૂછના ટપકાં (Whisker spots), ડાઘ (Scars), કેશવાળી (Mane) અને તંદુરસ્તી/ઈજા/રોગ તપાસો. " +
                "આપેલા રજીસ્ટર ડેટાબેઝ સાથે સરખાવીને શ્રેષ્ઠ મેચ (top_matches) શોધો અને શુદ્ધ ગુજરાતીમાં વૈજ્ઞાનિક કારણો આપો. " +
                "જો કોઈ ઘા, ઈજા, લંગડાપણું, અશક્તિ કે ચામડી/આંખનો રોગ દેખાય તો vet_alert_required = true કરો. " +
                "જવાબ ફરજિયાત ફક્ત સ્ટ્રક્ચર્ડ JSON ફોર્મેટમાં જ આપવો."

        fun buildCatalogSummary(profiles: List<LionProfileEntity>): String {
            if (profiles.isEmpty()) {
                return "ડેટાબેઝમાં હાલમાં કોઈ સિંહ રજીસ્ટર નથી. ફોટામાં દેખાતા દરેક સિંહની બાયોમેટ્રિક વિગતો (કાનના કટ, મૂછ, ડાઘ, તંદુરસ્તી) અને top_matches ખાલી રાખીને નવી ID બનાવવાની ભલામણ કરો."
            }
            return buildString {
                appendLine("નોંધાયેલા સિંહનો માસ્ટર બાયોમેટ્રિક રજીસ્ટર (${profiles.size} સિંહ):")
                profiles.take(40).forEach { p ->
                    append("- ID: ${p.id} | નામ: ${p.localName.ifBlank { "-" }} | લિંગ: ${p.sex} | ઉંમર: ${p.estimatedAge.ifBlank { "-" }}")
                    append(" | ડાબો કાન: ${LionCatalogs.formatEarNotchesGujarati(p.leftEarNotchMap)}")
                    append(" | જમણો કાન: ${LionCatalogs.formatEarNotchesGujarati(p.rightEarNotchMap)}")
                    append(" | મૂછ(L A/B, R A/B): ${p.whiskerLeftRowA}/${p.whiskerLeftRowB}, ${p.whiskerRightRowA}/${p.whiskerRightRowB}")
                    if (p.scarsDesc.isNotBlank()) append(" | ડાઘ: ${p.scarsDesc}")
                    if (p.maneDesc.isNotBlank()) append(" | કેશવાળી: ${p.maneDesc}")
                    if (p.tailTuftDesc.isNotBlank()) append(" | પૂંછડી: ${p.tailTuftDesc}")
                    append(" | તંદુરસ્તી: ${p.healthStatus}")
                    appendLine(" | વિસ્તાર: ${p.coreTerritory}")
                }
            }
        }

        fun buildRequestJson(
            base64Jpeg: String,
            catalogSummary: String,
            fieldNotes: String
        ): String {
            val prompt = buildString {
                appendLine("આ ફોટાનું Individual Lion ID & Biometric વિશ્લેષણ કરો.")
                appendLine("૧. ફોટામાં દેખાતા દરેક સિંહને અલગથી (સિંહ #1, સિંહ #2...) વિશ્લેષણ કરો.")
                appendLine("૨. દરેક સિંહ માટે નીચે આપેલા ડેટાબેઝ સાથે સરખામણી કરીને ૦-૧૦૦% confidence_score સાથે સૌથી નજીકના ટોચના ૩ (Top 3) મેચ (top_matches, વધતાથી ઘટતા ક્રમમાં) આપો.")
                appendLine("૩. ખાસ કરીને ડાબા/જમણા કાનના કટ (Top/Middle/Bottom/Tip), Row A અને Row B મૂછના ટપકાં, ચહેરાના ડાઘ અને કેશવાળીની સરખામણી કરો અને ચોક્કસ ગુજરાતી કારણ આપો (દા.ત. 'ડાબા કાનમાં V-કટ મેચ થાય છે').")
                appendLine("૪. આરોગ્યની સ્થિતિ ગુજરાતીમાં સ્પષ્ટ લખો.")
                appendLine()
                appendLine(catalogSummary)
                if (fieldNotes.isNotBlank()) {
                    appendLine()
                    appendLine("ફિલ્ડ નોંધ: $fieldNotes")
                }
            }

            fun strProp(desc: String) = JSONObject().put("type", "STRING").put("description", desc)
            fun intProp(desc: String) = JSONObject().put("type", "INTEGER").put("description", desc)
            fun boolProp(desc: String) = JSONObject().put("type", "BOOLEAN").put("description", desc)

            val matchSchema = JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("id", strProp("Matching lion unique ID from catalog (e.g. GR-KH-01)."))
                        .put("name", strProp("Matching lion local name in Gujarati."))
                        .put("confidence_score", intProp("Match confidence 0 to 100."))
                        .put("matched_features", strProp("Matched biometric features (ear notch, whiskers, scars, mane) in Gujarati."))
                        .put("mismatch_notes", strProp("Any visible difference or uncertainty in Gujarati."))
                        .put("gujarati_reasoning", strProp("Clear forensic reasoning in Gujarati explaining why this is a likely match."))
                )
                .put(
                    "required",
                    JSONArray(listOf("id", "name", "confidence_score", "matched_features", "mismatch_notes", "gujarati_reasoning"))
                )

            val lionSchema = JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("lion_label", strProp("Label such as સિંહ #1, સિંહ #2."))
                        .put("ear_notches_detected", strProp("Detected left/right ear notches (Top/Middle/Bottom/Tip, V-cut/Round-cut/Tear/Missing) in Gujarati."))
                        .put("whisker_and_scar_notes", strProp("Visible whisker spots, scars, mane, and tail tuft notes in Gujarati."))
                        .put("health_status_assessment", strProp("One of: તંદુરસ્ત, સામાન્ય ઈજા, લંગડાપણું, ત્વચા-આંખનો રોગ, ગંભીર બીમાર, or સારવાર હેઠળ."))
                        .put("vet_alert_required", boolProp("True if injury, wound, limping, extreme weakness, or skin/eye disease is visible."))
                        .put("vet_alert_reason", strProp("If vet_alert_required is true, describe urgent veterinary concern in Gujarati; else empty string."))
                        .put("top_matches", JSONObject().put("type", "ARRAY").put("items", matchSchema))
                )
                .put(
                    "required",
                    JSONArray(
                        listOf(
                            "lion_label",
                            "ear_notches_detected",
                            "whisker_and_scar_notes",
                            "health_status_assessment",
                            "vet_alert_required",
                            "vet_alert_reason",
                            "top_matches"
                        )
                    )
                )

            val responseSchema = JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("detected_lions_count", intProp("Total number of individual lions detected in the image."))
                        .put("overall_summary_gujarati", strProp("Short overall forensic summary in Gujarati."))
                        .put("lions", JSONObject().put("type", "ARRAY").put("items", lionSchema))
                )
                .put("required", JSONArray(listOf("detected_lions_count", "overall_summary_gujarati", "lions")))

            val parts = JSONArray()
                .put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", "image/jpeg")
                            .put("data", base64Jpeg)
                    )
                )
                .put(JSONObject().put("text", prompt))

            return JSONObject()
                .put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_INSTRUCTION)))
                )
                .put(
                    "contents",
                    JSONArray().put(JSONObject().put("role", "user").put("parts", parts))
                )
                .put(
                    "generationConfig",
                    JSONObject()
                        .put("responseMimeType", "application/json")
                        .put("responseSchema", responseSchema)
                        .put("temperature", 0.2)
                        .put("maxOutputTokens", 3072)
                )
                .toString()
        }

        fun parseResultJson(rawJsonText: String): LionAiIdentificationResult {
            val cleaned = rawJsonText.trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            val root = JSONObject(cleaned)
            val lionsArr = root.optJSONArray("lions") ?: JSONArray()
            val lions = buildList(lionsArr.length()) {
                for (i in 0 until lionsArr.length()) {
                    val obj = lionsArr.optJSONObject(i) ?: continue
                    val matchesArr = obj.optJSONArray("top_matches") ?: JSONArray()
                    val matches = buildList(matchesArr.length()) {
                        for (j in 0 until matchesArr.length()) {
                            val m = matchesArr.optJSONObject(j) ?: continue
                            add(
                                LionAiMatchCandidate(
                                    id = m.optString("id", "").trim(),
                                    name = m.optString("name", "").trim(),
                                    confidenceScore = m.optInt("confidence_score", 0).coerceIn(0, 100),
                                    matchedFeatures = m.optString("matched_features", ""),
                                    mismatchNotes = m.optString("mismatch_notes", ""),
                                    gujaratiReasoning = m.optString("gujarati_reasoning", "")
                                )
                            )
                        }
                    }.sortedByDescending { it.confidenceScore }

                    add(
                        LionAiDetectedSubject(
                            lionLabel = obj.optString("lion_label", "સિંહ #${i + 1}").ifBlank { "સિંહ #${i + 1}" },
                            earNotchesDetected = obj.optString("ear_notches_detected", "અસ્પષ્ટ / ક્લોઝ-અપ ફોટો જરૂરી"),
                            whiskerAndScarNotes = obj.optString("whisker_and_scar_notes", ""),
                            healthStatusAssessment = obj.optString("health_status_assessment", "તંદુરસ્ત").ifBlank { "તંદુરસ્ત" },
                            vetAlertRequired = obj.optBoolean("vet_alert_required", false),
                            vetAlertReason = obj.optString("vet_alert_reason", ""),
                            topMatches = matches
                        )
                    )
                }
            }
            val count = root.optInt("detected_lions_count", lions.size).coerceAtLeast(lions.size)
            return LionAiIdentificationResult(
                detectedLionsCount = count,
                overallSummaryGujarati = root.optString("overall_summary_gujarati", "પ્રાથમિક બાયોમેટ્રિક વિશ્લેષણ પૂર્ણ થયું."),
                lions = lions
            )
        }
    }

    suspend fun analyzeLionPhoto(
        bitmap: Bitmap,
        registeredProfiles: List<LionProfileEntity>,
        fieldNotes: String = ""
    ): Result<LionAiIdentificationResult> {
        return try {
            val apiKey = wildlifeAnalyzer.resolveGeminiApiKey()
            if (apiKey.isBlank()) {
                return Result.failure(
                    MissingGeminiApiKeyException(
                        "Gemini API Key સેટ કરેલ નથી. કૃપા કરીને વનપાલ (Super Admin) ને સેટિંગ્સમાંથી API Key સેવ કરવા વિનંતી કરો."
                    )
                )
            }

            val base64Jpeg = withContext(Dispatchers.IO) {
                val scaled = wildlifeAnalyzer.scaleBitmapSafely(bitmap, maxDim = 1280)
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
                Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            }

            val payload = buildRequestJson(
                base64Jpeg = base64Jpeg,
                catalogSummary = buildCatalogSummary(registeredProfiles),
                fieldNotes = fieldNotes
            )
            val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
            val request = Request.Builder()
                .url("${GeminiWildlifeAnalyzer.BASE_URL}?key=$encodedKey")
                .post(payload.toRequestBody(GeminiWildlifeAnalyzer.JSON_MEDIA_TYPE))
                .build()

            val responseBody = withContext(Dispatchers.IO) {
                GeminiWildlifeAnalyzer.httpClient.newCall(request).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val apiErrorMsg = runCatching {
                            JSONObject(bodyStr).optJSONObject("error")?.optString("message", "").orEmpty()
                        }.getOrDefault("")
                        when (resp.code) {
                            400, 401, 403 -> throw IllegalArgumentException(
                                "Gemini API Key અમાન્ય છે અથવા પરવાનગી નથી (HTTP ${resp.code})."
                            )
                            429 -> throw IllegalStateException(
                                "Gemini API લિમિટ (Quota) પૂરી થઈ ગઈ છે (HTTP 429). થોડી વાર પછી ફરી પ્રયાસ કરો."
                            )
                            else -> throw IllegalStateException(
                                "Gemini API ભૂલ (HTTP ${resp.code}): ${apiErrorMsg.ifBlank { resp.message }}"
                            )
                        }
                    }
                    bodyStr
                }
            }

            val candidateText = GeminiWildlifeAnalyzer.extractCandidateText(responseBody)
            if (candidateText.isBlank()) {
                return Result.failure(IllegalStateException("AI તરફથી ખાલી જવાબ મળ્યો. ફરી પ્રયાસ કરો."))
            }
            Result.success(parseResultJson(candidateText))
        } catch (e: CancellationException) {
            throw e
        } catch (e: MissingGeminiApiKeyException) {
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "Lion biometric AI analysis failed (${e::class.simpleName})")
            val safeMsg = com.example.util.AiKeyCryptoHelper.sanitizeErrorMessage(e.localizedMessage)
            Result.failure(Exception(safeMsg.ifBlank { "સિંહ AI બાયોમેટ્રિક વિશ્લેષણમાં ભૂલ આવી." }))
        }
    }
}
