package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

object LionCatalogs {
    val sexOptions = listOf("નર (Male)", "માદા (Female)", "સબ-એડલ્ટ (Sub-adult)", "બચ્ચું (Cub)")

    val earPositions = listOf("Top", "Middle", "Bottom", "Tip")
    val earPositionLabels = mapOf(
        "Top" to "ઉપર (Top)",
        "Middle" to "વચ્ચે (Middle)",
        "Bottom" to "નીચે (Bottom)",
        "Tip" to "ટોચ (Tip)"
    )

    val earCutTypes = listOf("None", "V-cut", "Round-cut", "Tear", "Missing")
    val earCutLabels = mapOf(
        "None" to "સામાન્ય",
        "V-cut" to "V-કટ",
        "Round-cut" to "ગોળ કટ",
        "Tear" to "ચીરો (Tear)",
        "Missing" to "ગુમ (Missing)"
    )

    val healthStatuses = listOf(
        "તંદુરસ્ત",
        "સામાન્ય ઈજા",
        "લંગડાપણું",
        "ત્વચા-આંખનો રોગ",
        "ગંભીર બીમાર",
        "સારવાર હેઠળ"
    )

    val behaviourOptions = listOf(
        "આરામ",
        "વિચરણ",
        "મેટિંગ",
        "શિકાર",
        "પાણી પીવું",
        "ગર્જના / ટેરિટરી"
    )

    val predationOptions = listOf(
        "કોઈ નહીં",
        "સાબર",
        "ચિત્તલ",
        "નીલગાય",
        "જંગલી ભૂંડ",
        "પાલતુ પશુ",
        "અન્ય"
    )

    val territories = listOf("દુબડી બીટ", "સામુદ્રી બીટ", "વિછૂડા બીટ", "ખોડિયાર રાઉન્ડ")

    val maneOptions = listOf(
        "ઘટ્ટ કાળી કેશવાળી",
        "મધ્યમ ભૂરી કેશવાળી",
        "આછી/સોનેરી કેશવાળી",
        "કેશવાળી નથી (માદા/બચ્ચું)"
    )

    val photoSlotLabels = listOf(
        "1. સામેનો ચહેરો",
        "2. ડાબી બાજુ",
        "3. જમણી બાજુ",
        "4. મૂછ/કાન ક્લોઝ-અપ",
        "5. ખાસ ડાઘ",
        "6. આખું શરીર"
    )

    fun isVetAlertHealth(status: String): Boolean =
        status.isNotBlank() && status != "તંદુરસ્ત"

    /** Pure-Kotlin encoder for ear notch map (safe for JVM unit tests without org.json). */
    fun encodeEarNotches(notches: Map<String, String>): String {
        val entries = earPositions.mapNotNull { pos ->
            val cut = notches[pos]?.trim().orEmpty()
            if (cut.isBlank() || cut == "None") null else "$pos=$cut"
        }
        return entries.joinToString(";")
    }

    /** Pure-Kotlin decoder for ear notch map; also tolerates simple JSON-like strings. */
    fun decodeEarNotches(raw: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        earPositions.forEach { result[it] = "None" }
        if (raw.isBlank()) return result
        raw.split(";", ",").forEach { token ->
            val sep = if (token.contains("=")) "=" else if (token.contains(":")) ":" else return@forEach
            val parts = token.split(sep, limit = 2)
            if (parts.size == 2) {
                val key = parts[0].trim().removeSurrounding("{", "}").removeSurrounding("\"")
                val value = parts[1].trim().removeSurrounding("{", "}").removeSurrounding("\"")
                val canonicalKey = earPositions.firstOrNull { it.equals(key, ignoreCase = true) }
                val canonicalVal = earCutTypes.firstOrNull { it.equals(value, ignoreCase = true) }
                if (canonicalKey != null && canonicalVal != null) {
                    result[canonicalKey] = canonicalVal
                }
            }
        }
        return result
    }

    fun formatEarNotchesGujarati(raw: String): String {
        val decoded = decodeEarNotches(raw).filterValues { it != "None" }
        if (decoded.isEmpty()) return "કોઈ કટ નથી (સામાન્ય)"
        return decoded.entries.joinToString(", ") { (pos, cut) ->
            "${earPositionLabels[pos] ?: pos}: ${earCutLabels[cut] ?: cut}"
        }
    }

    fun parseCsvIds(csv: String): List<String> =
        csv.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinct()

    fun formatCsvIds(ids: Collection<String>): String =
        ids.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(",")

    fun suggestNextLionId(existingIds: Collection<String>, prefix: String = "GR-KH"): String {
        val maxNum = existingIds.mapNotNull { id ->
            val clean = id.trim().uppercase()
            if (clean.startsWith("$prefix-")) {
                clean.removePrefix("$prefix-").toIntOrNull()
            } else {
                null
            }
        }.maxOrNull() ?: 0
        return "$prefix-${(maxNum + 1).toString().padStart(2, '0')}"
    }

    fun genderCodeFor(sex: String): String =
        if (sex.contains("Female", ignoreCase = true) || sex.contains("માદા")) "F" else "M"

    /**
     * Generates official unique lion ID in format `GFL-M-01` / `GFL-F-01`.
     * Maintains separate sequences for M and F, zero-pads 01..09, and grows unlimitedly (10..99, 100..999, 1000+).
     */
    fun generateUniqueLionId(sex: String, existingIds: Collection<String>): String {
        val genderCode = genderCodeFor(sex)
        val prefix = "GFL-$genderCode-"
        val maxNum = existingIds.mapNotNull { id ->
            val clean = id.trim().uppercase()
            if (clean.startsWith(prefix)) {
                clean.substringAfterLast("-").toIntOrNull()
            } else {
                null
            }
        }.maxOrNull() ?: 0
        val nextNumber = maxNum + 1
        val formattedNum = nextNumber.toString().padStart(2, '0')
        return "$prefix$formattedNum"
    }
}

@Entity(tableName = "lion_profiles")
data class LionProfileEntity(
    @PrimaryKey val id: String,
    val ownerUid: String = "",
    val localName: String = "",
    val prideId: String = "",
    val sex: String = "નર (Male)",
    val estimatedAge: String = "",
    val leftEarNotchMap: String = "",
    val rightEarNotchMap: String = "",
    val whiskerLeftRowA: Int = 0,
    val whiskerLeftRowB: Int = 0,
    val whiskerRightRowA: Int = 0,
    val whiskerRightRowB: Int = 0,
    val whiskerNotes: String = "",
    val scarsDesc: String = "",
    val maneDesc: String = "",
    val tailTuftDesc: String = "",
    val radioCollarId: String = "",
    val collarBatteryPercent: Int = -1,
    val healthStatus: String = "તંદુરસ્ત",
    val parentIdsCsv: String = "",
    val cubIdsCsv: String = "",
    val associatedIdsCsv: String = "",
    val coreTerritory: String = "દુબડી બીટ",
    val frontPhotoPath: String = "",
    val leftPhotoPath: String = "",
    val rightPhotoPath: String = "",
    val whiskerPhotoPath: String = "",
    val scarPhotoPath: String = "",
    val fullBodyPhotoPath: String = "",
    val notes: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun primaryPhotoPath(): String =
        listOf(frontPhotoPath, leftPhotoPath, rightPhotoPath, whiskerPhotoPath, scarPhotoPath, fullBodyPhotoPath)
            .firstOrNull { it.isNotBlank() }
            .orEmpty()

    fun photoPathAt(slotIndex: Int): String = when (slotIndex) {
        0 -> frontPhotoPath
        1 -> leftPhotoPath
        2 -> rightPhotoPath
        3 -> whiskerPhotoPath
        4 -> scarPhotoPath
        5 -> fullBodyPhotoPath
        else -> ""
    }

    fun withPhotoAt(slotIndex: Int, path: String): LionProfileEntity = when (slotIndex) {
        0 -> copy(frontPhotoPath = path)
        1 -> copy(leftPhotoPath = path)
        2 -> copy(rightPhotoPath = path)
        3 -> copy(whiskerPhotoPath = path)
        4 -> copy(scarPhotoPath = path)
        5 -> copy(fullBodyPhotoPath = path)
        else -> this
    }

    fun allPhotoPaths(): List<Pair<String, String>> = listOf(
        LionCatalogs.photoSlotLabels[0] to frontPhotoPath,
        LionCatalogs.photoSlotLabels[1] to leftPhotoPath,
        LionCatalogs.photoSlotLabels[2] to rightPhotoPath,
        LionCatalogs.photoSlotLabels[3] to whiskerPhotoPath,
        LionCatalogs.photoSlotLabels[4] to scarPhotoPath,
        LionCatalogs.photoSlotLabels[5] to fullBodyPhotoPath
    )

    fun photoCount(): Int = allPhotoPaths().count { it.second.isNotBlank() }
}

@Entity(tableName = "lion_sightings")
data class LionSightingEntity(
    @PrimaryKey val id: String,
    val ownerUid: String = "",
    val lionId: String = "",
    val date: String = "",
    val time: String = "",
    val beat: String = "દુબડી બીટ",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val photoPath: String = "",
    val behaviour: String = "વિચરણ",
    val predationType: String = "કોઈ નહીં",
    val predationNotes: String = "",
    val coSightedLionIdsCsv: String = "",
    val isRevenueAlert: Boolean = false,
    val revenueAlertMessage: String = "",
    val healthAtSighting: String = "તંદુરસ્ત",
    val vetAlertFlag: Boolean = false,
    val aiMatchScore: Int = 0,
    val aiMatchReasons: String = "",
    val observerName: String = "",
    val notes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "lion_pending_ai")
data class LionPendingAiEntity(
    @PrimaryKey val id: String,
    val ownerUid: String = "",
    val photoPath: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val beat: String = "દુબડી બીટ",
    val notes: String = "",
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val status: String = "PENDING", // PENDING, DONE, FAILED
    val errorMessage: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Dao
interface LionDao {
    // --- Lion Profiles ---
    @Query("SELECT * FROM lion_profiles WHERE ownerUid = :uid ORDER BY id ASC")
    fun observeProfiles(uid: String): Flow<List<LionProfileEntity>>

    @Query("SELECT * FROM lion_profiles WHERE ownerUid = :uid ORDER BY id ASC")
    suspend fun getAllProfiles(uid: String): List<LionProfileEntity>

    @Query("SELECT * FROM lion_profiles WHERE id = :id AND ownerUid = :uid LIMIT 1")
    suspend fun getProfileById(id: String, uid: String): LionProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(entity: LionProfileEntity)

    @Query("DELETE FROM lion_profiles WHERE id = :id AND ownerUid = :uid")
    suspend fun deleteProfile(id: String, uid: String)

    // --- Lion Sightings ---
    @Query("SELECT * FROM lion_sightings WHERE ownerUid = :uid ORDER BY createdAtMillis DESC")
    fun observeAllSightings(uid: String): Flow<List<LionSightingEntity>>

    @Query("SELECT * FROM lion_sightings WHERE ownerUid = :uid AND lionId = :lionId ORDER BY createdAtMillis DESC")
    fun observeSightingsForLion(uid: String, lionId: String): Flow<List<LionSightingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSighting(entity: LionSightingEntity)

    @Query("DELETE FROM lion_sightings WHERE id = :id AND ownerUid = :uid")
    suspend fun deleteSighting(id: String, uid: String)

    @Query("DELETE FROM lion_sightings WHERE lionId = :lionId AND ownerUid = :uid")
    suspend fun deleteSightingsForLion(lionId: String, uid: String)

    // --- Offline Pending AI Queue ---
    @Query("SELECT * FROM lion_pending_ai WHERE ownerUid = :uid ORDER BY createdAtMillis DESC")
    fun observePendingAi(uid: String): Flow<List<LionPendingAiEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPendingAi(entity: LionPendingAiEntity)

    @Query("DELETE FROM lion_pending_ai WHERE id = :id AND ownerUid = :uid")
    suspend fun deletePendingAi(id: String, uid: String)
}
