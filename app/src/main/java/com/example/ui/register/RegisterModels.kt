package com.example.ui.register

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

// Official Gujarat Forest Department Register Palette
val RegDeepGreen = Color(0xFF0B3624)
val RegRoyalGold = Color(0xFFD4AF37)
val RegRoyalGoldSoft = Color(0xFFEBD17E)
val RegCreamWhite = Color(0xFFF5F1E1)
val RegPureWhite = Color(0xFFFFFFFF)
val RegBgLight = Color(0xFFF8FAF7)

val RegHadbanColor = Color(0xFF0B3624)
val RegRescueColor = Color(0xFF881337) // Maroon/Pink
val RegMaraanColor = Color(0xFF0F4C5C) // Dark Blue/Teal
val RegObsColor = Color(0xFFB45309)    // Orange/Amber

enum class RegisterType(val labelGu: String) {
    HADBAN("હદબાણ રજિસ્ટર"),
    RESCUE("વન્યપ્રાણી રેસ્ક્યુ રજિસ્ટર"),
    MARAAN("મારણ રજિસ્ટર"),
    WILDLIFE_OBS("વન્યપ્રાણી અવલોકન રજિસ્ટર"),
    CUSTOM("કસ્ટમ રજિસ્ટર")
}

enum class PillarCondition(val labelGu: String, val badgeEmoji: String, val color: Color) {
    GOOD("સારી સ્થિતિ", "🟢", Color(0xFF15803D)),
    MINOR_DAMAGE("મામૂલી ક્ષતિગ્રસ્ત", "🟡", Color(0xFFB45309)),
    DEMOLISHED("સંપૂર્ણ તોડી પાડેલ", "🔴", Color(0xFFB91C1C)),
    MISSING("ગાયબ", "❌", Color(0xFF475569));

    companion object {
        fun fromKey(raw: String?): PillarCondition =
            entries.firstOrNull { it.name == raw } ?: GOOD
    }
}

enum class CustomFieldType(val labelGu: String) {
    TEXT("લખાણ (Text)"),
    NUMBER("આંકડો (Number)"),
    DATE_TIME("તારીખ / સમય"),
    DROPDOWN("ડ્રોપડાઉન"),
    GPS("GPS લોકેશન (↓)"),
    PHOTO("ફોટો (કેમેરા/ગેલેરી)"),
    YES_NO("હા / ના (Toggle)");

    companion object {
        fun fromKey(raw: String?): CustomFieldType =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

// 1. હદબાણ રજિસ્ટર (Boundary Pillar Register)
data class BoundaryPillarEntry(
    val id: String = UUID.randomUUID().toString().replace("-", "").take(14),
    val range: String = "ડુંગર દક્ષિણ રેંજ",
    val round: String = "ખોડિયાર રાઉન્ડ",
    val beat: String = "",
    val compartmentNo: String = "",
    val pillarNumber: String = "",
    val boundaryType: String = "કાયમી પિલર",
    val condition: PillarCondition = PillarCondition.GOOD,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val photoPath: String = "",
    val remarks: String = "",
    val createdBy: String = "",
    val syncStatus: String = "PENDING",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun gpsText(): String =
        if (latitude != null && longitude != null) String.format(java.util.Locale.US, "%.6f, %.6f", latitude, longitude) else ""

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("range", range)
        put("round", round)
        put("beat", beat)
        put("compartmentNo", compartmentNo)
        put("pillarNumber", pillarNumber)
        put("boundaryType", boundaryType)
        put("condition", condition.name)
        if (latitude != null) put("latitude", latitude) else put("latitude", JSONObject.NULL)
        if (longitude != null) put("longitude", longitude) else put("longitude", JSONObject.NULL)
        put("photoPath", photoPath)
        put("remarks", remarks)
        put("createdBy", createdBy)
        put("syncStatus", syncStatus)
        put("createdAtMillis", createdAtMillis)
        put("updatedAtMillis", updatedAtMillis)
    }

    companion object {
        fun fromJson(o: JSONObject): BoundaryPillarEntry = BoundaryPillarEntry(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString().take(14) },
            range = o.optString("range", "ડુંગર દક્ષિણ રેંજ"),
            round = o.optString("round", "ખોડિયાર રાઉન્ડ"),
            beat = o.optString("beat"),
            compartmentNo = o.optString("compartmentNo"),
            pillarNumber = o.optString("pillarNumber"),
            boundaryType = o.optString("boundaryType", "કાયમી પિલર"),
            condition = PillarCondition.fromKey(o.optString("condition")),
            latitude = if (o.has("latitude") && !o.isNull("latitude")) o.optDouble("latitude") else null,
            longitude = if (o.has("longitude") && !o.isNull("longitude")) o.optDouble("longitude") else null,
            photoPath = o.optString("photoPath"),
            remarks = o.optString("remarks"),
            createdBy = o.optString("createdBy"),
            syncStatus = o.optString("syncStatus", "PENDING"),
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }
}

// 2. વન્યપ્રાણી રેસ્ક્યુ રજિસ્ટર (Wildlife Rescue Register)
data class RescueAnimalRow(
    val id: String = UUID.randomUUID().toString().take(8),
    val sex: String = "નર",
    val count: Int = 1,
    val ageYears: String = "",
    val microchipNo: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("sex", sex)
        put("count", count)
        put("ageYears", ageYears)
        put("microchipNo", microchipNo)
    }

    companion object {
        fun fromJson(o: JSONObject): RescueAnimalRow = RescueAnimalRow(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString().take(8) },
            sex = o.optString("sex", "નર"),
            count = o.optInt("count", 1).coerceAtLeast(1),
            ageYears = o.optString("ageYears"),
            microchipNo = o.optString("microchipNo")
        )
    }
}

data class RescueEntry(
    val id: String = UUID.randomUUID().toString().replace("-", "").take(14),
    // Part 1: Capture details
    val date: String = "",
    val time: String = "",
    val range: String = "ડુંગર દક્ષિણ રેંજ",
    val round: String = "ખોડિયાર રાઉન્ડ",
    val beat: String = "",
    val captureLocation: String = "",
    val species: String = "એશિયાટીક સિંહ",
    val animalRows: List<RescueAnimalRow> = listOf(RescueAnimalRow()),
    val captureReason: String = "",
    val captureGps: String = "",
    val captureMethod: String = "",
    val staffInvolved: String = "",
    val vehicleNumber: String = "",
    val actionAfterCapture: String = "",
    val medicalDetails: String = "",
    // Part 2: Release details
    val releaseDate: String = "",
    val releaseTime: String = "",
    val releaseLocation: String = "",
    val releaseGps: String = "",
    val createdBy: String = "",
    val syncStatus: String = "PENDING",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val totalAnimals: Int get() = animalRows.sumOf { it.count }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("date", date)
        put("time", time)
        put("range", range)
        put("round", round)
        put("beat", beat)
        put("captureLocation", captureLocation)
        put("species", species)
        put("animalRows", JSONArray().apply { animalRows.forEach { put(it.toJson()) } })
        put("captureReason", captureReason)
        put("captureGps", captureGps)
        put("captureMethod", captureMethod)
        put("staffInvolved", staffInvolved)
        put("vehicleNumber", vehicleNumber)
        put("actionAfterCapture", actionAfterCapture)
        put("medicalDetails", medicalDetails)
        put("releaseDate", releaseDate)
        put("releaseTime", releaseTime)
        put("releaseLocation", releaseLocation)
        put("releaseGps", releaseGps)
        put("createdBy", createdBy)
        put("syncStatus", syncStatus)
        put("createdAtMillis", createdAtMillis)
        put("updatedAtMillis", updatedAtMillis)
    }

    companion object {
        fun fromJson(o: JSONObject): RescueEntry {
            val rows = mutableListOf<RescueAnimalRow>()
            val arr = o.optJSONArray("animalRows")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { rows.add(RescueAnimalRow.fromJson(it)) }
                }
            }
            if (rows.isEmpty()) rows.add(RescueAnimalRow())
            return RescueEntry(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString().take(14) },
                date = o.optString("date"),
                time = o.optString("time"),
                range = o.optString("range", "ડુંગર દક્ષિણ રેંજ"),
                round = o.optString("round", "ખોડિયાર રાઉન્ડ"),
                beat = o.optString("beat"),
                captureLocation = o.optString("captureLocation"),
                species = o.optString("species", "એશિયાટીક સિંહ"),
                animalRows = rows,
                captureReason = o.optString("captureReason"),
                captureGps = o.optString("captureGps"),
                captureMethod = o.optString("captureMethod"),
                staffInvolved = o.optString("staffInvolved"),
                vehicleNumber = o.optString("vehicleNumber"),
                actionAfterCapture = o.optString("actionAfterCapture"),
                medicalDetails = o.optString("medicalDetails"),
                releaseDate = o.optString("releaseDate"),
                releaseTime = o.optString("releaseTime"),
                releaseLocation = o.optString("releaseLocation"),
                releaseGps = o.optString("releaseGps"),
                createdBy = o.optString("createdBy"),
                syncStatus = o.optString("syncStatus", "PENDING"),
                createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
            )
        }
    }
}

// 3. મારણ રજિસ્ટર (Livestock Kill / Maraan Register)
data class MaraanEntry(
    val id: String = UUID.randomUUID().toString().replace("-", "").take(14),
    val serialNo: Int = 1,
    val range: String = "ડુંગર દક્ષિણ રેંજ",
    val round: String = "ખોડિયાર રાઉન્ડ",
    val beat: String = "",
    val applicantName: String = "",
    val village: String = "",
    val area: String = "",
    val livestockType: String = "ગાય",
    val livestockCount: Int = 1,
    val livestockDetails: String = "",
    val predatorSpecies: String = "એશિયાટીક સિંહ",
    val date: String = "",
    val time: String = "",
    val gpsLocation: String = "",
    val createdBy: String = "",
    val syncStatus: String = "PENDING",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("serialNo", serialNo)
        put("range", range)
        put("round", round)
        put("beat", beat)
        put("applicantName", applicantName)
        put("village", village)
        put("area", area)
        put("livestockType", livestockType)
        put("livestockCount", livestockCount)
        put("livestockDetails", livestockDetails)
        put("predatorSpecies", predatorSpecies)
        put("date", date)
        put("time", time)
        put("gpsLocation", gpsLocation)
        put("createdBy", createdBy)
        put("syncStatus", syncStatus)
        put("createdAtMillis", createdAtMillis)
        put("updatedAtMillis", updatedAtMillis)
    }

    companion object {
        fun fromJson(o: JSONObject): MaraanEntry = MaraanEntry(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString().take(14) },
            serialNo = o.optInt("serialNo", 1),
            range = o.optString("range", "ડુંગર દક્ષિણ રેંજ"),
            round = o.optString("round", "ખોડિયાર રાઉન્ડ"),
            beat = o.optString("beat"),
            applicantName = o.optString("applicantName"),
            village = o.optString("village"),
            area = o.optString("area"),
            livestockType = o.optString("livestockType", "ગાય"),
            livestockCount = o.optInt("livestockCount", 1).coerceAtLeast(1),
            livestockDetails = o.optString("livestockDetails"),
            predatorSpecies = o.optString("predatorSpecies", "એશિયાટીક સિંહ"),
            date = o.optString("date"),
            time = o.optString("time"),
            gpsLocation = o.optString("gpsLocation"),
            createdBy = o.optString("createdBy"),
            syncStatus = o.optString("syncStatus", "PENDING"),
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
        )
    }
}

// 4. વન્યપ્રાણી અવલોકન રજિસ્ટર + વન્યપ્રાણી પ્રોફાઈલ
val OBS_AGE_BUCKETS = listOf("0 થી 1", "1 થી 3", "3 થી 5", "5 થી 9", "9 થી 12", "12 ઉપર")

data class AgeSexRow(
    val ageLabel: String,
    val male: Int = 0,
    val female: Int = 0,
    val unknown: Int = 0
) {
    val rowTotal: Int get() = male + female + unknown

    fun toJson(): JSONObject = JSONObject().apply {
        put("ageLabel", ageLabel)
        put("male", male)
        put("female", female)
        put("unknown", unknown)
    }

    companion object {
        fun fromJson(o: JSONObject): AgeSexRow = AgeSexRow(
            ageLabel = o.optString("ageLabel"),
            male = o.optInt("male", 0).coerceAtLeast(0),
            female = o.optInt("female", 0).coerceAtLeast(0),
            unknown = o.optInt("unknown", 0).coerceAtLeast(0)
        )
    }
}

data class WildlifeObservationEntry(
    val id: String = UUID.randomUUID().toString().replace("-", "").take(14),
    val date: String = "",
    val time: String = "",
    val weekday: String = "",
    val range: String = "ડુંગર દક્ષિણ રેંજ",
    val round: String = "ખોડિયાર રાઉન્ડ",
    val beat: String = "",
    val area: String = "",
    val behavior: String = "સામાન્ય હલનચલન",
    val species: String = "એશિયાટીક સિંહ",
    val profileId: String = "",
    val profileName: String = "",
    val description: String = "",
    val gpsLocation: String = "",
    val photoPath: String = "",
    val ageMatrix: List<AgeSexRow> = OBS_AGE_BUCKETS.map { AgeSexRow(it) },
    val createdBy: String = "",
    val syncStatus: String = "PENDING",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val totalMale: Int get() = ageMatrix.sumOf { it.male }
    val totalFemale: Int get() = ageMatrix.sumOf { it.female }
    val totalUnknown: Int get() = ageMatrix.sumOf { it.unknown }
    val totalCount: Int get() = ageMatrix.sumOf { it.rowTotal }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("date", date)
        put("time", time)
        put("weekday", weekday)
        put("range", range)
        put("round", round)
        put("beat", beat)
        put("area", area)
        put("behavior", behavior)
        put("species", species)
        put("profileId", profileId)
        put("profileName", profileName)
        put("description", description)
        put("gpsLocation", gpsLocation)
        put("photoPath", photoPath)
        put("ageMatrix", JSONArray().apply { ageMatrix.forEach { put(it.toJson()) } })
        put("createdBy", createdBy)
        put("syncStatus", syncStatus)
        put("createdAtMillis", createdAtMillis)
        put("updatedAtMillis", updatedAtMillis)
    }

    companion object {
        fun fromJson(o: JSONObject): WildlifeObservationEntry {
            val matrixMap = mutableMapOf<String, AgeSexRow>()
            val arr = o.optJSONArray("ageMatrix")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let {
                        val r = AgeSexRow.fromJson(it)
                        matrixMap[r.ageLabel] = r
                    }
                }
            }
            val matrix = OBS_AGE_BUCKETS.map { lbl -> matrixMap[lbl] ?: AgeSexRow(lbl) }
            return WildlifeObservationEntry(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString().take(14) },
                date = o.optString("date"),
                time = o.optString("time"),
                weekday = o.optString("weekday"),
                range = o.optString("range", "ડુંગર દક્ષિણ રેંજ"),
                round = o.optString("round", "ખોડિયાર રાઉન્ડ"),
                beat = o.optString("beat"),
                area = o.optString("area"),
                behavior = o.optString("behavior", "સામાન્ય હલનચલન"),
                species = o.optString("species", "એશિયાટીક સિંહ"),
                profileId = o.optString("profileId"),
                profileName = o.optString("profileName"),
                description = o.optString("description"),
                gpsLocation = o.optString("gpsLocation"),
                photoPath = o.optString("photoPath"),
                ageMatrix = matrix,
                createdBy = o.optString("createdBy"),
                syncStatus = o.optString("syncStatus", "PENDING"),
                createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
            )
        }
    }
}

data class WildlifeProfileEntry(
    val id: String = UUID.randomUUID().toString().replace("-", "").take(14),
    val nameOrId: String = "",
    val speciesType: String = "એશિયાટીક સિંહ",
    val approxAge: String = "",
    val sex: String = "નર",
    val microchipNo: String = "",
    val idMarks: String = "",
    val history: String = "",
    val medicalHistory: String = "",
    val alwaysInGroup: Boolean = false,
    val companions: String = "",
    val photoPaths: List<String> = emptyList(),
    val createdBy: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("nameOrId", nameOrId)
        put("speciesType", speciesType)
        put("approxAge", approxAge)
        put("sex", sex)
        put("microchipNo", microchipNo)
        put("idMarks", idMarks)
        put("history", history)
        put("medicalHistory", medicalHistory)
        put("alwaysInGroup", alwaysInGroup)
        put("companions", companions)
        put("photoPaths", JSONArray().apply { photoPaths.forEach { put(it) } })
        put("createdBy", createdBy)
        put("updatedAtMillis", updatedAtMillis)
    }

    companion object {
        fun fromJson(o: JSONObject): WildlifeProfileEntry {
            val photos = mutableListOf<String>()
            val arr = o.optJSONArray("photoPaths")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i)?.takeIf { it.isNotBlank() }?.let { photos.add(it) }
                }
            }
            return WildlifeProfileEntry(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString().take(14) },
                nameOrId = o.optString("nameOrId"),
                speciesType = o.optString("speciesType", "એશિયાટીક સિંહ"),
                approxAge = o.optString("approxAge"),
                sex = o.optString("sex", "નર"),
                microchipNo = o.optString("microchipNo"),
                idMarks = o.optString("idMarks"),
                history = o.optString("history"),
                medicalHistory = o.optString("medicalHistory"),
                alwaysInGroup = o.optBoolean("alwaysInGroup", false),
                companions = o.optString("companions"),
                photoPaths = photos,
                createdBy = o.optString("createdBy"),
                updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
            )
        }
    }
}

// 5. કસ્ટમ રજિસ્ટર બિલ્ડર
data class CustomRegisterField(
    val id: String = UUID.randomUUID().toString().take(8),
    val label: String = "",
    val type: CustomFieldType = CustomFieldType.TEXT,
    val dropdownOptions: List<String> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("label", label)
        put("type", type.name)
        put("dropdownOptions", JSONArray().apply { dropdownOptions.forEach { put(it) } })
    }

    companion object {
        fun fromJson(o: JSONObject): CustomRegisterField {
            val opts = mutableListOf<String>()
            val arr = o.optJSONArray("dropdownOptions")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i)?.takeIf { it.isNotBlank() }?.let { opts.add(it) }
                }
            }
            return CustomRegisterField(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString().take(8) },
                label = o.optString("label"),
                type = CustomFieldType.fromKey(o.optString("type")),
                dropdownOptions = opts
            )
        }
    }
}

data class CustomRegisterDef(
    val id: String = UUID.randomUUID().toString().replace("-", "").take(12),
    val name: String = "",
    val colorHex: Long = 0xFF0B3624,
    val iconKey: String = "LIST", // LIST, TREE, WATER, ALERT, SHIELD, PETS
    val fields: List<CustomRegisterField> = emptyList(),
    val createdBy: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("colorHex", colorHex)
        put("iconKey", iconKey)
        put("fields", JSONArray().apply { fields.forEach { put(it.toJson()) } })
        put("createdBy", createdBy)
        put("createdAtMillis", createdAtMillis)
    }

    companion object {
        fun fromJson(o: JSONObject): CustomRegisterDef {
            val list = mutableListOf<CustomRegisterField>()
            val arr = o.optJSONArray("fields")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { list.add(CustomRegisterField.fromJson(it)) }
                }
            }
            return CustomRegisterDef(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString().take(12) },
                name = o.optString("name"),
                colorHex = o.optLong("colorHex", 0xFF0B3624),
                iconKey = o.optString("iconKey", "LIST"),
                fields = list,
                createdBy = o.optString("createdBy"),
                createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
            )
        }
    }
}

data class CustomRegisterEntry(
    val id: String = UUID.randomUUID().toString().replace("-", "").take(14),
    val registerId: String,
    val values: Map<String, String> = emptyMap(),
    val createdBy: String = "",
    val syncStatus: String = "PENDING",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("registerId", registerId)
        put("values", JSONObject().apply { values.forEach { (k, v) -> put(k, v) } })
        put("createdBy", createdBy)
        put("syncStatus", syncStatus)
        put("createdAtMillis", createdAtMillis)
        put("updatedAtMillis", updatedAtMillis)
    }

    companion object {
        fun fromJson(o: JSONObject): CustomRegisterEntry {
            val vals = mutableMapOf<String, String>()
            val vo = o.optJSONObject("values")
            if (vo != null) {
                vo.keys().forEach { k -> vals[k] = vo.optString(k) }
            }
            return CustomRegisterEntry(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString().take(14) },
                registerId = o.optString("registerId"),
                values = vals,
                createdBy = o.optString("createdBy"),
                syncStatus = o.optString("syncStatus", "PENDING"),
                createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
            )
        }
    }
}

data class RegistersSnapshot(
    val hadban: List<BoundaryPillarEntry> = emptyList(),
    val rescue: List<RescueEntry> = emptyList(),
    val maraan: List<MaraanEntry> = emptyList(),
    val wildlifeObs: List<WildlifeObservationEntry> = emptyList(),
    val wildlifeProfiles: List<WildlifeProfileEntry> = emptyList(),
    val customDefs: List<CustomRegisterDef> = emptyList(),
    val customEntries: List<CustomRegisterEntry> = emptyList(),
    val customOptions: Map<String, List<String>> = emptyMap()
)
