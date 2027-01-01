package com.example.data.eaglecall

import android.content.Context
import android.util.Log
import com.example.data.local.AttendanceEntity
import com.example.data.model.UserRole
import com.example.data.patrol.PatrolScheduleEntry
import com.example.data.patrol.PatrolScheduleStore
import com.example.data.remote.FirebaseSafeAccess
import com.example.ui.staff.KarmyogiLiveStaffRecord
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Per-user settings for the daily 5:25 PM Eagle Call Reminder (5 mins before 5:30 PM Eagle Call).
 * Mirrored offline in SharedPreferences and synced to Firestore at `users/{uid}/preferences/eagleCall`.
 */
data class EagleCallSettings(
    val enabled: Boolean = false,
    val reminderTime: String = "17:25", // HH:mm (24h)
    val ringEnabled: Boolean = true,
    val snoozeMinutes: Int = 5,
    val updatedAtMillis: Long = 0L
) {
    val hour24: Int
        get() = reminderTime.split(":").getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 17

    val minute: Int
        get() = reminderTime.split(":").getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 25

    fun formattedTime12(): String {
        val h = hour24
        val m = minute
        val amPm = if (h >= 12) "PM" else "AM"
        val h12 = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return String.format(Locale.US, "%02d:%02d %s", h12, m, amPm)
    }
}

/**
 * Unified row for the 5:30 PM Live Staff Timing Summary.
 * Strictly populated from existing Attendance (`karmyogi_punch_status` + `AttendanceEntity`) records.
 */
data class EagleCallStaffTimingRow(
    val key: String,
    val staffName: String,
    val beatOrRound: String,
    val statusCode: String, // "IN", "OUT", "P", "LEAVE", "WO", "A", "OD", "HD"
    val statusLabelGu: String,
    val firstInTime: String = "",
    val lastOutOrPunchTime: String = "",
    val activeDurationLabel: String = "",
    val note: String = "",
    val source: String = "LIVE" // "LIVE" or "REGISTER"
)

/**
 * Tonight's scheduled patrol duty summary strictly read from `patrol_schedules` / offline store.
 */
data class EagleCallTonightDuty(
    val id: String,
    val roundName: String,
    val teamCode: String,
    val patrolTypeLabel: String,
    val isNight: Boolean,
    val beats: List<String>,
    val staffNames: List<String>,
    val timeWindow: String,
    val startEndLocation: String,
    val specialNotes: String
)

object EagleCallStore {
    private const val TAG = "EagleCallStore"
    private const val PREFS_NAME = "khodiyar_eagle_call_prefs"
    private const val KEY_ACTIVE_USER = "active_eagle_call_user_key"
    private const val KEY_CACHED_SUMMARY_JSON = "cached_summary_rows_v1"
    private const val KEY_CACHED_SUMMARY_DATE = "cached_summary_date_v1"

    fun sanitizeUserKey(uid: String, fallbackName: String = ""): String {
        val raw = uid.trim().ifBlank { fallbackName.trim().ifBlank { "default" } }
        return raw.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_]"), "_").take(48).ifBlank { "default" }
    }

    fun defaultEnabledForRole(role: UserRole): Boolean {
        return role == UserRole.OFFICER ||
            role == UserRole.FORESTER ||
            role == UserRole.BEAT_1_GUARD ||
            role == UserRole.BEAT_2_GUARD ||
            role == UserRole.BEAT_3_GUARD
    }

    fun loadLocal(context: Context, userKey: String, role: UserRole): EagleCallSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString("settings_$userKey", null)
        if (raw.isNullOrBlank()) {
            return EagleCallSettings(
                enabled = defaultEnabledForRole(role),
                reminderTime = "17:25",
                ringEnabled = true,
                snoozeMinutes = 5,
                updatedAtMillis = 0L
            )
        }
        return runCatching {
            val obj = JSONObject(raw)
            EagleCallSettings(
                enabled = obj.optBoolean("enabled", defaultEnabledForRole(role)),
                reminderTime = sanitizeTime(obj.optString("reminderTime", "17:25")),
                ringEnabled = obj.optBoolean("ringEnabled", true),
                snoozeMinutes = obj.optInt("snoozeMinutes", 5).coerceIn(1, 60),
                updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
            )
        }.getOrElse {
            EagleCallSettings(enabled = defaultEnabledForRole(role))
        }
    }

    fun loadActiveLocal(context: Context): EagleCallSettings? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val activeKey = prefs.getString(KEY_ACTIVE_USER, null).orEmpty()
        if (activeKey.isBlank()) return null
        val raw = prefs.getString("settings_$activeKey", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            EagleCallSettings(
                enabled = obj.optBoolean("enabled", false),
                reminderTime = sanitizeTime(obj.optString("reminderTime", "17:25")),
                ringEnabled = obj.optBoolean("ringEnabled", true),
                snoozeMinutes = obj.optInt("snoozeMinutes", 5).coerceIn(1, 60),
                updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
            )
        }.getOrNull()
    }

    fun cacheActiveLocalOnly(
        context: Context,
        userKey: String,
        settings: EagleCallSettings
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = JSONObject()
            .put("enabled", settings.enabled)
            .put("reminderTime", sanitizeTime(settings.reminderTime))
            .put("ringEnabled", settings.ringEnabled)
            .put("snoozeMinutes", settings.snoozeMinutes.coerceIn(1, 60))
            .put("updatedAtMillis", settings.updatedAtMillis)
            .toString()
        prefs.edit()
            .putString(KEY_ACTIVE_USER, userKey)
            .putString("settings_$userKey", json)
            .apply()
    }

    fun saveLocalAndSync(
        context: Context,
        ownerUid: String,
        userKey: String,
        settings: EagleCallSettings
    ) {
        val clean = settings.copy(
            reminderTime = sanitizeTime(settings.reminderTime),
            snoozeMinutes = settings.snoozeMinutes.coerceIn(1, 60),
            updatedAtMillis = System.currentTimeMillis()
        )
        cacheActiveLocalOnly(context, userKey, clean)
        syncToFirestoreAsync(context, ownerUid, clean)
    }

    private fun syncToFirestoreAsync(
        context: Context,
        ownerUid: String,
        settings: EagleCallSettings
    ) {
        if (ownerUid.isBlank() || ownerUid.startsWith("local_")) return
        runCatching {
            val authUid = FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid ?: return
            if (authUid != ownerUid) return
            val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return
            val payload = hashMapOf<String, Any>(
                "enabled" to settings.enabled,
                "reminderTime" to settings.reminderTime,
                "ringEnabled" to settings.ringEnabled,
                "snoozeMinutes" to settings.snoozeMinutes,
                "ownerUid" to authUid,
                "createdBy" to authUid,
                "updatedAtMillis" to settings.updatedAtMillis,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users")
                .document(authUid)
                .collection("preferences")
                .document("eagleCall")
                .set(payload, SetOptions.merge())
                .addOnFailureListener { err ->
                    Log.w(TAG, "EagleCall Firestore sync skipped: ${err.message}")
                }
        }.onFailure { err ->
            Log.w(TAG, "EagleCall Firestore unavailable: ${err.message}")
        }
    }

    fun fetchFromFirestoreIfNewer(
        context: Context,
        ownerUid: String,
        userKey: String,
        localCurrent: EagleCallSettings,
        onUpdated: (EagleCallSettings) -> Unit
    ) {
        if (ownerUid.isBlank() || ownerUid.startsWith("local_")) return
        runCatching {
            val authUid = FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid ?: return
            if (authUid != ownerUid) return
            val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return
            db.collection("users")
                .document(authUid)
                .collection("preferences")
                .document("eagleCall")
                .get()
                .addOnSuccessListener { doc ->
                    if (!doc.exists()) return@addOnSuccessListener
                    val remoteMillis = doc.getLong("updatedAtMillis") ?: 0L
                    if (remoteMillis >= localCurrent.updatedAtMillis) {
                        val remote = EagleCallSettings(
                            enabled = doc.getBoolean("enabled") ?: localCurrent.enabled,
                            reminderTime = sanitizeTime(doc.getString("reminderTime") ?: localCurrent.reminderTime),
                            ringEnabled = doc.getBoolean("ringEnabled") ?: localCurrent.ringEnabled,
                            snoozeMinutes = (doc.getLong("snoozeMinutes") ?: localCurrent.snoozeMinutes.toLong())
                                .toInt()
                                .coerceIn(1, 60),
                            updatedAtMillis = remoteMillis
                        )
                        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        val json = JSONObject()
                            .put("enabled", remote.enabled)
                            .put("reminderTime", remote.reminderTime)
                            .put("ringEnabled", remote.ringEnabled)
                            .put("snoozeMinutes", remote.snoozeMinutes)
                            .put("updatedAtMillis", remote.updatedAtMillis)
                            .toString()
                        prefs.edit()
                            .putString(KEY_ACTIVE_USER, userKey)
                            .putString("settings_$userKey", json)
                            .apply()
                        onUpdated(remote)
                    }
                }
                .addOnFailureListener { err ->
                    Log.w(TAG, "EagleCall Firestore fetch skipped: ${err.message}")
                }
        }
    }

    /**
     * Caches today's merged live staff timing summary offline so officers can still view it in zero-network beats.
     */
    fun cacheSummaryRows(context: Context, dateIso: String, rows: List<EagleCallStaffTimingRow>) {
        if (rows.isEmpty()) return
        runCatching {
            val arr = JSONArray()
            rows.forEach { r ->
                arr.put(
                    JSONObject()
                        .put("key", r.key)
                        .put("staffName", r.staffName)
                        .put("beatOrRound", r.beatOrRound)
                        .put("statusCode", r.statusCode)
                        .put("statusLabelGu", r.statusLabelGu)
                        .put("firstInTime", r.firstInTime)
                        .put("lastOutOrPunchTime", r.lastOutOrPunchTime)
                        .put("activeDurationLabel", r.activeDurationLabel)
                        .put("note", r.note)
                        .put("source", r.source)
                )
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CACHED_SUMMARY_DATE, dateIso)
                .putString(KEY_CACHED_SUMMARY_JSON, arr.toString())
                .apply()
        }
    }

    fun loadCachedSummaryRows(context: Context, dateIso: String): List<EagleCallStaffTimingRow> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_CACHED_SUMMARY_DATE, null) != dateIso) return emptyList()
        val raw = prefs.getString(KEY_CACHED_SUMMARY_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<EagleCallStaffTimingRow>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(
                    EagleCallStaffTimingRow(
                        key = o.optString("key"),
                        staffName = o.optString("staffName"),
                        beatOrRound = o.optString("beatOrRound"),
                        statusCode = o.optString("statusCode"),
                        statusLabelGu = o.optString("statusLabelGu"),
                        firstInTime = o.optString("firstInTime"),
                        lastOutOrPunchTime = o.optString("lastOutOrPunchTime"),
                        activeDurationLabel = o.optString("activeDurationLabel"),
                        note = o.optString("note"),
                        source = o.optString("source", "LIVE")
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    /**
     * Merges live Karmyogi punch records with existing AttendanceEntity register rows for `todayIso`.
     * Strictly uses existing attendance data — zero fabricated/mock records.
     */
    fun buildStaffTimingRows(
        todayIso: String,
        liveRecords: List<KarmyogiLiveStaffRecord>,
        attendanceEntities: List<AttendanceEntity>
    ): List<EagleCallStaffTimingRow> {
        val rows = LinkedHashMap<String, EagleCallStaffTimingRow>()
        val seenNames = mutableSetOf<String>()

        liveRecords.forEach { rec ->
            val sortedPunches = rec.punches.sortedBy { it.timestampMillis }
            val firstIn = sortedPunches.firstOrNull { it.type == "IN" }?.effectiveSelectedTime.orEmpty()
            val lastOut = sortedPunches.lastOrNull { it.type == "OUT" }?.effectiveSelectedTime.orEmpty()
            val lastAny = rec.lastSelectedTime.ifBlank { rec.lastPunchTime }
            val labelGu = when (rec.currentStatus.uppercase(Locale.ROOT)) {
                "IN" -> "ફરજ પર (IN)"
                "OUT" -> if (sortedPunches.isNotEmpty()) "પૂર્ણ (OUT)" else "નોંધાયેલ નથી"
                "LEAVE" -> rec.leaveLabel.ifBlank { "રજા પર" }
                "WO" -> "સાપ્તાહિક રજા (WO)"
                else -> rec.currentStatus
            }
            val duration = if (rec.totalActiveMinutes > 0) {
                val hrs = rec.totalActiveMinutes / 60
                val mins = rec.totalActiveMinutes % 60
                if (hrs > 0) "$hrs કલાક $mins મિ." else "$mins મિ."
            } else ""
            val nameKey = rec.displayName.trim().lowercase(Locale.ROOT)
            seenNames.add(nameKey)
            rows["live_${rec.docId}"] = EagleCallStaffTimingRow(
                key = "live_${rec.docId}",
                staffName = rec.displayName.ifBlank { "સ્ટાફ સભ્ય" },
                beatOrRound = listOf(rec.beatName, rec.roundName).filter { it.isNotBlank() }.joinToString(" • "),
                statusCode = rec.currentStatus.uppercase(Locale.ROOT),
                statusLabelGu = labelGu,
                firstInTime = firstIn,
                lastOutOrPunchTime = lastOut.ifBlank { lastAny },
                activeDurationLabel = duration,
                note = rec.lastGpsSummary.takeIf { it.isNotBlank() && !it.contains("ચકાસણી") }.orEmpty(),
                source = "LIVE"
            )
        }

        attendanceEntities
            .filter { it.date == todayIso }
            .sortedByDescending { it.updatedAtMillis }
            .forEach { rec ->
                val nameKey = rec.employeeName.trim().lowercase(Locale.ROOT)
                if (nameKey.isNotBlank() && seenNames.contains(nameKey)) return@forEach
                seenNames.add(nameKey)
                val code = rec.status.uppercase(Locale.ROOT)
                val labelGu = when (code) {
                    "P" -> "હાજર (P)"
                    "OD" -> "ઓન ડ્યુટી (OD)"
                    "HD" -> "અડધી રજા (HD)"
                    "L" -> "રજા પર (L)"
                    "WO" -> "સાપ્તાહિક રજા (WO)"
                    "A" -> "ગેરહાજર (A)"
                    else -> code
                }
                rows["reg_${rec.id}"] = EagleCallStaffTimingRow(
                    key = "reg_${rec.id}",
                    staffName = rec.employeeName.ifBlank { "કર્મચારી" },
                    beatOrRound = rec.beat,
                    statusCode = code,
                    statusLabelGu = labelGu,
                    firstInTime = "",
                    lastOutOrPunchTime = "",
                    activeDurationLabel = "",
                    note = listOf(rec.dutyAllocation, rec.notes).filter { it.isNotBlank() }.joinToString(" • "),
                    source = "REGISTER"
                )
            }

        return rows.values.toList()
    }

    /**
     * Reads tonight's duty strictly from offline `PatrolScheduleStore` first,
     * then enriches from Firestore `patrol_schedules` when signed in & online.
     */
    fun loadTonightDuties(
        context: Context,
        todayIso: String,
        onResult: (List<EagleCallTonightDuty>) -> Unit
    ) {
        val localEntries = PatrolScheduleStore.load(context).entries
            .filter { it.dateIso == todayIso }
            .map { it.toTonightDuty() }
        onResult(localEntries)

        runCatching {
            val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return
            FirebaseSafeAccess.authOrNull(context)?.currentUser ?: return
            db.collection("patrol_schedules")
                .whereEqualTo("dateIso", todayIso)
                .get()
                .addOnSuccessListener { snap ->
                    val remoteList = snap.documents.mapNotNull { doc ->
                        val round = doc.getString("roundName").orEmpty().ifBlank { "ખોડિયાર રાઉન્ડ" }
                        val team = doc.getString("teamCode").orEmpty()
                        val typeLabel = doc.getString("patrolTypeLabel").orEmpty().ifBlank { "પેટ્રોલિંગ" }
                        val isNight = doc.getBoolean("isNight") ?: typeLabel.contains("Night", ignoreCase = true)
                        @Suppress("UNCHECKED_CAST")
                        val beats = (doc.get("beats") as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }.orEmpty()
                        @Suppress("UNCHECKED_CAST")
                        val staff = (doc.get("staffNames") as? List<*>)?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }.orEmpty()
                        EagleCallTonightDuty(
                            id = doc.id,
                            roundName = round,
                            teamCode = team,
                            patrolTypeLabel = typeLabel,
                            isNight = isNight,
                            beats = beats,
                            staffNames = staff,
                            timeWindow = doc.getString("timeWindow").orEmpty(),
                            startEndLocation = doc.getString("startEndLocation").orEmpty(),
                            specialNotes = doc.getString("specialNotes").orEmpty()
                        )
                    }
                    if (remoteList.isNotEmpty()) {
                        onResult(remoteList)
                    }
                }
                .addOnFailureListener { err ->
                    Log.w(TAG, "patrol_schedules fetch skipped: ${err.message}")
                }
        }
    }

    private fun PatrolScheduleEntry.toTonightDuty(): EagleCallTonightDuty = EagleCallTonightDuty(
        id = id,
        roundName = roundName,
        teamCode = teamCode,
        patrolTypeLabel = patrolTypeLabel,
        isNight = isNight,
        beats = beats,
        staffNames = staffNames,
        timeWindow = timeWindow,
        startEndLocation = startEndLocation,
        specialNotes = specialNotes
    )

    fun formatShareableSummary(
        dateIso: String,
        rows: List<EagleCallStaffTimingRow>,
        duties: List<EagleCallTonightDuty>
    ): String = buildString {
        appendLine("📢 ઇગલ કોલ લાઈવ સ્ટાફ ટાઈમિંગ રિપોર્ટ (5:30 PM)")
        appendLine("ખોડિયાર રાઉન્ડ • ગુજરાત વન વિભાગ")
        appendLine("તારીખ: $dateIso")
        appendLine("━━━━━━━━━━━━━━━━━━")
        if (rows.isEmpty()) {
            appendLine("• આજની કોઈ હાજરી નોંધ હજી મળી નથી.")
        } else {
            val activeIn = rows.count { it.statusCode == "IN" || it.statusCode == "P" || it.statusCode == "OD" }
            val outCount = rows.count { it.statusCode == "OUT" }
            val leaveCount = rows.count { it.statusCode == "LEAVE" || it.statusCode == "L" || it.statusCode == "WO" || it.statusCode == "HD" }
            appendLine("કુલ સ્ટાફ: ${rows.size} | ફરજ/હાજર: $activeIn | પૂર્ણ: $outCount | રજા/WO: $leaveCount")
            appendLine()
            rows.forEachIndexed { idx, r ->
                val timing = buildList {
                    if (r.firstInTime.isNotBlank()) add("IN: ${r.firstInTime}")
                    if (r.lastOutOrPunchTime.isNotBlank() && r.lastOutOrPunchTime != r.firstInTime) add("OUT: ${r.lastOutOrPunchTime}")
                    if (r.activeDurationLabel.isNotBlank()) add("(${r.activeDurationLabel})")
                }.joinToString(" | ")
                appendLine("${idx + 1}. ${r.staffName} — ${r.statusLabelGu}")
                if (r.beatOrRound.isNotBlank()) appendLine("   વિસ્તાર: ${r.beatOrRound}")
                if (timing.isNotBlank()) appendLine("   સમય: $timing")
                if (r.note.isNotBlank()) appendLine("   નોંધ: ${r.note}")
            }
        }
        appendLine()
        appendLine("🌙 આજની રાત્રિની પેટ્રોલિંગ ફરજ:")
        if (duties.isEmpty()) {
            appendLine("• આજે રાત્રિ પેટ્રોલિંગ શેડ્યૂલ નોંધાયેલ નથી.")
        } else {
            duties.forEach { d ->
                val header = buildList {
                    if (d.teamCode.isNotBlank()) add("ટીમ ${d.teamCode}")
                    add(d.patrolTypeLabel)
                }.joinToString(" • ")
                appendLine("• ${d.roundName}: $header")
                if (d.beats.isNotEmpty()) appendLine("  બીટ: ${d.beats.joinToString(", ")}")
                if (d.staffNames.isNotEmpty()) appendLine("  સ્ટાફ: ${d.staffNames.joinToString(", ")}")
                if (d.timeWindow.isNotBlank() || d.startEndLocation.isNotBlank()) {
                    appendLine("  સમય/સ્થળ: ${listOf(d.timeWindow, d.startEndLocation).filter { it.isNotBlank() }.joinToString(" • ")}")
                }
                if (d.specialNotes.isNotBlank()) appendLine("  નોંધ: ${d.specialNotes}")
            }
        }
    }.trim()

    private fun sanitizeTime(raw: String): String {
        val m = Regex("""^([01]?\d|2[0-3]):([0-5]\d)$""").find(raw.trim())
        return if (m != null) {
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].toInt()
            String.format(Locale.US, "%02d:%02d", h, min)
        } else {
            "17:25"
        }
    }
}
