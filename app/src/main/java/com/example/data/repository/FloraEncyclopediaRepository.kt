package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.local.FloraEncyclopediaDao
import com.example.data.local.FloraFieldObservationEntity
import com.example.data.local.FloraPhotoEntity
import com.example.data.local.FloraResearchProfileEntity
import com.example.data.local.SyncStatus
import com.example.data.local.WildlifeSightingEntity
import com.example.data.model.BiodiversityCategory
import com.example.data.model.FloraDeepResearchPayload
import com.example.data.model.FloraKeyNormalizer
import com.example.data.model.FloraPhenologyCalendar
import com.example.data.model.FloraPhotoCategory
import com.example.data.model.FloraPhotoSourceType
import com.example.data.remote.FirebaseSafeAccess
import com.example.util.DateTimeHelper
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FloraEncyclopediaRepository(
    context: Context,
    private val dao: FloraEncyclopediaDao
) {
    private val appContext: Context = context.applicationContext
    private val db: FirebaseFirestore? = FirebaseSafeAccess.firestoreOrNull(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var listeners: MutableList<ListenerRegistration> = mutableListOf()

    fun observeProfiles(uid: String): Flow<List<FloraResearchProfileEntity>> =
        dao.observeProfiles(uid)

    fun observeAllPhotos(uid: String): Flow<List<FloraPhotoEntity>> =
        dao.observeAllPhotos(uid)

    fun observePhotosForTree(treeId: String): Flow<List<FloraPhotoEntity>> =
        dao.observePhotosForTree(treeId)

    fun observeAllObservations(uid: String): Flow<List<FloraFieldObservationEntity>> =
        dao.observeAllObservations(uid)

    fun observeObservationsForTree(treeId: String): Flow<List<FloraFieldObservationEntity>> =
        dao.observeObservationsForTree(treeId)

    fun startRealtimeListeners(uid: String) {
        stopRealtimeListeners()
        val firestore = db ?: return
        if (uid.isBlank() || FirebaseSafeAccess.authOrNullNoContext()?.currentUser == null) return

        val profileReg = firestore.collection(ForestSharedCollections.FLORA_PROFILES)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "flora_profiles listener error: ${err.message}")
                    return@addSnapshotListener
                }
                snap ?: return@addSnapshotListener
                scope.launch {
                    snap.documents.forEach { doc ->
                        val remoteUpdated = doc.getLong("updatedAtMillis") ?: 0L
                        val local = dao.getProfileById(doc.id)
                        if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > remoteUpdated) {
                            return@forEach
                        }
                        val entity = FloraResearchProfileEntity(
                            id = doc.id,
                            ownerUid = uid,
                            linkedSightingId = doc.getString("linkedSightingId").orEmpty(),
                            speciesKey = doc.getString("speciesKey").orEmpty().ifBlank { doc.id },
                            gujaratiName = doc.getString("gujaratiName").orEmpty(),
                            englishName = doc.getString("englishName").orEmpty(),
                            scientificName = doc.getString("scientificName").orEmpty(),
                            localName = doc.getString("localName").orEmpty(),
                            hindiName = doc.getString("hindiName").orEmpty(),
                            sanskritName = doc.getString("sanskritName").orEmpty(),
                            family = doc.getString("family").orEmpty(),
                            genus = doc.getString("genus").orEmpty(),
                            speciesEpithet = doc.getString("speciesEpithet").orEmpty(),
                            subspecies = doc.getString("subspecies").orEmpty(),
                            synonyms = doc.getString("synonyms").orEmpty(),
                            nativeStatus = doc.getString("nativeStatus").orEmpty(),
                            taxonomicClassification = doc.getString("taxonomicClassification").orEmpty(),
                            treeType = doc.getString("treeType").orEmpty(),
                            heightRange = doc.getString("heightRange").orEmpty(),
                            trunkDiameter = doc.getString("trunkDiameter").orEmpty(),
                            girth = doc.getString("girth").orEmpty(),
                            avgAge = doc.getString("avgAge").orEmpty(),
                            maxLifespan = doc.getString("maxLifespan").orEmpty(),
                            rootStructure = doc.getString("rootStructure").orEmpty(),
                            trunkStructure = doc.getString("trunkStructure").orEmpty(),
                            barkDesc = doc.getString("barkDesc").orEmpty(),
                            leafShape = doc.getString("leafShape").orEmpty(),
                            leafSize = doc.getString("leafSize").orEmpty(),
                            leafArrangement = doc.getString("leafArrangement").orEmpty(),
                            flowerStructure = doc.getString("flowerStructure").orEmpty(),
                            fruitStructure = doc.getString("fruitStructure").orEmpty(),
                            seedStructure = doc.getString("seedStructure").orEmpty(),
                            growthRate = doc.getString("growthRate").orEmpty(),
                            indiaDistribution = doc.getString("indiaDistribution").orEmpty(),
                            gujaratDistribution = doc.getString("gujaratDistribution").orEmpty(),
                            saurashtraDistribution = doc.getString("saurashtraDistribution").orEmpty(),
                            girGirnarAvailability = doc.getString("girGirnarAvailability").orEmpty(),
                            girGirnarLocalVerified = doc.getBoolean("girGirnarLocalVerified") ?: false,
                            naturalHabitat = doc.getString("naturalHabitat").orEmpty(),
                            forestType = doc.getString("forestType").orEmpty(),
                            soilType = doc.getString("soilType").orEmpty(),
                            soilPh = doc.getString("soilPh").orEmpty(),
                            rainfallReq = doc.getString("rainfallReq").orEmpty(),
                            tempTolerance = doc.getString("tempTolerance").orEmpty(),
                            altitudeRange = doc.getString("altitudeRange").orEmpty(),
                            waterReq = doc.getString("waterReq").orEmpty(),
                            droughtTolerance = doc.getString("droughtTolerance").orEmpty(),
                            phenologyJson = doc.getString("phenologyJson").orEmpty(),
                            carbonSequestration = doc.getString("carbonSequestration").orEmpty(),
                            erosionControl = doc.getString("erosionControl").orEmpty(),
                            soilFertility = doc.getString("soilFertility").orEmpty(),
                            pollinationValue = doc.getString("pollinationValue").orEmpty(),
                            beeImportance = doc.getString("beeImportance").orEmpty(),
                            butterflyImportance = doc.getString("butterflyImportance").orEmpty(),
                            birdUse = doc.getString("birdUse").orEmpty(),
                            mammalUse = doc.getString("mammalUse").orEmpty(),
                            wildlifeRelations = doc.getString("wildlifeRelations").orEmpty(),
                            biodiversityRole = doc.getString("biodiversityRole").orEmpty(),
                            ayurvedicUse = doc.getString("ayurvedicUse").orEmpty(),
                            traditionalUse = doc.getString("traditionalUse").orEmpty(),
                            leafUse = doc.getString("leafUse").orEmpty(),
                            barkUse = doc.getString("barkUse").orEmpty(),
                            rootUse = doc.getString("rootUse").orEmpty(),
                            flowerUse = doc.getString("flowerUse").orEmpty(),
                            fruitSeedUse = doc.getString("fruitSeedUse").orEmpty(),
                            timberUse = doc.getString("timberUse").orEmpty(),
                            economicImportance = doc.getString("economicImportance").orEmpty(),
                            medicinalReferences = doc.getString("medicinalReferences").orEmpty(),
                            iucnStatus = doc.getString("iucnStatus").orEmpty(),
                            citesStatus = doc.getString("citesStatus").orEmpty(),
                            rarityStatus = doc.getString("rarityStatus").orEmpty(),
                            endemicStatus = doc.getString("endemicStatus").orEmpty(),
                            mainThreats = doc.getString("mainThreats").orEmpty(),
                            diseasesPests = doc.getString("diseasesPests").orEmpty(),
                            naturalRegeneration = doc.getString("naturalRegeneration").orEmpty(),
                            conservationMethods = doc.getString("conservationMethods").orEmpty(),
                            afforestationUse = doc.getString("afforestationUse").orEmpty(),
                            aiResearchJson = doc.getString("aiResearchJson").orEmpty(),
                            researchLastUpdated = doc.getString("researchLastUpdated").orEmpty(),
                            researchVerifiedStatus = doc.getString("researchVerifiedStatus") ?: "UNVERIFIED",
                            researchVerifiedBy = doc.getString("researchVerifiedBy").orEmpty(),
                            syncStatus = SyncStatus.SYNCED,
                            updatedAtMillis = remoteUpdated
                        )
                        dao.upsertProfile(entity)
                    }
                }
            }
        listeners.add(profileReg)

        val photoReg = firestore.collection(ForestSharedCollections.FLORA_PHOTOS)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "flora_photos listener error: ${err.message}")
                    return@addSnapshotListener
                }
                snap ?: return@addSnapshotListener
                scope.launch {
                    snap.documents.forEach { doc ->
                        val remoteUpdated = doc.getLong("updatedAtMillis") ?: 0L
                        val local = dao.getPhotoById(doc.id)
                        if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis >= remoteUpdated) {
                            return@forEach
                        }
                        val entity = FloraPhotoEntity(
                            id = doc.id,
                            ownerUid = uid,
                            treeId = doc.getString("treeId").orEmpty(),
                            photoCategory = FloraPhotoCategory.safeFromCode(doc.getString("photoCategory")).code,
                            photoSourceType = FloraPhotoSourceType.safeFromCode(doc.getString("photoSourceType")).code,
                            imagePath = doc.getString("imagePath").orEmpty(),
                            description = doc.getString("description").orEmpty(),
                            uploaderName = doc.getString("uploaderName").orEmpty(),
                            capturedDate = doc.getString("capturedDate").orEmpty(),
                            latitude = doc.getDouble("latitude") ?: 0.0,
                            longitude = doc.getDouble("longitude") ?: 0.0,
                            sourceCredit = doc.getString("sourceCredit").orEmpty(),
                            syncStatus = SyncStatus.SYNCED,
                            createdAtMillis = doc.getLong("createdAtMillis") ?: remoteUpdated,
                            updatedAtMillis = remoteUpdated
                        )
                        if (entity.treeId.isNotBlank() && entity.imagePath.isNotBlank()) {
                            dao.upsertPhoto(entity)
                        }
                    }
                }
            }
        listeners.add(photoReg)

        val obsReg = firestore.collection(ForestSharedCollections.FLORA_OBSERVATIONS)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "flora_observations listener error: ${err.message}")
                    return@addSnapshotListener
                }
                snap ?: return@addSnapshotListener
                scope.launch {
                    snap.documents.forEach { doc ->
                        val remoteUpdated = doc.getLong("updatedAtMillis") ?: 0L
                        val local = dao.getObservationById(doc.id)
                        if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis >= remoteUpdated) {
                            return@forEach
                        }
                        val entity = FloraFieldObservationEntity(
                            id = doc.id,
                            ownerUid = uid,
                            treeId = doc.getString("treeId").orEmpty(),
                            latitude = doc.getDouble("latitude") ?: 0.0,
                            longitude = doc.getDouble("longitude") ?: 0.0,
                            date = doc.getString("date").orEmpty(),
                            time = doc.getString("time").orEmpty(),
                            beat = doc.getString("beat").orEmpty(),
                            observerName = doc.getString("observerName").orEmpty(),
                            treeCount = (doc.getLong("treeCount") ?: 1L).toInt().coerceIn(1, 50000),
                            treeCondition = doc.getString("treeCondition").orEmpty().ifBlank { "તંદુરસ્ત" },
                            approxHeight = doc.getString("approxHeight").orEmpty(),
                            girth = doc.getString("girth").orEmpty(),
                            photoPath = doc.getString("photoPath").orEmpty(),
                            locationDesc = doc.getString("locationDesc").orEmpty(),
                            remarks = doc.getString("remarks").orEmpty(),
                            syncStatus = SyncStatus.SYNCED,
                            createdAtMillis = doc.getLong("createdAtMillis") ?: remoteUpdated,
                            updatedAtMillis = remoteUpdated
                        )
                        if (entity.treeId.isNotBlank()) {
                            dao.upsertObservation(entity)
                        }
                    }
                }
            }
        listeners.add(obsReg)
    }

    fun stopRealtimeListeners() {
        listeners.forEach { runCatching { it.remove() } }
        listeners.clear()
    }

    suspend fun flushPendingSync(uid: String) {
        if (uid.isBlank() || db == null || FirebaseSafeAccess.authOrNullNoContext()?.currentUser == null) return
        runCatching {
            dao.getPendingProfiles(uid).forEach { pushProfileToFirestore(it) }
            dao.getPendingPhotos(uid).forEach { pushPhotoToFirestore(it) }
            dao.getPendingObservations(uid).forEach { pushObservationToFirestore(it) }
        }.onFailure { Log.w(TAG, "flushPendingSync warning: ${it.message}") }
    }

    /**
     * Ensures a unique Botanical Encyclopedia Profile exists for any existing Flora sighting
     * without duplicating or altering the original /sightings record.
     */
    suspend fun ensureProfileForSighting(uid: String, sighting: WildlifeSightingEntity): FloraResearchProfileEntity {
        val key = FloraKeyNormalizer.buildSpeciesKey(sighting.species, sighting.scientificName)
        val existing = dao.findBySpeciesKey(uid, key)
        if (existing != null) {
            // Merge any newly entered sighting photos into gallery safely if not present yet
            syncLegacyPhotosIntoGallery(uid, existing.id, sighting)
            return existing
        }

        val safeKey = key.replace(Regex("[^a-zA-Z0-9_]"), "_").take(80)
        val deterministicId = "flora_$safeKey"
        val existingById = dao.getProfileById(deterministicId)
        if (existingById != null) {
            syncLegacyPhotosIntoGallery(uid, existingById.id, sighting)
            return existingById
        }

        val now = System.currentTimeMillis()
        val calendar = FloraPhenologyCalendar(
            floweringMonths = FloraPhenologyCalendar.parseGujaratiMonthNames(sighting.floweringMonths),
            fruitingMonths = FloraPhenologyCalendar.parseGujaratiMonthNames(sighting.fruitingMonths)
        )
        val profile = FloraResearchProfileEntity(
            id = deterministicId,
            ownerUid = uid,
            linkedSightingId = sighting.id,
            speciesKey = key,
            gujaratiName = sighting.species.trim(),
            englishName = sighting.englishName.trim(),
            scientificName = sighting.scientificName.trim(),
            barkDesc = sighting.trunkBarkDesc.trim(),
            leafShape = sighting.leavesDesc.trim(),
            flowerStructure = sighting.flowerDesc.trim(),
            fruitStructure = sighting.fruitSeedDesc.trim(),
            phenologyJson = calendar.toJson(),
            wildlifeRelations = sighting.wildlifeUse.trim(),
            biodiversityRole = sighting.ecologicalUse.trim(),
            traditionalUse = sighting.medicinalValue.trim(),
            rarityStatus = sighting.conservationStatus.trim(),
            researchVerifiedStatus = "UNVERIFIED",
            researchVerifiedBy = "",
            girGirnarLocalVerified = false,
            syncStatus = SyncStatus.PENDING,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        dao.upsertProfile(profile)
        syncLegacyPhotosIntoGallery(uid, profile.id, sighting)

        // Seed the sighting's own GPS observation if coordinates or beat are recorded
        if (sighting.date.isNotBlank()) {
            val obsId = "fobs_seed_${sighting.id.take(40)}"
            val obs = FloraFieldObservationEntity(
                id = obsId,
                ownerUid = uid,
                treeId = profile.id,
                latitude = sighting.latitude,
                longitude = sighting.longitude,
                date = sighting.date,
                time = sighting.time,
                beat = sighting.beat,
                observerName = sighting.observerName,
                treeCount = sighting.totalCount.coerceAtLeast(1),
                treeCondition = "તંદુરસ્ત",
                photoPath = sighting.photoPath,
                locationDesc = sighting.location,
                remarks = sighting.notes,
                syncStatus = SyncStatus.PENDING,
                createdAtMillis = sighting.createdAtMillis,
                updatedAtMillis = now
            )
            dao.upsertObservation(obs)
            pushObservationToFirestore(obs)
        }

        pushProfileToFirestore(profile)
        return profile
    }

    private suspend fun syncLegacyPhotosIntoGallery(
        uid: String,
        treeId: String,
        sighting: WildlifeSightingEntity
    ) {
        val existingPhotos = dao.getAllPhotos(uid).filter { it.treeId == treeId }
        val existingPaths = existingPhotos.map { it.imagePath }.toSet()
        val legacySlots = listOf(
            FloraPhotoCategory.FULL_TREE to sighting.photoPath,
            FloraPhotoCategory.LEAVES to sighting.leafPhotoPath,
            FloraPhotoCategory.TRUNK to sighting.trunkPhotoPath,
            FloraPhotoCategory.FLOWER to sighting.flowerPhotoPath,
            FloraPhotoCategory.FRUIT to sighting.fruitPhotoPath
        )
        val now = System.currentTimeMillis()
        legacySlots.forEach { (cat, path) ->
            if (path.isNotBlank() && path !in existingPaths) {
                val photo = FloraPhotoEntity(
                    id = "fph_leg_${cat.code.lowercase()}_${sighting.id.take(32)}",
                    ownerUid = uid,
                    treeId = treeId,
                    photoCategory = cat.code,
                    photoSourceType = FloraPhotoSourceType.OFFICIAL_FIELD.code,
                    imagePath = path,
                    description = "${sighting.species} — ${cat.gujaratiTitle} (PBR રજીસ્ટરમાંથી)",
                    uploaderName = sighting.observerName,
                    capturedDate = sighting.date,
                    latitude = sighting.latitude,
                    longitude = sighting.longitude,
                    sourceCredit = "ગુજરાત વન વિભાગ (PBR Field Photo)",
                    syncStatus = SyncStatus.PENDING,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
                dao.upsertPhoto(photo)
                pushPhotoToFirestore(photo)
            }
        }
    }

    suspend fun saveProfile(profile: FloraResearchProfileEntity): Result<FloraResearchProfileEntity> {
        val updated = profile.copy(
            speciesKey = profile.speciesKey.ifBlank {
                FloraKeyNormalizer.buildSpeciesKey(profile.gujaratiName, profile.scientificName)
            },
            syncStatus = SyncStatus.PENDING,
            updatedAtMillis = System.currentTimeMillis()
        )
        dao.upsertProfile(updated)
        return pushProfileToFirestore(updated).map { updated }
    }

    suspend fun saveAiResearchResult(
        profile: FloraResearchProfileEntity,
        research: FloraDeepResearchPayload,
        mergedFields: FloraResearchProfileEntity
    ): Result<FloraResearchProfileEntity> {
        val today = DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso())
        val updated = mergedFields.copy(
            id = profile.id,
            ownerUid = profile.ownerUid,
            speciesKey = profile.speciesKey,
            aiResearchJson = research.copy(lastUpdatedDate = today).toJson(),
            researchLastUpdated = today,
            girGirnarLocalVerified = profile.girGirnarLocalVerified,
            researchVerifiedStatus = "AI_ESTIMATED",
            syncStatus = SyncStatus.PENDING,
            updatedAtMillis = System.currentTimeMillis()
        )
        dao.upsertProfile(updated)
        return pushProfileToFirestore(updated).map { updated }
    }

    suspend fun verifyProfile(profile: FloraResearchProfileEntity, verified: Boolean, verifierName: String): Result<FloraResearchProfileEntity> {
        val updated = profile.copy(
            researchVerifiedStatus = if (verified) "VERIFIED" else "UNVERIFIED",
            researchVerifiedBy = if (verified) verifierName else "",
            girGirnarLocalVerified = verified,
            syncStatus = SyncStatus.PENDING,
            updatedAtMillis = System.currentTimeMillis()
        )
        dao.upsertProfile(updated)
        return pushProfileToFirestore(updated).map { updated }
    }

    suspend fun addPhoto(photo: FloraPhotoEntity): Result<Unit> {
        val id = photo.id.ifBlank { "fph_${UUID.randomUUID().toString().replace("-", "").take(16)}" }
        val entity = photo.copy(id = id, syncStatus = SyncStatus.PENDING, updatedAtMillis = System.currentTimeMillis())
        dao.upsertPhoto(entity)
        return pushPhotoToFirestore(entity)
    }

    suspend fun deletePhoto(photoId: String): Result<Unit> {
        dao.deletePhoto(photoId)
        val firestore = db ?: return Result.success(Unit)
        return try {
            firestore.collection(ForestSharedCollections.FLORA_PHOTOS).document(photoId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "deletePhoto remote error: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun addObservation(obs: FloraFieldObservationEntity): Result<Unit> {
        val id = obs.id.ifBlank { "fobs_${UUID.randomUUID().toString().replace("-", "").take(16)}" }
        val entity = obs.copy(id = id, syncStatus = SyncStatus.PENDING, updatedAtMillis = System.currentTimeMillis())
        dao.upsertObservation(entity)
        return pushObservationToFirestore(entity)
    }

    suspend fun deleteObservation(obsId: String): Result<Unit> {
        dao.deleteObservation(obsId)
        val firestore = db ?: return Result.success(Unit)
        return try {
            firestore.collection(ForestSharedCollections.FLORA_OBSERVATIONS).document(obsId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "deleteObservation remote error: ${e.message}")
            Result.failure(e)
        }
    }

    private suspend fun pushProfileToFirestore(p: FloraResearchProfileEntity): Result<Unit> {
        val payload = mapOf(
            "linkedSightingId" to p.linkedSightingId,
            "speciesKey" to p.speciesKey,
            "gujaratiName" to p.gujaratiName.take(160),
            "englishName" to p.englishName.take(160),
            "scientificName" to p.scientificName.take(160),
            "localName" to p.localName,
            "hindiName" to p.hindiName,
            "sanskritName" to p.sanskritName,
            "family" to p.family.take(120),
            "genus" to p.genus.take(120),
            "speciesEpithet" to p.speciesEpithet,
            "subspecies" to p.subspecies,
            "synonyms" to p.synonyms,
            "nativeStatus" to p.nativeStatus,
            "taxonomicClassification" to p.taxonomicClassification,
            "treeType" to p.treeType,
            "heightRange" to p.heightRange,
            "trunkDiameter" to p.trunkDiameter,
            "girth" to p.girth,
            "avgAge" to p.avgAge,
            "maxLifespan" to p.maxLifespan,
            "rootStructure" to p.rootStructure,
            "trunkStructure" to p.trunkStructure,
            "barkDesc" to p.barkDesc,
            "leafShape" to p.leafShape,
            "leafSize" to p.leafSize,
            "leafArrangement" to p.leafArrangement,
            "flowerStructure" to p.flowerStructure,
            "fruitStructure" to p.fruitStructure,
            "seedStructure" to p.seedStructure,
            "growthRate" to p.growthRate,
            "indiaDistribution" to p.indiaDistribution,
            "gujaratDistribution" to p.gujaratDistribution,
            "saurashtraDistribution" to p.saurashtraDistribution,
            "girGirnarAvailability" to p.girGirnarAvailability,
            "girGirnarLocalVerified" to p.girGirnarLocalVerified,
            "naturalHabitat" to p.naturalHabitat,
            "forestType" to p.forestType,
            "soilType" to p.soilType,
            "soilPh" to p.soilPh,
            "rainfallReq" to p.rainfallReq,
            "tempTolerance" to p.tempTolerance,
            "altitudeRange" to p.altitudeRange,
            "waterReq" to p.waterReq,
            "droughtTolerance" to p.droughtTolerance,
            "phenologyJson" to p.phenologyJson.take(2000),
            "carbonSequestration" to p.carbonSequestration,
            "erosionControl" to p.erosionControl,
            "soilFertility" to p.soilFertility,
            "pollinationValue" to p.pollinationValue,
            "beeImportance" to p.beeImportance,
            "butterflyImportance" to p.butterflyImportance,
            "birdUse" to p.birdUse,
            "mammalUse" to p.mammalUse,
            "wildlifeRelations" to p.wildlifeRelations,
            "biodiversityRole" to p.biodiversityRole,
            "ayurvedicUse" to p.ayurvedicUse,
            "traditionalUse" to p.traditionalUse,
            "leafUse" to p.leafUse,
            "barkUse" to p.barkUse,
            "rootUse" to p.rootUse,
            "flowerUse" to p.flowerUse,
            "fruitSeedUse" to p.fruitSeedUse,
            "timberUse" to p.timberUse,
            "economicImportance" to p.economicImportance,
            "medicinalReferences" to p.medicinalReferences,
            "iucnStatus" to p.iucnStatus,
            "citesStatus" to p.citesStatus,
            "rarityStatus" to p.rarityStatus,
            "endemicStatus" to p.endemicStatus,
            "mainThreats" to p.mainThreats,
            "diseasesPests" to p.diseasesPests,
            "naturalRegeneration" to p.naturalRegeneration,
            "conservationMethods" to p.conservationMethods,
            "afforestationUse" to p.afforestationUse,
            "aiResearchJson" to p.aiResearchJson.take(58000),
            "researchLastUpdated" to p.researchLastUpdated,
            "researchVerifiedStatus" to p.researchVerifiedStatus.take(30),
            "researchVerifiedBy" to p.researchVerifiedBy,
            "updatedAtMillis" to p.updatedAtMillis
        )
        val res = com.example.data.remote.SafeFirestoreWrite.safeFirestoreWrite(
            context = appContext,
            db = db,
            collection = ForestSharedCollections.FLORA_PROFILES,
            docId = p.id,
            rawData = payload,
            isCreate = false,
            moduleLabel = "વનસ્પતિ જ્ઞાનકોશ",
            useMerge = true,
            includeOwnerUidOnMerge = false
        )
        return res.onSuccess {
            dao.updateProfileSync(p.id, SyncStatus.SYNCED)
        }.onFailure { e ->
            Log.w(TAG, "pushProfileToFirestore failed: ${e.message}")
            dao.updateProfileSync(p.id, SyncStatus.PENDING)
        }
    }

    private suspend fun pushPhotoToFirestore(photo: FloraPhotoEntity): Result<Unit> {
        val payload = mapOf(
            "treeId" to photo.treeId,
            "photoCategory" to photo.photoCategory,
            "photoSourceType" to photo.photoSourceType,
            "imagePath" to photo.imagePath.take(800),
            "description" to photo.description.take(1000),
            "uploaderName" to photo.uploaderName.take(120),
            "capturedDate" to photo.capturedDate,
            "latitude" to photo.latitude,
            "longitude" to photo.longitude,
            "sourceCredit" to photo.sourceCredit.take(300),
            "createdAtMillis" to photo.createdAtMillis,
            "updatedAtMillis" to photo.updatedAtMillis
        )
        val res = com.example.data.remote.SafeFirestoreWrite.safeFirestoreWrite(
            context = appContext,
            db = db,
            collection = ForestSharedCollections.FLORA_PHOTOS,
            docId = photo.id,
            rawData = payload,
            isCreate = false,
            moduleLabel = "વનસ્પતિ ફોટો",
            useMerge = true,
            includeOwnerUidOnMerge = false
        )
        return res.onSuccess {
            dao.updatePhotoSync(photo.id, SyncStatus.SYNCED)
        }.onFailure { e ->
            Log.w(TAG, "pushPhotoToFirestore failed: ${e.message}")
            dao.updatePhotoSync(photo.id, SyncStatus.PENDING)
        }
    }

    private suspend fun pushObservationToFirestore(obs: FloraFieldObservationEntity): Result<Unit> {
        val payload = mapOf(
            "treeId" to obs.treeId,
            "latitude" to obs.latitude,
            "longitude" to obs.longitude,
            "date" to obs.date,
            "time" to obs.time,
            "beat" to obs.beat.take(120),
            "observerName" to obs.observerName.take(120),
            "treeCount" to obs.treeCount.coerceIn(1, 50000),
            "treeCondition" to obs.treeCondition,
            "approxHeight" to obs.approxHeight,
            "girth" to obs.girth,
            "photoPath" to obs.photoPath,
            "locationDesc" to obs.locationDesc.take(500),
            "remarks" to obs.remarks.take(1500),
            "createdAtMillis" to obs.createdAtMillis,
            "updatedAtMillis" to obs.updatedAtMillis
        )
        val res = com.example.data.remote.SafeFirestoreWrite.safeFirestoreWrite(
            context = appContext,
            db = db,
            collection = ForestSharedCollections.FLORA_OBSERVATIONS,
            docId = obs.id,
            rawData = payload,
            isCreate = false,
            defaultBeat = obs.beat,
            moduleLabel = "વનસ્પતિ અવલોકન",
            useMerge = true,
            includeOwnerUidOnMerge = false
        )
        return res.onSuccess {
            dao.updateObservationSync(obs.id, SyncStatus.SYNCED)
        }.onFailure { e ->
            Log.w(TAG, "pushObservationToFirestore failed: ${e.message}")
            dao.updateObservationSync(obs.id, SyncStatus.PENDING)
        }
    }

    companion object {
        private const val TAG = "FloraEncyclopediaRepo"
    }
}
