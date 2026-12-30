package com.example.ui.sarthi

import android.content.Context
import android.util.Log
import com.example.data.remote.FirebaseSafeAccess
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Isolated offline-first repository for Sarthi AI.
 * Stores local JSON cache per userId AND syncs exclusively to:
 *   - sarthi_ai_chats/{chatId}      (scoped by ownerUid)
 *   - sarthi_ai_settings/{userId}   (scoped by userId)
 * Zero interaction with existing khodiyarroundfieldapp operational collections or Navin AI.
 */
class SarthiRepository(
    private val context: Context,
    private val userId: String,
    private val isLocalMode: Boolean = false
) {
    companion object {
        private const val TAG = "SarthiRepository"
        const val CHATS_COLLECTION = "sarthi_ai_chats"
        const val SETTINGS_COLLECTION = "sarthi_ai_settings"
        private const val PREFS_NAME = "sarthi_ai_isolated_store"
        private const val MAX_LOCAL_SESSIONS = 40
        private const val MAX_MESSAGES_PER_SESSION = 60
    }

    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val safeUid: String
        get() = userId.trim().ifBlank { "local_user" }

    private val sessionsKey: String get() = "sessions_$safeUid"
    private val settingsKey: String get() = "settings_$safeUid"

    private fun firestoreOrNull(): FirebaseFirestore? {
        if (isLocalMode) return null
        val auth = FirebaseSafeAccess.authOrNull(context)
        if (auth?.currentUser == null) return null
        return FirebaseSafeAccess.firestoreOrNull(context)
    }

    // ─── Settings ─────────────────────────────────────────────────────────────

    fun loadLocalSettings(): SarthiSettings {
        val raw = prefs.getString(settingsKey, null).orEmpty()
        if (raw.isBlank()) return SarthiSettings()
        return runCatching {
            val obj = JSONObject(raw)
            SarthiSettings(
                selectedProvider = SarthiProvider.fromId(obj.optString("selectedProvider")),
                language = SarthiLanguage.fromCode(obj.optString("language")),
                webSearchDefault = obj.optBoolean("webSearchDefault", false),
                autoSpeakReplies = obj.optBoolean("autoSpeakReplies", false),
                darkMode = obj.optBoolean("darkMode", false)
            )
        }.getOrDefault(SarthiSettings())
    }

    suspend fun fetchRemoteSettings(): SarthiSettings? = withContext(Dispatchers.IO) {
        val db = firestoreOrNull() ?: return@withContext null
        val authUid = FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid ?: return@withContext null
        runCatching {
            val snap = db.collection(SETTINGS_COLLECTION).document(authUid).get().await()
            if (!snap.exists()) return@runCatching null
            val localDark = loadLocalSettings().darkMode
            val loaded = SarthiSettings(
                selectedProvider = SarthiProvider.fromId(snap.getString("selectedProvider")),
                language = SarthiLanguage.fromCode(snap.getString("language")),
                webSearchDefault = snap.getBoolean("webSearchDefault") ?: false,
                autoSpeakReplies = snap.getBoolean("autoSpeakReplies") ?: false,
                darkMode = localDark
            )
            saveLocalSettings(loaded)
            loaded
        }.onFailure { err ->
            Log.w(TAG, "fetchRemoteSettings skipped: ${err.message}")
        }.getOrNull()
    }

    fun saveLocalSettings(settings: SarthiSettings) {
        val obj = JSONObject().apply {
            put("selectedProvider", settings.selectedProvider.id)
            put("language", settings.language.code)
            put("webSearchDefault", settings.webSearchDefault)
            put("autoSpeakReplies", settings.autoSpeakReplies)
            put("darkMode", settings.darkMode)
            put("updatedAtMillis", System.currentTimeMillis())
        }
        prefs.edit().putString(settingsKey, obj.toString()).apply()
    }

    suspend fun saveSettings(settings: SarthiSettings) = withContext(Dispatchers.IO) {
        saveLocalSettings(settings)
        val db = firestoreOrNull() ?: return@withContext
        val authUid = FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid ?: return@withContext
        runCatching {
            val payload = hashMapOf(
                "userId" to authUid,
                "ownerUid" to authUid,
                "selectedProvider" to settings.selectedProvider.id,
                "language" to settings.language.code,
                "webSearchDefault" to settings.webSearchDefault,
                "autoSpeakReplies" to settings.autoSpeakReplies,
                "updatedAtMillis" to System.currentTimeMillis()
            )
            db.collection(SETTINGS_COLLECTION)
                .document(authUid)
                .set(payload, SetOptions.merge())
                .await()
        }.onFailure { err ->
            Log.w(TAG, "saveSettings cloud sync deferred: ${err.message}")
        }
    }

    // ─── Chat Sessions ────────────────────────────────────────────────────────

    fun loadLocalSessions(): List<SarthiChatSession> {
        val raw = prefs.getString(sessionsKey, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(parseSessionJson(obj))
                }
            }.sortedByDescending { it.updatedAtMillis }
        }.getOrDefault(emptyList())
    }

    private fun saveLocalSessions(sessions: List<SarthiChatSession>) {
        val capped = sessions
            .sortedByDescending { it.updatedAtMillis }
            .take(MAX_LOCAL_SESSIONS)
        val arr = JSONArray()
        capped.forEach { session -> arr.put(serializeSessionJson(session)) }
        prefs.edit().putString(sessionsKey, arr.toString()).apply()
    }

    suspend fun fetchRemoteSessions(): List<SarthiChatSession>? = withContext(Dispatchers.IO) {
        val db = firestoreOrNull() ?: return@withContext null
        val authUid = FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid ?: return@withContext null
        runCatching {
            val snap = db.collection(CHATS_COLLECTION)
                .whereEqualTo("ownerUid", authUid)
                .get()
                .await()
            val remote = snap.documents.mapNotNull { doc ->
                val messagesJson = doc.getString("messagesJson").orEmpty()
                val msgs = parseMessagesJson(messagesJson)
                SarthiChatSession(
                    id = doc.id,
                    title = doc.getString("title").orEmpty().ifBlank { "Sarthi AI ચેટ" },
                    categoryId = doc.getString("categoryId").orEmpty(),
                    createdAtMillis = doc.getLong("createdAtMillis") ?: System.currentTimeMillis(),
                    updatedAtMillis = doc.getLong("updatedAtMillis") ?: System.currentTimeMillis(),
                    messages = msgs
                )
            }
            val mergedMap = linkedMapOf<String, SarthiChatSession>()
            loadLocalSessions().forEach { mergedMap[it.id] = it }
            remote.forEach { rem ->
                val local = mergedMap[rem.id]
                if (local == null || rem.updatedAtMillis >= local.updatedAtMillis) {
                    mergedMap[rem.id] = rem
                }
            }
            val merged = mergedMap.values.sortedByDescending { it.updatedAtMillis }.take(MAX_LOCAL_SESSIONS)
            saveLocalSessions(merged)
            merged
        }.onFailure { err ->
            Log.w(TAG, "fetchRemoteSessions skipped: ${err.message}")
        }.getOrNull()
    }

    suspend fun saveSession(session: SarthiChatSession): List<SarthiChatSession> = withContext(Dispatchers.IO) {
        val cleanMsgs = session.messages
            .filterNot { it.isStreaming }
            .takeLast(MAX_MESSAGES_PER_SESSION)
        val cleanSession = session.copy(
            messages = cleanMsgs,
            updatedAtMillis = System.currentTimeMillis()
        )
        val updatedList = (listOf(cleanSession) + loadLocalSessions().filterNot { it.id == cleanSession.id })
            .sortedByDescending { it.updatedAtMillis }
            .take(MAX_LOCAL_SESSIONS)
        saveLocalSessions(updatedList)

        val db = firestoreOrNull()
        val authUid = FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid
        if (db != null && !authUid.isNullOrBlank()) {
            runCatching {
                val serializedMsgs = serializeMessagesJson(cleanMsgs).toString().take(750_000)
                val payload = hashMapOf(
                    "id" to cleanSession.id,
                    "ownerUid" to authUid,
                    "title" to cleanSession.title.take(180),
                    "categoryId" to cleanSession.categoryId.take(60),
                    "createdAtMillis" to cleanSession.createdAtMillis,
                    "updatedAtMillis" to cleanSession.updatedAtMillis,
                    "messageCount" to cleanMsgs.size,
                    "messagesJson" to serializedMsgs
                )
                db.collection(CHATS_COLLECTION)
                    .document(cleanSession.id)
                    .set(payload, SetOptions.merge())
                    .await()
            }.onFailure { err ->
                Log.w(TAG, "saveSession cloud sync deferred: ${err.message}")
            }
        }
        updatedList
    }

    suspend fun deleteSession(sessionId: String): List<SarthiChatSession> = withContext(Dispatchers.IO) {
        val remaining = loadLocalSessions().filterNot { it.id == sessionId }
        saveLocalSessions(remaining)

        val db = firestoreOrNull()
        if (db != null) {
            runCatching {
                db.collection(CHATS_COLLECTION).document(sessionId).delete().await()
            }.onFailure { err ->
                Log.w(TAG, "deleteSession cloud delete deferred: ${err.message}")
            }
        }
        remaining
    }

    private fun serializeSessionJson(session: SarthiChatSession): JSONObject = JSONObject().apply {
        put("id", session.id)
        put("title", session.title)
        put("categoryId", session.categoryId)
        put("createdAtMillis", session.createdAtMillis)
        put("updatedAtMillis", session.updatedAtMillis)
        put("messages", serializeMessagesJson(session.messages.filterNot { it.isStreaming }))
    }

    private fun serializeMessagesJson(messages: List<SarthiMessage>): JSONArray {
        val arr = JSONArray()
        messages.forEach { msg ->
            arr.put(
                JSONObject().apply {
                    put("id", msg.id)
                    put("isUser", msg.isUser)
                    put("text", msg.text)
                    put("timestampMillis", msg.timestampMillis)
                    put("modelLabel", msg.modelLabel)
                    put("attachmentSummary", msg.attachmentSummary)
                    put("webSearchUsed", msg.webSearchUsed)
                    put("isError", msg.isError)
                    if (msg.sources.isNotEmpty()) {
                        val sArr = JSONArray()
                        msg.sources.forEach { src ->
                            sArr.put(JSONObject().put("title", src.title).put("url", src.url))
                        }
                        put("sources", sArr)
                    }
                }
            )
        }
        return arr
    }

    private fun parseSessionJson(obj: JSONObject): SarthiChatSession {
        val msgArray = obj.optJSONArray("messages")
        val messages = if (msgArray != null) parseMessagesArray(msgArray) else emptyList()
        return SarthiChatSession(
            id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
            title = obj.optString("title").ifBlank { "Sarthi AI ચેટ" },
            categoryId = obj.optString("categoryId"),
            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis()),
            messages = messages
        )
    }

    private fun parseMessagesJson(raw: String): List<SarthiMessage> {
        if (raw.isBlank()) return emptyList()
        return runCatching { parseMessagesArray(JSONArray(raw)) }.getOrDefault(emptyList())
    }

    private fun parseMessagesArray(arr: JSONArray): List<SarthiMessage> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val sourcesArr = o.optJSONArray("sources")
            val sources = if (sourcesArr != null) {
                buildList {
                    for (j in 0 until sourcesArr.length()) {
                        val s = sourcesArr.optJSONObject(j) ?: continue
                        val url = s.optString("url")
                        if (url.isNotBlank()) {
                            add(SarthiSourceLink(s.optString("title").ifBlank { url }, url))
                        }
                    }
                }
            } else emptyList()
            add(
                SarthiMessage(
                    id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                    isUser = o.optBoolean("isUser", false),
                    text = o.optString("text"),
                    timestampMillis = o.optLong("timestampMillis", System.currentTimeMillis()),
                    modelLabel = o.optString("modelLabel"),
                    attachmentSummary = o.optString("attachmentSummary"),
                    webSearchUsed = o.optBoolean("webSearchUsed", false),
                    sources = sources,
                    isStreaming = false,
                    isError = o.optBoolean("isError", false)
                )
            )
        }
    }
}
