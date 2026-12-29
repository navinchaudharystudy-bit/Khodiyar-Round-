package com.example.ui.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

sealed class NavinAiAgentAction {
    data class Navigate(val routeKey: String, val labelGu: String) : NavinAiAgentAction()
    data class SaveToDiary(val noteText: String) : NavinAiAgentAction()
    data class AddTask(val taskTitle: String) : NavinAiAgentAction()
}

object NavinAiAgentRouter {
    fun detectInstantAction(rawInput: String): NavinAiAgentAction? {
        val text = rawInput.trim()
        val lower = text.lowercase()
        if (text.isBlank()) return null

        // Direct Save-to-Diary command
        val diaryPrefixes = listOf("ડાયરીમાં નોંધો:", "ડાયરીમાં લખો:", "ડાયરીમાં સેવ કરો:", "diary:")
        for (p in diaryPrefixes) {
            if (lower.startsWith(p.lowercase())) {
                val content = text.substring(p.length).trim()
                if (content.isNotBlank()) return NavinAiAgentAction.SaveToDiary(content)
            }
        }

        // Direct Add-Task command
        val taskPrefixes = listOf("ટાસ્ક ઉમેરો:", "કામ ઉમેરો:", "રિમાઈન્ડર:", "task:", "reminder:")
        for (p in taskPrefixes) {
            if (lower.startsWith(p.lowercase())) {
                val title = text.substring(p.length).trim()
                if (title.isNotBlank()) return NavinAiAgentAction.AddTask(title)
            }
        }

        // Navigation commands (only when explicitly asking to open/go to a screen)
        val wantsOpen = lower.contains("ખોલો") || lower.contains("બતાવો") || lower.contains("જાઓ") ||
            lower.startsWith("open ") || lower.startsWith("go to ")
        if (!wantsOpen) return null

        return when {
            lower.contains("ડિજિટલ મેપ") || lower.contains("digital map") || lower.contains("નકશો") ->
                NavinAiAgentAction.Navigate("DIGITAL_MAP", "ડિજિટલ મેપ")
            lower.contains("3d") || lower.contains("earth view") || lower.contains("અર્થ વ્યૂ") ->
                NavinAiAgentAction.Navigate("EARTH_VIEW_3D", "3D Map / Earth View")
            lower.contains("por") || lower.contains("પીઓઆર") ->
                NavinAiAgentAction.Navigate("INCIDENT_POR", "POR / ઘટના")
            lower.contains("નાકા") || lower.contains("naka") ->
                NavinAiAgentAction.Navigate("NAKA_REGISTER", "નાકા નોંધ")
            lower.contains("વોટર") || lower.contains("કુંડ") || lower.contains("water") ->
                NavinAiAgentAction.Navigate("WATER_POINTS", "વોટર પોઈન્ટ")
            lower.contains("ટાસ્ક") || lower.contains("task") ->
                NavinAiAgentAction.Navigate("TASK_MANAGEMENT", "ટાસ્ક મેનેજર")
            lower.contains("દસ્તાવેજ") || lower.contains("document") ->
                NavinAiAgentAction.Navigate("DOCUMENTS", "દસ્તાવેજ વ્યવસ્થાપન")
            lower.contains("ફાયર") || lower.contains("આગ") || lower.contains("fire") ->
                NavinAiAgentAction.Navigate("FIRE_MANAGEMENT", "ફાયર મેનેજમેન્ટ")
            lower.contains("પેટ્રોલ") || lower.contains("patrol") ->
                NavinAiAgentAction.Navigate("GPS_PATROL", "પેટ્રોલિંગ")
            lower.contains("pbr") || lower.contains("જૈવવિવિધતા") ->
                NavinAiAgentAction.Navigate("PBR_OVERLAY", "જૈવવિવિધતા (PBR)")
            lower.contains("સિંહ") || lower.contains("lion") ->
                NavinAiAgentAction.Navigate("LION_OVERLAY", "સિંહ અવલોકન અને ID")
            lower.contains("sos") || lower.contains("ઇમરજન્સી") ->
                NavinAiAgentAction.Navigate("SOS_OVERLAY", "SOS ઇમરજન્સી સેન્ટર")
            lower.contains("હાજરી") || lower.contains("attendance") ->
                NavinAiAgentAction.Navigate("TAB_ATTENDANCE", "હાજરી")
            lower.contains("ડિજિટલ ડાયરી") ->
                NavinAiAgentAction.Navigate("DIGITAL_DIARY", "ડિજિટલ ડાયરી")
            lower.contains("ડાયરી") || lower.contains("diary") ->
                NavinAiAgentAction.Navigate("TAB_DIARY", "દૈનિક ડાયરી")
            lower.contains("હોમ") || lower.contains("home") ->
                NavinAiAgentAction.Navigate("TAB_HOME", "હોમ")
            else -> null
        }
    }
}

data class NavinAiChatSessionRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val updatedAtLabel: String,
    val messages: List<NavinAiMessage>
)

object NavinAiChatHistoryStore {
    private const val FILE_NAME = "navin_ai_chat_history.json"
    private const val MAX_SESSIONS = 30

    private fun storeFile(context: Context): File = File(context.filesDir, FILE_NAME)

    fun loadSessions(context: Context): List<NavinAiChatSessionRecord> {
        val f = storeFile(context)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val msgsArr = o.optJSONArray("messages") ?: JSONArray()
                    val msgs = buildList {
                        for (j in 0 until msgsArr.length()) {
                            val m = msgsArr.optJSONObject(j) ?: continue
                            add(
                                NavinAiMessage(
                                    id = m.optString("id", UUID.randomUUID().toString()),
                                    isUser = m.optBoolean("isUser", false),
                                    text = m.optString("text", ""),
                                    photoPath = m.optString("photoPath", ""),
                                    timestamp = m.optString("timestamp", ""),
                                    isError = m.optBoolean("isError", false)
                                )
                            )
                        }
                    }
                    if (msgs.isEmpty()) continue
                    add(
                        NavinAiChatSessionRecord(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            title = o.optString("title", "Navin AI ચેટ"),
                            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis()),
                            updatedAtLabel = o.optString("updatedAtLabel", ""),
                            messages = msgs
                        )
                    )
                }
            }.sortedByDescending { it.updatedAtMillis }
        }.getOrDefault(emptyList())
    }

    fun saveSession(
        context: Context,
        sessionId: String,
        messages: List<NavinAiMessage>,
        updatedAtLabel: String
    ): List<NavinAiChatSessionRecord> {
        val cleanMsgs = messages.filter { it.text.isNotBlank() || it.photoPath.isNotBlank() }
        if (cleanMsgs.isEmpty()) return loadSessions(context)

        val current = loadSessions(context).toMutableList()
        current.removeAll { it.id == sessionId }
        val firstUserText = cleanMsgs.firstOrNull { it.isUser }?.text.orEmpty()
            .replace("\n", " ")
            .trim()
            .take(48)
            .ifBlank { "Navin AI વાતચીત" }
        current.add(
            0,
            NavinAiChatSessionRecord(
                id = sessionId,
                title = firstUserText,
                updatedAtMillis = System.currentTimeMillis(),
                updatedAtLabel = updatedAtLabel,
                messages = cleanMsgs.takeLast(60)
            )
        )
        val trimmed = current.take(MAX_SESSIONS)
        persist(context, trimmed)
        return trimmed
    }

    fun deleteSession(context: Context, sessionId: String): List<NavinAiChatSessionRecord> {
        val updated = loadSessions(context).filterNot { it.id == sessionId }
        persist(context, updated)
        return updated
    }

    private fun persist(context: Context, sessions: List<NavinAiChatSessionRecord>) {
        runCatching {
            val arr = JSONArray()
            sessions.forEach { s ->
                val msgsArr = JSONArray()
                s.messages.forEach { m ->
                    msgsArr.put(
                        JSONObject()
                            .put("id", m.id)
                            .put("isUser", m.isUser)
                            .put("text", m.text)
                            .put("photoPath", m.photoPath)
                            .put("timestamp", m.timestamp)
                            .put("isError", m.isError)
                    )
                }
                arr.put(
                    JSONObject()
                        .put("id", s.id)
                        .put("title", s.title)
                        .put("updatedAtMillis", s.updatedAtMillis)
                        .put("updatedAtLabel", s.updatedAtLabel)
                        .put("messages", msgsArr)
                )
            }
            storeFile(context).writeText(arr.toString())
        }
    }
}
