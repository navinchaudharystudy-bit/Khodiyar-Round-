package com.example.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.data.preferences.UserSessionPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class MissingGeminiApiKeyException(message: String) : IllegalStateException(message)

data class WildlifeAiObservation(
    val probableSpecies: String,
    val visibleFeatures: String,
    val pugmarkDescription: String,
    val confidenceLevel: String,
    val furtherInspectionSuggestions: String,
    val scientificName: String = "",
    val categoryCode: String = "ANIMALS",
    val leavesDesc: String = "",
    val trunkBarkDesc: String = "",
    val flowerDesc: String = "",
    val fruitSeedDesc: String = "",
    val floweringMonths: String = "",
    val fruitingMonths: String = "",
    val medicinalValue: String = "",
    val wildlifeUse: String = "",
    val conservationStatus: String = "સામાન્ય",
    val habitatAndBehaviour: String = "",
    val englishName: String = "",
    val fieldIdMarks: String = "",
    val safetyBadge: String = "COMMON",
    val ecologicalUse: String = "",
    val seasonality: String = "",
    // Upgraded Botanical / Research AI Identification fields (backward compatible)
    val family: String = "",
    val genus: String = "",
    val leafIdNotes: String = "",
    val flowerFruitIdNotes: String = "",
    val similarSpeciesComparison: String = "",
    val confidenceScore: Int = 0,
    val identificationLimitations: String = ""
) {
    fun toFormattedGujaratiSummary(): String = buildString {
        appendLine("• સંભવિત ઓળખ: $probableSpecies${if (englishName.isNotBlank()) " ($englishName)" else ""}${if (scientificName.isNotBlank()) " — $scientificName" else ""}")
        if (family.isNotBlank() || genus.isNotBlank()) {
            appendLine("• કુળ / પ્રજાતિ (Family / Genus): ${family.ifBlank { "-" }} / ${genus.ifBlank { "-" }}")
        }
        if (fieldIdMarks.isNotBlank()) appendLine("• ઓળખની ચાવી: $fieldIdMarks")
        appendLine("• દેખાતી વિશેષતાઓ: $visibleFeatures")
        if (leavesDesc.isNotBlank()) appendLine("• પાન: $leavesDesc")
        if (leafIdNotes.isNotBlank()) appendLine("• પાન આધારિત ઓળખ: $leafIdNotes")
        if (trunkBarkDesc.isNotBlank()) appendLine("• થડ/છાલ: $trunkBarkDesc")
        if (flowerDesc.isNotBlank()) appendLine("• ફૂલ: $flowerDesc")
        if (fruitSeedDesc.isNotBlank()) appendLine("• ફળ/બીજ: $fruitSeedDesc")
        if (flowerFruitIdNotes.isNotBlank()) appendLine("• ફૂલ-ફળ આધારિત ઓળખ: $flowerFruitIdNotes")
        if (similarSpeciesComparison.isNotBlank()) appendLine("• મળતી આવતી પ્રજાતિઓની સરખામણી: $similarSpeciesComparison")
        if (seasonality.isNotBlank()) appendLine("• ઋતુ: $seasonality")
        if (medicinalValue.isNotBlank()) appendLine("• ઔષધીય ઉપયોગ: $medicinalValue")
        if (ecologicalUse.isNotBlank()) appendLine("• ઇકોલોજીકલ ઉપયોગ: $ecologicalUse")
        if (wildlifeUse.isNotBlank()) appendLine("• વન્યજીવો માટે મહત્વ: $wildlifeUse")
        if (pugmarkDescription.isNotBlank()) appendLine("• પગમાર્ક / નિશાનીઓ: $pugmarkDescription")
        if (habitatAndBehaviour.isNotBlank()) appendLine("• વર્તણૂક અને રહેઠાણ: $habitatAndBehaviour")
        appendLine("• વિશ્વાસનું સ્તર: $confidenceLevel${if (confidenceScore > 0) " ($confidenceScore%)" else ""}")
        if (identificationLimitations.isNotBlank()) appendLine("• ઓળખની મર્યાદા: $identificationLimitations")
        appendLine("• વધારાની તપાસ: $furtherInspectionSuggestions")
        appendLine()
        append("AI દ્વારા કરવામાં આવેલું અવલોકન પ્રાથમિક છે. અંતિમ ઓળખ અધિકૃત વન વિભાગના કર્મચારી દ્વારા ચકાસવી જરૂરી છે.")
    }

    companion object {
        const val AI_DISCLAIMER_GUJARATI =
            "AI દ્વારા કરવામાં આવેલું અવલોકન પ્રાથમિક છે. અંતિમ ઓળખ અધિકૃત વન વિભાગના કર્મચારી દ્વારા ચકાસવી જરૂરી છે."
    }
}

class GeminiWildlifeAnalyzer(
    private val context: Context? = null,
    private val prefs: UserSessionPreferences? = null,
    private val firestoreKeyFetcher: (suspend () -> String)? = null
) {
    companion object {
        private const val TAG = "GeminiDirectREST"
        internal const val MODEL_ID = "gemini-3.5-flash-lite"
        internal const val BASE_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/$MODEL_ID:generateContent"
        private const val DEFAULT_KEY_PLACEHOLDER = "GEMINI_API_KEY_DEFAULT_VALUE"
        internal val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val ALLOWED_CATEGORIES = setOf(
            "ANIMALS", "BIRDS", "REPTILES", "TREES", "SHRUBS_HERBS", "CLIMBERS", "GRASS", "INSECTS"
        )
        private val ALLOWED_SAFETY_BADGES = setOf(
            "RARE", "VENOMOUS", "MEDICINAL", "COMMON"
        )

        internal val httpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .writeTimeout(25, TimeUnit.SECONDS)
                .build()
        }

        private const val SYSTEM_PROMPT_GUJARATI =
            "તમે ગુજરાત વન વિભાગ, ગિરનાર અભયારણ્ય (ખોડિયાર રાઉન્ડ, જુનાગઢ) ના જૈવવિવિધતા (Biodiversity) અને વન્યજીવ અવલોકન સહાયક છો. " +
                "ફોટામાં દેખાતા પ્રાણી, પક્ષી, સરિસૃપ, પગમાર્ક અથવા વૃક્ષ, છોડ/ક્ષુપ, વેલા, પાન, છાલ, ફૂલ કે ફળનું પ્રાથમિક વૈજ્ઞાનિક વિશ્લેષણ " +
                "૧૦૦% શુદ્ધ ગુજરાતીમાં અને વૈજ્ઞાનિક નામ (Latin binomial) સાથે આપો. " +
                "ક્યારેય ૧૦૦% નિશ્ચિત દાવો ન કરવો; હંમેશા પ્રાથમિક અવલોકન તરીકે રજૂ કરો."

        fun buildRequestJson(
            base64Jpeg: String,
            additionalContext: String = "",
            categoryHint: String = ""
        ): String {
            val promptText = buildString {
                append("ગિરનાર અભયારણ્ય (ખોડિયાર રાઉન્ડ) માંથી લેવામાં આવેલા આ ફોટાનું જૈવવિવિધતા વિશ્લેષણ કરો. ")
                append("સૌપ્રથમ ઓળખો કે આ ફોટો ANIMALS, BIRDS, REPTILES, TREES, SHRUBS_HERBS, CLIMBERS, GRASS કે INSECTS માંથી કઈ કેટેગરીનો છે. ")
                append("સામાન્ય ગુજરાતી નામ, અંગ્રેજી નામ અને વૈજ્ઞાનિક નામ આપો. ")
                append("નવા સ્ટાફ માટે 'ઓળખની ચાવી' (fieldIdMarks), સુરક્ષા બેજ (RARE/VENOMOUS/MEDICINAL/COMMON), ઋતુ (ચોમાસું, શિયાળો, ઉનાળો) અને ઇકોલોજીકલ ઉપયોગ જણાવો. ")
                append("જો વનસ્પતિ (વૃક્ષ/છોડ/વેલો/ઘાસ) હોય તો પાન, થડ/છાલ, ફૂલ, ફળ, ફૂલ-ફળ આવવાના ગુજરાતી મહિના, ઔષધીય ઉપયોગ અને વન્યજીવ ઉપયોગીતા જણાવો. ")
                append("જો પ્રાણી/પક્ષી/સરીસૃપ/જીવજંતુ કે પગમાર્ક હોય તો વર્તણૂક, રહેઠાણ અને પગમાર્ક/નિશાનીઓ ગુજરાતીમાં જણાવો.")
                if (categoryHint.isNotBlank()) {
                    append("\nપસંદ કરેલી કેટેગરી સંકેત: ")
                    append(categoryHint)
                }
                if (additionalContext.isNotBlank()) {
                    append("\nફિલ્ડ નોંધ: ")
                    append(additionalContext)
                }
            }

            fun strProp(desc: String) = JSONObject()
                .put("type", "STRING")
                .put("description", desc)

            val props = JSONObject()
                .put("categoryCode", strProp("Exact code: ANIMALS, BIRDS, REPTILES, TREES, SHRUBS_HERBS, CLIMBERS, GRASS, or INSECTS."))
                .put("probableSpecies", strProp("Probable species common name in Gujarati."))
                .put("englishName", strProp("Standard English common name or empty string."))
                .put("scientificName", strProp("Probable Latin binomial scientific name or empty string."))
                .put("fieldIdMarks", strProp("Concise field identification key in Gujarati (leaf shape, bark, call, pugmarks, seasonal blooms) for new forest guards."))
                .put("safetyBadge", strProp("Exact code: RARE (endangered/rare), VENOMOUS (poisonous/toxic snake/plant), MEDICINAL (medicinal herb/tree), or COMMON."))
                .put("visibleFeatures", strProp("Visible anatomical, leaf, bark, flower, plumage, or coat features in Gujarati."))
                .put("leavesDesc", strProp("If Flora: leaf shape and type in Gujarati; else empty string."))
                .put("trunkBarkDesc", strProp("If Flora: trunk and bark color/texture in Gujarati; else empty string."))
                .put("flowerDesc", strProp("If Flora: flower color and shape in Gujarati; else empty string."))
                .put("fruitSeedDesc", strProp("If Flora: fruit and seed description in Gujarati; else empty string."))
                .put("floweringMonths", strProp("If Flora: comma-separated Gujarati months; else empty string."))
                .put("fruitingMonths", strProp("If Flora: comma-separated Gujarati months; else empty string."))
                .put("seasonality", strProp("Comma-separated Gujarati seasons when commonly seen/blooming: ચોમાસું, શિયાળો, ઉનાળો."))
                .put("medicinalValue", strProp("If Flora: medicinal value in Gujarati; else empty string."))
                .put("ecologicalUse", strProp("Ecological role/use in Girnar ecosystem in Gujarati."))
                .put("wildlifeUse", strProp("If Flora: wildlife food/shelter importance in Gujarati; else empty string."))
                .put("conservationStatus", strProp("Conservation status in Gujarati: સામાન્ય, દુર્લભ, સંકટગ્રસ્ત, or સ્થાનિક (Endemic)."))
                .put("habitatAndBehaviour", strProp("If Fauna: typical Girnar habitat and behaviour in Gujarati; else empty string."))
                .put("pugmarkDescription", strProp("If Fauna: pugmarks, scat, nest, shed skin, or calls in Gujarati; else empty string."))
                .put("confidenceLevel", strProp("Confidence level in Gujarati: ઊંચો વિશ્વાસ, મધ્યમ વિશ્વાસ, or ઓછો વિશ્વાસ."))
                .put("furtherInspectionSuggestions", strProp("Field verification suggestions in Gujarati."))
                .put("family", strProp("Botanical or zoological Family name in Latin (e.g. Lamiaceae, Fabaceae) or empty string."))
                .put("genus", strProp("Genus name in Latin (e.g. Tectona, Butea) or empty string."))
                .put("leafIdNotes", strProp("Specific leaf-based identification cues in Gujarati or empty string."))
                .put("flowerFruitIdNotes", strProp("Specific flower/fruit-based identification cues in Gujarati or empty string."))
                .put("similarSpeciesComparison", strProp("Compare with 1-2 lookalike species in Gujarat/Girnar in Gujarati."))
                .put("confidenceScore", JSONObject().put("type", "INTEGER").put("description", "Estimated visual confidence score from 0 to 100."))
                .put("identificationLimitations", strProp("Honest limitations of photo-based ID in Gujarati (e.g. missing flower/fruit/bark close-up)."))

            val requiredFields = JSONArray(
                listOf(
                    "categoryCode",
                    "probableSpecies",
                    "scientificName",
                    "visibleFeatures",
                    "confidenceLevel",
                    "furtherInspectionSuggestions"
                )
            )

            val responseSchema = JSONObject()
                .put("type", "OBJECT")
                .put("properties", props)
                .put("required", requiredFields)

            val inlineData = JSONObject()
                .put("mimeType", "image/jpeg")
                .put("data", base64Jpeg)

            val parts = JSONArray()
                .put(JSONObject().put("inlineData", inlineData))
                .put(JSONObject().put("text", promptText))

            val userContent = JSONObject()
                .put("role", "user")
                .put("parts", parts)

            val systemInstruction = JSONObject().put(
                "parts",
                JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT_GUJARATI))
            )

            val generationConfig = JSONObject()
                .put("responseMimeType", "application/json")
                .put("responseSchema", responseSchema)
                .put("temperature", 0.2)
                .put("maxOutputTokens", 2048)

            return JSONObject()
                .put("systemInstruction", systemInstruction)
                .put("contents", JSONArray().put(userContent))
                .put("generationConfig", generationConfig)
                .toString()
        }

        fun extractCandidateText(rawResponseBody: String): String {
            val root = JSONObject(rawResponseBody)
            val candidates = root.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val text = parts.optJSONObject(i)?.optString("text", "") ?: ""
                if (text.isNotEmpty()) sb.append(text)
            }
            return sb.toString()
        }

        fun parseObservationJson(rawJsonText: String): WildlifeAiObservation {
            val cleaned = rawJsonText.trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            val json = JSONObject(cleaned)
            val rawCat = json.optString("categoryCode", "ANIMALS").trim().uppercase()
            val safeCat = if (rawCat in ALLOWED_CATEGORIES) rawCat else "ANIMALS"

            val rawBadge = json.optString("safetyBadge", "COMMON").trim().uppercase()
            val safeBadge = if (rawBadge in ALLOWED_SAFETY_BADGES) rawBadge else "COMMON"

            return WildlifeAiObservation(
                probableSpecies = json.optString("probableSpecies", "અસ્પષ્ટ / વધારાની ચકાસણી જરૂરી"),
                visibleFeatures = json.optString("visibleFeatures", "કોઈ સ્પષ્ટ વિશેષતા ઓળખાઈ નથી."),
                pugmarkDescription = json.optString("pugmarkDescription", ""),
                confidenceLevel = json.optString("confidenceLevel", "મધ્યમ વિશ્વાસ"),
                furtherInspectionSuggestions = json.optString(
                    "furtherInspectionSuggestions",
                    "નજીકના વિસ્તારમાં વધુ ફોટા અને ફિલ્ડ ચકાસણી કરો."
                ),
                scientificName = json.optString("scientificName", ""),
                categoryCode = safeCat,
                leavesDesc = json.optString("leavesDesc", ""),
                trunkBarkDesc = json.optString("trunkBarkDesc", ""),
                flowerDesc = json.optString("flowerDesc", ""),
                fruitSeedDesc = json.optString("fruitSeedDesc", ""),
                floweringMonths = json.optString("floweringMonths", ""),
                fruitingMonths = json.optString("fruitingMonths", ""),
                medicinalValue = json.optString("medicinalValue", ""),
                wildlifeUse = json.optString("wildlifeUse", ""),
                conservationStatus = json.optString("conservationStatus", "સામાન્ય"),
                habitatAndBehaviour = json.optString("habitatAndBehaviour", ""),
                englishName = json.optString("englishName", ""),
                fieldIdMarks = json.optString("fieldIdMarks", ""),
                safetyBadge = safeBadge,
                ecologicalUse = json.optString("ecologicalUse", ""),
                seasonality = json.optString("seasonality", ""),
                family = json.optString("family", ""),
                genus = json.optString("genus", ""),
                leafIdNotes = json.optString("leafIdNotes", ""),
                flowerFruitIdNotes = json.optString("flowerFruitIdNotes", ""),
                similarSpeciesComparison = json.optString("similarSpeciesComparison", ""),
                confidenceScore = json.optInt("confidenceScore", 0).coerceIn(0, 100),
                identificationLimitations = json.optString("identificationLimitations", "")
            )
        }
    }

    internal suspend fun resolveGeminiApiKey(): String {
        // 1. Shared Firestore app_config/ai_settings (AES-256-GCM encrypted, decrypted in memory)
        val remoteKey = firestoreKeyFetcher?.let { fetcher ->
            withTimeoutOrNull(3_500L) {
                runCatching { fetcher().trim() }.getOrDefault("")
            }.orEmpty()
        }.orEmpty()
        if (remoteKey.isNotBlank()) {
            prefs?.let { store ->
                val cached = runCatching { store.getDecryptedGeminiApiKey().trim() }.getOrDefault("")
                if (cached != remoteKey) {
                    runCatching { store.saveGeminiApiKey(remoteKey) }
                }
            }
            return remoteKey
        }

        // 2. Locally cached encrypted API key synced from Forester (DataStore, decrypted in memory)
        val localKey = prefs?.let {
            runCatching { it.getDecryptedGeminiApiKey().trim() }.getOrDefault("")
        }.orEmpty()
        if (localKey.isNotBlank()) return localKey

        // 3. Build-time Secrets Plugin BuildConfig.GEMINI_API_KEY
        val buildKey = runCatching { BuildConfig.GEMINI_API_KEY.trim() }.getOrDefault("")
        if (buildKey.isNotBlank() && buildKey != DEFAULT_KEY_PLACEHOLDER) {
            return buildKey
        }
        return ""
    }

    suspend fun testGeminiApiKey(candidateKey: String = ""): Result<String> {
        return try {
            val apiKey = candidateKey.trim().ifBlank { resolveGeminiApiKey() }
            if (apiKey.isBlank()) {
                return Result.failure(
                    MissingGeminiApiKeyException(
                        "Gemini API Key સેટ કરેલ નથી. કૃપા કરીને પહેલા Key દાખલ કરો."
                    )
                )
            }
            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put("parts", JSONArray().put(JSONObject().put("text", "OK")))
                        }
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("maxOutputTokens", 8)
                        put("temperature", 0.0)
                    }
                )
            }.toString()

            val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
            val request = Request.Builder()
                .url("$BASE_URL?key=$encodedKey")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            withContext(Dispatchers.IO) {
                httpClient.newCall(request).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val apiErrorMsg = com.example.util.AiKeyCryptoHelper.sanitizeErrorMessage(
                            runCatching {
                                JSONObject(bodyStr).optJSONObject("error")?.optString("message", "").orEmpty()
                            }.getOrDefault("")
                        )
                        when (resp.code) {
                            400, 401, 403 -> throw IllegalArgumentException(
                                "API Key અમાન્ય છે અથવા પરવાનગી નથી (HTTP ${resp.code}). કૃપા કરીને માન્ય Gemini API Key તપાસો."
                            )
                            429 -> throw IllegalStateException(
                                "API લિમિટ (Quota) પૂરી થઈ ગઈ છે (HTTP 429). થોડી વાર પછી ફરી પ્રયાસ કરો."
                            )
                            else -> throw IllegalStateException(
                                "API ચકાસણી નિષ્ફળ (HTTP ${resp.code})${if (apiErrorMsg.isNotBlank()) ": $apiErrorMsg" else ""}"
                            )
                        }
                    }
                    Result.success("Gemini API Key સાચી અને સક્રિય છે! ($MODEL_ID)")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: MissingGeminiApiKeyException) {
            Result.failure(e)
        } catch (e: Exception) {
            val safeMsg = com.example.util.AiKeyCryptoHelper.sanitizeErrorMessage(e.localizedMessage)
            Log.e(TAG, "Gemini API key test failed (${e::class.simpleName})")
            Result.failure(Exception(safeMsg.ifBlank { "API Key ચકાસવામાં ભૂલ આવી. ઇન્ટરનેટ તપાસો." }))
        }
    }

    suspend fun analyzeWildlifeImage(
        bitmap: Bitmap,
        additionalContext: String = "",
        categoryHint: String = ""
    ): Result<WildlifeAiObservation> {
        return try {
            val apiKey = resolveGeminiApiKey()
            if (apiKey.isBlank()) {
                return Result.failure(
                    MissingGeminiApiKeyException(
                        "Gemini API Key સેટ કરેલ નથી. કૃપા કરીને વનપાલ (Super Admin) ને સેટિંગ્સમાંથી API Key સેવ કરવા વિનંતી કરો."
                    )
                )
            }

            val base64Jpeg = withContext(Dispatchers.IO) {
                val scaled = scaleBitmapSafely(bitmap)
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
                Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            }

            val payload = buildRequestJson(base64Jpeg, additionalContext, categoryHint)
            val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
            val request = Request.Builder()
                .url("$BASE_URL?key=$encodedKey")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            val responseBody = withContext(Dispatchers.IO) {
                httpClient.newCall(request).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val apiErrorMsg = runCatching {
                            JSONObject(bodyStr).optJSONObject("error")?.optString("message", "").orEmpty()
                        }.getOrDefault("")
                        when (resp.code) {
                            400, 401, 403 -> throw IllegalArgumentException(
                                "Gemini API Key અમાન્ય છે અથવા પરવાનગી નથી (HTTP ${resp.code}). કૃપા કરીને માન્ય Gemini API Key તપાસો."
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

            val candidateText = extractCandidateText(responseBody)
            if (candidateText.isBlank()) {
                return Result.failure(IllegalStateException("AI તરફથી ખાલી જવાબ મળ્યો. કૃપા કરીને ફરી પ્રયાસ કરો."))
            }

            Result.success(parseObservationJson(candidateText))
        } catch (e: CancellationException) {
            throw e
        } catch (e: MissingGeminiApiKeyException) {
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "Direct Gemini REST analysis failed (${e::class.simpleName})")
            val safeMsg = com.example.util.AiKeyCryptoHelper.sanitizeErrorMessage(e.localizedMessage)
            Result.failure(Exception(safeMsg.ifBlank { "AI વિશ્લેષણમાં ભૂલ આવી છે." }))
        }
    }

    internal fun scaleBitmapSafely(source: Bitmap, maxDim: Int = 1280): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= maxDim && height <= maxDim) return source
        val ratio = minOf(maxDim.toFloat() / width, maxDim.toFloat() / height)
        val targetW = (width * ratio).toInt().coerceAtLeast(1)
        val targetH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    suspend fun sendNavinAiChat(
        history: List<NavinAiChatTurn>,
        userMessage: String,
        fieldContextSummary: String,
        attachedBitmap: Bitmap? = null,
        attachedPdfBase64: String? = null
    ): Result<String> {
        return try {
            val apiKey = resolveGeminiApiKey()
            if (apiKey.isBlank()) {
                return Result.failure(
                    MissingGeminiApiKeyException(
                        "Gemini API Key સેટ કરેલ નથી. કૃપા કરીને વનપાલ (Super Admin) ને સેટિંગ્સમાંથી API Key સેવ કરવા વિનંતી કરો."
                    )
                )
            }

            val base64Jpeg = attachedBitmap?.let { bmp ->
                withContext(Dispatchers.IO) {
                    val scaled = scaleBitmapSafely(bmp, maxDim = 1280)
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                }
            }

            val payload = buildChatRequestJson(
                history = history,
                userMessage = userMessage,
                fieldContextSummary = fieldContextSummary,
                base64Jpeg = base64Jpeg,
                base64Pdf = attachedPdfBase64?.takeIf { it.isNotBlank() }
            )
            val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
            val request = Request.Builder()
                .url("$BASE_URL?key=$encodedKey")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            val responseBody = withContext(Dispatchers.IO) {
                httpClient.newCall(request).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val apiErrorMsg = runCatching {
                            JSONObject(bodyStr).optJSONObject("error")?.optString("message", "").orEmpty()
                        }.getOrDefault("")
                        when (resp.code) {
                            400, 401, 403 -> throw IllegalArgumentException(
                                "Gemini API Key અમાન્ય છે અથવા પરવાનગી નથી (HTTP ${resp.code}). કૃપા કરીને વનપાલને API Key તપાસવા જણાવો."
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

            val reply = extractCandidateText(responseBody).trim()
            if (reply.isBlank()) {
                return Result.failure(IllegalStateException("Navin AI તરફથી ખાલી જવાબ મળ્યો. ફરી પ્રયાસ કરો."))
            }
            Result.success(reply)
        } catch (e: CancellationException) {
            throw e
        } catch (e: MissingGeminiApiKeyException) {
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "Navin AI chat request failed (${e::class.simpleName})")
            val safeMsg = com.example.util.AiKeyCryptoHelper.sanitizeErrorMessage(e.localizedMessage)
            Result.failure(Exception(safeMsg.ifBlank { "Navin AI સાથે સંપર્ક કરવામાં ભૂલ આવી છે." }))
        }
    }

    private fun buildChatRequestJson(
        history: List<NavinAiChatTurn>,
        userMessage: String,
        fieldContextSummary: String,
        base64Jpeg: String?,
        base64Pdf: String? = null
    ): String {
        val systemText = buildString {
            appendLine(com.example.util.LegalReportFormatter.NAVIN_AI_LEGAL_SYSTEM_PROMPT)
            appendLine()
            appendLine("[વધારાની તકનીકી અને એપ માર્ગદર્શિકા]")
            appendLine("• ક્યારેય પોતાની ઓળખ ન આપો, 'નમસ્કાર, હું નવિન AI છું', 'જય ભીમાશંકર / જય વનરાજ!' કે 'ગુજરાત વન વિભાગ, જૂનાગઢ...' થી જવાબ શરૂ ન કરો.")
            appendLine("• ફોટો કે PDF જોડેલ હોય તો તેનું સચોટ પ્રાથમિક તકનીકી/કાયદાકીય વિશ્લેષણ આપો (અધિકૃત ચકાસણી જરૂરી હોવાનું ટૂંકમાં લખો).")
            appendLine("• એપના સીધા કમાન્ડ્સ અંગે પૂછે તો જાણ કરો કે યુઝર 'ડિજિટલ મેપ ખોલો', 'POR ખોલો', 'ટાસ્ક ઉમેરો: ...', 'ડાયરીમાં નોંધો: ...' જેવા સીધા કમાન્ડ વાપરી શકે છે.")
            appendLine("• કાચા માર્કડાઉન ચિહ્નો ('*', '**', '#', '~') બિલકુલ ન વાપરો; શુદ્ધ અને સીધું ગુજરાતી લખાણ જ આપો.")
            if (fieldContextSummary.isNotBlank()) {
                appendLine()
                appendLine("--- બેકગ્રાઉન્ડ એપ ડેટા (યુઝર સ્પષ્ટપણે હાજરી/વન્યજીવ સંખ્યા/રિપોર્ટ પૂછે ત્યારે જ વાપરવું) ---")
                appendLine(fieldContextSummary)
            }
        }

        val contents = JSONArray()
        history.takeLast(10).forEach { turn ->
            if (turn.text.isNotBlank()) {
                val role = if (turn.isUser) "user" else "model"
                contents.put(
                    JSONObject()
                        .put("role", role)
                        .put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
                )
            }
        }

        val userParts = JSONArray()
        if (!base64Jpeg.isNullOrBlank()) {
            userParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", base64Jpeg)
                )
            )
        }
        if (!base64Pdf.isNullOrBlank()) {
            userParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", "application/pdf")
                        .put("data", base64Pdf)
                )
            )
        }
        val effectivePrompt = userMessage.ifBlank {
            when {
                !base64Pdf.isNullOrBlank() -> "આ PDF દસ્તાવેજનું ગુજરાત વન વિભાગની સત્તાવાર કાયદાકીય ભાષામાં અને 6-ભાગના ફોર્મેટમાં વિગતવાર વિશ્લેષણ આપો."
                else -> "આ ફોટાનું ગુજરાત વન વિભાગની સત્તાવાર કાયદાકીય ભાષામાં અને 6-ભાગના ફોર્મેટમાં પ્રાથમિક વિશ્લેષણ આપો."
            }
        }
        userParts.put(JSONObject().put("text", effectivePrompt))
        contents.put(JSONObject().put("role", "user").put("parts", userParts))

        val systemInstruction = JSONObject().put(
            "parts",
            JSONArray().put(JSONObject().put("text", systemText))
        )

        val generationConfig = JSONObject()
            .put("temperature", 0.3)
            .put("maxOutputTokens", 3072)

        return JSONObject()
            .put("systemInstruction", systemInstruction)
            .put("contents", contents)
            .put("generationConfig", generationConfig)
            .toString()
    }
}

data class NavinAiChatTurn(
    val isUser: Boolean,
    val text: String
)
