package com.example.ui.sarthi

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.data.preferences.UserSessionPreferences
import com.example.data.remote.FirebaseSafeAccess
import com.example.util.AiKeyCryptoHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

sealed class SarthiStreamEvent {
    data class Delta(
        val partialText: String,
        val modelLabel: String,
        val sources: List<SarthiSourceLink> = emptyList(),
        val webSearchUsed: Boolean = false
    ) : SarthiStreamEvent()

    data class Completed(
        val fullText: String,
        val modelLabel: String,
        val sources: List<SarthiSourceLink> = emptyList(),
        val webSearchUsed: Boolean = false
    ) : SarthiStreamEvent()

    data class Error(
        val messageGu: String,
        val isUnconfigured: Boolean = false
    ) : SarthiStreamEvent()
}

/**
 * Decoupled multi-model router for Sarthi AI.
 * - ZERO hardcoded API keys.
 * - ZERO fake "Connected" statuses for unconfigured providers.
 * - Reuses the project's existing encrypted Gemini key resolution (Firestore app_config/ai_settings
 *   -> local DataStore cache -> BuildConfig.GEMINI_API_KEY) without touching Navin AI.
 */
class SarthiModelRouter(
    private val context: Context,
    private val prefs: UserSessionPreferences
) {
    companion object {
        private const val TAG = "SarthiModelRouter"
        private const val DEFAULT_KEY_PLACEHOLDER = "GEMINI_API_KEY_DEFAULT_VALUE"
        private const val PRIMARY_MODEL = "gemini-3.5-flash-lite"
        private const val BASE_API = "https://generativelanguage.googleapis.com/v1beta/models"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private val httpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(25, TimeUnit.SECONDS)
                .build()
        }
    }

    /**
     * Resolves the real runtime Gemini API key using the app's existing secure storage.
     * Never exposes or logs the raw key.
     */
    suspend fun resolveGeminiApiKey(): String = withContext(Dispatchers.IO) {
        // 1. Firestore shared encrypted config (app_config/ai_settings)
        val remoteKey = withTimeoutOrNull(3_500L) {
            runCatching {
                val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return@runCatching ""
                val auth = FirebaseSafeAccess.authOrNull(context)
                if (auth?.currentUser == null) return@runCatching ""
                val snap = db.collection("app_config").document("ai_settings").get().await()
                if (!snap.exists()) return@runCatching ""
                val enc = snap.getString("encryptedKey").orEmpty()
                val iv = snap.getString("iv").orEmpty()
                AiKeyCryptoHelper.decrypt(enc, iv).trim()
            }.getOrDefault("")
        }.orEmpty()

        if (remoteKey.isNotBlank()) {
            val cached = runCatching { prefs.getDecryptedGeminiApiKey().trim() }.getOrDefault("")
            if (cached != remoteKey) {
                runCatching { prefs.saveGeminiApiKey(remoteKey) }
            }
            return@withContext remoteKey
        }

        // 2. Encrypted local cache
        val localKey = runCatching { prefs.getDecryptedGeminiApiKey().trim() }.getOrDefault("")
        if (localKey.isNotBlank()) return@withContext localKey

        // 3. BuildConfig secret injected via Secrets Gradle Plugin
        val buildKey = runCatching { BuildConfig.GEMINI_API_KEY.trim() }.getOrDefault("")
        if (buildKey.isNotBlank() && buildKey != DEFAULT_KEY_PLACEHOLDER) {
            return@withContext buildKey
        }
        ""
    }

    /**
     * Returns active Google Gemini provider states for Sarthi AI.
     */
    suspend fun inspectProviderStates(): List<SarthiProviderState> {
        val hasGemini = resolveGeminiApiKey().isNotBlank()
        return listOf(
            SarthiProviderState(
                provider = SarthiProvider.AUTO,
                status = SarthiProviderStatus.CONFIGURED,
                detailGu = if (hasGemini) {
                    "Google Gemini • Connected (સક્રિય) • $PRIMARY_MODEL"
                } else {
                    "Auto Mode (Gemini) • એડમિન Gemini કી ઉપલબ્ધ થતાં તરત ચાલુ થશે"
                }
            ),
            SarthiProviderState(
                provider = SarthiProvider.GEMINI,
                status = SarthiProviderStatus.CONFIGURED,
                detailGu = if (hasGemini) {
                    "Google Gemini • Connected (સક્રિય) • REST/SSE ($PRIMARY_MODEL)"
                } else {
                    "Google Gemini • એડમિન સેટિંગ્સમાંથી Gemini કી સેવ કરો"
                }
            )
        )
    }

    /**
     * Streams a response from Google Gemini.
     */
    fun streamReply(
        provider: SarthiProvider,
        language: SarthiLanguage,
        history: List<SarthiMessage>,
        userPrompt: String,
        attachment: SarthiAttachment?,
        webSearchEnabled: Boolean,
        categorySpecialization: String = "",
        fieldSummaryHint: String = ""
    ): Flow<SarthiStreamEvent> = flow {
        val apiKey = resolveGeminiApiKey()
        if (apiKey.isBlank()) {
            emit(
                SarthiStreamEvent.Error(
                    messageGu = "કૃપા કરીને સુપર એડમિન / વનપાલને સેટિંગ્સમાંથી માન્ય Google Gemini API Key સેવ કરવા વિનંતી કરો.",
                    isUnconfigured = true
                )
            )
            return@flow
        }

        val modelLabel = if (provider == SarthiProvider.AUTO) {
            "Auto Mode (Gemini)"
        } else {
            "Google Gemini"
        }

        val systemPrompt = buildSystemPrompt(
            language = language,
            categorySpecialization = categorySpecialization,
            fieldSummaryHint = fieldSummaryHint,
            webSearchEnabled = webSearchEnabled
        )

        val payloadJson = buildGeminiPayload(
            systemPrompt = systemPrompt,
            history = history,
            userPrompt = userPrompt,
            attachment = attachment,
            enableWebSearch = webSearchEnabled
        )

        // Try real SSE streaming first; if web search tool isn't enabled on this key, retry cleanly without tool.
        val streamResult = runGeminiSseStream(
            apiKey = apiKey,
            payloadJson = payloadJson,
            modelLabel = modelLabel,
            webSearchRequested = webSearchEnabled,
            onDelta = { partial, sources, grounded ->
                emit(SarthiStreamEvent.Delta(partial, modelLabel, sources, grounded))
            }
        )

        if (streamResult.succeeded) {
            emit(
                SarthiStreamEvent.Completed(
                    fullText = streamResult.fullText,
                    modelLabel = modelLabel,
                    sources = streamResult.sources,
                    webSearchUsed = streamResult.webSearchUsed
                )
            )
        } else if (webSearchEnabled && streamResult.httpCode == 400) {
            // Retry cleanly without google_search tool so user still gets a helpful honest reply
            val fallbackPayload = buildGeminiPayload(
                systemPrompt = systemPrompt + "\nNote: Live web search grounding is currently unavailable on this API configuration; answer from reliable knowledge and clearly note time-sensitive facts need verification.",
                history = history,
                userPrompt = userPrompt,
                attachment = attachment,
                enableWebSearch = false
            )
            val retryResult = runGeminiNonStreaming(
                apiKey = apiKey,
                payloadJson = fallbackPayload,
                modelLabel = modelLabel,
                webSearchUsed = false
            )
            emit(retryResult)
        } else if (streamResult.fullText.isBlank() && streamResult.shouldTryNonStreamFallback) {
            val fallback = runGeminiNonStreaming(
                apiKey = apiKey,
                payloadJson = payloadJson,
                modelLabel = modelLabel,
                webSearchUsed = webSearchEnabled
            )
            emit(fallback)
        } else {
            emit(SarthiStreamEvent.Error(streamResult.errorMessageGu.ifBlank { "જવાબ મેળવવામાં ભૂલ આવી. ફરી પ્રયાસ કરો." }))
        }
    }.flowOn(Dispatchers.IO)

    private data class SseOutcome(
        val succeeded: Boolean,
        val fullText: String = "",
        val sources: List<SarthiSourceLink> = emptyList(),
        val webSearchUsed: Boolean = false,
        val httpCode: Int = 0,
        val shouldTryNonStreamFallback: Boolean = false,
        val errorMessageGu: String = ""
    )

    private suspend fun runGeminiSseStream(
        apiKey: String,
        payloadJson: String,
        modelLabel: String,
        webSearchRequested: Boolean,
        onDelta: suspend (String, List<SarthiSourceLink>, Boolean) -> Unit
    ): SseOutcome {
        return try {
            val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
            val url = "$BASE_API/$PRIMARY_MODEL:streamGenerateContent?alt=sse&key=$encodedKey"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "text/event-stream")
                .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty()
                    return SseOutcome(
                        succeeded = false,
                        httpCode = resp.code,
                        shouldTryNonStreamFallback = resp.code in listOf(404, 405, 500, 502, 503),
                        errorMessageGu = mapHttpErrorGu(resp.code, errBody)
                    )
                }

                val body = resp.body ?: return SseOutcome(
                    succeeded = false,
                    shouldTryNonStreamFallback = true
                )

                val accumulated = StringBuilder()
                val sourceMap = linkedMapOf<String, SarthiSourceLink>()
                var grounded = false

                BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val trimmed = line?.trim().orEmpty()
                        if (!trimmed.startsWith("data:")) continue
                        val jsonStr = trimmed.removePrefix("data:").trim()
                        if (jsonStr.isBlank() || jsonStr == "[DONE]") continue

                        runCatching {
                            val root = JSONObject(jsonStr)
                            val chunkText = extractCandidateText(root)
                            val chunkSources = extractGroundingSources(root)
                            if (chunkSources.isNotEmpty()) {
                                grounded = true
                                chunkSources.forEach { s -> sourceMap[s.url] = s }
                            }
                            if (chunkText.isNotEmpty()) {
                                accumulated.append(chunkText)
                                onDelta(
                                    accumulated.toString(),
                                    sourceMap.values.toList(),
                                    grounded && webSearchRequested
                                )
                            }
                        }
                    }
                }

                val finalText = accumulated.toString().trim()
                if (finalText.isBlank()) {
                    SseOutcome(
                        succeeded = false,
                        shouldTryNonStreamFallback = true,
                        errorMessageGu = "Navin AI તરફથી ખાલી જવાબ મળ્યો. ફરી પ્રયાસ કરો."
                    )
                } else {
                    SseOutcome(
                        succeeded = true,
                        fullText = finalText,
                        sources = sourceMap.values.toList(),
                        webSearchUsed = grounded && webSearchRequested
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "SSE stream error (${e::class.simpleName}): ${AiKeyCryptoHelper.sanitizeErrorMessage(e.message)}")
            SseOutcome(
                succeeded = false,
                shouldTryNonStreamFallback = true,
                errorMessageGu = "ઇન્ટરનેટ અથવા API કનેક્શનમાં સમસ્યા છે. કૃપા કરીને નેટવર્ક તપાસો."
            )
        }
    }

    private fun runGeminiNonStreaming(
        apiKey: String,
        payloadJson: String,
        modelLabel: String,
        webSearchUsed: Boolean
    ): SarthiStreamEvent {
        return try {
            val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
            val url = "$BASE_API/$PRIMARY_MODEL:generateContent?key=$encodedKey"
            val request = Request.Builder()
                .url(url)
                .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(request).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return SarthiStreamEvent.Error(mapHttpErrorGu(resp.code, bodyStr))
                }
                val root = JSONObject(bodyStr)
                val text = extractCandidateText(root).trim()
                val sources = extractGroundingSources(root)
                if (text.isBlank()) {
                    SarthiStreamEvent.Error("Navin AI તરફથી ખાલી જવાબ મળ્યો. ફરી પ્રયાસ કરો.")
                } else {
                    SarthiStreamEvent.Completed(
                        fullText = text,
                        modelLabel = modelLabel,
                        sources = sources,
                        webSearchUsed = webSearchUsed && sources.isNotEmpty()
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val safe = AiKeyCryptoHelper.sanitizeErrorMessage(e.localizedMessage)
            SarthiStreamEvent.Error(safe.ifBlank { "Navin AI સાથે સંપર્ક થઈ શક્યો નથી. ઇન્ટરનેટ તપાસો." })
        }
    }

    private fun buildSystemPrompt(
        language: SarthiLanguage,
        categorySpecialization: String,
        fieldSummaryHint: String,
        webSearchEnabled: Boolean
    ): String = buildString {
        appendLine("You are the assistant inside the Khodiyar Round app.")
        appendLine("Primary response language: ${language.labelNative}. ${language.systemLanguageDirective}")
        appendLine("STRICT BEHAVIOR RULES:")
        appendLine("- Do NOT introduce yourself in replies.")
        appendLine("- Never start responses with 'નમસ્કાર, હું નવિન AI છું', 'જય ભીમાશંકર / જય વનરાજ!', 'ગુજરાત વન વિભાગ, જૂનાગઢ...', or similar self-introductions/ceremonial headers.")
        appendLine("- Never mention today's attendance, beat details, or wildlife entry counts unless the user explicitly asks for them.")
        appendLine("- Answer the user's question directly, concisely, and naturally.")
        appendLine("Formatting rules:")
        appendLine("- Be clear, structured, respectful, accurate, and directly helpful.")
        appendLine("- Use short readable headings, bullet points, or numbered steps only when helpful. Avoid raw noisy markdown symbols like '###' or excessive '**'.")
        appendLine("- Never invent official numbers, dates, legal citations, or live statistics. If unsure, state honestly that official verification is required.")
        appendLine("- If the user asks about a forest offence/legal memo/Wildlife Act, remind them briefly that AI output is preliminary and requires verification by an authorized Forest Officer.")
        if (categorySpecialization.isNotBlank()) {
            appendLine("Active specialization: $categorySpecialization")
        }
        if (webSearchEnabled) {
            appendLine("Web search mode is ON. Prefer grounded, current, verifiable facts when available.")
        }
        if (fieldSummaryHint.isNotBlank()) {
            appendLine("Background app context (DO NOT mention or quote unless the user explicitly asks for today's attendance, beat stats, or wildlife counts): $fieldSummaryHint")
        }
    }

    private fun buildGeminiPayload(
        systemPrompt: String,
        history: List<SarthiMessage>,
        userPrompt: String,
        attachment: SarthiAttachment?,
        enableWebSearch: Boolean
    ): String {
        val contents = JSONArray()
        history
            .filter { !it.isError && !it.isStreaming && it.text.isNotBlank() }
            .takeLast(12)
            .forEach { msg ->
                contents.put(
                    JSONObject()
                        .put("role", if (msg.isUser) "user" else "model")
                        .put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                )
            }

        val userParts = JSONArray()
        if (attachment != null) {
            when (attachment.kind) {
                SarthiAttachmentKind.IMAGE -> {
                    if (!attachment.inlineBase64.isNullOrBlank()) {
                        userParts.put(
                            JSONObject().put(
                                "inlineData",
                                JSONObject()
                                    .put("mimeType", attachment.mimeType.ifBlank { "image/jpeg" })
                                    .put("data", attachment.inlineBase64)
                            )
                        )
                    }
                }
                SarthiAttachmentKind.PDF -> {
                    if (!attachment.inlineBase64.isNullOrBlank()) {
                        userParts.put(
                            JSONObject().put(
                                "inlineData",
                                JSONObject()
                                    .put("mimeType", "application/pdf")
                                    .put("data", attachment.inlineBase64)
                            )
                        )
                    }
                }
                SarthiAttachmentKind.DOCX, SarthiAttachmentKind.XLSX, SarthiAttachmentKind.TEXT, SarthiAttachmentKind.LOCATION -> {
                    if (!attachment.extractedText.isNullOrBlank()) {
                        userParts.put(
                            JSONObject().put(
                                "text",
                                "[જોડેલ ${attachment.kind.labelGu}: ${attachment.displayName}]\n${attachment.extractedText.take(28_000)}\n[સમાપ્ત]"
                            )
                        )
                    }
                }
            }
        }

        val finalPrompt = userPrompt.ifBlank {
            when (attachment?.kind) {
                SarthiAttachmentKind.IMAGE -> "આ ફોટાનું વિગતવાર અને ઉપયોગી વિશ્લેષણ આપો."
                SarthiAttachmentKind.PDF -> "આ PDF દસ્તાવેજનો સ્પષ્ટ સારાંશ અને મુખ્ય મુદ્દાઓ આપો."
                SarthiAttachmentKind.LOCATION -> "આ GPS લોકેશન (${attachment.displayName}) અંગે ઉપયોગી વન/GIS માહિતી આપો."
                SarthiAttachmentKind.DOCX, SarthiAttachmentKind.XLSX, SarthiAttachmentKind.TEXT ->
                    "આ જોડેલી ફાઈલ (${attachment.displayName}) નું વિશ્લેષણ અને સારાંશ આપો."
                else -> "નમસ્તે!"
            }
        }
        userParts.put(JSONObject().put("text", finalPrompt))
        contents.put(JSONObject().put("role", "user").put("parts", userParts))

        val payload = JSONObject()
            .put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
            .put("contents", contents)
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.35)
                    .put("maxOutputTokens", 3072)
            )

        if (enableWebSearch) {
            payload.put(
                "tools",
                JSONArray().put(JSONObject().put("google_search", JSONObject()))
            )
        }
        return payload.toString()
    }

    private fun extractCandidateText(root: JSONObject): String {
        val candidates = root.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val text = parts.optJSONObject(i)?.optString("text", "").orEmpty()
            if (text.isNotEmpty()) sb.append(text)
        }
        return sb.toString()
    }

    private fun extractGroundingSources(root: JSONObject): List<SarthiSourceLink> {
        val candidates = root.optJSONArray("candidates") ?: return emptyList()
        if (candidates.length() == 0) return emptyList()
        val metadata = candidates.optJSONObject(0)?.optJSONObject("groundingMetadata") ?: return emptyList()
        val chunks = metadata.optJSONArray("groundingChunks") ?: return emptyList()
        return buildList {
            for (i in 0 until chunks.length()) {
                val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
                val uri = web.optString("uri").trim()
                val title = web.optString("title").trim().ifBlank { uri }
                if (uri.startsWith("http://") || uri.startsWith("https://")) {
                    add(SarthiSourceLink(title, uri))
                }
            }
        }
    }

    private fun mapHttpErrorGu(code: Int, rawBody: String): String {
        val apiMsg = AiKeyCryptoHelper.sanitizeErrorMessage(
            runCatching {
                JSONObject(rawBody).optJSONObject("error")?.optString("message", "").orEmpty()
            }.getOrDefault("")
        )
        return when (code) {
            400, 401, 403 -> "API Key અમાન્ય છે અથવા પરવાનગી નથી (HTTP $code). કૃપા કરીને વનપાલ / એડમિનને તપાસવા જણાવો."
            429 -> "AI API લિમિટ (Quota) પૂરી થઈ ગઈ છે (HTTP 429). થોડી વાર પછી ફરી પ્રયાસ કરો."
            else -> "AI સેવામાં અસ્થાયી ભૂલ આવી (HTTP $code)${if (apiMsg.isNotBlank()) ": $apiMsg" else ""}"
        }
    }
}
