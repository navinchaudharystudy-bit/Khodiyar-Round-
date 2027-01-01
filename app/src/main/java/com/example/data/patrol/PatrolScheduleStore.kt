package com.example.data.patrol

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Offline SharedPreferences-backed JSON store for Monthly Patrol Schedule & Alarm Reminder.
 * Completely independent from `khodiyarroundfieldapp` Firestore collections and works
 * reliably offline in remote forest beat areas.
 */
object PatrolScheduleStore {
    private const val PREFS_NAME = "khodiyar_patrol_schedule_prefs"
    private const val KEY_STATE_JSON = "patrol_schedule_state_v1"

    fun load(context: Context, fallbackRound: String = DEFAULT_PATROL_ROUND): PatrolScheduleState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_STATE_JSON, null)
        val resolvedRound = resolveRoundFromProfile(fallbackRound)
        if (raw.isNullOrBlank()) {
            return PatrolScheduleState(
                monthLabel = "જાન્યુઆરી ૨૦૨૭",
                selectedRound = resolvedRound,
                entries = PatrolDateFormatterGu.buildDefaultEntriesForRound(resolvedRound),
                settings = PatrolAlarmSettings()
            )
        }
        return runCatching {
            val obj = JSONObject(raw)
            val entriesArr = obj.optJSONArray("entries") ?: JSONArray()
            val entries = mutableListOf<PatrolScheduleEntry>()
            for (i in 0 until entriesArr.length()) {
                val e = entriesArr.optJSONObject(i) ?: continue
                val dateIso = e.optString("dateIso")
                if (dateIso.isBlank()) continue
                val (fallbackDisp, fallbackDow) = PatrolDateFormatterGu.formatDateParts(dateIso)
                entries.add(
                    PatrolScheduleEntry(
                        id = e.optString("id").ifBlank { "e_${i}_$dateIso" },
                        dateIso = dateIso,
                        displayDateGu = e.optString("displayDateGu").ifBlank { fallbackDisp },
                        dayOfWeekGu = e.optString("dayOfWeekGu").ifBlank { fallbackDow },
                        patrolTypeLabel = e.optString("patrolTypeLabel").ifBlank { "પગપાળા બીટ પેટ્રોલિંગ (Day)" },
                        isNight = e.optBoolean("isNight", false),
                        roundName = e.optString("roundName").ifBlank { resolvedRound },
                        source = e.optString("source").ifBlank { "MANUAL" }
                    )
                )
            }
            val s = obj.optJSONObject("settings") ?: JSONObject()
            val settings = PatrolAlarmSettings(
                morningEnabled = s.optBoolean("morningEnabled", true),
                morningHour = s.optInt("morningHour", 9),
                morningMinute = s.optInt("morningMinute", 0),
                eveningEnabled = s.optBoolean("eveningEnabled", true),
                eveningHour = s.optInt("eveningHour", 20),
                eveningMinute = s.optInt("eveningMinute", 0),
                ringtoneLabel = s.optString("ringtoneLabel").ifBlank { "વન રક્ષક એલાર્મ રિંગ" },
                volumePercent = s.optInt("volumePercent", 100).coerceIn(0, 100),
                ringOnPatrolDays = s.optBoolean("ringOnPatrolDays", true),
                alarmsActive = s.optBoolean("alarmsActive", false)
            )
            PatrolScheduleState(
                monthLabel = obj.optString("monthLabel").ifBlank { "જાન્યુઆરી ૨૦૨૭" },
                uploadedFileName = obj.optString("uploadedFileName"),
                uploadedFileSizeLabel = obj.optString("uploadedFileSizeLabel"),
                uploadSuccess = obj.optBoolean("uploadSuccess", false),
                selectedRound = obj.optString("selectedRound").ifBlank { resolvedRound },
                entries = entries.sortedBy { it.dateIso },
                settings = settings
            )
        }.getOrElse {
            PatrolScheduleState(
                monthLabel = "જાન્યુઆરી ૨૦૨૭",
                selectedRound = resolvedRound,
                entries = PatrolDateFormatterGu.buildDefaultEntriesForRound(resolvedRound),
                settings = PatrolAlarmSettings()
            )
        }
    }

    fun save(context: Context, state: PatrolScheduleState) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val entriesArr = JSONArray()
        state.entries.sortedBy { it.dateIso }.forEach { e ->
            entriesArr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("dateIso", e.dateIso)
                    .put("displayDateGu", e.displayDateGu)
                    .put("dayOfWeekGu", e.dayOfWeekGu)
                    .put("patrolTypeLabel", e.patrolTypeLabel)
                    .put("isNight", e.isNight)
                    .put("roundName", e.roundName)
                    .put("source", e.source)
            )
        }
        val settingsObj = JSONObject()
            .put("morningEnabled", state.settings.morningEnabled)
            .put("morningHour", state.settings.morningHour)
            .put("morningMinute", state.settings.morningMinute)
            .put("eveningEnabled", state.settings.eveningEnabled)
            .put("eveningHour", state.settings.eveningHour)
            .put("eveningMinute", state.settings.eveningMinute)
            .put("ringtoneLabel", state.settings.ringtoneLabel)
            .put("volumePercent", state.settings.volumePercent.coerceIn(0, 100))
            .put("ringOnPatrolDays", state.settings.ringOnPatrolDays)
            .put("alarmsActive", state.settings.alarmsActive)

        val root = JSONObject()
            .put("monthLabel", state.monthLabel)
            .put("uploadedFileName", state.uploadedFileName)
            .put("uploadedFileSizeLabel", state.uploadedFileSizeLabel)
            .put("uploadSuccess", state.uploadSuccess)
            .put("selectedRound", state.selectedRound)
            .put("entries", entriesArr)
            .put("settings", settingsObj)

        prefs.edit().putString(KEY_STATE_JSON, root.toString()).apply()
    }

    private fun resolveRoundFromProfile(profileHint: String): String {
        val clean = profileHint.trim()
        if (clean.isBlank()) return DEFAULT_PATROL_ROUND
        val matched = RANGE_PATROL_ROUNDS.firstOrNull { round ->
            clean.contains(round.replace(" રાઉન્ડ", ""), ignoreCase = true) ||
                clean.contains(round, ignoreCase = true)
        }
        return matched ?: DEFAULT_PATROL_ROUND
    }
}
