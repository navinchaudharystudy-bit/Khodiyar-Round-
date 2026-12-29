package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "flora_profiles",
    indices = [Index(value = ["speciesKey"])]
)
data class FloraResearchProfileEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val linkedSightingId: String = "",
    val speciesKey: String,
    // A. Botanical Identity
    val gujaratiName: String,
    val englishName: String = "",
    val scientificName: String = "",
    val localName: String = "",
    val hindiName: String = "",
    val sanskritName: String = "",
    val family: String = "",
    val genus: String = "",
    val speciesEpithet: String = "",
    val subspecies: String = "",
    val synonyms: String = "",
    val nativeStatus: String = "",
    val taxonomicClassification: String = "",
    // B. Detailed Morphology
    val treeType: String = "",
    val heightRange: String = "",
    val trunkDiameter: String = "",
    val girth: String = "",
    val avgAge: String = "",
    val maxLifespan: String = "",
    val rootStructure: String = "",
    val trunkStructure: String = "",
    val barkDesc: String = "",
    val leafShape: String = "",
    val leafSize: String = "",
    val leafArrangement: String = "",
    val flowerStructure: String = "",
    val fruitStructure: String = "",
    val seedStructure: String = "",
    val growthRate: String = "",
    // C. Habitat & Distribution
    val indiaDistribution: String = "",
    val gujaratDistribution: String = "",
    val saurashtraDistribution: String = "",
    val girGirnarAvailability: String = "",
    val girGirnarLocalVerified: Boolean = false,
    val naturalHabitat: String = "",
    val forestType: String = "",
    val soilType: String = "",
    val soilPh: String = "",
    val rainfallReq: String = "",
    val tempTolerance: String = "",
    val altitudeRange: String = "",
    val waterReq: String = "",
    val droughtTolerance: String = "",
    // D. Seasonal Calendar / Phenology (12-month JSON)
    val phenologyJson: String = "",
    // E. Ecological Importance
    val carbonSequestration: String = "",
    val erosionControl: String = "",
    val soilFertility: String = "",
    val pollinationValue: String = "",
    val beeImportance: String = "",
    val butterflyImportance: String = "",
    val birdUse: String = "",
    val mammalUse: String = "",
    val wildlifeRelations: String = "",
    val biodiversityRole: String = "",
    // F. Medicinal & Economic Importance
    val ayurvedicUse: String = "",
    val traditionalUse: String = "",
    val leafUse: String = "",
    val barkUse: String = "",
    val rootUse: String = "",
    val flowerUse: String = "",
    val fruitSeedUse: String = "",
    val timberUse: String = "",
    val economicImportance: String = "",
    val medicinalReferences: String = "",
    // G. Conservation & Threats
    val iucnStatus: String = "",
    val citesStatus: String = "",
    val rarityStatus: String = "",
    val endemicStatus: String = "",
    val mainThreats: String = "",
    val diseasesPests: String = "",
    val naturalRegeneration: String = "",
    val conservationMethods: String = "",
    val afforestationUse: String = "",
    // AI Deep Research Report & Metadata
    val aiResearchJson: String = "",
    val researchLastUpdated: String = "",
    val researchVerifiedStatus: String = "UNVERIFIED", // VERIFIED, UNVERIFIED, AI_ESTIMATED
    val researchVerifiedBy: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "flora_photos",
    indices = [Index(value = ["treeId"]), Index(value = ["photoCategory"])]
)
data class FloraPhotoEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val treeId: String,
    val photoCategory: String, // FloraPhotoCategory code
    val photoSourceType: String = "OFFICIAL_FIELD", // OFFICIAL_FIELD, REFERENCE
    val imagePath: String,
    val description: String = "",
    val uploaderName: String = "",
    val capturedDate: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val sourceCredit: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "flora_observations",
    indices = [Index(value = ["treeId"]), Index(value = ["beat"])]
)
data class FloraFieldObservationEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val treeId: String,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val date: String,
    val time: String = "",
    val beat: String,
    val observerName: String,
    val treeCount: Int = 1,
    val treeCondition: String = "તંદુરસ્ત",
    val approxHeight: String = "",
    val girth: String = "",
    val photoPath: String = "",
    val locationDesc: String = "",
    val remarks: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Dao
interface FloraEncyclopediaDao {
    // Profiles
    @Query("SELECT * FROM flora_profiles WHERE ownerUid = :uid ORDER BY gujaratiName ASC")
    fun observeProfiles(uid: String): Flow<List<FloraResearchProfileEntity>>

    @Query("SELECT * FROM flora_profiles WHERE ownerUid = :uid")
    suspend fun getAllProfiles(uid: String): List<FloraResearchProfileEntity>

    @Query("SELECT * FROM flora_profiles WHERE ownerUid = :uid AND speciesKey = :key LIMIT 1")
    suspend fun findBySpeciesKey(uid: String, key: String): FloraResearchProfileEntity?

    @Query("SELECT * FROM flora_profiles WHERE id = :id LIMIT 1")
    suspend fun getProfileById(id: String): FloraResearchProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(entity: FloraResearchProfileEntity)

    @Query("UPDATE flora_profiles SET syncStatus = :status WHERE id = :id")
    suspend fun updateProfileSync(id: String, status: String)

    @Query("DELETE FROM flora_profiles WHERE id = :id")
    suspend fun deleteProfile(id: String)

    // Photos
    @Query("SELECT * FROM flora_photos WHERE ownerUid = :uid ORDER BY createdAtMillis DESC")
    fun observeAllPhotos(uid: String): Flow<List<FloraPhotoEntity>>

    @Query("SELECT * FROM flora_photos WHERE treeId = :treeId ORDER BY createdAtMillis DESC")
    fun observePhotosForTree(treeId: String): Flow<List<FloraPhotoEntity>>

    @Query("SELECT * FROM flora_photos WHERE id = :id LIMIT 1")
    suspend fun getPhotoById(id: String): FloraPhotoEntity?

    @Query("SELECT * FROM flora_photos WHERE ownerUid = :uid")
    suspend fun getAllPhotos(uid: String): List<FloraPhotoEntity>

    @Query("SELECT * FROM flora_photos WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getPendingPhotos(uid: String): List<FloraPhotoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPhoto(entity: FloraPhotoEntity)

    @Query("UPDATE flora_photos SET syncStatus = :status WHERE id = :id")
    suspend fun updatePhotoSync(id: String, status: String)

    @Query("DELETE FROM flora_photos WHERE id = :id")
    suspend fun deletePhoto(id: String)

    // Field Observations
    @Query("SELECT * FROM flora_observations WHERE ownerUid = :uid ORDER BY date DESC, createdAtMillis DESC")
    fun observeAllObservations(uid: String): Flow<List<FloraFieldObservationEntity>>

    @Query("SELECT * FROM flora_observations WHERE treeId = :treeId ORDER BY date DESC, createdAtMillis DESC")
    fun observeObservationsForTree(treeId: String): Flow<List<FloraFieldObservationEntity>>

    @Query("SELECT * FROM flora_observations WHERE id = :id LIMIT 1")
    suspend fun getObservationById(id: String): FloraFieldObservationEntity?

    @Query("SELECT * FROM flora_observations WHERE ownerUid = :uid")
    suspend fun getAllObservations(uid: String): List<FloraFieldObservationEntity>

    @Query("SELECT * FROM flora_observations WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getPendingObservations(uid: String): List<FloraFieldObservationEntity>

    @Query("SELECT * FROM flora_profiles WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getPendingProfiles(uid: String): List<FloraResearchProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertObservation(entity: FloraFieldObservationEntity)

    @Query("UPDATE flora_observations SET syncStatus = :status WHERE id = :id")
    suspend fun updateObservationSync(id: String, status: String)

    @Query("DELETE FROM flora_observations WHERE id = :id")
    suspend fun deleteObservation(id: String)
}
