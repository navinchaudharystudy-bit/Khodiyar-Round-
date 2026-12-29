package com.example.data.repository

import android.util.Log
import com.example.data.local.*
import com.example.data.model.UserRole
import com.example.data.preferences.UserSessionPreferences
import com.example.data.remote.formatFirestoreErrorGujarati
import com.example.util.SmartPatrolEngine
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages live Firestore addSnapshotListener (onSnapshot) subscriptions across all
 * shared global top-level collections (`staff`, `attendance`, `diary`, `waterpoints`,
 * `sightings`, etc.) so edits made on ANY device propagate instantly to ALL other
 * signed-in devices — without silently swallowing permission or network errors.
 */
class ForestRealtimeSyncManager(
    private val dao: ForestDao,
    private val db: FirebaseFirestore?,
    private val prefs: UserSessionPreferences
) {
    private val TAG = "RealtimeSync"
    private val registrations = mutableListOf<ListenerRegistration>()
    private val collectionErrors = ConcurrentHashMap<String, String>()
    private var activeUid: String? = null

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _cloudStaffCount = MutableStateFlow<Int?>(null)
    val cloudStaffCount: StateFlow<Int?> = _cloudStaffCount.asStateFlow()

    private val _lastListenerError = MutableStateFlow<String?>(null)
    val lastListenerError: StateFlow<String?> = _lastListenerError.asStateFlow()

    private val _lastSnapshotTimeMillis = MutableStateFlow(0L)
    val lastSnapshotTimeMillis: StateFlow<Long> = _lastSnapshotTimeMillis.asStateFlow()

    fun updateCloudStaffCount(count: Int) {
        _cloudStaffCount.value = count.coerceAtLeast(0)
    }

    fun clearErrorIfCollectionMatches(collection: String) {
        collectionErrors.remove(collection)
        _lastListenerError.value = collectionErrors.values.firstOrNull()
    }

    private fun reportListenerError(collection: String, label: String, error: Throwable) {
        val formatted = formatFirestoreErrorGujarati(error, "લાઇવ સિંક ($label • /$collection)")
        Log.e(TAG, "Listener error on /$collection: ${error.message}", error)
        collectionErrors[collection] = formatted
        _lastListenerError.value = formatted
    }

    @Synchronized
    fun start(uid: String, scope: CoroutineScope) {
        val firestore = db ?: run {
            _lastListenerError.value = "Firestore ઉપલબ્ધ નથી — લોકલ મોડ અથવા Firebase સેટઅપ તપાસો."
            return
        }
        if (uid.isBlank() || uid == UserSessionPreferences.LOCAL_MODE_UID) return
        if (activeUid == uid && registrations.isNotEmpty()) return

        stop()
        activeUid = uid
        collectionErrors.clear()
        _lastListenerError.value = null

        val userDoc = firestore.collection(ForestSharedCollections.USERS).document(uid)

        fun tsMillis(doc: DocumentSnapshot, key: String): Long =
            doc.getTimestamp(key, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
                ?: System.currentTimeMillis()

        // 0. User profile live sync (per-user path /users/{uid})
        registrations += userDoc.addSnapshotListener { snap, err ->
            if (err != null) {
                reportListenerError("users/$uid", "પ્રોફાઇલ", err)
                return@addSnapshotListener
            }
            clearErrorIfCollectionMatches("users/$uid")
            if (snap == null || !snap.exists() || snap.metadata.hasPendingWrites()) return@addSnapshotListener
            scope.launch(Dispatchers.IO) {
                val role = UserRole.safeValueOf(snap.getString("role"))
                prefs.saveProfile(
                    displayName = snap.getString("displayName").orEmpty(),
                    role = role,
                    assignedBeat = snap.getString("assignedBeat") ?: role.defaultBeat,
                    mobileNumber = snap.getString("mobileNumber").orEmpty(),
                    foresterPhone = snap.getString("foresterPhone").orEmpty(),
                    rfoPhone = snap.getString("rfoPhone").orEmpty()
                )
            }
        }

        // Helper for shared top-level collection listeners with visible error reporting
        fun listenCollection(
            collectionName: String,
            label: String,
            onSnapshotSize: ((Int) -> Unit)? = null,
            onUpsert: suspend (DocumentSnapshot, Long, Long) -> Unit,
            onDelete: (suspend (String) -> Unit)? = null
        ) {
            val reg = firestore.collection(collectionName).addSnapshotListener { snapshot, error ->
                if (error != null) {
                    reportListenerError(collectionName, label, error)
                    return@addSnapshotListener
                }
                clearErrorIfCollectionMatches(collectionName)
                if (snapshot == null) return@addSnapshotListener

                onSnapshotSize?.invoke(snapshot.size())
                _lastSnapshotTimeMillis.value = System.currentTimeMillis()

                val changes = snapshot.documentChanges
                if (changes.isEmpty()) return@addSnapshotListener
                scope.launch(Dispatchers.IO) {
                    for (change in changes) {
                        val doc = change.document
                        // Skip only the single document whose write is still unconfirmed locally
                        if (doc.metadata.hasPendingWrites()) continue
                        when (change.type) {
                            DocumentChange.Type.ADDED, DocumentChange.Type.MODIFIED -> {
                                val created = tsMillis(doc, "createdAt")
                                val updated = tsMillis(doc, "updatedAt")
                                runCatching { onUpsert(doc, created, updated) }
                                    .onFailure {
                                        val msg = "લોકલ અપડેટ ભૂલ (/$collectionName/${doc.id}): ${it.message}"
                                        Log.e(TAG, msg, it)
                                        collectionErrors[collectionName] = msg
                                        _lastListenerError.value = msg
                                    }
                            }
                            DocumentChange.Type.REMOVED -> {
                                if (onDelete != null) {
                                    runCatching { onDelete(doc.id) }
                                        .onFailure { Log.w(TAG, "Delete failed $collectionName/${doc.id}: ${it.message}") }
                                }
                            }
                        }
                    }
                }
            }
            registrations += reg
        }

        // 1. Shared Global Staff / Employees (/staff)
        listenCollection(
            collectionName = ForestSharedCollections.STAFF,
            label = "સ્ટાફ",
            onSnapshotSize = { size -> _cloudStaffCount.value = size },
            onUpsert = { doc, created, updated ->
                val local = dao.getEmployeeById(doc.id)
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                dao.upsertEmployee(
                    EmployeeEntity(
                        id = doc.id,
                        ownerUid = uid,
                        name = doc.getString("name").orEmpty(),
                        mobileNumber = doc.getString("mobileNumber").orEmpty(),
                        staffType = doc.getString("staffType") ?: "PERMANENT",
                        postOrBeat = doc.getString("postOrBeat").orEmpty(),
                        designation = local?.designation.orEmpty(),
                        assignedBeat = local?.assignedBeat.orEmpty(),
                        employeeCode = local?.employeeCode.orEmpty(),
                        assignedDuty = doc.getString("assignedDuty").orEmpty(),
                        customDuties = local?.customDuties.orEmpty(),
                        joinDate = doc.getString("joinDate").orEmpty(),
                        currentBeatJoinDate = local?.currentBeatJoinDate.orEmpty(),
                        retirementDate = local?.retirementDate.orEmpty(),
                        bloodGroup = local?.bloodGroup.orEmpty(),
                        emergencyContactName = local?.emergencyContactName.orEmpty(),
                        emergencyContactPhone = local?.emergencyContactPhone.orEmpty(),
                        dailyWageRate = local?.dailyWageRate ?: 0.0,
                        status = doc.getString("status") ?: "ACTIVE",
                        photoPath = doc.getString("photoPath").orEmpty(),
                        employmentHistory = doc.getString("employmentHistory").orEmpty(),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            },
            onDelete = { docId ->
                dao.deleteEmployee(docId, uid)
            }
        )

        // 2. Attendance (/attendance)
        listenCollection(
            collectionName = ForestSharedCollections.ATTENDANCE,
            label = "હાજરી",
            onUpsert = { doc, created, updated ->
                val local = dao.getAllAttendance(uid).firstOrNull { it.id == doc.id }
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                val rawStatus = doc.getString("status") ?: "P"
                val rawNotes = doc.getString("notes").orEmpty()
                val tagMatch = Regex("^\\[(CL|EL|ML)]\\s*").find(rawNotes)
                val restoredStatus = if (rawStatus == "L" && tagMatch != null) tagMatch.groupValues[1] else rawStatus
                val restoredNotes = if (rawStatus == "L" && tagMatch != null) rawNotes.removePrefix(tagMatch.value) else rawNotes
                dao.upsertAttendance(
                    AttendanceEntity(
                        id = doc.id,
                        ownerUid = uid,
                        employeeId = doc.getString("employeeId").orEmpty(),
                        employeeName = doc.getString("employeeName").orEmpty(),
                        date = doc.getString("date").orEmpty(),
                        status = restoredStatus,
                        dutyAllocation = doc.getString("dutyAllocation").orEmpty(),
                        beat = doc.getString("beat").orEmpty(),
                        notes = restoredNotes,
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            }
        )

        // 3. Daily Diaries (/diary)
        listenCollection(
            collectionName = ForestSharedCollections.DIARY,
            label = "ડાયરી",
            onUpsert = { doc, created, updated ->
                val local = dao.getAllDiaries(uid).firstOrNull { it.id == doc.id }
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                dao.upsertDiary(
                    DailyDiaryEntity(
                        id = doc.id,
                        ownerUid = uid,
                        date = doc.getString("date").orEmpty(),
                        post = doc.getString("post").orEmpty(),
                        employeeName = doc.getString("employeeName").orEmpty(),
                        dutyTime = doc.getString("dutyTime").orEmpty(),
                        patrolRoute = doc.getString("patrolRoute").orEmpty(),
                        patrolStartTime = doc.getString("patrolStartTime").orEmpty(),
                        patrolEndTime = doc.getString("patrolEndTime").orEmpty(),
                        startGps = doc.getString("startGps").orEmpty(),
                        endGps = doc.getString("endGps").orEmpty(),
                        patrolDistanceKm = doc.getDouble("patrolDistanceKm") ?: 0.0,
                        dayWork = doc.getString("dayWork").orEmpty(),
                        wildlifeObservation = doc.getString("wildlifeObservation").orEmpty(),
                        waterPointStatus = doc.getString("waterPointStatus").orEmpty(),
                        fireLineWork = doc.getString("fireLineWork").orEmpty(),
                        feranu = doc.getString("feranu").orEmpty(),
                        otherNotes = doc.getString("otherNotes").orEmpty(),
                        photoPath = doc.getString("photoPath").orEmpty(),
                        workflowStatus = doc.getString("workflowStatus") ?: "DRAFT",
                        reviewedBy = doc.getString("reviewedBy").orEmpty(),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            },
            onDelete = { docId ->
                val local = dao.getAllDiaries(uid).firstOrNull { it.id == docId }
                if (local != null && local.syncStatus == SyncStatus.SYNCED) {
                    dao.deleteDiary(docId, uid)
                }
            }
        )

        // 3b. Digital Diary (/digital_diary)
        listenCollection(
            collectionName = ForestSharedCollections.DIGITAL_DIARY,
            label = "ડિજિટલ ડાયરી",
            onUpsert = { doc, created, updated ->
                val local = dao.getAllDigitalDiaries(uid).firstOrNull { it.id == doc.id }
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                dao.upsertDigitalDiary(
                    DigitalDiaryEntity(
                        id = doc.id,
                        ownerUid = uid,
                        date = doc.getString("date").orEmpty(),
                        time = doc.getString("time").orEmpty(),
                        title = doc.getString("title").orEmpty(),
                        beatOrLocation = doc.getString("beatOrLocation").orEmpty(),
                        content = doc.getString("content").orEmpty(),
                        attachmentsJson = doc.getString("attachmentsJson")?.ifBlank { "[]" } ?: "[]",
                        isPinned = doc.getBoolean("isPinned") ?: false,
                        authorName = doc.getString("authorName").orEmpty(),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            },
            onDelete = { docId ->
                val local = dao.getAllDigitalDiaries(uid).firstOrNull { it.id == docId }
                if (local != null && local.syncStatus == SyncStatus.SYNCED) {
                    dao.deleteDigitalDiary(docId, uid)
                }
            }
        )

        // 4. Patrol Sessions (/patrols)
        listenCollection(
            collectionName = ForestSharedCollections.PATROLS,
            label = "પેટ્રોલિંગ",
            onUpsert = { doc, created, updated ->
                val local = dao.getAllPatrols(uid).firstOrNull { it.id == doc.id }
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                val rawRoute = doc.getString("routePoints") ?: "[]"
                val isSmart = rawRoute.trimStart().startsWith("{")
                val baseEntity = PatrolSessionEntity(
                    id = doc.id,
                    ownerUid = uid,
                    employeeName = doc.getString("employeeName").orEmpty(),
                    beat = doc.getString("beat").orEmpty(),
                    date = doc.getString("date").orEmpty(),
                    startTime = doc.getString("startTime").orEmpty(),
                    endTime = doc.getString("endTime").orEmpty(),
                    distanceKm = doc.getDouble("distanceKm") ?: 0.0,
                    routePoints = rawRoute,
                    status = doc.getString("status") ?: "COMPLETED",
                    notes = doc.getString("notes").orEmpty(),
                    smartDataJson = if (isSmart) rawRoute else local?.smartDataJson.orEmpty(),
                    syncStatus = SyncStatus.SYNCED,
                    createdAtMillis = created,
                    updatedAtMillis = updated
                )
                val finalEntity = if (isSmart) {
                    val rec = SmartPatrolEngine.decodePatrolEntity(baseEntity)
                    baseEntity.copy(
                        role = rec.role,
                        totalDurationMinutes = rec.totalDurationMinutes,
                        coveragePercent = rec.coveragePercent,
                        integrityFlag = rec.integrityFlag,
                        integrityReason = rec.integrityReason
                    )
                } else baseEntity
                dao.upsertPatrol(finalEntity)
            }
        )

        // 5. Wildlife / Biodiversity Sightings (/sightings)
        listenCollection(
            collectionName = ForestSharedCollections.SIGHTINGS,
            label = "જૈવવિવિધતા",
            onUpsert = { doc, created, updated ->
                val local = dao.getAllWildlife(uid).firstOrNull { it.id == doc.id }
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                dao.upsertWildlife(
                    WildlifeSightingEntity(
                        id = doc.id,
                        ownerUid = uid,
                        species = doc.getString("species").orEmpty(),
                        maleCount = (doc.getLong("maleCount") ?: 0L).toInt(),
                        femaleCount = (doc.getLong("femaleCount") ?: 0L).toInt(),
                        cubsCount = (doc.getLong("cubsCount") ?: 0L).toInt(),
                        totalCount = (doc.getLong("totalCount") ?: 0L).toInt(),
                        date = doc.getString("date").orEmpty(),
                        time = doc.getString("time").orEmpty(),
                        location = doc.getString("location").orEmpty(),
                        beat = doc.getString("beat").orEmpty(),
                        latitude = doc.getDouble("latitude") ?: 0.0,
                        longitude = doc.getDouble("longitude") ?: 0.0,
                        observerName = doc.getString("observerName").orEmpty(),
                        behaviour = doc.getString("behaviour").orEmpty(),
                        photoPath = doc.getString("photoPath").orEmpty(),
                        videoPath = doc.getString("videoPath").orEmpty(),
                        notes = doc.getString("notes").orEmpty(),
                        aiAnalysis = doc.getString("aiAnalysis").orEmpty(),
                        restrictedLocation = doc.getBoolean("restrictedLocation") ?: false,
                        entryCategory = doc.getString("entryCategory") ?: "ANIMALS",
                        scientificName = doc.getString("scientificName").orEmpty(),
                        leavesDesc = doc.getString("leavesDesc").orEmpty(),
                        trunkBarkDesc = doc.getString("trunkBarkDesc").orEmpty(),
                        flowerDesc = doc.getString("flowerDesc").orEmpty(),
                        fruitSeedDesc = doc.getString("fruitSeedDesc").orEmpty(),
                        floweringMonths = doc.getString("floweringMonths").orEmpty(),
                        fruitingMonths = doc.getString("fruitingMonths").orEmpty(),
                        medicinalValue = doc.getString("medicinalValue").orEmpty(),
                        wildlifeUse = doc.getString("wildlifeUse").orEmpty(),
                        conservationStatus = doc.getString("conservationStatus").orEmpty(),
                        leafPhotoPath = doc.getString("leafPhotoPath").orEmpty(),
                        trunkPhotoPath = doc.getString("trunkPhotoPath").orEmpty(),
                        flowerPhotoPath = doc.getString("flowerPhotoPath").orEmpty(),
                        fruitPhotoPath = doc.getString("fruitPhotoPath").orEmpty(),
                        estimatedAge = doc.getString("estimatedAge").orEmpty(),
                        physicalCondition = doc.getString("physicalCondition").orEmpty(),
                        habitat = doc.getString("habitat").orEmpty(),
                        indirectSigns = doc.getString("indirectSigns").orEmpty(),
                        englishName = doc.getString("englishName").orEmpty(),
                        fieldIdMarks = doc.getString("fieldIdMarks").orEmpty(),
                        safetyBadge = doc.getString("safetyBadge") ?: "COMMON",
                        ecologicalUse = doc.getString("ecologicalUse").orEmpty(),
                        seasonality = doc.getString("seasonality").orEmpty(),
                        verificationStatus = doc.getString("verificationStatus") ?: "PENDING",
                        verifiedBy = doc.getString("verifiedBy").orEmpty(),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            },
            onDelete = { docId ->
                val local = dao.getAllWildlife(uid).firstOrNull { it.id == docId }
                if (local != null && local.syncStatus == SyncStatus.SYNCED) {
                    dao.deleteWildlife(docId, uid)
                }
            }
        )

        // 6. Water Points (/waterpoints)
        listenCollection(
            collectionName = ForestSharedCollections.WATERPOINTS,
            label = "વોટર પોઈન્ટ",
            onUpsert = { doc, created, updated ->
                val local = dao.getAllWaterPoints(uid).firstOrNull { it.id == doc.id }
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                dao.upsertWaterPoint(
                    WaterPointEntity(
                        id = doc.id,
                        ownerUid = uid,
                        name = doc.getString("name").orEmpty(),
                        beat = doc.getString("beat").orEmpty(),
                        latitude = doc.getDouble("latitude") ?: 0.0,
                        longitude = doc.getDouble("longitude") ?: 0.0,
                        waterLevel = doc.getString("waterLevel") ?: "FULL",
                        inspectionDate = doc.getString("inspectionDate").orEmpty(),
                        inspectorName = doc.getString("inspectorName").orEmpty(),
                        photoPath = doc.getString("photoPath").orEmpty(),
                        notes = doc.getString("notes").orEmpty(),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            }
        )

        // 7. Water Inspections (/water_inspections)
        listenCollection(
            collectionName = ForestSharedCollections.WATER_INSPECTIONS,
            label = "પાણી તપાસ",
            onUpsert = { doc, created, updated ->
                val local = dao.getAllWaterInspections(uid).firstOrNull { it.id == doc.id }
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                dao.upsertWaterInspection(
                    WaterInspectionEntity(
                        id = doc.id,
                        ownerUid = uid,
                        waterPointId = doc.getString("waterPointId").orEmpty(),
                        waterPointName = doc.getString("waterPointName").orEmpty(),
                        beat = doc.getString("beat").orEmpty(),
                        waterLevel = doc.getString("waterLevel") ?: "FULL",
                        inspectionDate = doc.getString("inspectionDate").orEmpty(),
                        inspectorName = doc.getString("inspectorName").orEmpty(),
                        photoPath = doc.getString("photoPath").orEmpty(),
                        notes = doc.getString("notes").orEmpty(),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            }
        )

        // 8. Naka Records (/naka_records)
        listenCollection(
            collectionName = ForestSharedCollections.NAKA_RECORDS,
            label = "નાકા રજીસ્ટર",
            onUpsert = { doc, created, updated ->
                val local = dao.getAllNakaRecords(uid).firstOrNull { it.id == doc.id }
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                dao.upsertNakaRecord(
                    NakaRecordEntity(
                        id = doc.id,
                        ownerUid = uid,
                        date = doc.getString("date").orEmpty(),
                        time = doc.getString("time").orEmpty(),
                        vehicleNumber = doc.getString("vehicleNumber").orEmpty(),
                        vehicleType = doc.getString("vehicleType").orEmpty(),
                        visitorCount = (doc.getLong("visitorCount") ?: 0L).toInt(),
                        visitPurpose = doc.getString("visitPurpose").orEmpty(),
                        entryTime = doc.getString("entryTime").orEmpty(),
                        exitTime = doc.getString("exitTime").orEmpty(),
                        suspiciousActivity = doc.getBoolean("suspiciousActivity") ?: false,
                        photoPath = doc.getString("photoPath").orEmpty(),
                        notes = doc.getString("notes").orEmpty(),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            }
        )

        // 9. Incidents / POR (/incidents)
        listenCollection(
            collectionName = ForestSharedCollections.INCIDENTS,
            label = "ઘટના/POR",
            onUpsert = { doc, created, updated ->
                val local = dao.getAllIncidents(uid).firstOrNull { it.id == doc.id }
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                dao.upsertIncident(
                    IncidentEntity(
                        id = doc.id,
                        ownerUid = uid,
                        incidentType = doc.getString("incidentType").orEmpty(),
                        dateTime = doc.getString("dateTime").orEmpty(),
                        location = doc.getString("location").orEmpty(),
                        latitude = doc.getDouble("latitude") ?: 0.0,
                        longitude = doc.getDouble("longitude") ?: 0.0,
                        details = doc.getString("details").orEmpty(),
                        vehiclePersonDetails = doc.getString("vehiclePersonDetails").orEmpty(),
                        photoPath = doc.getString("photoPath").orEmpty(),
                        preliminaryAction = doc.getString("preliminaryAction").orEmpty(),
                        reportingStaff = doc.getString("reportingStaff").orEmpty(),
                        recordCategory = doc.getString("recordCategory") ?: "PRELIMINARY",
                        porNumber = doc.getString("porNumber").orEmpty(),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            }
        )

        // 10. SOS Alerts (/sos_alerts)
        listenCollection(
            collectionName = ForestSharedCollections.SOS_ALERTS,
            label = "SOS એલર્ટ",
            onUpsert = { doc, created, updated ->
                val local = dao.getAllSosAlerts(uid).firstOrNull { it.id == doc.id }
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                dao.upsertSosAlert(
                    SosAlertEntity(
                        id = doc.id,
                        ownerUid = uid,
                        category = doc.getString("category").orEmpty(),
                        dateTime = doc.getString("dateTime").orEmpty(),
                        latitude = doc.getDouble("latitude") ?: 0.0,
                        longitude = doc.getDouble("longitude") ?: 0.0,
                        reportingStaff = doc.getString("reportingStaff").orEmpty(),
                        photoPath = doc.getString("photoPath").orEmpty(),
                        message = doc.getString("message").orEmpty(),
                        status = doc.getString("status") ?: "CREATED",
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            }
        )

        // 11. Tasks (/tasks)
        listenCollection(
            collectionName = ForestSharedCollections.TASKS,
            label = "ટાસ્ક",
            onUpsert = { doc, created, updated ->
                val local = dao.getAllTasks(uid).firstOrNull { it.id == doc.id }
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                dao.upsertTask(
                    ForestTaskEntity(
                        id = doc.id,
                        ownerUid = uid,
                        title = doc.getString("title").orEmpty(),
                        description = doc.getString("description").orEmpty(),
                        category = doc.getString("category").orEmpty(),
                        assignedTo = doc.getString("assignedTo").orEmpty(),
                        beat = doc.getString("beat").orEmpty(),
                        dueDate = doc.getString("dueDate").orEmpty(),
                        priority = doc.getString("priority") ?: "MEDIUM",
                        status = doc.getString("status") ?: "PENDING",
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            }
        )

        // 12. Documents (/documents)
        listenCollection(
            collectionName = ForestSharedCollections.DOCUMENTS,
            label = "દસ્તાવેજ",
            onUpsert = { doc, created, updated ->
                val local = dao.getAllDocuments(uid).firstOrNull { it.id == doc.id }
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                val remotePath = doc.getString("filePath").orEmpty()
                val keepLocalPath = local?.filePath?.takeIf { it.isNotBlank() && java.io.File(it).exists() } ?: remotePath
                val remotePdfName = doc.getString("pdfName").orEmpty()
                val remotePdfSize = doc.getLong("pdfSizeBytes") ?: 0L
                val rawSummary = doc.getString("assetSummaryJson").orEmpty().ifBlank { local?.assetSummaryJson.orEmpty() }
                val mergedSummary = com.example.util.DocumentVaultHelper.mergeRemoteDownloadUrlIntoSummary(
                    rawSummaryJson = rawSummary,
                    topLevelDownloadUrl = doc.getString("downloadURL").orEmpty(),
                    fallbackPdfName = remotePdfName,
                    fallbackPdfSize = remotePdfSize
                )
                dao.upsertDocument(
                    ForestDocumentEntity(
                        id = doc.id,
                        ownerUid = uid,
                        title = doc.getString("title").orEmpty(),
                        category = doc.getString("category").orEmpty(),
                        docNumber = doc.getString("docNumber").orEmpty(),
                        date = doc.getString("date").orEmpty(),
                        filePath = keepLocalPath,
                        notes = doc.getString("notes").orEmpty(),
                        customCategory = doc.getString("customCategory").orEmpty(),
                        beat = doc.getString("beat").orEmpty(),
                        isPinned = doc.getBoolean("isPinned") ?: false,
                        pdfName = remotePdfName,
                        pdfSizeBytes = remotePdfSize,
                        photoPathsJson = local?.photoPathsJson ?: "[]",
                        assetSummaryJson = mergedSummary,
                        folderId = doc.getString("folderId")?.takeIf { it.isNotBlank() },
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            }
        )

        // 12b. Vault Folders (/vault_folders)
        listenCollection(
            collectionName = ForestSharedCollections.VAULT_FOLDERS,
            label = "દસ્તાવેજ ફોલ્ડર",
            onUpsert = { doc, created, updated ->
                val local = dao.getAllVaultFolders(uid).firstOrNull { it.id == doc.id }
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                val name = doc.getString("name").orEmpty().trim()
                if (name.isBlank()) return@listenCollection
                dao.upsertVaultFolder(
                    VaultFolderEntity(
                        id = doc.id,
                        ownerUid = uid,
                        name = name,
                        parentId = doc.getString("parentId")?.takeIf { it.isNotBlank() },
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            }
        )

        // 12c. GIS Map Folders (/map_folders)
        listenCollection(
            collectionName = ForestSharedCollections.MAP_FOLDERS,
            label = "GIS ફોલ્ડર",
            onUpsert = { doc, created, updated ->
                val local = dao.getAllMapFolders(uid).firstOrNull { it.id == doc.id }
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                val name = doc.getString("name").orEmpty().trim()
                if (name.isBlank()) return@listenCollection
                dao.upsertMapFolder(
                    MapFolderEntity(
                        id = doc.id,
                        ownerUid = uid,
                        name = name,
                        parentId = doc.getString("parentId")?.takeIf { it.isNotBlank() },
                        colorHex = doc.getString("color")?.takeIf { it.isNotBlank() } ?: "#0B3624",
                        isExpanded = doc.getBoolean("isExpanded") ?: true,
                        isVisible = doc.getBoolean("isVisible") ?: true,
                        sortOrder = (doc.getLong("sortOrder") ?: 0L).toInt(),
                        isDefaultSeed = doc.getBoolean("isDefaultSeed") ?: false,
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            }
        )

        // 12d. GIS Map Layers (/map_layers)
        listenCollection(
            collectionName = ForestSharedCollections.MAP_LAYERS,
            label = "GIS લેયર",
            onUpsert = { doc, created, updated ->
                val local = dao.getAllMapLayers(uid).firstOrNull { it.id == doc.id }
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                val name = doc.getString("name").orEmpty().trim()
                val folderId = doc.getString("folderId").orEmpty().trim()
                if (name.isBlank() || folderId.isBlank()) return@listenCollection
                dao.upsertMapLayer(
                    MapLayerEntity(
                        id = doc.id,
                        ownerUid = uid,
                        folderId = folderId,
                        name = name,
                        fileName = doc.getString("fileName").orEmpty(),
                        sourceType = doc.getString("sourceType")?.takeIf { it.isNotBlank() } ?: "KML",
                        colorHex = doc.getString("color")?.takeIf { it.isNotBlank() } ?: "#D4AF37",
                        isVisible = doc.getBoolean("isVisible") ?: true,
                        placemarkCount = (doc.getLong("placemarkCount") ?: 0L).toInt(),
                        lineCount = (doc.getLong("lineCount") ?: 0L).toInt(),
                        polygonCount = (doc.getLong("polygonCount") ?: 0L).toInt(),
                        featuresJson = doc.getString("featuresJson")?.takeIf { it.isNotBlank() } ?: local?.featuresJson ?: "{}",
                        localRawPath = local?.localRawPath.orEmpty(),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            }
        )

        // 13. Notifications (/notifications)
        listenCollection(
            collectionName = ForestSharedCollections.NOTIFICATIONS,
            label = "નોટિફિકેશન",
            onUpsert = { doc, created, updated ->
                val local = dao.getAllNotifications(uid).firstOrNull { it.id == doc.id }
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > updated) {
                    return@listenCollection
                }
                dao.upsertNotification(
                    FieldNotificationEntity(
                        id = doc.id,
                        ownerUid = uid,
                        title = doc.getString("title").orEmpty(),
                        body = doc.getString("body").orEmpty(),
                        category = doc.getString("category").orEmpty(),
                        dateTime = doc.getString("dateTime").orEmpty(),
                        read = doc.getBoolean("read") ?: false,
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = created,
                        updatedAtMillis = updated
                    )
                )
            }
        )

        _isActive.value = true
    }

    @Synchronized
    fun stop() {
        registrations.forEach { reg ->
            runCatching { reg.remove() }
        }
        registrations.clear()
        collectionErrors.clear()
        activeUid = null
        _isActive.value = false
    }
}
