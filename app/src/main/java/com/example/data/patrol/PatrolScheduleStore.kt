package com.example.data.patrol

import android.content.Context
import android.util.Log
import com.example.data.remote.FirebaseSafeAccess
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import org.json.JSONArray
import org.json.JSONObject

/**
 * Offline-first SharedPreferences-backed JSON store for Monthly Patrol Schedule & Alarm Reminder,
 * with best-effort cloud mirroring to Firestore collection `patrol_schedules` when signed in.
 * Does NOT modify or interfere with any existing `khodiyarroundfieldapp` operational collections.
 */
object PatrolScheduleStore {
    private const val TAG = "PatrolScheduleStore"
    private const val PREFS_NAME = "khodiyar_patrol_schedule_prefs"
    private const val KEY_STATE_JSON = "patrol_schedule_state_v1"
    private const val FIRESTORE_COLLECTION = "patrol_schedules"

    fun load(context: Context, fallbackRound: String = DEFAULT_PATROL_ROUND): PatrolScheduleState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_STATE_JSON, null)
        val resolvedRound = resolveRoundFromProfile(fallbackRound)
        if (raw.isNullOrBlank()) {
            val defaultEntries = PatrolDateFormatterGu.buildDefaultEntriesForRound(resolvedRound)
            val defaultMonthYear = defaultEntries.firstOrNull()?.let {
                PatrolDateFormatterGu.monthYearFromIso(it.dateIso)
            }.orEmpty().ifBlank { PatrolDateFormatterGu.currentMonthYear() }
            return PatrolScheduleState(
                monthYear = defaultMonthYear,
                monthLabel = PatrolDateFormatterGu.formatMonthLabelFromMonthYear(defaultMonthYear),
                selectedRound = resolvedRound,
                entries = defaultEntries,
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
                        source = e.optString("source").ifBlank { "MANUAL" },
                        teamCode = e.optString("teamCode"),
                        beats = readStringList(e.optJSONArray("beats")),
                        staffNames = readStringList(e.optJSONArray("staffNames")),
                        timeWindow = e.optString("timeWindow"),
                        startEndLocation = e.optString("startEndLocation"),
                        specialNotes = e.optString("specialNotes"),
                        manuallyEdited = e.optBoolean("manuallyEdited", false)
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
            val savedFileName = obj.optString("uploadedFileName")
            val uploadedFiles = readStringList(obj.optJSONArray("uploadedFiles")).ifEmpty {
                if (savedFileName.isNotBlank()) listOf(savedFileName) else emptyList()
            }
            val savedMonthYear = obj.optString("monthYear").ifBlank {
                entries.firstOrNull()?.let { PatrolDateFormatterGu.monthYearFromIso(it.dateIso) }.orEmpty()
            }
            val resolvedMonthLabel = obj.optString("monthLabel").ifBlank {
                if (savedMonthYear.isNotBlank()) {
                    PatrolDateFormatterGu.formatMonthLabelFromMonthYear(savedMonthYear)
                } else {
                    PatrolDateFormatterGu.formatMonthLabelFromMonthYear(PatrolDateFormatterGu.currentMonthYear())
                }
            }
            PatrolScheduleState(
                monthYear = savedMonthYear,
                monthLabel = resolvedMonthLabel,
                uploadedFileName = savedFileName,
                uploadedFileSizeLabel = obj.optString("uploadedFileSizeLabel"),
                uploadedFiles = uploadedFiles,
                uploadSuccess = obj.optBoolean("uploadSuccess", false),
                selectedRound = obj.optString("selectedRound").ifBlank { resolvedRound },
                entries = entries.sortedBy { it.dateIso },
                settings = settings,
                hasSkippedManualEdits = false
            )
        }.getOrElse {
            val defaultEntries = PatrolDateFormatterGu.buildDefaultEntriesForRound(resolvedRound)
            val defaultMonthYear = defaultEntries.firstOrNull()?.let {
                PatrolDateFormatterGu.monthYearFromIso(it.dateIso)
            }.orEmpty().ifBlank { PatrolDateFormatterGu.currentMonthYear() }
            PatrolScheduleState(
                monthYear = defaultMonthYear,
                monthLabel = PatrolDateFormatterGu.formatMonthLabelFromMonthYear(defaultMonthYear),
                selectedRound = resolvedRound,
                entries = defaultEntries,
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
                    .put("teamCode", e.teamCode)
                    .put("beats", JSONArray(e.beats))
                    .put("staffNames", JSONArray(e.staffNames))
                    .put("timeWindow", e.timeWindow)
                    .put("startEndLocation", e.startEndLocation)
                    .put("specialNotes", e.specialNotes)
                    .put("manuallyEdited", e.manuallyEdited)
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
            .put("monthYear", state.monthYear)
            .put("monthLabel", state.monthLabel)
            .put("uploadedFileName", state.uploadedFileName)
            .put("uploadedFileSizeLabel", state.uploadedFileSizeLabel)
            .put("uploadedFiles", JSONArray(state.uploadedFiles))
            .put("uploadSuccess", state.uploadSuccess)
            .put("selectedRound", state.selectedRound)
            .put("entries", entriesArr)
            .put("settings", settingsObj)

        prefs.edit().putString(KEY_STATE_JSON, root.toString()).apply()
    }

    /**
     * Best-effort cloud sync to Firestore `patrol_schedules` when user is signed in.
     * Failures are logged only and never disrupt offline operation.
     */
    fun syncEntriesToFirestoreAsync(
        context: Context,
        entries: List<PatrolScheduleEntry>,
        uploadedFiles: List<String> = emptyList()
    ) {
        if (entries.isEmpty()) return
        runCatching {
            val user = FirebaseSafeAccess.authOrNull(context)?.currentUser ?: return
            val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return
            val col = db.collection(FIRESTORE_COLLECTION)
            entries.forEach { entry ->
                val docId = PatrolScheduleMergeEngine.firestoreDocId(entry)
                val payload = hashMapOf<String, Any>(
                    "entryId" to entry.id,
                    "dateIso" to entry.dateIso,
                    "monthYear" to PatrolDateFormatterGu.monthYearFromIso(entry.dateIso),
                    "displayDateGu" to entry.displayDateGu,
                    "dayOfWeekGu" to entry.dayOfWeekGu,
                    "patrolTypeLabel" to entry.patrolTypeLabel,
                    "isNight" to entry.isNight,
                    "roundName" to entry.roundName,
                    "source" to entry.source,
                    "teamCode" to entry.teamCode,
                    "beats" to entry.beats,
                    "staffNames" to entry.staffNames,
                    "timeWindow" to entry.timeWindow,
                    "startEndLocation" to entry.startEndLocation,
                    "specialNotes" to entry.specialNotes,
                    "manuallyEdited" to entry.manuallyEdited,
                    "uploadedFiles" to uploadedFiles,
                    "createdBy" to user.uid,
                    "ownerUid" to user.uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                col.document(docId).set(payload, SetOptions.merge())
                    .addOnFailureListener { err ->
                        Log.w(TAG, "Skipped patrol_schedules sync for $docId: ${err.message}")
                    }
            }
        }.onFailure { err ->
            Log.w(TAG, "Firestore sync unavailable: ${err.message}")
        }
    }

    /**
     * Best-effort cloud delete for a single removed entry.
     */
    fun deleteEntryFromFirestoreAsync(context: Context, entry: PatrolScheduleEntry) {
        runCatching {
            FirebaseSafeAccess.authOrNull(context)?.currentUser ?: return
            val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return
            val docId = PatrolScheduleMergeEngine.firestoreDocId(entry)
            db.collection(FIRESTORE_COLLECTION).document(docId).delete()
                .addOnFailureListener { err ->
                    Log.w(TAG, "Skipped patrol_schedules delete for $docId: ${err.message}")
                }
        }.onFailure { err ->
            Log.w(TAG, "Firestore delete unavailable: ${err.message}")
        }
    }

    private fun readStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.isNotBlank()) list.add(s)
        }
        return list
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
