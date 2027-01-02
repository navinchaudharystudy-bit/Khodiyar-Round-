package com.example.ui.forreport

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.example.data.local.IncidentEntity
import com.example.data.model.AccessLevel
import com.example.data.preferences.OfficerSession
import com.example.data.task.IndianDateUtil
import com.example.util.DateTimeHelper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

// Official Government of Gujarat Forest Heritage Palette Tokens
internal val ForHeaderGreen = Color(0xFF3E7A5D)
internal val ForDeepForest = Color(0xFF143627)
internal val ForHeritageGold = Color(0xFFB58D31)
internal val ForCanvasBg = Color(0xFFF5F3EC)
internal val ForCardWhite = Color(0xFFFFFFFF)
internal val ForCardBorder = Color(0xFFDCE2D8)
internal val ForMutedText = Color(0xFF4B5C54)
internal val ForPendingBg = Color(0xFFFEF3C7)
internal val ForPendingText = Color(0xFF92400E)
internal val ForApprovedBg = Color(0xFFDCFCE7)
internal val ForApprovedText = Color(0xFF166534)

const val FOR_CATEGORY_PRELIMINARY = "PRELIMINARY"
const val FOR_CATEGORY_OFFICIAL = "OFFICIAL_POR"

const val FOR_HEADER_SUBTITLE = "ખોડિયાર રાઉન્ડ • વન ગુનાનો પ્રથમ અહેવાલ (સ્થળ પ્રત)"
const val FOR_REF_LINE_1 = "(સ.મુ.વ.)-વાય-૧૨૩૦-૧૦,૦૦૦ બુક-૨-૨૦૧૭"
const val FOR_REF_LINE_2 = "વ.૫.-તરવ/૧૦૨૦૧૫/૧૧૨૧/એક તા. ૨૪-૧-૨૦૧૭"

/**
 * Exact 10 offence checkboxes arranged in the 4-column printed register grid (Point 4).
 */
val FOR_OFFENCE_GRID_ROWS: List<List<String>> = listOf(
    listOf("કપાણ", "અપપ્રવેશ", "વાહતુક", "અન્ય"),
    listOf("દબાણ", "ખેડાણ", "દવ", "શિકાર"),
    listOf("બાણને નુકશાન", "ચરીયાણ")
)

/**
 * Strict RBAC: ONLY Super Admin (સુપર એડમિન) or Admin (એડમિન) can convert
 * પ્રાથમિક ઘટના into મંડળી અધિકૃત FOR.
 */
fun canConvertToOfficialFor(accessLevel: AccessLevel): Boolean {
    return accessLevel == AccessLevel.SUPER_ADMIN || accessLevel == AccessLevel.ADMIN
}

/**
 * Complete 11-point Official First Offence Report (વન ગુનાનો પ્રથમ અહેવાલ - સ્થળ પ્રત).
 * Mirrors existing Room/Firestore IncidentEntity without altering any database schema.
 */
data class OfficialForRecord(
    val id: String = UUID.randomUUID().toString(),
    val recordCategory: String = FOR_CATEGORY_PRELIMINARY,
    // Top Metadata Strip
    val headerBeat: String = "",
    val headerRound: String = "ખોડિયાર રાઉન્ડ",
    val headerRange: String = "ડુંગર દક્ષિણ રેંજ",
    val headerDivision: String = "જૂનાગઢ વન વિભાગ",
    val gunaNumber: String = "",
    // (૧) અ.નં. | તારીખ | ગુનો બન્યાનો સમય
    val serialNo: String = "",
    val dateDmy: String = IndianDateUtil.todayDmy(),
    val offenceTime: String = DateTimeHelper.currentTime(),
    // (૨) સ્થાનિક ગુના નંબર અને વિસ્તારની વિગત
    val district: String = "જૂનાગઢ",
    val beatName: String = "",
    val roundName: String = "ખોડિયાર રાઉન્ડ",
    val roundGunaNo: String = "",
    val rangeName: String = "ડુંગર દક્ષિણ રેંજ",
    val rangeGunaNo: String = "",
    val divisionName: String = "જૂનાગઢ વન વિભાગ",
    val divisionalGunaNo: String = "",
    // (૩) ગુનાનું સ્થળ
    val compSurveyNo: String = "",
    val locBeat: String = "",
    val locRound: String = "ખોડિયાર રાઉન્ડ",
    val locRange: String = "ડુંગર દક્ષિણ રેંજ",
    val gpsPoint: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    // (૪) ગુનાની ટૂંકમાં વિગત (Checkboxes)
    val offenceTypes: Set<String> = emptySet(),
    // (૫) કાયદો અને કલમ/નિયમ
    val lawIfa1927Section: String = "",
    val lawWpa1972Section: String = "",
    val lawOtherSection: String = "",
    // (૬) ગુનાનું વર્ણન
    val description: String = "",
    // (૭) માહિતી કેવી રીતે મળી
    val howInfoReceived: String = "",
    // (૮) તહોમતદારનું નામ/સરનામુ/ફોટોગ્રાફ (શક્ય હોય તો)
    val suspectName: String = "",
    val suspectAddress: String = "",
    val suspectPhotoPath: String = "",
    // (૯) તહોમતદારની વ્યવસ્થા શું થઈ
    val suspectArrangement: String = "",
    // (૧૦) મુદ્દામાલ હોય તો વ્યવસ્થા શું થઈ
    val muddamalArrangement: String = "",
    // (૧૧) ગુનો નોંધ્યા પછી કરેલ કાર્યવાહી
    val actionAfterRegistration: String = "",
    // Signature Footer
    val signaturePath: String = "",
    val officerNameDesignation: String = "",
    // RBAC Conversion Stamp
    val approvedBy: String = "",
    val approvedAt: String = "",
    val convertedFromId: String = "",
    val createdByUid: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val isOfficialFor: Boolean
        get() = recordCategory == FOR_CATEGORY_OFFICIAL

    fun displayGunaNo(): String = gunaNumber.trim()
        .ifBlank { roundGunaNo.trim() }
        .ifBlank { rangeGunaNo.trim() }
        .ifBlank { serialNo.trim() }
        .ifBlank { id.takeLast(6).uppercase(Locale.US) }

    fun safeFileSlug(): String = displayGunaNo()
        .replace(Regex("[^a-zA-Z0-9\\-_]"), "_")
        .trim('_')
        .ifBlank { id.takeLast(6) }

    fun primaryOffenceLabel(): String =
        if (offenceTypes.isNotEmpty()) offenceTypes.joinToString(", ") else "વન ગુનો"

    fun toIncidentEntity(ownerUid: String): IncidentEntity {
        val locationCombined = listOfNotNull(
            compSurveyNo.takeIf { it.isNotBlank() },
            locBeat.ifBlank { beatName }.takeIf { it.isNotBlank() },
            locRound.ifBlank { roundName }.takeIf { it.isNotBlank() },
            locRange.ifBlank { rangeName }.takeIf { it.isNotBlank() }
        ).joinToString(" • ")

        val suspectCombined = listOfNotNull(
            suspectName.takeIf { it.isNotBlank() }?.let { "નામ: $it" },
            suspectAddress.takeIf { it.isNotBlank() }?.let { "સરનામું: $it" },
            suspectArrangement.takeIf { it.isNotBlank() }?.let { "વ્યવસ્થા: $it" }
        ).joinToString(" | ")

        val actionCombined = listOfNotNull(
            muddamalArrangement.takeIf { it.isNotBlank() }?.let { "મુદ્દામાલ: $it" },
            actionAfterRegistration.takeIf { it.isNotBlank() }
        ).joinToString(" | ")

        val dateTimeCombined = listOfNotNull(
            dateDmy.takeIf { it.isNotBlank() },
            offenceTime.takeIf { it.isNotBlank() }
        ).joinToString(" ")

        return IncidentEntity(
            id = id,
            ownerUid = ownerUid,
            incidentType = primaryOffenceLabel().take(120),
            dateTime = dateTimeCombined.ifBlank { "${IndianDateUtil.todayDmy()} ${DateTimeHelper.currentTime()}" },
            location = locationCombined.ifBlank { headerBeat.ifBlank { "ખોડિયાર રાઉન્ડ" } },
            latitude = latitude,
            longitude = longitude,
            details = description,
            vehiclePersonDetails = suspectCombined,
            photoPath = suspectPhotoPath,
            preliminaryAction = actionCombined,
            reportingStaff = officerNameDesignation.ifBlank { "વન સ્ટાફ" },
            recordCategory = recordCategory,
            porNumber = if (isOfficialFor) displayGunaNo() else gunaNumber,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("recordCategory", recordCategory)
        put("headerBeat", headerBeat)
        put("headerRound", headerRound)
        put("headerRange", headerRange)
        put("headerDivision", headerDivision)
        put("gunaNumber", gunaNumber)
        put("serialNo", serialNo)
        put("dateDmy", dateDmy)
        put("offenceTime", offenceTime)
        put("district", district)
        put("beatName", beatName)
        put("roundName", roundName)
        put("roundGunaNo", roundGunaNo)
        put("rangeName", rangeName)
        put("rangeGunaNo", rangeGunaNo)
        put("divisionName", divisionName)
        put("divisionalGunaNo", divisionalGunaNo)
        put("compSurveyNo", compSurveyNo)
        put("locBeat", locBeat)
        put("locRound", locRound)
        put("locRange", locRange)
        put("gpsPoint", gpsPoint)
        put("latitude", latitude)
        put("longitude", longitude)
        put("offenceTypes", JSONArray(offenceTypes.toList()))
        put("lawIfa1927Section", lawIfa1927Section)
        put("lawWpa1972Section", lawWpa1972Section)
        put("lawOtherSection", lawOtherSection)
        put("description", description)
        put("howInfoReceived", howInfoReceived)
        put("suspectName", suspectName)
        put("suspectAddress", suspectAddress)
        put("suspectPhotoPath", suspectPhotoPath)
        put("suspectArrangement", suspectArrangement)
        put("muddamalArrangement", muddamalArrangement)
        put("actionAfterRegistration", actionAfterRegistration)
        put("signaturePath", signaturePath)
        put("officerNameDesignation", officerNameDesignation)
        put("approvedBy", approvedBy)
        put("approvedAt", approvedAt)
        put("convertedFromId", convertedFromId)
        put("createdByUid", createdByUid)
        put("createdAtMillis", createdAtMillis)
        put("updatedAtMillis", updatedAtMillis)
    }

    companion object {
        fun newDraft(session: OfficerSession, category: String = FOR_CATEGORY_PRELIMINARY, uid: String = ""): OfficialForRecord {
            val cleanBeat = session.assignedBeat.substringBefore(" (").trim().ifBlank { "દુબડી બીટ" }
            val officerLabel = buildList {
                if (session.displayName.isNotBlank()) add(session.displayName.trim())
                add(session.role.badgeTitle)
            }.joinToString(" • ")
            return OfficialForRecord(
                recordCategory = category,
                headerBeat = cleanBeat,
                beatName = cleanBeat,
                locBeat = cleanBeat,
                officerNameDesignation = officerLabel,
                createdByUid = uid
            )
        }

        fun fromIncidentEntity(inc: IncidentEntity, session: OfficerSession): OfficialForRecord {
            val cleanBeat = session.assignedBeat.substringBefore(" (").trim().ifBlank { "દુબડી બીટ" }
            val matchedTypes = FOR_OFFENCE_GRID_ROWS.flatten().filter { item ->
                inc.incidentType.contains(item, ignoreCase = true)
            }.toSet()
            val dtParts = inc.dateTime.trim().split(" ", limit = 2)
            val rawDate = dtParts.getOrNull(0).orEmpty()
            val dmy = when {
                Regex("""^\d{2}/\d{2}/\d{4}$""").matches(rawDate) -> rawDate
                Regex("""^\d{4}-\d{2}-\d{2}$""").matches(rawDate) -> IndianDateUtil.formatIsoToDmy(rawDate)
                else -> IndianDateUtil.todayDmy()
            }
            val rawTime = dtParts.getOrNull(1).orEmpty().ifBlank { DateTimeHelper.currentTime() }
            val gpsFormatted = if (inc.latitude != 0.0 || inc.longitude != 0.0) {
                String.format(Locale.US, "%.6f, %.6f", inc.latitude, inc.longitude)
            } else ""

            return OfficialForRecord(
                id = inc.id,
                recordCategory = inc.recordCategory,
                headerBeat = cleanBeat,
                beatName = cleanBeat,
                locBeat = cleanBeat,
                gunaNumber = inc.porNumber,
                dateDmy = dmy,
                offenceTime = rawTime,
                compSurveyNo = inc.location,
                gpsPoint = gpsFormatted,
                latitude = inc.latitude,
                longitude = inc.longitude,
                offenceTypes = matchedTypes.ifEmpty { setOf("અન્ય") },
                description = inc.details,
                suspectName = inc.vehiclePersonDetails,
                suspectPhotoPath = inc.photoPath,
                actionAfterRegistration = inc.preliminaryAction,
                officerNameDesignation = inc.reportingStaff,
                createdAtMillis = inc.createdAtMillis,
                updatedAtMillis = inc.updatedAtMillis
            )
        }

        fun fromJson(o: JSONObject): OfficialForRecord {
            val typesArr = o.optJSONArray("offenceTypes") ?: JSONArray()
            val typesSet = buildSet {
                for (i in 0 until typesArr.length()) {
                    val v = typesArr.optString(i).trim()
                    if (v.isNotBlank()) add(v)
                }
            }
            return OfficialForRecord(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                recordCategory = o.optString("recordCategory", FOR_CATEGORY_PRELIMINARY),
                headerBeat = o.optString("headerBeat"),
                headerRound = o.optString("headerRound", "ખોડિયાર રાઉન્ડ"),
                headerRange = o.optString("headerRange", "ડુંગર દક્ષિણ રેંજ"),
                headerDivision = o.optString("headerDivision", "જૂનાગઢ વન વિભાગ"),
                gunaNumber = o.optString("gunaNumber"),
                serialNo = o.optString("serialNo"),
                dateDmy = o.optString("dateDmy", IndianDateUtil.todayDmy()),
                offenceTime = o.optString("offenceTime"),
                district = o.optString("district", "જૂનાગઢ"),
                beatName = o.optString("beatName"),
                roundName = o.optString("roundName", "ખોડિયાર રાઉન્ડ"),
                roundGunaNo = o.optString("roundGunaNo"),
                rangeName = o.optString("rangeName", "ડુંગર દક્ષિણ રેંજ"),
                rangeGunaNo = o.optString("rangeGunaNo"),
                divisionName = o.optString("divisionName", "જૂનાગઢ વન વિભાગ"),
                divisionalGunaNo = o.optString("divisionalGunaNo"),
                compSurveyNo = o.optString("compSurveyNo"),
                locBeat = o.optString("locBeat"),
                locRound = o.optString("locRound", "ખોડિયાર રાઉન્ડ"),
                locRange = o.optString("locRange", "ડુંગર દક્ષિણ રેંજ"),
                gpsPoint = o.optString("gpsPoint"),
                latitude = o.optDouble("latitude", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                longitude = o.optDouble("longitude", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                offenceTypes = typesSet,
                lawIfa1927Section = o.optString("lawIfa1927Section"),
                lawWpa1972Section = o.optString("lawWpa1972Section"),
                lawOtherSection = o.optString("lawOtherSection"),
                description = o.optString("description"),
                howInfoReceived = o.optString("howInfoReceived"),
                suspectName = o.optString("suspectName"),
                suspectAddress = o.optString("suspectAddress"),
                suspectPhotoPath = o.optString("suspectPhotoPath"),
                suspectArrangement = o.optString("suspectArrangement"),
                muddamalArrangement = o.optString("muddamalArrangement"),
                actionAfterRegistration = o.optString("actionAfterRegistration"),
                signaturePath = o.optString("signaturePath"),
                officerNameDesignation = o.optString("officerNameDesignation"),
                approvedBy = o.optString("approvedBy"),
                approvedAt = o.optString("approvedAt"),
                convertedFromId = o.optString("convertedFromId"),
                createdByUid = o.optString("createdByUid"),
                createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
            )
        }
    }
}

/**
 * Offline-first local JSON store persisting all 11 official FOR fields, checkboxes,
 * signature paths, suspect photo paths, and RBAC conversion stamps without touching
 * or altering any existing Room table or Firestore collection.
 */
object OfficialForStore {
    private const val FILE_NAME = "official_for_records_v1.json"

    private fun storeFile(context: Context): File = File(context.filesDir, FILE_NAME)

    @Synchronized
    fun loadMap(context: Context): Map<String, OfficialForRecord> {
        val f = storeFile(context)
        if (!f.exists()) return emptyMap()
        return runCatching {
            val arr = JSONArray(f.readText(Charsets.UTF_8))
            buildMap {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val rec = OfficialForRecord.fromJson(obj)
                    put(rec.id, rec)
                }
            }
        }.getOrDefault(emptyMap())
    }

    @Synchronized
    fun saveRecord(context: Context, record: OfficialForRecord): Map<String, OfficialForRecord> {
        val current = loadMap(context).toMutableMap()
        current[record.id] = record.copy(updatedAtMillis = System.currentTimeMillis())
        persist(context, current.values.toList())
        return current
    }

    @Synchronized
    fun deleteRecord(context: Context, id: String): Map<String, OfficialForRecord> {
        val current = loadMap(context).toMutableMap()
        current.remove(id)
        persist(context, current.values.toList())
        return current
    }

    @Synchronized
    fun mergeWithIncidents(
        context: Context,
        incidents: List<IncidentEntity>,
        session: OfficerSession
    ): List<OfficialForRecord> {
        val stored = loadMap(context)
        val merged = LinkedHashMap<String, OfficialForRecord>()

        // Preserve every IncidentEntity hydrated with rich 11-point data if stored locally
        incidents.sortedByDescending { it.updatedAtMillis }.forEach { inc ->
            val rich = stored[inc.id]
            merged[inc.id] = if (rich != null) {
                rich.copy(
                    recordCategory = inc.recordCategory,
                    gunaNumber = rich.gunaNumber.ifBlank { inc.porNumber },
                    suspectPhotoPath = rich.suspectPhotoPath.ifBlank { inc.photoPath },
                    latitude = if (rich.latitude != 0.0) rich.latitude else inc.latitude,
                    longitude = if (rich.longitude != 0.0) rich.longitude else inc.longitude
                )
            } else {
                OfficialForRecord.fromIncidentEntity(inc, session)
            }
        }

        // Also include any locally stored records not yet echoed in the list
        stored.values.forEach { r ->
            if (!merged.containsKey(r.id)) merged[r.id] = r
        }

        return merged.values.sortedByDescending { it.updatedAtMillis }
    }

    private fun persist(context: Context, list: List<OfficialForRecord>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            val target = storeFile(context)
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            tmp.renameTo(target)
        }
    }
}
