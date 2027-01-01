package com.example.data.task

import android.content.Context
import android.util.Log
import com.example.data.remote.FirebaseSafeAccess
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

/**
 * Companion metadata for ForestTaskEntity so we keep the existing Room schema intact
 * while supporting Indian Govt DD/MM/YYYY start/end dates, assignedBy, photo thumbnail, and RBAC creator UID.
 */
data class TaskExtraMeta(
    val taskId: String,
    val startDateDmy: String = "",
    val endDateDmy: String = "",
    val assignedBy: String = "",
    val photoUri: String = "",
    val createdByUid: String = ""
)

object IndianDateUtil {
    private val isoRegex = Regex("""^(\d{4})-(\d{2})-(\d{2})$""")
    private val dmyRegex = Regex("""^(\d{2})/(\d{2})/(\d{4})$""")

    fun todayDmy(): String {
        val cal = Calendar.getInstance()
        return String.format(
            Locale.US,
            "%02d/%02d/%04d",
            cal.get(Calendar.DAY_OF_MONTH),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.YEAR)
        )
    }

    fun formatIsoToDmy(iso: String): String {
        val t = iso.trim()
        val m = isoRegex.matchEntire(t) ?: return if (dmyRegex.matches(t)) t else ""
        return "${m.groupValues[3]}/${m.groupValues[2]}/${m.groupValues[1]}"
    }

    fun formatDmyToIso(dmy: String): String {
        val t = dmy.trim()
        val m = dmyRegex.matchEntire(t) ?: return if (isoRegex.matches(t)) t else ""
        return "${m.groupValues[3]}-${m.groupValues[2]}-${m.groupValues[1]}"
    }

    fun formatIsoToShortChip(iso: String): String {
        val t = iso.trim()
        val m = isoRegex.matchEntire(t) ?: return t
        return "${m.groupValues[3]}/${m.groupValues[2]}"
    }

    fun isValidDmy(dmy: String): Boolean {
        val m = dmyRegex.matchEntire(dmy.trim()) ?: return false
        val day = m.groupValues[1].toIntOrNull() ?: return false
        val month = m.groupValues[2].toIntOrNull() ?: return false
        val year = m.groupValues[3].toIntOrNull() ?: return false
        if (month !in 1..12 || year !in 2020..2040) return false
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return day in 1..cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    /** Formats typed digits neatly into DD/MM/YYYY while typing manually. */
    fun maskDmyInput(raw: String): String {
        val digits = raw.filter { it.isDigit() }.take(8)
        return buildString {
            digits.forEachIndexed { idx, ch ->
                if (idx == 2 || idx == 4) append('/')
                append(ch)
            }
        }
    }

    fun parseDmyToCalendar(dmy: String): Calendar {
        val cal = Calendar.getInstance()
        val m = dmyRegex.matchEntire(dmy.trim())
        if (m != null) {
            val d = m.groupValues[1].toIntOrNull() ?: return cal
            val mo = (m.groupValues[2].toIntOrNull() ?: return cal) - 1
            val y = m.groupValues[3].toIntOrNull() ?: return cal
            cal.set(y, mo.coerceIn(0, 11), d.coerceIn(1, 31))
        }
        return cal
    }
}

object TaskMetaStore {
    private const val PREFS_NAME = "khodiyar_task_extra_meta_prefs"
    private const val KEY_ALL_META = "task_meta_map_v1"

    fun loadAll(context: Context): Map<String, TaskExtraMeta> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ALL_META, null) ?: return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = mutableMapOf<String, TaskExtraMeta>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val o = root.optJSONObject(id) ?: continue
                result[id] = TaskExtraMeta(
                    taskId = id,
                    startDateDmy = o.optString("startDateDmy"),
                    endDateDmy = o.optString("endDateDmy"),
                    assignedBy = o.optString("assignedBy"),
                    photoUri = o.optString("photoUri"),
                    createdByUid = o.optString("createdByUid")
                )
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun save(context: Context, meta: TaskExtraMeta) {
        if (meta.taskId.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = runCatching {
            JSONObject(prefs.getString(KEY_ALL_META, "{}").orEmpty())
        }.getOrDefault(JSONObject())

        root.put(
            meta.taskId,
            JSONObject()
                .put("startDateDmy", meta.startDateDmy)
                .put("endDateDmy", meta.endDateDmy)
                .put("assignedBy", meta.assignedBy)
                .put("photoUri", meta.photoUri)
                .put("createdByUid", meta.createdByUid)
        )
        prefs.edit().putString(KEY_ALL_META, root.toString()).apply()
    }

    fun remove(context: Context, taskId: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = runCatching {
            JSONObject(prefs.getString(KEY_ALL_META, "{}").orEmpty())
        }.getOrDefault(JSONObject())
        root.remove(taskId)
        prefs.edit().putString(KEY_ALL_META, root.toString()).apply()
    }
}

/**
 * Monthly Night Duty roster entry parsed from PDF or handwritten photo via Gemini Vision / PDF parser.
 * Persisted offline and synced to Firestore `night_duty_schedules`.
 */
data class NightDutyScheduleEntry(
    val id: String = UUID.randomUUID().toString(),
    val staffName: String,
    val designation: String = "",
    val monthYear: String = "", // YYYY-MM
    val dutyDatesIso: List<String> = emptyList(), // sorted YYYY-MM-DD
    val dutyTiming: String = "રાત્રે 11:00 થી 04:00",
    val roundName: String = "ખોડિયાર રાઉન્ડ",
    val notes: String = "",
    val source: String = "MANUAL", // "GEMINI_PHOTO", "GEMINI_PDF", "MANUAL"
    val updatedAtMillis: Long = System.currentTimeMillis()
)

object NightDutyScheduleStore {
    private const val TAG = "NightDutyStore"
    private const val PREFS_NAME = "khodiyar_night_duty_prefs"
    private const val KEY_ENTRIES = "night_duty_entries_v1"
    private const val KEY_ACTIVE_STAFF_NAME = "night_duty_active_staff_name"
    private const val COLLECTION = "night_duty_schedules"

    fun loadAll(context: Context): List<NightDutyScheduleEntry> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ENTRIES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<NightDutyScheduleEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val datesArr = o.optJSONArray("dutyDatesIso") ?: JSONArray()
                val dates = mutableListOf<String>()
                for (j in 0 until datesArr.length()) {
                    val d = datesArr.optString(j).trim()
                    if (d.isNotBlank()) dates.add(d)
                }
                list.add(
                    NightDutyScheduleEntry(
                        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                        staffName = o.optString("staffName").trim(),
                        designation = o.optString("designation").trim(),
                        monthYear = o.optString("monthYear").trim(),
                        dutyDatesIso = dates.distinct().sorted(),
                        dutyTiming = o.optString("dutyTiming").ifBlank { "રાત્રે 11:00 થી 04:00" },
                        roundName = o.optString("roundName").ifBlank { "ખોડિયાર રાઉન્ડ" },
                        notes = o.optString("notes").trim(),
                        source = o.optString("source").ifBlank { "MANUAL" },
                        updatedAtMillis = o.optLong("updatedAtMillis", 0L)
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    fun saveAllLocal(context: Context, entries: List<NightDutyScheduleEntry>, activeStaffName: String = "") {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("staffName", e.staffName)
                    .put("designation", e.designation)
                    .put("monthYear", e.monthYear)
                    .put("dutyDatesIso", JSONArray(e.dutyDatesIso.distinct().sorted()))
                    .put("dutyTiming", e.dutyTiming)
                    .put("roundName", e.roundName)
                    .put("notes", e.notes)
                    .put("source", e.source)
                    .put("updatedAtMillis", e.updatedAtMillis)
            )
        }
        val edit = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_ENTRIES, arr.toString())
        if (activeStaffName.isNotBlank()) {
            edit.putString(KEY_ACTIVE_STAFF_NAME, activeStaffName.trim())
        }
        edit.apply()
    }

    fun loadActiveStaffName(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_STAFF_NAME, null).orEmpty()

    fun syncEntryToFirestoreAsync(context: Context, entry: NightDutyScheduleEntry) {
        runCatching {
            val user = FirebaseSafeAccess.authOrNull(context)?.currentUser ?: return
            val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return
            val docId = safeDocId(entry)
            val payload = hashMapOf<String, Any>(
                "entryId" to entry.id,
                "staffName" to entry.staffName,
                "designation" to entry.designation,
                "monthYear" to entry.monthYear,
                "dutyDatesIso" to entry.dutyDatesIso.distinct().sorted(),
                "dutyTiming" to entry.dutyTiming,
                "roundName" to entry.roundName,
                "notes" to entry.notes,
                "source" to entry.source,
                "ownerUid" to user.uid,
                "createdBy" to user.uid,
                "updatedAtMillis" to entry.updatedAtMillis,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection(COLLECTION).document(docId)
                .set(payload, SetOptions.merge())
                .addOnFailureListener { err ->
                    Log.w(TAG, "night_duty_schedules sync skipped: ${err.message}")
                }
        }
    }

    fun deleteEntryFromFirestoreAsync(context: Context, entry: NightDutyScheduleEntry) {
        runCatching {
            FirebaseSafeAccess.authOrNull(context)?.currentUser ?: return
            val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return
            db.collection(COLLECTION).document(safeDocId(entry)).delete()
                .addOnFailureListener { err ->
                    Log.w(TAG, "night_duty_schedules delete skipped: ${err.message}")
                }
        }
    }

    fun matchesLoggedInStaff(entry: NightDutyScheduleEntry, userDisplayName: String): Boolean {
        val target = normalizeName(userDisplayName)
        val entryName = normalizeName(entry.staffName)
        if (target.isBlank() || entryName.isBlank()) return true // fallback if profile name unset
        if (entryName.contains(target) || target.contains(entryName)) return true
        val targetTokens = target.split(" ").filter { it.length >= 3 }
        return targetTokens.any { token -> entryName.contains(token) }
    }

    private fun normalizeName(s: String): String =
        s.trim().lowercase(Locale.ROOT).replace(Regex("""[.\s]+"""), " ")

    private fun safeDocId(entry: NightDutyScheduleEntry): String {
        val slug = entry.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80)
        return slug.ifBlank { "nd_${entry.staffName.hashCode().and(0x7FFFFFFF)}_${entry.monthYear}" }
    }
}
