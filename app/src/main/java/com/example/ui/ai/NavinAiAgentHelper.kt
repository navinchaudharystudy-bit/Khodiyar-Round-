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
    data class ToggleTorch(val enable: Boolean) : NavinAiAgentAction()
    data class MakePhoneCall(val queryOrName: String, val phoneHint: String = "") : NavinAiAgentAction()
    data class SendEmail(val to: String, val subject: String = "", val body: String = "") : NavinAiAgentAction()
    data class OpenWhatsApp(val target: String, val message: String = "") : NavinAiAgentAction()
    data class SendSms(val target: String, val body: String = "") : NavinAiAgentAction()
    data class OpenExternalApp(val appKey: String, val labelGu: String) : NavinAiAgentAction()
    data class GetAttendanceSummary(val mode: String = "TODAY") : NavinAiAgentAction()
    data class GetPatrolSchedule(val query: String = "") : NavinAiAgentAction()
    data class SearchRegisters(val query: String) : NavinAiAgentAction()
}

object NavinAiAgentRouter {
    fun detectInstantAction(rawInput: String): NavinAiAgentAction? {
        val text = rawInput.trim()
        val lower = text.lowercase()
        if (text.isBlank()) return null

        // 1. Direct Flashlight / Torch commands
        val mentionsTorch = lower.contains("ટોર્ચ") || lower.contains("ફ્લેશ") ||
            lower.contains("બેટરી") || lower.contains("torch") || lower.contains("flashlight")
        if (mentionsTorch) {
            val turnOff = lower.contains("બંધ") || lower.contains("off") || lower.contains("stop") || lower.contains("બંદ")
            val turnOn = lower.contains("ચાલુ") || lower.contains("on") || lower.contains("start") || lower.contains("ઓન")
            if (turnOff) return NavinAiAgentAction.ToggleTorch(enable = false)
            if (turnOn) return NavinAiAgentAction.ToggleTorch(enable = true)
        }

        // 2. Direct Save-to-Diary command
        val diaryPrefixes = listOf("ડાયરીમાં નોંધો:", "ડાયરીમાં લખો:", "ડાયરીમાં સેવ કરો:", "diary:")
        for (p in diaryPrefixes) {
            if (lower.startsWith(p.lowercase())) {
                val content = text.substring(p.length).trim()
                if (content.isNotBlank()) return NavinAiAgentAction.SaveToDiary(content)
            }
        }
        if (lower.startsWith("ડાયરીમાં નોંધો ") || lower.startsWith("ડાયરીમાં લખો ")) {
            val content = text.substringAfter(" ").substringAfter(" ").trim()
            if (content.isNotBlank()) return NavinAiAgentAction.SaveToDiary(content)
        }

        // 3. Direct Add-Task command (both prefix and natural Gujarati sentence)
        val taskPrefixes = listOf("ટાસ્ક ઉમેરો:", "કામ ઉમેરો:", "રિમાઈન્ડર:", "task:", "reminder:")
        for (p in taskPrefixes) {
            if (lower.startsWith(p.lowercase())) {
                val title = text.substring(p.length).trim()
                if (title.isNotBlank()) return NavinAiAgentAction.AddTask(title)
            }
        }
        if (lower.contains("ટાસ્ક ઉમેરો") || lower.contains("કામ ઉમેરો") || lower.startsWith("add task ")) {
            val cleaned = text
                .replace(Regex("(?i)ટાસ્ક\\s*ઉમેરો\\s*[:\\-]?"), "")
                .replace(Regex("(?i)કામ\\s*ઉમેરો\\s*[:\\-]?"), "")
                .replace(Regex("(?i)^add\\s+task\\s*[:\\-]?"), "")
                .replace(Regex("નો\\s*$"), "")
                .replace(Regex("કરવાનો\\s*$"), "કરવું")
                .trim()
            if (cleaned.length >= 3) return NavinAiAgentAction.AddTask(cleaned)
        }

        // 4. Live 5:30 PM Eagle Report & Attendance Summary
        val isEagleReport = (lower.contains("ઇગલ") || lower.contains("eagle")) &&
            (lower.contains("રિપોર્ટ") || lower.contains("report") || lower.contains("5:30") || lower.contains("5.30") || lower.contains("સારાંશ"))
        if (isEagleReport) {
            return NavinAiAgentAction.GetAttendanceSummary(mode = "EAGLE_REPORT")
        }
        if (lower.contains("મારી હાજરી") || lower.contains("my attendance")) {
            return NavinAiAgentAction.GetAttendanceSummary(mode = "MY_ATTENDANCE")
        }
        if (lower.contains("આજે કોણ હાજર") || lower.contains("આજની હાજરી") || lower.contains("who is present") ||
            lower.contains("attendance summary") || lower.contains("હાજરી રિપોર્ટ")
        ) {
            return NavinAiAgentAction.GetAttendanceSummary(mode = "TODAY")
        }

        // 5. Direct Phone Call commands (avoid intercepting "ઇગલ રિપોર્ટ" or "ઇગલ ખોલો")
        val wantsCall = (lower.contains("કોલ કરો") || lower.contains("કૉલ કરો") || lower.contains("કોલ લગાવો") ||
            lower.contains("કૉલ લગાવો") || lower.contains("ફોન કરો") || lower.contains("ફોન લગાવો") ||
            lower.startsWith("call ") || lower.startsWith("dial ")) &&
            !lower.contains("રિપોર્ટ") && !lower.contains("report") && !lower.contains("ખોલો")
        if (wantsCall) {
            val phoneMatch = Regex("""\+?\d[\d\s\-]{6,14}\d""").find(text)?.value.orEmpty()
            val cleanedName = text
                .replace(Regex("(?i)(માં|ને|પર)?\\s*(કોલ|કૉલ|ફોન)\\s*(કરો|લગાવો)"), "")
                .replace(Regex("(?i)^(call|dial)\\s+"), "")
                .replace(phoneMatch, "")
                .trim()
                .trim(',', '.', '-', ':')
            return NavinAiAgentAction.MakePhoneCall(
                queryOrName = cleanedName.ifBlank { phoneMatch },
                phoneHint = phoneMatch
            )
        }

        // 6. Email command
        if (lower.contains("ઈમેલ કરો") || lower.contains("ઇમેલ કરો") || lower.contains("મેઈલ કરો") ||
            lower.startsWith("email ") || lower.startsWith("send email ")
        ) {
            val emailMatch = Regex("""[a-zA-Z0-9._%+\-]+@[a-zA-Z0-9.\-]+\.[a-zA-Z]{2,}""").find(text)?.value.orEmpty()
            val body = text
                .replace(emailMatch, "")
                .replace(Regex("(?i)(ઈમેલ|ઇમેલ|મેઈલ)\\s*કરો\\s*[:\\-]?"), "")
                .replace(Regex("(?i)^(send\\s+)?email\\s+(to\\s+)?"), "")
                .trim()
            return NavinAiAgentAction.SendEmail(to = emailMatch, subject = "Khodiyar Round સંદેશ", body = body)
        }

        // 7. WhatsApp message command (not just "WhatsApp ખોલો")
        if ((lower.contains("વોટ્સએપ કરો") || lower.contains("whatsapp કરો") || lower.startsWith("whatsapp ") || lower.startsWith("send whatsapp ")) &&
            !lower.contains("ખોલો") && !lower.startsWith("open ")
        ) {
            val phoneMatch = Regex("""\+?\d[\d\s\-]{6,14}\d""").find(text)?.value.orEmpty()
            val msg = text
                .replace(phoneMatch, "")
                .replace(Regex("(?i)(વોટ્સએપ|whatsapp)\\s*(કરો|મેસેજ)?\\s*[:\\-]?"), "")
                .replace(Regex("(?i)^send\\s+"), "")
                .trim()
            return NavinAiAgentAction.OpenWhatsApp(target = phoneMatch, message = msg)
        }

        // 8. SMS command
        if (lower.startsWith("sms ") || lower.contains("એસએમએસ કરો") || lower.contains("મેસેજ કરો")) {
            val phoneMatch = Regex("""\+?\d[\d\s\-]{6,14}\d""").find(text)?.value.orEmpty()
            val body = text
                .replace(phoneMatch, "")
                .replace(Regex("(?i)(sms|એસએમએસ|મેસેજ)\\s*(કરો)?\\s*[:\\-]?"), "")
                .trim()
            return NavinAiAgentAction.SendSms(target = phoneMatch, body = body)
        }

        // 9. Patrol & Night Duty Queries
        val asksScheduleInfo = (lower.contains("ક્યારે") || lower.contains("કોણ છે") || lower.contains("who is in") ||
            lower.contains("next night") || lower.contains("આગામી")) &&
            (lower.contains("નાઈટ") || lower.contains("પેટ્રોલ") || lower.contains("ડ્યુટી") ||
                lower.contains("ટીમ") || lower.contains("night") || lower.contains("patrol") ||
                Regex("""(?i)s-?\d+""").containsMatchIn(lower) || lower.contains("એસ-"))
        if (asksScheduleInfo) {
            return NavinAiAgentAction.GetPatrolSchedule(query = text)
        }

        // 10. Search Registers Query
        val wantsRegisterSearch = (lower.contains("શોધો") || lower.contains("search") || lower.contains("કેટલી નોંધ") || lower.contains("રેકોર્ડ")) &&
            (lower.contains("રજિસ્ટર") || lower.contains("હદબાણ") || lower.contains("રેસ્ક્યુ") ||
                lower.contains("મારણ") || lower.contains("વન્યપ્રાણી અવલોકન") || lower.contains("register"))
        if (wantsRegisterSearch) {
            return NavinAiAgentAction.SearchRegisters(query = text)
        }

        // 11. Open External Phone Apps & In-App Modules
        val wantsOpen = lower.contains("ખોલો") || lower.contains("બતાવો") || lower.contains("જાઓ") ||
            lower.startsWith("open ") || lower.startsWith("go to ")
        if (!wantsOpen) return null

        // External apps (distinguish phone camera vs in-app GPS camera)
        when {
            lower.contains("whatsapp") || lower.contains("વોટ્સએપ") ->
                return NavinAiAgentAction.OpenExternalApp("whatsapp", "WhatsApp")
            lower.contains("gmail") || lower.contains("જીમેલ") ->
                return NavinAiAgentAction.OpenExternalApp("gmail", "Gmail")
            lower.contains("google maps") || lower.contains("ગૂગલ મેપ") ->
                return NavinAiAgentAction.OpenExternalApp("maps", "Google Maps")
            lower.contains("કેલ્ક્યુલેટર") || lower.contains("calculator") ->
                return NavinAiAgentAction.OpenExternalApp("calculator", "કેલ્ક્યુલેટર")
            lower.contains("કેલેન્ડર") || lower.contains("calendar") ->
                return NavinAiAgentAction.OpenExternalApp("calendar", "કેલેન્ડર")
            lower.contains("ફોન કેમેરો") || lower.contains("phone camera") ->
                return NavinAiAgentAction.OpenExternalApp("camera", "ફોન કેમેરો")
            lower.contains("ફોન સેટિંગ્સ") || lower.contains("phone settings") ->
                return NavinAiAgentAction.OpenExternalApp("settings", "ફોન સેટિંગ્સ")
            lower.contains("ડાયલર") || lower.contains("dialer") ->
                return NavinAiAgentAction.OpenExternalApp("dialer", "ફોન ડાયલર")
            lower.contains("એલાર્મ") || lower.contains("alarm") ->
                return NavinAiAgentAction.OpenExternalApp("alarm", "એલાર્મ")
        }

        // Khodiyar Round In-App Modules & Overlays
        return when {
            lower.contains("gps કેમેરો") || lower.contains("કેમેરો") || lower.contains("gps camera") ->
                NavinAiAgentAction.Navigate("GPS_CAMERA_OVERLAY", "GPS કેમેરો")
            lower.contains("વન સંપર્ક") || lower.contains("સંદેશ") || lower.contains("ચેટ") || lower.contains("van sampark") ->
                NavinAiAgentAction.Navigate("VAN_SAMPARK", "વન સંપર્ક")
            lower.contains("નાઈટપત્રક") || lower.contains("નાઈટ ડ્યુટી") || lower.contains("ઇગલ") || lower.contains("night duty") ->
                NavinAiAgentAction.Navigate("NIGHT_DUTY_EAGLE", "નાઈટપત્રક")
            lower.contains("પેટ્રોલિંગ શેડ્યૂલ") || lower.contains("પેટ્રોલ શેડ્યૂલ") || lower.contains("patrol schedule") ->
                NavinAiAgentAction.Navigate("PATROL_SCHEDULE", "પેટ્રોલિંગ શેડ્યૂલ")
            lower.contains("રજિસ્ટર") || lower.contains("હદબાણ") || lower.contains("રેસ્ક્યુ") || lower.contains("મારણ") || lower.contains("register") ->
                NavinAiAgentAction.Navigate("REGISTERS_OVERLAY", "રજિસ્ટર")
            lower.contains("સ્ટાફ gps") || lower.contains("staff gps") || lower.contains("24x7") ->
                NavinAiAgentAction.Navigate("STAFF_GPS_OVERLAY", "24×7 સ્ટાફ GPS ટ્રેકિંગ")
            lower.contains("માપન") || lower.contains("smart measure") ->
                NavinAiAgentAction.Navigate("SMART_MEASURE_OVERLAY", "AI માપન")
            lower.contains("ફૂટપ્રિન્ટ") || lower.contains("footprint") ->
                NavinAiAgentAction.Navigate("DIGITAL_FOOTPRINT_OVERLAY", "ડિજિટલ ફૂટપ્રિન્ટ")
            lower.contains("પદાનુક્રમ") || lower.contains("hierarchy") ->
                NavinAiAgentAction.Navigate("HIERARCHY_OVERLAY", "વિભાગ પદાનુક્રમ")
            lower.contains("કર્મચારી વૃક્ષ") || lower.contains("staff tree") ->
                NavinAiAgentAction.Navigate("STAFF_TREE_OVERLAY", "કર્મચારી વૃક્ષ")
            lower.contains("ડિજિટલ મેપ") || lower.contains("digital map") || lower.contains("નકશો") ->
                NavinAiAgentAction.Navigate("DIGITAL_MAP", "ડિજિટલ મેપ")
            lower.contains("3d") || lower.contains("earth view") || lower.contains("અર્થ વ્યૂ") ->
                NavinAiAgentAction.Navigate("EARTH_VIEW_3D", "3D Map / Earth View")
            lower.contains("por") || lower.contains("પીઓઆર") || lower.contains("ફોર") || lower.contains("મંડળી") ||
                lower.contains("પ્રાથમિક ઘટના") || Regex("""\bfor\b""").containsMatchIn(lower) ->
                NavinAiAgentAction.Navigate("INCIDENT_POR", "મંડળી અધિકૃત FOR")
            lower.contains("નાકા") || lower.contains("naka") ->
                NavinAiAgentAction.Navigate("NAKA_REGISTER", "નાકા નોંધ")
            lower.contains("વોટર") || lower.contains("કુંડ") || lower.contains("water") ->
                NavinAiAgentAction.Navigate("WATER_POINTS", "વોટર પોઈન્ટ")
            lower.contains("ટાસ્ક") || lower.contains("task") ->
                NavinAiAgentAction.Navigate("TASK_MANAGEMENT", "ટાસ્ક મેનેજમેન્ટ")
            lower.contains("દસ્તાવેજ") || lower.contains("document") ->
                NavinAiAgentAction.Navigate("DOCUMENTS", "દસ્તાવેજ વ્યવસ્થાપન")
            lower.contains("ફાયર") || lower.contains("આગ") || lower.contains("fire") ->
                NavinAiAgentAction.Navigate("FIRE_MANAGEMENT", "ફાયર મેનેજમેન્ટ")
            lower.contains("પેટ્રોલ") || lower.contains("patrol") ->
                NavinAiAgentAction.Navigate("GPS_PATROL", "GPS પેટ્રોલિંગ")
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
            lower.contains("સેટિંગ્સ") || lower.contains("settings") ->
                NavinAiAgentAction.Navigate("SETTINGS", "સેટિંગ્સ")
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
