package com.example.ui.monthlyreports

import android.content.Context
import android.util.Log
import com.example.data.local.AttendanceEntity
import com.example.data.local.EmployeeEntity
import com.example.data.local.IncidentEntity
import com.example.data.local.PatrolSessionEntity
import com.example.data.local.WaterPointEntity
import com.example.data.local.WildlifeSightingEntity
import com.example.data.patrol.PatrolScheduleStore
import com.example.data.preferences.OfficerSession
import com.example.data.remote.FirebaseSafeAccess
import com.example.data.task.NightDutyScheduleStore
import com.example.ui.forreport.OfficialForStore
import com.example.ui.register.RegisterStore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/**
 * Offline-first storage & live month-end auto-fill engine for `માસિક રીપોર્ટ`.
 * Local JSON cache lives in SharedPreferences (`monthly_reports_cache_v1`).
 * Best-effort cloud sync writes to `monthly_reports/{YYYY-MM}/forms/{formId}` without
 * touching any existing collection (`khodiyarroundfieldapp`, `attendance`, `patrol_schedules`, etc.).
 */
object MonthlyReportStore {
    private const val TAG = "MonthlyReportStore"
    private const val PREFS_NAME = "monthly_reports_cache_v1"
    private const val FIRESTORE_ROOT = "monthly_reports"

    private fun docKey(monthKey: String, formId: String): String = "doc_${monthKey}_$formId"

    fun loadDocument(
        context: Context,
        monthKey: String,
        formId: String,
        session: OfficerSession? = null
    ): MonthlyReportDocument {
        val spec = MonthlyReportCatalog.formById(formId)
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(docKey(monthKey, formId), null)
        if (raw.isNullOrBlank()) {
            return MonthlyReportCatalog.createBlankDocument(
                spec = spec,
                monthKey = monthKey,
                defaultRound = "ખોડિયાર રાઉન્ડ",
                defaultBeat = session?.assignedBeat.orEmpty(),
                defaultOfficer = session?.displayName.orEmpty(),
                defaultDesignation = session?.role?.badgeTitle.orEmpty().ifBlank { "વનરક્ષક" }
            )
        }
        return runCatching { fromJson(JSONObject(raw), spec, monthKey) }
            .getOrElse {
                MonthlyReportCatalog.createBlankDocument(
                    spec = spec,
                    monthKey = monthKey,
                    defaultBeat = session?.assignedBeat.orEmpty(),
                    defaultOfficer = session?.displayName.orEmpty(),
                    defaultDesignation = session?.role?.badgeTitle.orEmpty().ifBlank { "વનરક્ષક" }
                )
            }
    }

    fun hasSavedDraft(context: Context, monthKey: String, formId: String): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .contains(docKey(monthKey, formId))

    fun listSavedFormIdsForMonth(context: Context, monthKey: String): Set<String> {
        val prefix = "doc_${monthKey}_"
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .all.keys
            .filter { it.startsWith(prefix) }
            .map { it.removePrefix(prefix) }
            .toSet()
    }

    fun saveDocument(context: Context, doc: MonthlyReportDocument) {
        val stamped = doc.copy(updatedAtMillis = System.currentTimeMillis())
        val json = toJson(stamped)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(docKey(stamped.monthKey, stamped.formId), json.toString())
            .apply()
        syncToFirestoreAsync(context, stamped, json.toString())
    }

    fun deleteDocument(context: Context, monthKey: String, formId: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(docKey(monthKey, formId))
            .apply()
        runCatching {
            FirebaseSafeAccess.authOrNull(context)?.currentUser ?: return
            val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return
            db.collection(FIRESTORE_ROOT)
                .document(monthKey)
                .collection("forms")
                .document(formId)
                .delete()
                .addOnFailureListener { e -> Log.w(TAG, "Skipped cloud delete: ${e.message}") }
        }
    }

    private fun syncToFirestoreAsync(context: Context, doc: MonthlyReportDocument, rawJson: String) {
        runCatching {
            val user = FirebaseSafeAccess.authOrNull(context)?.currentUser ?: return
            val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return
            val payload = hashMapOf<String, Any>(
                "monthKey" to doc.monthKey,
                "formId" to doc.formId,
                "payloadJson" to rawJson,
                "roundName" to doc.roundName,
                "updatedAtMillis" to doc.updatedAtMillis,
                "updatedBy" to user.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection(FIRESTORE_ROOT)
                .document(doc.monthKey)
                .collection("forms")
                .document(doc.formId)
                .set(payload, SetOptions.merge())
                .addOnFailureListener { err ->
                    Log.w(TAG, "Skipped monthly_reports sync for ${doc.formId}: ${err.message}")
                }
        }.onFailure { err ->
            Log.w(TAG, "Firestore sync unavailable: ${err.message}")
        }
    }

    private fun toJson(doc: MonthlyReportDocument): JSONObject {
        val fieldsObj = JSONObject()
        doc.fields.forEach { (k, v) -> fieldsObj.put(k, v) }
        val tablesArr = JSONArray()
        doc.tables.forEach { t ->
            val rowsArr = JSONArray()
            t.rows.forEach { row ->
                rowsArr.put(JSONArray().apply { row.forEach(::put) })
            }
            tablesArr.put(JSONObject().put("id", t.id).put("rows", rowsArr))
        }
        return JSONObject()
            .put("monthKey", doc.monthKey)
            .put("formId", doc.formId)
            .put("kramank", doc.kramank)
            .put("roundName", doc.roundName)
            .put("beatName", doc.beatName)
            .put("rangeName", doc.rangeName)
            .put("dateStr", doc.dateStr)
            .put("fromDate", doc.fromDate)
            .put("toDate", doc.toDate)
            .put("monthLabel", doc.monthLabel)
            .put("senderName", doc.senderName)
            .put("senderDesignation", doc.senderDesignation)
            .put("fields", fieldsObj)
            .put("tables", tablesArr)
            .put("updatedAtMillis", doc.updatedAtMillis)
    }

    private fun fromJson(obj: JSONObject, spec: MonthlyReportFormSpec, monthKey: String): MonthlyReportDocument {
        val fieldsObj = obj.optJSONObject("fields") ?: JSONObject()
        val fields = mutableMapOf<String, String>()
        fieldsObj.keys().forEach { key -> fields[key] = fieldsObj.optString(key) }

        val tablesArr = obj.optJSONArray("tables") ?: JSONArray()
        val tablesMap = mutableMapOf<String, List<List<String>>>()
        for (i in 0 until tablesArr.length()) {
            val tObj = tablesArr.optJSONObject(i) ?: continue
            val tId = tObj.optString("id")
            val rArr = tObj.optJSONArray("rows") ?: JSONArray()
            val rows = mutableListOf<List<String>>()
            for (r in 0 until rArr.length()) {
                val cArr = rArr.optJSONArray(r) ?: JSONArray()
                val cols = mutableListOf<String>()
                for (c in 0 until cArr.length()) cols.add(cArr.optString(c))
                rows.add(cols)
            }
            tablesMap[tId] = rows
        }

        val normalizedTables = spec.tables.map { tSpec ->
            val savedRows = tablesMap[tSpec.id]
            val finalRows = if (savedRows.isNullOrEmpty()) {
                if (tSpec.fixedRows.isNotEmpty()) tSpec.fixedRows
                else List(tSpec.defaultRowCount) { r ->
                    List(tSpec.columns.size) { c -> if (c == 0 && tSpec.id != "jhupda_table" && tSpec.id != "sign_table" && tSpec.id != "lion_obs_25") (r + 1).toString() else "" }
                }
            } else {
                savedRows.map { row ->
                    if (row.size >= tSpec.columns.size) row.take(tSpec.columns.size)
                    else row + List(tSpec.columns.size - row.size) { "" }
                }
            }
            MonthlyTableData(id = tSpec.id, rows = finalRows)
        }

        val (fromD, toD) = MonthlyReportCatalog.monthBoundsDmy(monthKey)
        return MonthlyReportDocument(
            monthKey = monthKey,
            formId = spec.id,
            kramank = obj.optString("kramank", spec.defaultKramankPrefix),
            roundName = obj.optString("roundName", "ખોડિયાર રાઉન્ડ"),
            beatName = obj.optString("beatName"),
            rangeName = obj.optString("rangeName", MonthlyReportCatalog.RANGE_TITLE),
            dateStr = obj.optString("dateStr"),
            fromDate = obj.optString("fromDate", fromD),
            toDate = obj.optString("toDate", toD),
            monthLabel = obj.optString("monthLabel", MonthlyReportCatalog.formatMonthLabelGu(monthKey)),
            senderName = obj.optString("senderName"),
            senderDesignation = obj.optString("senderDesignation", "વનરક્ષક"),
            fields = fields,
            tables = normalizedTables,
            updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }

    /**
     * Pulls live operational data for `monthKey` (`YYYY-MM`) from existing Room entities and
     * offline stores (`NightDutyScheduleStore`, `PatrolScheduleStore`, `OfficialForStore`, `RegisterStore`).
     */
    fun autoFillDocument(
        context: Context,
        currentDoc: MonthlyReportDocument,
        spec: MonthlyReportFormSpec,
        session: OfficerSession,
        employees: List<EmployeeEntity>,
        attendance: List<AttendanceEntity>,
        patrols: List<PatrolSessionEntity>,
        wildlife: List<WildlifeSightingEntity>,
        waterPoints: List<WaterPointEntity>,
        incidents: List<IncidentEntity>
    ): Pair<MonthlyReportDocument, Int> {
        val monthKey = currentDoc.monthKey
        val monthAtt = attendance.filter { it.date.startsWith(monthKey) }
        val monthPatrols = patrols.filter { it.date.startsWith(monthKey) }
        val monthWildlife = wildlife.filter { it.date.startsWith(monthKey) }
        val regSnap = runCatching { RegisterStore.loadSnapshot(context) }.getOrNull()
        val forRecords = runCatching { OfficialForStore.mergeWithIncidents(context, incidents, session) }
            .getOrDefault(emptyList())
            .filter { dateMatchesMonth(it.dateDmy, monthKey) }
        val nightEntries = runCatching { NightDutyScheduleStore.loadAll(context) }
            .getOrDefault(emptyList())
            .filter { it.monthYear.isBlank() || it.monthYear == monthKey }
        val patrolSchedule = runCatching { PatrolScheduleStore.load(context, currentDoc.roundName) }
            .getOrNull()
        val scheduleEntries = patrolSchedule?.entries.orEmpty().filter { it.dateIso.startsWith(monthKey) }

        val updatedFields = currentDoc.fields.toMutableMap().apply {
            if (get("officerName").isNullOrBlank()) put("officerName", session.displayName)
            if (get("designation").isNullOrBlank()) put("designation", session.role.badgeTitle)
            if (get("beatName").isNullOrBlank()) put("beatName", session.assignedBeat)
            put("monthName", MonthlyReportCatalog.formatMonthLabelGu(monthKey))
        }

        var filledCount = 0
        val newTables = currentDoc.tables.toMutableList()

        fun replaceTable(tableId: String, rows: List<List<String>>, minRows: Int = 0) {
            val idx = newTables.indexOfFirst { it.id == tableId }
            if (idx == -1) return
            val cols = spec.tables.firstOrNull { it.id == tableId }?.columns?.size ?: return
            val padded = rows.map { r ->
                if (r.size >= cols) r.take(cols) else r + List(cols - r.size) { "" }
            }.toMutableList()
            while (padded.size < minRows) {
                padded.add(List(cols) { c -> if (c == 0) (padded.size + 1).toString() else "" })
            }
            newTables[idx] = MonthlyTableData(id = tableId, rows = padded)
        }

        when (spec.id) {
            "staff_attendance", "rojamdar_attendance" -> {
                val isRojamdar = spec.id == "rojamdar_attendance"
                val filteredEmps = employees.filter { emp ->
                    val des = emp.effectiveDesignation().lowercase(Locale.ROOT)
                    val type = emp.staffType.uppercase(Locale.ROOT)
                    val isDaily = type.contains("DAILY") || type.contains("ROJAM") ||
                        type.contains("TEMP") || des.contains("રોજમદાર") ||
                        des.contains("ટ્રેકર") || des.contains("લેબર") || des.contains("મજૂર")
                    if (isRojamdar) isDaily else !isDaily
                }.ifEmpty { employees }

                val daysInMonth = daysInMonth(monthKey)
                val rows = filteredEmps.mapIndexed { i, emp ->
                    val byDay = mutableMapOf<Int, String>()
                    monthAtt.filter { it.employeeId == emp.id || it.employeeName.equals(emp.name, ignoreCase = true) }
                        .forEach { a ->
                            val d = a.date.substringAfterLast("-").toIntOrNull()
                            if (d != null && d in 1..31) byDay[d] = a.status.uppercase(Locale.ROOT)
                        }
                    var pCount = 0
                    var lCount = 0
                    var aCount = 0
                    val dayCells = (1..31).map { d ->
                        if (d > daysInMonth) "-"
                        else {
                            val st = byDay[d].orEmpty()
                            when (st) {
                                "P", "OD", "HD" -> { pCount++; st }
                                "L", "WO" -> { lCount++; st }
                                "A" -> { aCount++; "A" }
                                else -> ""
                            }
                        }
                    }
                    val total = pCount + lCount
                    listOf(
                        (i + 1).toString(),
                        emp.name,
                        emp.effectiveDesignation(),
                        emp.effectiveBeat()
                    ) + dayCells + listOf(
                        pCount.toString(),
                        lCount.toString(),
                        aCount.toString(),
                        total.toString(),
                        ""
                    )
                }
                if (rows.isNotEmpty()) {
                    replaceTable(spec.tables.first().id, rows, minRows = 8)
                    filledCount = rows.size
                }
            }

            "jungle_kheriyat" -> {
                if (forRecords.isNotEmpty()) {
                    val rows = forRecords.mapIndexed { i, rec ->
                        listOf(
                            (i + 1).toString(),
                            rec.displayGunaNo(),
                            "${rec.roundGunaNo.ifBlank { rec.roundName }} / ${rec.compSurveyNo.ifBlank { rec.locBeat }}",
                            "${rec.primaryOffenceLabel()} ${rec.muddamalArrangement}".trim()
                        )
                    }
                    replaceTable("offense_table", rows, minRows = 12)
                    updatedFields["offenseStatus"] = "છે"
                    filledCount = rows.size
                } else {
                    updatedFields["offenseStatus"] = "નથી"
                    filledCount = 1
                }
            }

            "peshkadmi_kheriyat" -> {
                updatedFields["officerName"] = session.displayName.ifBlank { updatedFields["officerName"].orEmpty() }
                updatedFields["beatName"] = session.assignedBeat.ifBlank { currentDoc.roundName }
                updatedFields["monthName"] = MonthlyReportCatalog.formatMonthLabelGu(monthKey)
                filledCount = 1
            }

            "patrak_1_wildlife" -> {
                val base = newTables.firstOrNull()?.rows?.map { it.toMutableList() } ?: return currentDoc to 0
                val natWater = waterPoints.count { it.name.contains("નદી") || it.name.contains("કુદરતી") || it.name.contains("નાળ") }
                val artWater = (waterPoints.size - natWater).coerceAtLeast(0)
                if (base.size >= 5) {
                    if (base[2].size > 10) base[2][10] = natWater.toString()
                    if (base[3].size > 10) base[3][10] = artWater.toString()
                    if (base[0].size > 8) base[0][8] = monthPatrols.size.toString()
                    newTables[0] = MonthlyTableData("p1_main", base)
                    filledCount = waterPoints.size + monthPatrols.size
                }
            }

            "patrak_2_lion_water" -> {
                val lions = monthWildlife.filter { it.species.contains("સિંહ") || it.species.contains("lion", ignoreCase = true) }
                val regLions = regSnap?.wildlifeObs.orEmpty().filter {
                    dateMatchesMonth(it.date, monthKey) && (it.species.contains("સિંહ") || it.species.contains("lion", ignoreCase = true))
                }
                val males = lions.sumOf { it.maleCount } + regLions.sumOf { it.totalMale }
                val females = lions.sumOf { it.femaleCount } + regLions.sumOf { it.totalFemale }
                val cubs = lions.sumOf { it.cubsCount }
                val totalLions = lions.sumOf { it.totalCount } + regLions.sumOf { it.totalCount }
                val obsCount = lions.size + regLions.size
                val base = newTables.firstOrNull()?.rows?.map { it.toMutableList() } ?: return currentDoc to 0
                if (base.size >= 7) {
                    base[0][2] = males.toString()
                    base[1][2] = females.toString()
                    base[3][2] = cubs.toString()
                    base[4][2] = totalLions.toString()
                    base[5][2] = obsCount.toString()
                    base[6][4] = waterPoints.size.toString()
                    base[0][8] = forRecords.size.toString()
                    newTables[0] = MonthlyTableData("p2_main", base)
                    filledCount = obsCount + waterPoints.size + forRecords.size
                }
            }

            "lion_observation_25col" -> {
                val rows = mutableListOf<List<String>>()
                regSnap?.wildlifeObs.orEmpty()
                    .filter { dateMatchesMonth(it.date, monthKey) && (it.species.contains("સિંહ") || it.species.contains("lion", ignoreCase = true)) }
                    .forEach { obs ->
                        val b0 = obs.ageMatrix.getOrNull(0)
                        val b1 = obs.ageMatrix.getOrNull(1)
                        val b2 = obs.ageMatrix.getOrNull(2)
                        val b3 = obs.ageMatrix.getOrNull(3)
                        val b4 = obs.ageMatrix.getOrNull(4)
                        val b5 = obs.ageMatrix.getOrNull(5)
                        rows.add(
                            listOf(
                                obs.date, "ડુંગર દક્ષિણ", obs.round, obs.beat,
                                b0?.male.orZero(), b0?.female.orZero(), b0?.unknown.orZero(),
                                b1?.male.orZero(), b1?.female.orZero(), b1?.unknown.orZero(),
                                b2?.male.orZero(), b2?.female.orZero(),
                                b3?.male.orZero(), b3?.female.orZero(),
                                b4?.male.orZero(), b4?.female.orZero(),
                                "", "",
                                b5?.male.orZero(), b5?.female.orZero(),
                                obs.totalMale.toString(), obs.totalFemale.toString(), obs.totalUnknown.toString(), obs.totalCount.toString(),
                                obs.behavior
                            )
                        )
                    }
                monthWildlife
                    .filter { it.species.contains("સિંહ") || it.species.contains("lion", ignoreCase = true) }
                    .forEach { w ->
                        rows.add(
                            listOf(
                                w.date, "ડુંગર દક્ષિણ", currentDoc.roundName, w.beat,
                                w.cubsCount.toString(), "", "",
                                "", "", "",
                                "", "",
                                "", "",
                                w.maleCount.toString(), w.femaleCount.toString(),
                                "", "", "", "",
                                w.maleCount.toString(), w.femaleCount.toString(), w.cubsCount.toString(), w.totalCount.toString(),
                                w.behaviour.ifBlank { w.location }
                            )
                        )
                    }
                if (rows.isNotEmpty()) {
                    replaceTable("lion_obs_25", rows, minRows = 10)
                    filledCount = rows.size
                }
            }

            "patrak_2_wildlife_offenses" -> {
                if (forRecords.isNotEmpty()) {
                    val rows = forRecords.mapIndexed { i, rec ->
                        val isLion = rec.description.contains("સિંહ") || rec.primaryOffenceLabel().contains("સિંહ")
                        listOf(
                            (i + 1).toString(),
                            "${rec.displayGunaNo()} તા.${rec.dateDmy}",
                            if (isLion) "1" else "0",
                            if (isLion) "0" else "1",
                            "1",
                            if (rec.suspectName.isNotBlank()) "1" else "0",
                            rec.actionAfterRegistration.ifBlank { rec.primaryOffenceLabel() }
                        )
                    }
                    replaceTable("ll_p2", rows, minRows = 10)
                    filledCount = rows.size
                }
            }

            "patrak_3_case_disposal" -> {
                val official = forRecords.count { it.isOfficialFor }
                val prelim = forRecords.count { !it.isOfficialFor }
                val total = forRecords.size
                val row = listOf("1", "0", "0", "0", official.toString(), prelim.toString(), total.toString(), "0", "0", "0", official.toString(), prelim.toString(), total.toString(), "")
                replaceTable("ll_p3", listOf(row), minRows = 8)
                filledCount = total
            }

            "night_duty_sheet" -> {
                val rows = nightEntries.mapIndexed { i, e ->
                    val datesDisplay = e.dutyDatesIso.mapNotNull { it.substringAfterLast("-").takeIf(String::isNotBlank) }.joinToString(", ")
                    listOf(
                        (i + 1).toString(),
                        e.staffName,
                        e.designation.ifBlank { "વનરક્ષક" },
                        "તા. $datesDisplay (${e.dutyTiming})",
                        e.notes.ifBlank { e.roundName }
                    )
                }.ifEmpty {
                    employees.mapIndexed { i, emp ->
                        listOf((i + 1).toString(), emp.name, emp.effectiveDesignation(), "", "")
                    }
                }
                if (rows.isNotEmpty()) {
                    replaceTable("nd_table", rows, minRows = 12)
                    filledCount = rows.size
                }
            }

            "night_patrol_combing" -> {
                val rows = mutableListOf<List<String>>()
                monthPatrols.forEachIndexed { i, p ->
                    rows.add(
                        listOf(
                            (i + 1).toString(),
                            p.date,
                            p.beat.ifBlank { currentDoc.roundName },
                            "${p.employeeName} (${String.format(Locale.US, "%.1f", p.distanceKm)} km)",
                            "1",
                            "${p.startTime} - ${p.endTime}".trim(' ', '-'),
                            p.notes,
                            "પેટ્રોલીંગ પૂર્ણ",
                            ""
                        )
                    )
                }
                if (rows.isEmpty() && scheduleEntries.isNotEmpty()) {
                    scheduleEntries.filter { it.isNight }.forEachIndexed { i, s ->
                        rows.add(
                            listOf(
                                (i + 1).toString(),
                                s.displayDateGu.ifBlank { s.dateIso },
                                s.roundName,
                                s.beats.joinToString(", ").ifBlank { s.startEndLocation },
                                s.staffNames.size.coerceAtLeast(1).toString(),
                                s.timeWindow,
                                s.specialNotes,
                                s.patrolTypeLabel,
                                ""
                            )
                        )
                    }
                }
                if (rows.isNotEmpty()) {
                    replaceTable("night_combing", rows, minRows = 10)
                    filledCount = rows.size
                }
            }

            "form_24" -> {
                if (forRecords.isNotEmpty()) {
                    val rows = forRecords.mapIndexed { i, rec ->
                        listOf(
                            (i + 1).toString(),
                            rec.roundName,
                            rec.displayGunaNo(),
                            monthKey.take(4),
                            "", "", "", "", "", rec.muddamalArrangement.take(24),
                            "", "", "", "", "", "",
                            rec.primaryOffenceLabel()
                        )
                    }
                    replaceTable("f24_p1", rows, minRows = 8)
                    filledCount = rows.size
                }
            }

            "sinh_gam_sampark" -> {
                val rows = monthPatrols.take(25).mapIndexed { i, p ->
                    listOf(
                        (i + 1).toString(),
                        currentDoc.roundName,
                        p.beat,
                        p.date,
                        "",
                        p.employeeName,
                        p.notes
                    )
                }
                if (rows.isNotEmpty()) {
                    replaceTable("villages_25", rows, minRows = 25)
                    updatedFields["totalVillages"] = rows.size.toString()
                    filledCount = rows.size
                }
            }
        }

        val updated = currentDoc.copy(
            fields = updatedFields,
            tables = newTables,
            updatedAtMillis = System.currentTimeMillis()
        )
        return updated to filledCount
    }

    private fun Int?.orZero(): String = (this ?: 0).takeIf { it > 0 }?.toString().orEmpty()

    private fun daysInMonth(monthKey: String): Int {
        val parts = monthKey.split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
        val m = ((parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1).coerceIn(0, 11)
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m)
            set(Calendar.DAY_OF_MONTH, 1)
        }.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    private fun dateMatchesMonth(dateStr: String, monthKey: String): Boolean {
        val clean = dateStr.trim()
        if (clean.isBlank()) return false
        if (clean.startsWith(monthKey)) return true
        // Support dd/MM/yyyy or dd-MM-yyyy
        val sep = if (clean.contains("/")) "/" else if (clean.contains("-")) "-" else return false
        val p = clean.split(sep)
        if (p.size == 3 && p[2].length == 4) {
            val mm = p[1].padStart(2, '0')
            return "${p[2]}-$mm" == monthKey
        }
        return false
    }
}
