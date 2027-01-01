package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.local.*
import com.example.data.model.UserRole
import com.example.data.preferences.UserSessionPreferences
import com.example.data.remote.FIRESTORE_HARD_TIMEOUT_MS
import com.example.data.remote.FirebaseConfigInfo
import com.example.data.remote.FirebaseSafeAccess
import com.example.data.remote.FirestoreRestFallback
import com.example.data.remote.FirestoreTimeoutException
import com.example.data.remote.OperationType
import com.example.data.remote.RestCallResult
import com.example.data.remote.extractFirestoreErrorCode
import com.example.data.remote.formatFirestoreErrorGujarati
import com.example.data.remote.handleFirestoreError
import com.example.data.remote.isAuthOrPermissionError
import com.example.data.remote.isTimeoutError
import com.example.data.remote.sanitizeFirestorePayload
import com.example.data.remote.withFirestoreTimeout
import com.example.data.sync.SyncWorkScheduler
import com.example.util.DateTimeHelper
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class SyncProgress(
    val current: Int,
    val total: Int,
    val label: String,
    val transport: String = "SDK"
)

data class SyncSummary(
    val uploadedCount: Int,
    val failedCount: Int,
    val lastError: String? = null,
    val failedDetails: List<String> = emptyList(),
    val usedRestFallback: Boolean = false,
    val checkedCount: Int = uploadedCount + failedCount
)

private class SyncTransportState(
    val config: FirebaseConfigInfo,
    var useRestFallback: Boolean = false,
    var idToken: String? = null,
    var effectiveDatabaseId: String = config.databaseId
)

private sealed interface UpsertResult {
    data object Synced : UpsertResult
    data class Failed(val code: String, val message: String) : UpsertResult
}

class ForestRepository(
    private val context: Context,
    private val dao: ForestDao,
    private val db: FirebaseFirestore?,
    private val prefs: UserSessionPreferences
) {
    constructor(context: Context) : this(
        context = context.applicationContext,
        dao = KhodiyarDatabase.getInstance(context).forestDao(),
        db = FirebaseSafeAccess.firestoreOrNull(context.applicationContext),
        prefs = UserSessionPreferences(context.applicationContext)
    )

    private val _mutationSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    val mutationSignal: SharedFlow<Unit> = _mutationSignal.asSharedFlow()

    fun createRealtimeSyncManager(): ForestRealtimeSyncManager =
        ForestRealtimeSyncManager(dao, db, prefs)

    private fun notifyLocalMutation() {
        SyncWorkScheduler.enqueueSync(context)
        _mutationSignal.tryEmit(Unit)
    }

    suspend fun adoptLocalOfflineRecords(targetUid: String): Int {
        if (targetUid.isBlank() || targetUid == UserSessionPreferences.LOCAL_MODE_UID) return 0
        val oldUid = UserSessionPreferences.LOCAL_MODE_UID
        var total = 0
        total += dao.adoptEmployees(oldUid, targetUid)
        total += dao.adoptAttendance(oldUid, targetUid)
        total += dao.adoptDiaries(oldUid, targetUid)
        total += dao.adoptDigitalDiaries(oldUid, targetUid)
        total += dao.adoptPatrols(oldUid, targetUid)
        total += dao.adoptWildlife(oldUid, targetUid)
        total += dao.adoptWaterPoints(oldUid, targetUid)
        total += dao.adoptWaterInspections(oldUid, targetUid)
        total += dao.adoptNakaRecords(oldUid, targetUid)
        total += dao.adoptIncidents(oldUid, targetUid)
        total += dao.adoptSosAlerts(oldUid, targetUid)
        total += dao.adoptTasks(oldUid, targetUid)
        total += dao.adoptDocuments(oldUid, targetUid)
        total += dao.adoptVaultFolders(oldUid, targetUid)
        total += dao.adoptMapFolders(oldUid, targetUid)
        total += dao.adoptMapLayers(oldUid, targetUid)
        total += dao.adoptNotifications(oldUid, targetUid)
        total += dao.adoptAuditLogs(oldUid, targetUid)
        dao.adoptBeatBoundaries(oldUid, targetUid)
        if (total > 0) {
            notifyLocalMutation()
        }
        return total
    }

    private fun currentAuthUid(): String? = FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid

    private fun requireUid(): String {
        return currentAuthUid()
            ?: throw IllegalStateException("Google Sign-In required before cloud operations.")
    }

    private fun requireDb(): FirebaseFirestore {
        return db ?: throw IllegalStateException("Cloud Firestore is unavailable in Local Mode.")
    }

    private fun nowDateTime(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())

    private fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun sanitizeDocId(rawId: String, prefix: String): String {
        val cleaned = rawId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        return cleaned.ifBlank { newId(prefix) }
    }

    private fun safeDateIso(raw: String): String {
        val parsed = DateTimeHelper.parseFlexibleDateToIso(raw).trim()
        val candidate = parsed.ifBlank { raw.trim() }
        return if (candidate.length in 8..20) candidate else DateTimeHelper.todayIso()
    }

    private fun safeDateTime(raw: String): String {
        val trimmed = raw.trim().take(40)
        return if (trimmed.length >= 8) trimmed else nowDateTime()
    }

    private suspend fun fetchIdToken(forceRefresh: Boolean): String? {
        val user = FirebaseSafeAccess.authOrNull(context)?.currentUser ?: return null
        return try {
            withFirestoreTimeout(10_000L) {
                user.getIdToken(forceRefresh).await()?.token
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun ensureFreshAuthToken(forceRefresh: Boolean): Boolean =
        fetchIdToken(forceRefresh) != null

    // --- Reactive Local Streams (Room Single Source of Truth) ---
    fun observeEmployees(uid: String): Flow<List<EmployeeEntity>> = dao.observeEmployees(uid)
    fun observeAttendance(uid: String): Flow<List<AttendanceEntity>> = dao.observeAttendance(uid)
    fun observeDiaries(uid: String): Flow<List<DailyDiaryEntity>> = dao.observeDiaries(uid)
    fun observeDigitalDiaries(uid: String): Flow<List<DigitalDiaryEntity>> = dao.observeDigitalDiaries(uid)
    fun observePatrols(uid: String): Flow<List<PatrolSessionEntity>> = dao.observePatrols(uid)
    fun observeWildlife(uid: String): Flow<List<WildlifeSightingEntity>> = dao.observeWildlife(uid)
    fun observeWaterPoints(uid: String): Flow<List<WaterPointEntity>> = dao.observeWaterPoints(uid)
    fun observeWaterInspections(uid: String): Flow<List<WaterInspectionEntity>> = dao.observeWaterInspections(uid)
    fun observeNakaRecords(uid: String): Flow<List<NakaRecordEntity>> = dao.observeNakaRecords(uid)
    fun observeIncidents(uid: String): Flow<List<IncidentEntity>> = dao.observeIncidents(uid)
    fun observeSosAlerts(uid: String): Flow<List<SosAlertEntity>> = dao.observeSosAlerts(uid)
    fun observeTasks(uid: String): Flow<List<ForestTaskEntity>> = dao.observeTasks(uid)
    fun observeDocuments(uid: String): Flow<List<ForestDocumentEntity>> = dao.observeDocuments(uid)
    fun observeVaultFolders(uid: String): Flow<List<VaultFolderEntity>> = dao.observeVaultFolders(uid)
    fun observeMapFolders(uid: String): Flow<List<MapFolderEntity>> = dao.observeMapFolders(uid)
    fun observeMapLayers(uid: String): Flow<List<MapLayerEntity>> = dao.observeMapLayers(uid)
    fun observeNotifications(uid: String): Flow<List<FieldNotificationEntity>> = dao.observeNotifications(uid)
    fun observeAuditLogs(uid: String): Flow<List<AuditLogEntity>> = dao.observeAuditLogs(uid)
    fun observeBeatBoundaries(uid: String): Flow<List<BeatBoundaryEntity>> = dao.observeBeatBoundaries(uid)
    fun observePendingSyncCount(uid: String): Flow<Int> = dao.observePendingSyncCount(uid)
    fun observeFailedSyncCount(uid: String): Flow<Int> = dao.observeFailedSyncCount(uid)

    // --- Profile Sync ---
    suspend fun saveUserProfile(
        uid: String,
        displayName: String,
        role: UserRole,
        assignedBeat: String,
        mobileNumber: String,
        foresterPhone: String,
        rfoPhone: String
    ): Result<Unit> {
        prefs.saveProfile(displayName, role, assignedBeat, mobileNumber, foresterPhone, rfoPhone)
        logAudit(uid, "PROFILE_UPDATE", "PROFILE", displayName, role.gujaratiTitle, "પ્રોફાઇલ અને ભૂમિકા અપડેટ: ${role.gujaratiTitle}")
        if (uid == UserSessionPreferences.LOCAL_MODE_UID) {
            return Result.success(Unit)
        }
        val authRes = com.example.data.remote.SafeFirestoreWrite.ensureAuthenticatedAndFreshToken(context, forceRefresh = true)
        val (user, _) = authRes.getOrElse { return Result.failure(it) }
        check(user.uid == uid)
        val safeName = displayName.trim().ifBlank { role.gujaratiTitle }.take(120)
        val safeBeat = assignedBeat.trim().ifBlank { com.example.data.remote.SafeFirestoreWrite.DEFAULT_BEAT_NAME_GU }.take(80)
        val isSuperAdmin = com.example.data.model.RbacPolicy.isSuperAdminEmail(user.email)
        val profileData = mapOf(
            "userId" to uid,
            "uid" to uid,
            "email" to user.email.orEmpty().trim().take(200),
            "displayName" to safeName,
            "name" to safeName,
            "role" to role.name,
            "status" to if (isSuperAdmin) "approved" else "active",
            "assignedBeat" to safeBeat,
            "beatName" to safeBeat,
            "mobileNumber" to mobileNumber.trim().take(20),
            "foresterPhone" to foresterPhone.trim().take(20),
            "rfoPhone" to rfoPhone.trim().take(20)
        )
        return com.example.data.remote.SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = db,
            collection = ForestSharedCollections.USERS,
            docId = uid,
            rawData = profileData,
            isCreate = false,
            defaultBeat = safeBeat,
            moduleLabel = "પ્રોફાઇલ",
            useMerge = true,
            includeOwnerUidOnMerge = false,
            forceRefreshToken = false
        )
    }

    // --- Offline-First Mutations (Write to Room first, schedule WorkManager sync) ---

    suspend fun saveEmployee(entity: EmployeeEntity, actorName: String, actorRole: String) {
        val now = System.currentTimeMillis()
        val id = entity.id.ifBlank { newId("emp") }
        val existing = if (entity.id.isNotBlank()) dao.getEmployeeById(entity.id) else null
        val todayIso = DateTimeHelper.todayIso()
        val todayDisplay = DateTimeHelper.formatDisplayDate(todayIso)

        val newDesignation = entity.effectiveDesignation().trim()
        val newBeat = entity.effectiveBeat().trim()
        val packedPostOrBeat = "$newDesignation • $newBeat".take(100)

        val normalizedJoin = DateTimeHelper.parseFlexibleDateToIso(entity.joinDate).ifBlank { entity.joinDate.trim() }
        val rawBeatJoin = DateTimeHelper.parseFlexibleDateToIso(entity.currentBeatJoinDate).ifBlank { entity.currentBeatJoinDate.trim() }
        val normalizedRetirement = DateTimeHelper.parseFlexibleDateToIso(entity.retirementDate).ifBlank { entity.retirementDate.trim() }

        var updatedHistory = entity.employmentHistory.trim()
        var effectiveBeatJoinDate = rawBeatJoin.ifBlank { normalizedJoin }

        if (existing != null) {
            val oldDesignation = existing.effectiveDesignation().trim()
            val oldBeat = existing.effectiveBeat().trim()
            val beatChanged = !oldBeat.equals(newBeat, ignoreCase = true)
            val postChanged = !oldDesignation.equals(newDesignation, ignoreCase = true)
            if (beatChanged || postChanged) {
                val fromRaw = existing.currentBeatJoinDate.ifBlank { existing.joinDate }
                val fromDisplay = DateTimeHelper.displayDateOrDash(fromRaw)
                val duration = if (fromRaw.isNotBlank()) {
                    DateTimeHelper.calculateDaysBetweenLabel(fromRaw, todayIso)
                } else "-"
                val entry = "બદલી: $oldDesignation ($oldBeat) → $newDesignation ($newBeat) • $fromDisplay થી $todayDisplay (સમય: $duration) [$actorName]"
                updatedHistory = buildString {
                    if (updatedHistory.isNotBlank()) appendLine(updatedHistory)
                    append(entry)
                }
                if (beatChanged && rawBeatJoin == existing.currentBeatJoinDate.trim()) {
                    effectiveBeatJoinDate = todayIso
                }
            }
        }

        val toSave = entity.copy(
            id = id,
            designation = newDesignation,
            assignedBeat = newBeat,
            postOrBeat = packedPostOrBeat,
            joinDate = normalizedJoin,
            currentBeatJoinDate = effectiveBeatJoinDate,
            retirementDate = normalizedRetirement,
            employmentHistory = updatedHistory,
            syncStatus = SyncStatus.PENDING,
            updatedAtMillis = now
        )
        dao.upsertEmployee(toSave)
        logAudit(toSave.ownerUid, "SAVE_EMPLOYEE", "STAFF", actorName, actorRole, "${toSave.name} ($packedPostOrBeat) - ${toSave.status}")
        notifyLocalMutation()
    }

    suspend fun saveEmployeeAndPush(entity: EmployeeEntity, actorName: String, actorRole: String): Result<Unit> {
        val id = entity.id.ifBlank { newId("emp") }
        saveEmployee(entity.copy(id = id), actorName, actorRole)
        val saved = dao.getEmployeeById(id) ?: return Result.success(Unit)
        return pushEmployeeDirect(saved.ownerUid, saved)
    }

    suspend fun deleteEmployee(uid: String, id: String, empName: String, actorName: String, actorRole: String): Result<Unit> {
        dao.deleteEmployee(id, uid)
        logAudit(uid, "DELETE_EMPLOYEE", "STAFF", actorName, actorRole, "કર્મચારી કાઢી નાખ્યા: $empName ($id)")
        if (uid == UserSessionPreferences.LOCAL_MODE_UID || currentAuthUid() == null || db == null) {
            return Result.success(Unit)
        }
        return try {
            val currentUid = requireUid()
            check(currentUid == uid) { "Authenticated user mismatch." }
            withFirestoreTimeout(FIRESTORE_HARD_TIMEOUT_MS) {
                requireDb().collection(ForestSharedCollections.STAFF).document(id).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ForestSharedCollections.docPath(ForestSharedCollections.STAFF, id))
            Result.failure(e)
        }
    }

    private fun buildEmployeePayloads(uid: String, e: EmployeeEntity): Pair<Map<String, Any>, Map<String, Any>> {
        val allowedStaffTypes = setOf("PERMANENT", "TEMPORARY")
        val allowedEmpStatuses = setOf("ACTIVE", "INACTIVE")
        val safeJoin = DateTimeHelper.parseFlexibleDateToIso(e.joinDate)
            .ifBlank { e.joinDate.trim() }
            .ifBlank { DateTimeHelper.todayIso() }
            .take(30)
        val update = mapOf(
            "name" to e.name.trim().ifBlank { "વન કર્મચારી" }.take(120),
            "mobileNumber" to e.mobileNumber.trim().take(25),
            "staffType" to if (e.staffType in allowedStaffTypes) e.staffType else "PERMANENT",
            "postOrBeat" to e.postOrBeat.trim().ifBlank { "${e.effectiveDesignation()} • ${e.effectiveBeat()}" }.take(100),
            "assignedDuty" to e.assignedDuty.trim().take(1500),
            "joinDate" to safeJoin,
            "status" to if (e.status in allowedEmpStatuses) e.status else "ACTIVE",
            "photoPath" to e.photoPath.trim().take(500),
            "employmentHistory" to e.employmentHistory.trim().take(2000),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf("ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp())
        return create to update
    }

    suspend fun pushEmployeeDirect(uid: String, e: EmployeeEntity): Result<Unit> {
        if (uid == UserSessionPreferences.LOCAL_MODE_UID || currentAuthUid() == null || db == null) {
            return Result.success(Unit)
        }
        return try {
            val currentUid = requireUid()
            check(currentUid == uid) { "Authenticated user mismatch." }
            val transportState = SyncTransportState(
                config = FirebaseSafeAccess.getConfigInfo(context),
                idToken = fetchIdToken(forceRefresh = false)
            )
            val (create, update) = buildEmployeePayloads(uid, e)
            when (val res = upsertFirestoreDoc(uid, ForestSharedCollections.STAFF, e.id, create, update, moduleLabel = "સ્ટાફ", transportState = transportState)) {
                is UpsertResult.Synced -> {
                    dao.updateEmployeeSync(e.id, SyncStatus.SYNCED)
                    Result.success(Unit)
                }
                is UpsertResult.Failed -> {
                    dao.updateEmployeeSync(e.id, SyncStatus.FAILED)
                    Result.failure(Exception(res.message))
                }
            }
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            dao.updateEmployeeSync(e.id, SyncStatus.FAILED)
            val msg = formatFirestoreErrorGujarati(ex, "સ્ટાફ")
            handleFirestoreError(ex, OperationType.WRITE, ForestSharedCollections.docPath(ForestSharedCollections.STAFF, e.id))
            Result.failure(Exception(msg, ex))
        }
    }

    suspend fun markAttendance(
        uid: String,
        employee: EmployeeEntity,
        date: String,
        status: String,
        dutyAllocation: String,
        notes: String,
        actorName: String,
        actorRole: String
    ) {
        // Deterministic unique ID per employee + date prevents duplicates across Room & Firestore
        val safeEmpId = employee.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val safeDate = date.replace(Regex("[^0-9-]"), "")
        val uniqueId = "${safeEmpId}_${safeDate}".take(120)
        val now = System.currentTimeMillis()
        val record = AttendanceEntity(
            id = uniqueId,
            ownerUid = uid,
            employeeId = employee.id,
            employeeName = employee.name,
            date = date,
            status = status,
            dutyAllocation = dutyAllocation,
            beat = employee.effectiveBeat(),
            notes = notes,
            syncStatus = SyncStatus.PENDING,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        dao.upsertAttendance(record)
        logAudit(uid, "ATTENDANCE", "ATTENDANCE", actorName, actorRole, "${employee.name}: $date ($status)")
        notifyLocalMutation()
    }

    suspend fun markAttendanceAndPush(
        uid: String,
        employee: EmployeeEntity,
        date: String,
        status: String,
        dutyAllocation: String,
        notes: String,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        markAttendance(uid, employee, date, status, dutyAllocation, notes, actorName, actorRole)
        val safeEmpId = employee.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val safeDate = date.replace(Regex("[^0-9-]"), "")
        val uniqueId = "${safeEmpId}_${safeDate}".take(120)
        val saved = dao.getAllAttendance(uid).firstOrNull { it.id == uniqueId } ?: return Result.success(Unit)
        return pushAttendanceDirect(uid, saved)
    }

    private fun buildAttendancePayloads(uid: String, a: AttendanceEntity): Pair<Map<String, Any>, Map<String, Any>> {
        val allowedAttStatuses = setOf("P", "A", "L", "OD", "WO", "HD")
        val (cloudStatus, cloudNotes) = when (a.status) {
            "CL", "EL", "ML" -> {
                val tag = "[${a.status}]"
                val stripped = a.notes.replace(Regex("^\\[(CL|EL|ML)]\\s*"), "")
                "L" to if (stripped.isBlank()) tag else "$tag $stripped"
            }
            in allowedAttStatuses -> a.status to a.notes
            else -> "P" to a.notes
        }
        val update = mapOf(
            "employeeName" to a.employeeName.trim().ifBlank { "વન કર્મચારી" }.take(120),
            "status" to cloudStatus,
            "dutyAllocation" to a.dutyAllocation.trim().take(120),
            "beat" to a.beat.trim().take(80),
            "notes" to cloudNotes.trim().take(500),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf(
            "ownerUid" to uid,
            "employeeId" to sanitizeDocId(a.employeeId, "emp"),
            "date" to safeDateIso(a.date),
            "createdAt" to FieldValue.serverTimestamp()
        )
        return create to update
    }

    suspend fun pushAttendanceDirect(uid: String, a: AttendanceEntity): Result<Unit> {
        if (uid == UserSessionPreferences.LOCAL_MODE_UID || currentAuthUid() == null || db == null) {
            return Result.success(Unit)
        }
        return try {
            val currentUid = requireUid()
            check(currentUid == uid) { "Authenticated user mismatch." }
            val transportState = SyncTransportState(
                config = FirebaseSafeAccess.getConfigInfo(context),
                idToken = fetchIdToken(forceRefresh = false)
            )
            val (create, update) = buildAttendancePayloads(uid, a)
            when (val res = upsertFirestoreDoc(uid, ForestSharedCollections.ATTENDANCE, a.id, create, update, moduleLabel = "હાજરી", transportState = transportState)) {
                is UpsertResult.Synced -> {
                    dao.updateAttendanceSync(a.id, SyncStatus.SYNCED)
                    Result.success(Unit)
                }
                is UpsertResult.Failed -> {
                    dao.updateAttendanceSync(a.id, SyncStatus.FAILED)
                    Result.failure(Exception(res.message))
                }
            }
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            dao.updateAttendanceSync(a.id, SyncStatus.FAILED)
            val msg = formatFirestoreErrorGujarati(ex, "હાજરી")
            handleFirestoreError(ex, OperationType.WRITE, ForestSharedCollections.docPath(ForestSharedCollections.ATTENDANCE, a.id))
            Result.failure(Exception(msg, ex))
        }
    }

    suspend fun markAllPresent(
        uid: String,
        employees: List<EmployeeEntity>,
        date: String,
        actorName: String,
        actorRole: String
    ): Int {
        val activeEmployees = employees.filter { it.status == "ACTIVE" }
        if (activeEmployees.isEmpty()) return 0
        val existingMap = dao.getAllAttendance(uid).filter { it.date == date }.associateBy { it.employeeId }
        val safeDate = date.replace(Regex("[^0-9-]"), "")
        val now = System.currentTimeMillis()
        activeEmployees.forEach { emp ->
            val safeEmpId = emp.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val uniqueId = "${safeEmpId}_${safeDate}".take(120)
            val prev = existingMap[emp.id]
            val duty = prev?.dutyAllocation?.ifBlank { emp.assignedDuty } ?: emp.assignedDuty
            dao.upsertAttendance(
                AttendanceEntity(
                    id = uniqueId,
                    ownerUid = uid,
                    employeeId = emp.id,
                    employeeName = emp.name,
                    date = date,
                    status = "P",
                    dutyAllocation = duty,
                    beat = emp.effectiveBeat(),
                    notes = prev?.notes.orEmpty(),
                    syncStatus = SyncStatus.PENDING,
                    createdAtMillis = prev?.createdAtMillis ?: now,
                    updatedAtMillis = now
                )
            )
        }
        logAudit(uid, "ATTENDANCE_BULK", "ATTENDANCE", actorName, actorRole, "$date: તમામ ${activeEmployees.size} સ્ટાફ હાજર (P)")
        notifyLocalMutation()
        return activeEmployees.size
    }

    suspend fun saveDiary(entity: DailyDiaryEntity, actorName: String, actorRole: String) {
        val now = System.currentTimeMillis()
        val id = entity.id.ifBlank { newId("diary") }
        val toSave = entity.copy(id = id, syncStatus = SyncStatus.PENDING, updatedAtMillis = now)
        dao.upsertDiary(toSave)
        // Real-time deduplicated auto-sync into Digital Diary (preserves pin status & attachments)
        val syncId = com.example.util.DigitalDiaryHelper.buildSyncedDailyDiaryId(toSave.id)
        val existingDigital = dao.getAllDigitalDiaries(toSave.ownerUid).firstOrNull { it.id == syncId }
        val mirrored = com.example.util.DigitalDiaryHelper.buildSyncedFromDailyDiary(toSave, existingDigital)
            .copy(syncStatus = SyncStatus.PENDING, updatedAtMillis = now)
        dao.upsertDigitalDiary(mirrored)
        logAudit(toSave.ownerUid, "SAVE_DIARY", "DIARY", actorName, actorRole, "ડાયરી ${toSave.date} - ${toSave.workflowStatus}")
        notifyLocalMutation()
    }

    suspend fun deleteDiary(uid: String, id: String, actorName: String, actorRole: String): Result<Unit> {
        dao.deleteDiary(id, uid)
        logAudit(uid, "DELETE_DIARY", "DIARY", actorName, actorRole, "ડાયરી કાઢી નાખી: $id")
        if (uid == UserSessionPreferences.LOCAL_MODE_UID || currentAuthUid() == null || db == null) {
            return Result.success(Unit)
        }
        return try {
            val currentUid = requireUid()
            check(currentUid == uid)
            withFirestoreTimeout(FIRESTORE_HARD_TIMEOUT_MS) {
                requireDb().collection(ForestSharedCollections.DIARY).document(id).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ForestSharedCollections.docPath(ForestSharedCollections.DIARY, id))
            Result.failure(e)
        }
    }

    suspend fun saveDigitalDiary(entity: DigitalDiaryEntity, actorName: String, actorRole: String) {
        val now = System.currentTimeMillis()
        val id = entity.id.ifBlank { newId("ddiary") }
        val toSave = entity.copy(id = id, syncStatus = SyncStatus.PENDING, updatedAtMillis = now)
        dao.upsertDigitalDiary(toSave)
        logAudit(toSave.ownerUid, "SAVE_DIGITAL_DIARY", "DIGITAL_DIARY", actorName, actorRole, "ડિજિટલ ડાયરી: ${toSave.title.take(60)}")
        notifyLocalMutation()
    }

    suspend fun deleteDigitalDiary(uid: String, id: String, actorName: String, actorRole: String): Result<Unit> {
        dao.deleteDigitalDiary(id, uid)
        logAudit(uid, "DELETE_DIGITAL_DIARY", "DIGITAL_DIARY", actorName, actorRole, "ડિજિટલ ડાયરી કાઢી નાખી: $id")
        if (uid == UserSessionPreferences.LOCAL_MODE_UID || currentAuthUid() == null || db == null) {
            return Result.success(Unit)
        }
        return try {
            val currentUid = requireUid()
            check(currentUid == uid)
            withFirestoreTimeout(FIRESTORE_HARD_TIMEOUT_MS) {
                requireDb().collection(ForestSharedCollections.DIGITAL_DIARY).document(id).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ForestSharedCollections.docPath(ForestSharedCollections.DIGITAL_DIARY, id))
            Result.failure(e)
        }
    }

    suspend fun savePatrol(entity: PatrolSessionEntity, actorName: String, actorRole: String) {
        val now = System.currentTimeMillis()
        val id = entity.id.ifBlank { newId("patrol") }
        val toSave = entity.copy(id = id, syncStatus = SyncStatus.PENDING, updatedAtMillis = now)
        dao.upsertPatrol(toSave)
        if (toSave.status.equals("COMPLETED", ignoreCase = true)) {
            val syncId = com.example.util.DigitalDiaryHelper.buildSyncedPatrolId(toSave.id)
            val existingDigital = dao.getAllDigitalDiaries(toSave.ownerUid).firstOrNull { it.id == syncId }
            val mirrored = com.example.util.DigitalDiaryHelper.buildSyncedFromPatrol(toSave, existingDigital)
                .copy(syncStatus = SyncStatus.PENDING, updatedAtMillis = now)
            dao.upsertDigitalDiary(mirrored)
        }
        logAudit(toSave.ownerUid, "SAVE_PATROL", "PATROL", actorName, actorRole, "પેટ્રોલિંગ ${toSave.beat} (${String.format(Locale.US, "%.2f", toSave.distanceKm)} km)")
        notifyLocalMutation()
    }

    suspend fun syncMissingDailyAndPatrolToDigitalDiary(uid: String): Int {
        val existingMap = dao.getAllDigitalDiaries(uid).associateBy { it.id }
        val allDailies = dao.getAllDiaries(uid)
        val allPatrols = dao.getAllPatrols(uid)
        var addedOrUpdated = 0
        allDailies.forEach { daily ->
            val syncId = com.example.util.DigitalDiaryHelper.buildSyncedDailyDiaryId(daily.id)
            val existing = existingMap[syncId]
            if (existing == null || daily.updatedAtMillis > existing.updatedAtMillis) {
                val mirrored = com.example.util.DigitalDiaryHelper.buildSyncedFromDailyDiary(daily, existing)
                    .copy(syncStatus = SyncStatus.PENDING)
                dao.upsertDigitalDiary(mirrored)
                addedOrUpdated++
            }
        }
        allPatrols.filter { it.status.equals("COMPLETED", ignoreCase = true) }.forEach { patrol ->
            val syncId = com.example.util.DigitalDiaryHelper.buildSyncedPatrolId(patrol.id)
            val existing = existingMap[syncId]
            if (existing == null || patrol.updatedAtMillis > existing.updatedAtMillis) {
                val mirrored = com.example.util.DigitalDiaryHelper.buildSyncedFromPatrol(patrol, existing)
                    .copy(syncStatus = SyncStatus.PENDING)
                dao.upsertDigitalDiary(mirrored)
                addedOrUpdated++
            }
        }
        if (addedOrUpdated > 0) {
            notifyLocalMutation()
        }
        return addedOrUpdated
    }

    suspend fun mirrorPatrolTrackToCloud(
        entity: PatrolSessionEntity,
        customTitle: String = "",
        customNote: String = "",
        isBinned: Boolean = false
    ) {
        val uid = entity.ownerUid
        if (uid == UserSessionPreferences.LOCAL_MODE_UID || currentAuthUid() == null || db == null) return
        val record = com.example.util.SmartPatrolEngine.decodePatrolEntity(entity)
        val stats = com.example.util.PatrolStatisticsEngine.computeFromRecord(record)
        val compactJson = com.example.util.SmartPatrolEngine.encodeSmartPatrolJson(record, maxChars = 55_000)
        val payload = mapOf(
            "ownerUid" to uid,
            "patrolId" to entity.id,
            "beatName" to entity.beat.trim().ifBlank { "ખોડિયાર રાઉન્ડ" }.take(120),
            "date" to safeDateIso(entity.date),
            "staffName" to entity.employeeName.trim().ifBlank { "વન કર્મચારી" }.take(120),
            "customTitle" to customTitle.trim().take(200),
            "notes" to (customNote.ifBlank { entity.notes }).trim().take(1500),
            "totalDistanceKm" to stats.trackLengthKm,
            "recordDurationSec" to stats.recordDurationSeconds,
            "movementDurationSec" to stats.movementDurationSeconds,
            "pointCount" to stats.pointCount,
            "maxSpeedKmh" to stats.maxSpeedKmh,
            "avgSpeedKmh" to stats.avgSpeedKmh,
            "avgMovingSpeedKmh" to stats.avgMovingSpeedKmh,
            "maxAltitudeM" to stats.maxAltitudeMeters,
            "minAltitudeM" to stats.minAltitudeMeters,
            "verticalAscentM" to stats.verticalAscentMeters,
            "maxSlopeDeg" to stats.maxSlopeDeg,
            "minSlopeDeg" to stats.minSlopeDeg,
            "avgSlopeDeg" to stats.avgSlopeDeg,
            "markerCount" to stats.markerCount,
            "isBinned" to isBinned,
            "trackJson" to compactJson,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        runCatching {
            withFirestoreTimeout(FIRESTORE_HARD_TIMEOUT_MS) {
                requireDb().collection(ForestSharedCollections.PATROL_TRACKS)
                    .document(entity.id)
                    .set(payload, com.google.firebase.firestore.SetOptions.merge())
                    .await()
            }
        }
    }

    private suspend fun syncSingleDailyDiaryToCloud(
        uid: String,
        d: DailyDiaryEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val update = mapOf(
            "date" to safeDateIso(d.date),
            "post" to d.post.trim().ifBlank { "ખોડિયાર રાઉન્ડ" }.take(100),
            "employeeName" to d.employeeName.trim().ifBlank { "વન કર્મચારી" }.take(120),
            "dutyTime" to d.dutyTime.trim().take(80),
            "patrolRoute" to d.patrolRoute.trim().take(300),
            "feranu" to d.feranu.trim().take(1000),
            "patrolStartTime" to d.patrolStartTime.trim().take(40),
            "patrolEndTime" to d.patrolEndTime.trim().take(40),
            "startGps" to d.startGps.trim().take(100),
            "endGps" to d.endGps.trim().take(100),
            "patrolDistanceKm" to d.patrolDistanceKm,
            "dayWork" to d.dayWork.trim().take(2000),
            "wildlifeObservation" to d.wildlifeObservation.trim().take(2000),
            "waterPointStatus" to d.waterPointStatus.trim().take(1000),
            "fireLineWork" to d.fireLineWork.trim().take(1000),
            "otherNotes" to d.otherNotes.trim().take(1000),
            "photoPath" to d.photoPath.trim().take(500),
            "workflowStatus" to if (d.workflowStatus in setOf("DRAFT", "SUBMITTED", "REVIEWED", "APPROVED")) d.workflowStatus else "DRAFT",
            "reviewedBy" to d.reviewedBy.trim().take(120),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf("ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp())
        return upsertFirestoreDoc(uid, ForestSharedCollections.DIARY, d.id, create, update, moduleLabel = "ડાયરી", transportState = transportState)
    }

    private suspend fun syncSingleDigitalDiaryToCloud(
        uid: String,
        dd: DigitalDiaryEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val update = mapOf(
            "date" to safeDateIso(dd.date),
            "time" to dd.time.trim().take(20),
            "title" to dd.title.trim().ifBlank { "ડિજિટલ નોંધ" }.take(200),
            "beatOrLocation" to dd.beatOrLocation.trim().take(150),
            "content" to dd.content.trim().take(10_000),
            "attachmentsJson" to dd.attachmentsJson.ifBlank { "[]" }.take(60_000),
            "isPinned" to dd.isPinned,
            "authorName" to dd.authorName.trim().take(120),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf("ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp())
        return upsertFirestoreDoc(uid, ForestSharedCollections.DIGITAL_DIARY, dd.id, create, update, moduleLabel = "ડિજિટલ ડાયરી", transportState = transportState)
    }

    private suspend fun syncSingleWildlifeToCloud(
        uid: String,
        w: WildlifeSightingEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val allowedEntryCategories = setOf("ANIMALS", "BIRDS", "REPTILES", "TREES", "SHRUBS_HERBS", "CLIMBERS", "GRASS", "INSECTS")
        val allowedSafetyBadges = setOf("RARE", "VENOMOUS", "MEDICINAL", "COMMON")
        val allowedVerifyStatuses = setOf("PENDING", "VERIFIED")
        val safeCategory = w.entryCategory.trim().uppercase().let {
            if (it in allowedEntryCategories) it else "ANIMALS"
        }
        val update = mapOf(
            "species" to w.species.trim().ifBlank { "અજ્ઞાત પ્રજાતિ" }.take(100),
            "maleCount" to w.maleCount.coerceAtLeast(0),
            "femaleCount" to w.femaleCount.coerceAtLeast(0),
            "cubsCount" to w.cubsCount.coerceAtLeast(0),
            "totalCount" to w.totalCount.coerceIn(0, 1000),
            "date" to safeDateIso(w.date),
            "time" to w.time.trim().take(30),
            "location" to w.location.trim().take(300),
            "beat" to w.beat.trim().ifBlank { "ખોડિયાર રાઉન્ડ" }.take(100),
            "latitude" to w.latitude,
            "longitude" to w.longitude,
            "observerName" to w.observerName.trim().ifBlank { "વન કર્મચારી" }.take(120),
            "behaviour" to w.behaviour.trim().take(500),
            "photoPath" to w.photoPath.trim().take(500),
            "videoPath" to w.videoPath.trim().take(500),
            "notes" to w.notes.trim().take(2000),
            "aiAnalysis" to w.aiAnalysis.trim().take(4000),
            "restrictedLocation" to w.restrictedLocation,
            "entryCategory" to safeCategory,
            "scientificName" to w.scientificName.trim().take(150),
            "leavesDesc" to w.leavesDesc.trim().take(500),
            "trunkBarkDesc" to w.trunkBarkDesc.trim().take(500),
            "flowerDesc" to w.flowerDesc.trim().take(500),
            "fruitSeedDesc" to w.fruitSeedDesc.trim().take(500),
            "floweringMonths" to w.floweringMonths.trim().take(200),
            "fruitingMonths" to w.fruitingMonths.trim().take(200),
            "medicinalValue" to w.medicinalValue.trim().take(1000),
            "wildlifeUse" to w.wildlifeUse.trim().take(1000),
            "conservationStatus" to w.conservationStatus.trim().take(80),
            "leafPhotoPath" to w.leafPhotoPath.trim().take(500),
            "trunkPhotoPath" to w.trunkPhotoPath.trim().take(500),
            "flowerPhotoPath" to w.flowerPhotoPath.trim().take(500),
            "fruitPhotoPath" to w.fruitPhotoPath.trim().take(500),
            "estimatedAge" to w.estimatedAge.trim().take(80),
            "physicalCondition" to w.physicalCondition.trim().take(80),
            "habitat" to w.habitat.trim().take(500),
            "indirectSigns" to w.indirectSigns.trim().take(500),
            "englishName" to w.englishName.trim().take(150),
            "fieldIdMarks" to w.fieldIdMarks.trim().take(1000),
            "safetyBadge" to (w.safetyBadge.trim().uppercase().takeIf { it in allowedSafetyBadges } ?: "COMMON"),
            "ecologicalUse" to w.ecologicalUse.trim().take(1000),
            "seasonality" to w.seasonality.trim().take(120),
            "verificationStatus" to (w.verificationStatus.trim().uppercase().takeIf { it in allowedVerifyStatuses } ?: "PENDING"),
            "verifiedBy" to w.verifiedBy.trim().take(120),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf("ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp())
        return upsertFirestoreDoc(uid, ForestSharedCollections.SIGHTINGS, w.id, create, update, moduleLabel = "જૈવવિવિધતા", transportState = transportState)
    }

    private suspend fun syncSingleEmployeeToCloud(
        uid: String,
        e: EmployeeEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val allowedStaffTypes = setOf("PERMANENT", "TEMPORARY")
        val allowedEmpStatuses = setOf("ACTIVE", "INACTIVE")
        val safeJoin = DateTimeHelper.parseFlexibleDateToIso(e.joinDate)
            .ifBlank { e.joinDate.trim() }
            .ifBlank { DateTimeHelper.todayIso() }
            .take(30)
        val update = mapOf(
            "name" to e.name.trim().ifBlank { "વન કર્મચારી" }.take(120),
            "mobileNumber" to e.mobileNumber.trim().take(25),
            "staffType" to if (e.staffType in allowedStaffTypes) e.staffType else "PERMANENT",
            "postOrBeat" to e.postOrBeat.trim().ifBlank { "${e.effectiveDesignation()} • ${e.effectiveBeat()}" }.take(100),
            "assignedDuty" to e.assignedDuty.trim().take(1500),
            "joinDate" to safeJoin,
            "status" to if (e.status in allowedEmpStatuses) e.status else "ACTIVE",
            "photoPath" to e.photoPath.trim().take(500),
            "employmentHistory" to e.employmentHistory.trim().take(2000),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf("ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp())
        return upsertFirestoreDoc(uid, ForestSharedCollections.STAFF, e.id, create, update, moduleLabel = "સ્ટાફ", transportState = transportState)
    }

    private suspend fun syncSingleAttendanceToCloud(
        uid: String,
        a: AttendanceEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val allowedAttStatuses = setOf("P", "A", "L", "OD", "WO", "HD")
        val (cloudStatus, cloudNotes) = when (a.status) {
            "CL", "EL", "ML" -> {
                val tag = "[${a.status}]"
                val stripped = a.notes.replace(Regex("^\\[(CL|EL|ML)]\\s*"), "")
                "L" to if (stripped.isBlank()) tag else "$tag $stripped"
            }
            in allowedAttStatuses -> a.status to a.notes
            else -> "P" to a.notes
        }
        val update = mapOf(
            "employeeName" to a.employeeName.trim().ifBlank { "વન કર્મચારી" }.take(120),
            "status" to cloudStatus,
            "dutyAllocation" to a.dutyAllocation.trim().take(120),
            "beat" to a.beat.trim().take(80),
            "notes" to cloudNotes.trim().take(500),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf(
            "ownerUid" to uid,
            "employeeId" to sanitizeDocId(a.employeeId, "emp"),
            "date" to safeDateIso(a.date),
            "createdAt" to FieldValue.serverTimestamp()
        )
        return upsertFirestoreDoc(uid, ForestSharedCollections.ATTENDANCE, a.id, create, update, moduleLabel = "હાજરી", transportState = transportState)
    }

    private suspend fun syncSingleWaterPointToCloud(
        uid: String,
        wp: WaterPointEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val allowedWaterLevels = setOf("FULL", "HALF", "LOW", "EMPTY")
        val update = mapOf(
            "name" to wp.name.trim().ifBlank { "વોટર પોઈન્ટ" }.take(150),
            "beat" to wp.beat.trim().ifBlank { "ખોડિયાર રાઉન્ડ" }.take(100),
            "latitude" to wp.latitude,
            "longitude" to wp.longitude,
            "waterLevel" to if (wp.waterLevel in allowedWaterLevels) wp.waterLevel else "FULL",
            "inspectionDate" to safeDateIso(wp.inspectionDate),
            "inspectorName" to wp.inspectorName.trim().take(120),
            "photoPath" to wp.photoPath.trim().take(500),
            "notes" to wp.notes.trim().take(1000),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf("ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp())
        return upsertFirestoreDoc(uid, ForestSharedCollections.WATERPOINTS, wp.id, create, update, moduleLabel = "વોટર પોઈન્ટ", transportState = transportState)
    }

    private suspend fun syncSingleWaterInspectionToCloud(
        uid: String,
        wi: WaterInspectionEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val allowedWaterLevels = setOf("FULL", "HALF", "LOW", "EMPTY")
        val update = mapOf(
            "waterPointName" to wi.waterPointName.trim().ifBlank { "વોટર પોઈન્ટ" }.take(150),
            "beat" to wi.beat.trim().take(100),
            "waterLevel" to if (wi.waterLevel in allowedWaterLevels) wi.waterLevel else "FULL",
            "inspectionDate" to safeDateIso(wi.inspectionDate),
            "inspectorName" to wi.inspectorName.trim().take(120),
            "photoPath" to wi.photoPath.trim().take(500),
            "notes" to wi.notes.trim().take(1000),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf(
            "ownerUid" to uid,
            "waterPointId" to sanitizeDocId(wi.waterPointId, "wp"),
            "createdAt" to FieldValue.serverTimestamp()
        )
        return upsertFirestoreDoc(uid, "water_inspections", wi.id, create, update, moduleLabel = "પાણી તપાસ", transportState = transportState)
    }

    private suspend fun syncSingleNakaRecordToCloud(
        uid: String,
        n: NakaRecordEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val update = mapOf(
            "date" to safeDateIso(n.date),
            "time" to n.time.trim().take(30),
            "vehicleNumber" to n.vehicleNumber.trim().ifBlank { "NA" }.take(40),
            "vehicleType" to n.vehicleType.trim().ifBlank { "અન્ય" }.take(80),
            "visitorCount" to n.visitorCount.coerceIn(0, 500),
            "visitPurpose" to n.visitPurpose.trim().take(300),
            "entryTime" to n.entryTime.trim().take(30),
            "exitTime" to n.exitTime.trim().take(30),
            "suspiciousActivity" to n.suspiciousActivity,
            "photoPath" to n.photoPath.trim().take(500),
            "notes" to n.notes.trim().take(1000),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf("ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp())
        return upsertFirestoreDoc(uid, "naka_records", n.id, create, update, moduleLabel = "નાકા રજીસ્ટર", transportState = transportState)
    }

    private suspend fun syncSingleIncidentToCloud(
        uid: String,
        inc: IncidentEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val allowedIncidentCategories = setOf("PRELIMINARY", "OFFICIAL_POR")
        val update = mapOf(
            "incidentType" to inc.incidentType.trim().ifBlank { "ઘટના" }.take(120),
            "dateTime" to safeDateTime(inc.dateTime),
            "location" to inc.location.trim().ifBlank { "ખોડિયાર રાઉન્ડ" }.take(300),
            "latitude" to inc.latitude,
            "longitude" to inc.longitude,
            "details" to inc.details.trim().take(3000),
            "vehiclePersonDetails" to inc.vehiclePersonDetails.trim().take(1000),
            "photoPath" to inc.photoPath.trim().take(500),
            "preliminaryAction" to inc.preliminaryAction.trim().take(1500),
            "reportingStaff" to inc.reportingStaff.trim().ifBlank { "વન કર્મચારી" }.take(120),
            "recordCategory" to if (inc.recordCategory in allowedIncidentCategories) inc.recordCategory else "PRELIMINARY",
            "porNumber" to inc.porNumber.trim().take(60),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf("ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp())
        return upsertFirestoreDoc(uid, "incidents", inc.id, create, update, moduleLabel = "ઘટના/POR", transportState = transportState)
    }

    private suspend fun syncSingleSosAlertToCloud(
        uid: String,
        sos: SosAlertEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val allowedSosStatuses = setOf("CREATED", "PENDING", "ACKNOWLEDGED", "ACTION_TAKEN", "RESOLVED")
        val safePhotoPath = buildString {
            sos.photoPath.split("|").map { it.trim() }.filter { it.isNotBlank() }.forEach { path ->
                if (isEmpty()) {
                    if (path.length <= 500) append(path)
                } else if (length + 1 + path.length <= 500) {
                    append("|").append(path)
                }
            }
        }
        val update = mapOf(
            "category" to sos.category.trim().ifBlank { "SOS ઇમરજન્સી" }.take(120),
            "dateTime" to safeDateTime(sos.dateTime),
            "latitude" to sos.latitude,
            "longitude" to sos.longitude,
            "reportingStaff" to sos.reportingStaff.trim().ifBlank { "વન કર્મચારી" }.take(120),
            "photoPath" to safePhotoPath,
            "message" to sos.message.trim().take(3000),
            "status" to if (sos.status in allowedSosStatuses) sos.status else "CREATED",
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf("ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp())
        return upsertFirestoreDoc(uid, "sos_alerts", sos.id, create, update, moduleLabel = "SOS એલર્ટ", transportState = transportState)
    }

    private suspend fun syncSingleTaskToCloud(
        uid: String,
        t: ForestTaskEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val allowedPriorities = setOf("LOW", "MEDIUM", "HIGH", "URGENT")
        val allowedTaskStatuses = setOf("PENDING", "IN_PROGRESS", "COMPLETED")
        val update = mapOf(
            "title" to t.title.trim().ifBlank { "કામગીરી" }.take(200),
            "description" to t.description.trim().take(2000),
            "category" to t.category.trim().ifBlank { "અન્ય" }.take(80),
            "assignedTo" to t.assignedTo.trim().take(120),
            "beat" to t.beat.trim().take(100),
            "dueDate" to t.dueDate.trim().take(30),
            "priority" to if (t.priority in allowedPriorities) t.priority else "MEDIUM",
            "status" to if (t.status in allowedTaskStatuses) t.status else "PENDING",
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf("ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp())
        return upsertFirestoreDoc(uid, "tasks", t.id, create, update, moduleLabel = "ટાસ્ક", transportState = transportState)
    }

    private suspend fun syncSingleDocumentToCloud(
        uid: String,
        doc: ForestDocumentEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val syncedAssetSummary = syncDocumentAssetsToStorage(uid, doc)
        if (syncedAssetSummary != doc.assetSummaryJson) {
            dao.upsertDocument(doc.copy(assetSummaryJson = syncedAssetSummary))
        }
        val parsedSum = com.example.util.DocumentVaultHelper.parseAssetSummary(syncedAssetSummary)
        val update = mapOf(
            "title" to doc.title.trim().ifBlank { "દસ્તાવેજ" }.take(200),
            "category" to doc.category.trim().ifBlank { "પરિપત્ર / ઓર્ડર / ઠરાવ" }.take(100),
            "customCategory" to doc.customCategory.trim().take(120),
            "beat" to doc.beat.trim().take(100),
            "isPinned" to doc.isPinned,
            "docNumber" to doc.docNumber.trim().take(100),
            "date" to safeDateIso(doc.date),
            "filePath" to doc.filePath.trim().take(500),
            "downloadURL" to parsedSum.pdfDownloadUrl,
            "fileName" to doc.pdfName.trim().take(220),
            "fileSize" to doc.pdfSizeBytes.coerceAtLeast(0L),
            "pdfName" to doc.pdfName.trim().take(220),
            "pdfSizeBytes" to doc.pdfSizeBytes.coerceAtLeast(0L),
            "assetSummaryJson" to syncedAssetSummary,
            "folderId" to doc.folderId?.trim()?.takeIf { it.isNotBlank() }?.take(128).orEmpty(),
            "notes" to doc.notes.trim().take(10000),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf("ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp())
        return upsertFirestoreDoc(uid, "documents", doc.id, create, update, moduleLabel = "દસ્તાવેજ", transportState = transportState)
    }

    private suspend fun syncSingleVaultFolderToCloud(
        uid: String,
        fld: VaultFolderEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val update = mapOf(
            "name" to fld.name.trim().ifBlank { "ફોલ્ડર" }.take(120),
            "parentId" to fld.parentId?.trim()?.takeIf { it.isNotBlank() && it != fld.id }?.take(128).orEmpty(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf("ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp())
        return upsertFirestoreDoc(uid, ForestSharedCollections.VAULT_FOLDERS, fld.id, create, update, moduleLabel = "દસ્તાવેજ ફોલ્ડર", transportState = transportState)
    }

    private suspend fun syncSingleMapFolderToCloud(
        uid: String,
        fld: MapFolderEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val update = mapOf(
            "name" to fld.name.trim().ifBlank { "ફોલ્ડર" }.take(120),
            "parentId" to fld.parentId?.trim()?.takeIf { it.isNotBlank() && it != fld.id }?.take(128).orEmpty(),
            "color" to fld.colorHex.trim().ifBlank { "#0B3624" }.take(20),
            "isExpanded" to fld.isExpanded,
            "isVisible" to fld.isVisible,
            "sortOrder" to fld.sortOrder,
            "isDefaultSeed" to fld.isDefaultSeed,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf("ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp())
        return upsertFirestoreDoc(uid, ForestSharedCollections.MAP_FOLDERS, fld.id, create, update, moduleLabel = "GIS ફોલ્ડર", transportState = transportState)
    }

    private suspend fun syncSingleMapLayerToCloud(
        uid: String,
        layer: MapLayerEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val safeFeatures = if (layer.featuresJson.length <= 750_000) layer.featuresJson else "{}"
        val update = mapOf(
            "folderId" to layer.folderId.trim().take(128),
            "name" to layer.name.trim().ifBlank { "GIS લેયર" }.take(180),
            "fileName" to layer.fileName.trim().take(240),
            "sourceType" to layer.sourceType.trim().ifBlank { "KML" }.take(20),
            "color" to layer.colorHex.trim().ifBlank { "#D4AF37" }.take(20),
            "isVisible" to layer.isVisible,
            "placemarkCount" to layer.placemarkCount,
            "lineCount" to layer.lineCount,
            "polygonCount" to layer.polygonCount,
            "featuresJson" to safeFeatures,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf("ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp())
        return upsertFirestoreDoc(uid, ForestSharedCollections.MAP_LAYERS, layer.id, create, update, moduleLabel = "GIS લેયર", transportState = transportState)
    }

    private suspend fun syncSingleNotificationToCloud(
        uid: String,
        n: FieldNotificationEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val safeTitle = n.title.trim().ifBlank { "સૂચના" }.take(200)
        val update = mapOf(
            "title" to safeTitle,
            "body" to n.body.trim().ifBlank { safeTitle }.take(1000),
            "category" to n.category.trim().ifBlank { "INFO" }.take(80),
            "dateTime" to safeDateTime(n.dateTime),
            "read" to n.read,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf("ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp())
        return upsertFirestoreDoc(uid, "notifications", n.id, create, update, moduleLabel = "નોટિફિકેશન", transportState = transportState)
    }

    private suspend fun syncSingleAuditLogToCloud(
        uid: String,
        log: AuditLogEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val create = mapOf(
            "ownerUid" to uid,
            "action" to log.action.trim().ifBlank { "ACTION" }.take(120),
            "module" to log.module.trim().ifBlank { "SYSTEM" }.take(100),
            "actorName" to log.actorName.trim().ifBlank { "વન કર્મચારી" }.take(120),
            "actorRole" to log.actorRole.trim().ifBlank { "STAFF" }.take(80),
            "summary" to log.summary.trim().take(1000),
            "dateTime" to safeDateTime(log.dateTime),
            "createdAt" to FieldValue.serverTimestamp()
        )
        return upsertFirestoreDoc(uid, "audit_logs", log.id, create, emptyMap(), immutableCreateOnly = true, moduleLabel = "ઓડિટ લોગ", transportState = transportState)
    }

    private suspend fun syncSinglePatrolToCloud(
        uid: String,
        p: PatrolSessionEntity,
        transportState: SyncTransportState
    ): UpsertResult {
        val cloudRoutePoints = if (p.smartDataJson.isNotBlank()) {
            val rec = com.example.util.SmartPatrolEngine.decodePatrolEntity(p)
            com.example.util.SmartPatrolEngine.encodeSmartPatrolJson(rec, maxChars = 48_000)
        } else {
            p.routePoints.take(49_000)
        }
        val safeNotes = buildString {
            append(p.notes.trim())
            if (p.integrityFlag && !contains("Integrity Flag")) {
                if (isNotEmpty()) append(" | ")
                append("Integrity Flag: ${p.integrityReason}")
            }
        }.take(1000)
        val safeStatus = if (p.status == "ACTIVE" || p.status == "PAUSED" || p.status == "COMPLETED") p.status else "COMPLETED"
        val update = mapOf(
            "employeeName" to p.employeeName.trim().ifBlank { "વન કર્મચારી" }.take(120),
            "beat" to p.beat.trim().ifBlank { "ખોડિયાર રાઉન્ડ" }.take(100),
            "date" to safeDateIso(p.date),
            "startTime" to p.startTime.trim().take(40),
            "endTime" to p.endTime.trim().take(40),
            "distanceKm" to p.distanceKm,
            "routePoints" to cloudRoutePoints,
            "status" to safeStatus,
            "notes" to safeNotes,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val create = update + mapOf("ownerUid" to uid, "createdAt" to FieldValue.serverTimestamp())
        val outcome = upsertFirestoreDoc(uid, "patrols", p.id, create, update, moduleLabel = "પેટ્રોલિંગ", transportState = transportState)
        mirrorPatrolTrackToCloud(p, "", "", false)
        return outcome
    }

    suspend fun saveWildlife(entity: WildlifeSightingEntity, actorName: String, actorRole: String) {
        val now = System.currentTimeMillis()
        val id = entity.id.ifBlank { newId("ws") }
        val total = (entity.maleCount + entity.femaleCount + entity.cubsCount).coerceAtLeast(entity.totalCount)
        val toSave = entity.copy(id = id, totalCount = total, syncStatus = SyncStatus.PENDING, updatedAtMillis = now)
        dao.upsertWildlife(toSave)
        logAudit(toSave.ownerUid, "WILDLIFE_LOG", "WILDLIFE", actorName, actorRole, "${toSave.species} (કુલ: $total) - ${toSave.beat}")
        notifyLocalMutation()
    }

    suspend fun deleteWildlife(uid: String, id: String, actorName: String, actorRole: String): Result<Unit> {
        dao.deleteWildlife(id, uid)
        logAudit(uid, "DELETE_WILDLIFE", "WILDLIFE", actorName, actorRole, "વન્યજીવ નોંધ કાઢી નાખી: $id")
        if (uid == UserSessionPreferences.LOCAL_MODE_UID || currentAuthUid() == null || db == null) {
            return Result.success(Unit)
        }
        return try {
            val currentUid = requireUid()
            check(currentUid == uid)
            withFirestoreTimeout(FIRESTORE_HARD_TIMEOUT_MS) {
                requireDb().collection(ForestSharedCollections.SIGHTINGS).document(id).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ForestSharedCollections.docPath(ForestSharedCollections.SIGHTINGS, id))
            Result.failure(e)
        }
    }

    suspend fun saveWaterPointWithInspection(
        point: WaterPointEntity,
        actorName: String,
        actorRole: String
    ) {
        val now = System.currentTimeMillis()
        val wpId = point.id.ifBlank { newId("wp") }
        val savedPoint = point.copy(id = wpId, syncStatus = SyncStatus.PENDING, updatedAtMillis = now)
        dao.upsertWaterPoint(savedPoint)

        val inspection = WaterInspectionEntity(
            id = newId("wi"),
            ownerUid = savedPoint.ownerUid,
            waterPointId = wpId,
            waterPointName = savedPoint.name,
            beat = savedPoint.beat,
            waterLevel = savedPoint.waterLevel,
            inspectionDate = savedPoint.inspectionDate,
            inspectorName = savedPoint.inspectorName.ifBlank { actorName },
            photoPath = savedPoint.photoPath,
            notes = savedPoint.notes,
            syncStatus = SyncStatus.PENDING,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        dao.upsertWaterInspection(inspection)

        if (savedPoint.waterLevel == "EMPTY" || savedPoint.waterLevel == "LOW") {
            val levelText = if (savedPoint.waterLevel == "EMPTY") "ખાલી છે" else "માં પાણી ઓછું છે"
            addNotification(
                uid = savedPoint.ownerUid,
                title = "પાણીના કુંડની ચેતવણી: ${savedPoint.name}",
                body = "${savedPoint.beat} ખાતેનો ${savedPoint.name} કુંડ $levelText. તાત્કાલિક પાણી ભરવાની વ્યવસ્થા કરો.",
                category = "WATER"
            )
        }

        logAudit(savedPoint.ownerUid, "WATER_INSPECTION", "WATER", actorName, actorRole, "${savedPoint.name} - ${savedPoint.waterLevel}")
        notifyLocalMutation()
    }

    suspend fun saveNakaRecord(entity: NakaRecordEntity, actorName: String, actorRole: String) {
        val now = System.currentTimeMillis()
        val id = entity.id.ifBlank { newId("naka") }
        val toSave = entity.copy(id = id, syncStatus = SyncStatus.PENDING, updatedAtMillis = now)
        dao.upsertNakaRecord(toSave)
        if (toSave.suspiciousActivity) {
            addNotification(
                uid = toSave.ownerUid,
                title = "નાકા શંકાસ્પદ પ્રવૃત્તિ ચેતવણી",
                body = "વાહન ${toSave.vehicleNumber} (${toSave.vehicleType}) અંગે શંકાસ્પદ નોંધ કરવામાં આવી છે.",
                category = "NAKA"
            )
        }
        logAudit(toSave.ownerUid, "NAKA_ENTRY", "NAKA", actorName, actorRole, "વાહન ${toSave.vehicleNumber} (${toSave.visitorCount} મુલાકાતી)")
        notifyLocalMutation()
    }

    suspend fun saveIncident(entity: IncidentEntity, actorName: String, actorRole: String) {
        val now = System.currentTimeMillis()
        val id = entity.id.ifBlank { newId("inc") }
        val toSave = entity.copy(id = id, syncStatus = SyncStatus.PENDING, updatedAtMillis = now)
        dao.upsertIncident(toSave)
        logAudit(toSave.ownerUid, "INCIDENT_${toSave.recordCategory}", "INCIDENT", actorName, actorRole, "${toSave.incidentType} - ${toSave.location}")
        notifyLocalMutation()
    }

    suspend fun saveSosAlert(entity: SosAlertEntity, actorName: String, actorRole: String): SosAlertEntity {
        val now = System.currentTimeMillis()
        val id = entity.id.ifBlank { newId("sos") }
        val toSave = entity.copy(id = id, syncStatus = SyncStatus.PENDING, updatedAtMillis = now)
        dao.upsertSosAlert(toSave)
        addNotification(
            uid = toSave.ownerUid,
            title = "SOS ઇમરજન્સી: ${toSave.category}",
            body = "${toSave.reportingStaff} દ્વારા ${toSave.dateTime} સમયે SOS એલર્ટ નોંધાયું (${toSave.status}).",
            category = "SOS"
        )
        logAudit(toSave.ownerUid, "SOS_ALERT", "SOS", actorName, actorRole, "${toSave.category} - ${toSave.status}")
        notifyLocalMutation()
        return toSave
    }

    suspend fun saveTask(entity: ForestTaskEntity, actorName: String, actorRole: String) {
        val now = System.currentTimeMillis()
        val id = entity.id.ifBlank { newId("task") }
        val toSave = entity.copy(id = id, syncStatus = SyncStatus.PENDING, updatedAtMillis = now)
        dao.upsertTask(toSave)
        logAudit(toSave.ownerUid, "SAVE_TASK", "TASKS", actorName, actorRole, "${toSave.title} (${toSave.status})")
        notifyLocalMutation()
    }

    suspend fun deleteTask(entity: ForestTaskEntity, actorName: String, actorRole: String) {
        val uid = entity.ownerUid
        dao.deleteTask(entity.id, uid)
        logAudit(uid, "DELETE_TASK", "TASKS", actorName, actorRole, "ટાસ્ક ડિલીટ કર્યો: ${entity.title}")
        val firestore = db
        if (uid != UserSessionPreferences.LOCAL_MODE_UID && currentAuthUid() != null && firestore != null) {
            runCatching { firestore.collection("users").document(uid).collection("tasks").document(entity.id).delete() }
            runCatching { firestore.collection("tasks").document(entity.id).delete() }
        }
        notifyLocalMutation()
    }

    suspend fun saveDocument(entity: ForestDocumentEntity, actorName: String, actorRole: String) {
        val now = System.currentTimeMillis()
        val id = entity.id.ifBlank { newId("doc") }
        val toSave = entity.copy(id = id, syncStatus = SyncStatus.PENDING, updatedAtMillis = now)
        dao.upsertDocument(toSave)
        val shownCategory = com.example.util.DocumentVaultHelper.displayCategory(toSave)
        logAudit(toSave.ownerUid, "SAVE_DOC", "DOCUMENTS", actorName, actorRole, "${toSave.title} ($shownCategory)")
        notifyLocalMutation()
    }

    suspend fun deleteDocument(entity: ForestDocumentEntity, actorName: String, actorRole: String): Result<Unit> {
        val uid = entity.ownerUid
        dao.deleteDocument(entity.id, uid)
        com.example.util.DocumentVaultHelper.deleteLocalFilesForDoc(entity)
        logAudit(uid, "DELETE_DOC", "DOCUMENTS", actorName, actorRole, "દસ્તાવેજ કાઢ્યો: ${entity.title}")
        if (uid == UserSessionPreferences.LOCAL_MODE_UID || currentAuthUid() == null || db == null) {
            return Result.success(Unit)
        }
        val summaryForDelete = com.example.util.DocumentVaultHelper.parseAssetSummary(entity.assetSummaryJson)
        return try {
            val currentUid = requireUid()
            check(currentUid == uid)
            runCatching {
                if (summaryForDelete.pdfStoragePath.isNotBlank() || summaryForDelete.pdfDownloadUrl.isNotBlank()) {
                    com.example.data.remote.VaultStorageUploader.deleteRemoteFile(
                        summaryForDelete.pdfStoragePath,
                        summaryForDelete.pdfDownloadUrl
                    )
                }
                summaryForDelete.photoAssets.forEach { p ->
                    if (p.storagePath.isNotBlank() || p.downloadUrl.isNotBlank()) {
                        com.example.data.remote.VaultStorageUploader.deleteRemoteFile(p.storagePath, p.downloadUrl)
                    }
                }
            }
            withFirestoreTimeout(FIRESTORE_HARD_TIMEOUT_MS) {
                val firestore = requireDb()
                firestore.collection(ForestSharedCollections.DOCUMENTS).document(entity.id).delete().await()
                runCatching {
                    val chunks = firestore.collection(ForestSharedCollections.DOCUMENT_ASSETS)
                        .whereEqualTo("docId", entity.id)
                        .get()
                        .await()
                    chunks.documents.forEach { it.reference.delete().await() }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ForestSharedCollections.docPath(ForestSharedCollections.DOCUMENTS, entity.id))
            Result.failure(e)
        }
    }

    suspend fun saveVaultFolder(entity: VaultFolderEntity, actorName: String, actorRole: String): VaultFolderEntity {
        val now = System.currentTimeMillis()
        val id = entity.id.ifBlank { newId("fld") }
        val cleanName = com.example.util.DocumentVaultHelper.cleanPlainText(entity.name).take(120)
        val cleanParent = entity.parentId?.trim()?.takeIf { it.isNotBlank() && it != id }
        val toSave = entity.copy(
            id = id,
            name = cleanName,
            parentId = cleanParent,
            syncStatus = SyncStatus.PENDING,
            updatedAtMillis = now
        )
        dao.upsertVaultFolder(toSave)
        logAudit(toSave.ownerUid, "SAVE_VAULT_FOLDER", "DOCUMENTS", actorName, actorRole, "ફોલ્ડર: ${toSave.name}")
        notifyLocalMutation()
        return toSave
    }

    suspend fun deleteVaultFolderRecursive(
        folder: VaultFolderEntity,
        allFolders: List<VaultFolderEntity>,
        allDocs: List<ForestDocumentEntity>,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        val uid = folder.ownerUid
        // Collect target folder and all descendants
        val toDeleteIds = mutableSetOf<String>()
        val queue = ArrayDeque<String>()
        queue.add(folder.id)
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            if (toDeleteIds.add(curr)) {
                allFolders.filter { it.parentId == curr }.forEach { queue.add(it.id) }
            }
        }
        // Safely move all documents inside deleted folders to the deleted folder's parent (or Root = null)
        val fallbackParent = folder.parentId?.takeIf { it.isNotBlank() && it !in toDeleteIds }
        val affectedDocs = allDocs.filter { it.folderId in toDeleteIds }
        val now = System.currentTimeMillis()
        affectedDocs.forEach { d ->
            dao.upsertDocument(d.copy(folderId = fallbackParent, syncStatus = SyncStatus.PENDING, updatedAtMillis = now))
        }
        toDeleteIds.forEach { fid ->
            dao.deleteVaultFolder(fid, uid)
        }
        logAudit(
            uid,
            "DELETE_VAULT_FOLDER",
            "DOCUMENTS",
            actorName,
            actorRole,
            "ફોલ્ડર કાઢ્યું: ${folder.name} (સબ-ફોલ્ડર: ${toDeleteIds.size - 1}, સુરક્ષિત ખસેડેલા દસ્તાવેજ: ${affectedDocs.size})"
        )
        notifyLocalMutation()
        if (uid == UserSessionPreferences.LOCAL_MODE_UID || currentAuthUid() == null || db == null) {
            return Result.success(Unit)
        }
        return try {
            val currentUid = requireUid()
            check(currentUid == uid)
            withFirestoreTimeout(FIRESTORE_HARD_TIMEOUT_MS) {
                val firestore = requireDb()
                toDeleteIds.forEach { fid ->
                    runCatching {
                        firestore.collection(ForestSharedCollections.VAULT_FOLDERS).document(fid).delete().await()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ForestSharedCollections.docPath(ForestSharedCollections.VAULT_FOLDERS, folder.id))
            Result.failure(e)
        }
    }

    suspend fun ensureDefaultMapFolders(uid: String) {
        if (dao.getAllMapFolders(uid).isNotEmpty()) return
        val now = System.currentTimeMillis()
        val defaults = listOf(
            MapFolderEntity("mf_gujarat_forest", uid, "ગુજરાત ફોરેસ્ટ", null, "#0B3624", isExpanded = true, isVisible = true, sortOrder = 1, isDefaultSeed = true, syncStatus = SyncStatus.PENDING, createdAtMillis = now, updatedAtMillis = now),
            MapFolderEntity("mf_junagadh_div", uid, "જૂનાગઢ ડિવિઝન", "mf_gujarat_forest", "#14532D", isExpanded = true, isVisible = true, sortOrder = 2, isDefaultSeed = true, syncStatus = SyncStatus.PENDING, createdAtMillis = now, updatedAtMillis = now),
            MapFolderEntity("mf_girnar_sanctuary", uid, "ગિરનાર અભ્યારણ", "mf_junagadh_div", "#166534", isExpanded = true, isVisible = true, sortOrder = 3, isDefaultSeed = true, syncStatus = SyncStatus.PENDING, createdAtMillis = now, updatedAtMillis = now),
            MapFolderEntity("mf_dungar_south", uid, "ડુંગર દક્ષિણ રેન્જ", "mf_girnar_sanctuary", "#15803D", isExpanded = true, isVisible = true, sortOrder = 4, isDefaultSeed = true, syncStatus = SyncStatus.PENDING, createdAtMillis = now, updatedAtMillis = now),
            MapFolderEntity("mf_khodiyar_round", uid, "ખોડિયાર રાઉન્ડ", "mf_dungar_south", "#D4AF37", isExpanded = true, isVisible = true, sortOrder = 5, isDefaultSeed = true, syncStatus = SyncStatus.PENDING, createdAtMillis = now, updatedAtMillis = now),
            MapFolderEntity("mf_dubadi_beat", uid, "દુબડી બીટ", "mf_khodiyar_round", "#166534", isExpanded = true, isVisible = true, sortOrder = 6, isDefaultSeed = true, syncStatus = SyncStatus.PENDING, createdAtMillis = now, updatedAtMillis = now),
            MapFolderEntity("mf_samudri_beat", uid, "સામુદ્રી બીટ", "mf_khodiyar_round", "#1D4ED8", isExpanded = true, isVisible = true, sortOrder = 7, isDefaultSeed = true, syncStatus = SyncStatus.PENDING, createdAtMillis = now, updatedAtMillis = now),
            MapFolderEntity("mf_vichhuda_beat", uid, "વિછૂડા બીટ", "mf_khodiyar_round", "#EA580C", isExpanded = true, isVisible = true, sortOrder = 8, isDefaultSeed = true, syncStatus = SyncStatus.PENDING, createdAtMillis = now, updatedAtMillis = now)
        )
        dao.upsertMapFolders(defaults)
    }

    suspend fun saveMapFolder(
        entity: MapFolderEntity,
        actorName: String,
        actorRole: String,
        audit: Boolean = true
    ): MapFolderEntity {
        val now = System.currentTimeMillis()
        val id = entity.id.ifBlank { newId("mfld") }
        val cleanName = entity.name.trim().ifBlank { "નવું ફોલ્ડર" }.take(120)
        val cleanParent = entity.parentId?.trim()?.takeIf { it.isNotBlank() && it != id }
        val toSave = entity.copy(
            id = id,
            name = cleanName,
            parentId = cleanParent,
            colorHex = entity.colorHex.trim().ifBlank { "#0B3624" }.take(20),
            syncStatus = SyncStatus.PENDING,
            updatedAtMillis = now
        )
        dao.upsertMapFolder(toSave)
        if (audit) {
            logAudit(toSave.ownerUid, "SAVE_MAP_FOLDER", "DIGITAL_MAP", actorName, actorRole, "GIS ફોલ્ડર: ${toSave.name}")
        }
        notifyLocalMutation()
        return toSave
    }

    suspend fun deleteMapFolderRecursive(
        folder: MapFolderEntity,
        allFolders: List<MapFolderEntity>,
        allLayers: List<MapLayerEntity>,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        val uid = folder.ownerUid
        val toDeleteFolderIds = mutableSetOf<String>()
        val queue = ArrayDeque<String>()
        queue.add(folder.id)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            if (toDeleteFolderIds.add(cur)) {
                allFolders.filter { it.parentId == cur }.forEach { queue.add(it.id) }
            }
        }
        val toDeleteLayers = allLayers.filter { it.folderId in toDeleteFolderIds }
        toDeleteLayers.forEach { layer ->
            if (layer.localRawPath.isNotBlank()) {
                runCatching { File(layer.localRawPath).delete() }
            }
            dao.deleteMapLayer(layer.id, uid)
        }
        toDeleteFolderIds.forEach { fid ->
            dao.deleteMapFolder(fid, uid)
        }
        logAudit(
            uid,
            "DELETE_MAP_FOLDER",
            "DIGITAL_MAP",
            actorName,
            actorRole,
            "GIS ફોલ્ડર કાઢ્યું: ${folder.name} (સબફોલ્ડર: ${toDeleteFolderIds.size - 1}, ફાઈલો: ${toDeleteLayers.size})"
        )
        notifyLocalMutation()
        if (uid == UserSessionPreferences.LOCAL_MODE_UID || currentAuthUid() == null || db == null) {
            return Result.success(Unit)
        }
        return try {
            val currentUid = requireUid()
            check(currentUid == uid)
            withFirestoreTimeout(FIRESTORE_HARD_TIMEOUT_MS) {
                val firestore = requireDb()
                toDeleteLayers.forEach { layer ->
                    runCatching {
                        firestore.collection(ForestSharedCollections.MAP_LAYERS).document(layer.id).delete().await()
                    }
                }
                toDeleteFolderIds.forEach { fid ->
                    runCatching {
                        firestore.collection(ForestSharedCollections.MAP_FOLDERS).document(fid).delete().await()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ForestSharedCollections.docPath(ForestSharedCollections.MAP_FOLDERS, folder.id))
            Result.failure(e)
        }
    }

    suspend fun saveMapLayer(
        entity: MapLayerEntity,
        actorName: String,
        actorRole: String,
        audit: Boolean = true
    ): MapLayerEntity {
        val now = System.currentTimeMillis()
        val id = entity.id.ifBlank { newId("mlyr") }
        val toSave = entity.copy(
            id = id,
            name = entity.name.trim().ifBlank { "GIS લેયર" }.take(180),
            colorHex = entity.colorHex.trim().ifBlank { "#D4AF37" }.take(20),
            syncStatus = SyncStatus.PENDING,
            updatedAtMillis = now
        )
        dao.upsertMapLayer(toSave)
        if (audit) {
            logAudit(toSave.ownerUid, "SAVE_MAP_LAYER", "DIGITAL_MAP", actorName, actorRole, "GIS લેયર: ${toSave.name} (${toSave.sourceType})")
        }
        notifyLocalMutation()
        return toSave
    }

    suspend fun deleteMapLayer(
        layer: MapLayerEntity,
        actorName: String,
        actorRole: String
    ): Result<Unit> {
        val uid = layer.ownerUid
        if (layer.localRawPath.isNotBlank()) {
            runCatching { File(layer.localRawPath).delete() }
        }
        dao.deleteMapLayer(layer.id, uid)
        logAudit(uid, "DELETE_MAP_LAYER", "DIGITAL_MAP", actorName, actorRole, "GIS લેયર કાઢ્યું: ${layer.name}")
        notifyLocalMutation()
        if (uid == UserSessionPreferences.LOCAL_MODE_UID || currentAuthUid() == null || db == null) {
            return Result.success(Unit)
        }
        return try {
            val currentUid = requireUid()
            check(currentUid == uid)
            withFirestoreTimeout(FIRESTORE_HARD_TIMEOUT_MS) {
                requireDb().collection(ForestSharedCollections.MAP_LAYERS).document(layer.id).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ForestSharedCollections.docPath(ForestSharedCollections.MAP_LAYERS, layer.id))
            Result.failure(e)
        }
    }

    private suspend fun syncDocumentAssetsToStorage(
        uid: String,
        doc: ForestDocumentEntity
    ): String {
        if (uid == UserSessionPreferences.LOCAL_MODE_UID || currentAuthUid() == null) {
            return doc.assetSummaryJson
        }
        // Skip internal pillar GPS status documents
        if (doc.category == com.example.util.KmlPillarStore.PILLAR_DOC_CATEGORY) {
            return doc.assetSummaryJson
        }
        val existingSummary = com.example.util.DocumentVaultHelper.parseAssetSummary(doc.assetSummaryJson)
        var pdfAssetId = existingSummary.pdfAssetId
        var pdfChunksCount = existingSummary.pdfChunks
        var pdfNameOut = doc.pdfName.ifBlank { existingSummary.pdfName }
        var pdfSizeOut = if (doc.pdfSizeBytes > 0L) doc.pdfSizeBytes else existingSummary.pdfSizeBytes
        var pdfDownloadUrlOut = existingSummary.pdfDownloadUrl
        var pdfStoragePathOut = existingSummary.pdfStoragePath

        // Upload PDF directly via streaming Firebase Storage (NO Base64 in Firestore, NO size limit)
        if (doc.filePath.endsWith(".pdf", ignoreCase = true) && doc.filePath.isNotBlank()) {
            val pdfFile = java.io.File(doc.filePath)
            val alreadyUploadedSame = pdfDownloadUrlOut.isNotBlank() &&
                pdfSizeOut == pdfFile.length() &&
                pdfNameOut == doc.pdfName.ifBlank { pdfFile.name }
            if (pdfFile.exists() && pdfFile.length() > 0L && !alreadyUploadedSame) {
                val uploaded = com.example.data.remote.VaultStorageUploader.uploadFile(
                    localFile = pdfFile,
                    docId = doc.id,
                    displayName = doc.pdfName.ifBlank { pdfFile.name },
                    mimeType = "application/pdf",
                    assetKind = "PDF",
                    ownerUid = uid
                )
                if (uploaded != null) {
                    pdfAssetId = "${doc.id}_pdf"
                    pdfChunksCount = 0
                    pdfNameOut = uploaded.fileName
                    pdfSizeOut = uploaded.sizeBytes
                    pdfDownloadUrlOut = uploaded.downloadUrl
                    pdfStoragePathOut = uploaded.storagePath
                }
            }
        } else if (doc.pdfName.isBlank()) {
            pdfAssetId = ""
            pdfChunksCount = 0
            pdfNameOut = ""
            pdfSizeOut = 0L
            pdfDownloadUrlOut = ""
            pdfStoragePathOut = ""
        }

        // Upload unlimited photo assets directly via streaming Firebase Storage
        val localPhotos = com.example.util.DocumentVaultHelper.parsePhotoPaths(doc.photoPathsJson)
            .map { java.io.File(it) }
            .filter { it.exists() && it.length() > 0L }
        val uploadedPhotoMetas = mutableListOf<com.example.util.PhotoAssetMeta>()
        if (localPhotos.isNotEmpty()) {
            val existingByName = existingSummary.photoAssets.associateBy { it.fileName }
            localPhotos.forEachIndexed { pIdx, file ->
                val prior = existingByName[file.name]
                if (prior != null && prior.downloadUrl.isNotBlank()) {
                    uploadedPhotoMetas.add(prior)
                } else {
                    val ext = file.extension.lowercase()
                    val mime = when (ext) {
                        "png" -> "image/png"
                        "webp" -> "image/webp"
                        "gif" -> "image/gif"
                        "heic", "heif" -> "image/heic"
                        else -> "image/jpeg"
                    }
                    val uploaded = com.example.data.remote.VaultStorageUploader.uploadFile(
                        localFile = file,
                        docId = doc.id,
                        displayName = file.name,
                        mimeType = mime,
                        assetKind = "PHOTO",
                        ownerUid = uid
                    )
                    if (uploaded != null) {
                        uploadedPhotoMetas.add(
                            com.example.util.PhotoAssetMeta(
                                assetId = "${doc.id}_p$pIdx",
                                fileName = uploaded.fileName,
                                chunks = 0,
                                downloadUrl = uploaded.downloadUrl,
                                storagePath = uploaded.storagePath,
                                sizeBytes = uploaded.sizeBytes
                            )
                        )
                    } else if (prior != null) {
                        uploadedPhotoMetas.add(prior)
                    }
                }
            }
        } else {
            uploadedPhotoMetas.addAll(existingSummary.photoAssets)
        }

        val updatedSummary = com.example.util.DocumentAssetSummary(
            pdfAssetId = pdfAssetId,
            pdfChunks = pdfChunksCount,
            pdfName = pdfNameOut,
            pdfSizeBytes = pdfSizeOut,
            pdfDownloadUrl = pdfDownloadUrlOut,
            pdfStoragePath = pdfStoragePathOut,
            photoAssets = uploadedPhotoMetas
        )
        return com.example.util.DocumentVaultHelper.encodeAssetSummary(updatedSummary)
    }

    suspend fun downloadDocumentAssetIfMissing(
        doc: ForestDocumentEntity,
        assetId: String,
        expectedChunks: Int,
        fileName: String,
        targetDir: java.io.File,
        downloadUrl: String = "",
        onProgress: ((Int) -> Unit)? = null
    ): String? {
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_").ifBlank { assetId.ifBlank { "file" } }
        val prefix = assetId.ifBlank { doc.id }
        val destFile = java.io.File(targetDir, "${prefix}_$safeName")
        if (destFile.exists() && destFile.length() > 0L) {
            onProgress?.invoke(100)
            return destFile.absolutePath
        }

        // Primary: streaming download directly from Firebase Storage URL (zero RAM bloat)
        if (downloadUrl.isNotBlank()) {
            val ok = com.example.data.remote.VaultStorageUploader.downloadFileFromUrl(
                downloadUrl = downloadUrl,
                targetFile = destFile,
                onProgress = onProgress
            )
            if (ok) return destFile.absolutePath
        }

        // Legacy fallback: older Base64 chunked assets saved prior to Storage migration
        val firestore = db ?: return null
        if (currentAuthUid() == null || assetId.isBlank() || expectedChunks <= 0) return null
        return try {
            val chunkStrings = mutableListOf<String>()
            for (idx in 0 until expectedChunks) {
                val snap = withFirestoreTimeout(FIRESTORE_HARD_TIMEOUT_MS) {
                    firestore.collection(ForestSharedCollections.DOCUMENT_ASSETS)
                        .document("${assetId}_c$idx")
                        .get()
                        .await()
                }
                val part = snap.getString("data").orEmpty()
                if (part.isBlank()) return null
                chunkStrings.add(part)
                onProgress?.invoke(((idx + 1) * 100) / expectedChunks)
            }
            val ok = com.example.util.DocumentVaultHelper.writeBase64ChunksToFile(chunkStrings, destFile)
            if (ok) destFile.absolutePath else null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun cacheDownloadedDocumentPaths(doc: ForestDocumentEntity) {
        dao.upsertDocument(doc)
    }

    suspend fun saveBeatBoundary(entity: BeatBoundaryEntity, actorName: String, actorRole: String) {
        val now = System.currentTimeMillis()
        val id = entity.id.ifBlank { "boundary_${entity.beatName.hashCode().toUInt()}" }
        val toSave = entity.copy(id = id, updatedBy = actorName, updatedAtMillis = now)
        dao.upsertBeatBoundary(toSave)
        logAudit(
            toSave.ownerUid,
            "SAVE_BOUNDARY",
            "MAP",
            actorName,
            actorRole,
            "${toSave.beatName} બોર્ડર અપડેટ (${toSave.sourceType})"
        )
    }

    suspend fun deleteBeatBoundary(uid: String, id: String, beatName: String, actorName: String, actorRole: String) {
        dao.deleteBeatBoundary(id, uid)
        logAudit(uid, "DELETE_BOUNDARY", "MAP", actorName, actorRole, "$beatName બોર્ડર દૂર કરી")
    }

    suspend fun addNotification(uid: String, title: String, body: String, category: String) {
        val now = System.currentTimeMillis()
        dao.upsertNotification(
            FieldNotificationEntity(
                id = newId("notif"),
                ownerUid = uid,
                title = title.take(200),
                body = body.take(1000),
                category = category.take(80),
                dateTime = nowDateTime(),
                read = false,
                syncStatus = SyncStatus.PENDING,
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
        notifyLocalMutation()
    }

    suspend fun markNotificationRead(entity: FieldNotificationEntity) {
        dao.upsertNotification(entity.copy(read = true, syncStatus = SyncStatus.PENDING, updatedAtMillis = System.currentTimeMillis()))
        notifyLocalMutation()
    }

    suspend fun markAllNotificationsRead(uid: String) {
        val unread = dao.getAllNotifications(uid).filter { !it.read }
        if (unread.isEmpty()) return
        val now = System.currentTimeMillis()
        unread.forEach { entity ->
            dao.upsertNotification(entity.copy(read = true, syncStatus = SyncStatus.PENDING, updatedAtMillis = now))
        }
        notifyLocalMutation()
    }

    suspend fun logAudit(
        uid: String,
        action: String,
        module: String,
        actorName: String,
        actorRole: String,
        summary: String
    ) {
        dao.insertAuditLog(
            AuditLogEntity(
                id = newId("log"),
                ownerUid = uid,
                action = action.take(120),
                module = module.take(100),
                actorName = actorName.ifBlank { "વન કર્મચારી" }.take(120),
                actorRole = actorRole.take(80),
                summary = summary.take(1000),
                dateTime = nowDateTime(),
                syncStatus = SyncStatus.PENDING,
                createdAtMillis = System.currentTimeMillis()
            )
        )
    }

    // --- Cloud Sync (Room -> Firestore) preserving immutable createdAt & rules parity ---
    private suspend fun upsertViaRestFallback(
        state: SyncTransportState,
        uid: String,
        collection: String,
        safeDocId: String,
        safeCreateFields: Map<String, Any>,
        safeUpdateFields: Map<String, Any>,
        immutableCreateOnly: Boolean,
        moduleLabel: String
    ): UpsertResult {
        val path = ForestSharedCollections.docPath(collection, safeDocId)
        val token = state.idToken ?: fetchIdToken(forceRefresh = true)?.also { state.idToken = it }
            ?: return UpsertResult.Failed(
                "UNAUTHENTICATED",
                com.example.data.remote.SafeFirestoreWrite.MSG_LOGIN_REQUIRED_GU
            )

        suspend fun attemptOnDatabase(dbId: String): UpsertResult {
            val existingRes = FirestoreRestFallback.getDocument(
                projectId = state.config.projectId,
                databaseId = dbId,
                idToken = token,
                docPath = path,
                moduleLabel = moduleLabel
            )
            when (existingRes) {
                is RestCallResult.Failure -> {
                    return UpsertResult.Failed(existingRes.code, existingRes.message)
                }
                is RestCallResult.Success -> {
                    val existingFields = existingRes.data
                    if (existingFields != null) {
                        if (immutableCreateOnly) return UpsertResult.Synced
                        if (collection == ForestSharedCollections.DIARY && existingFields["workflowStatus"] == "APPROVED") {
                            return UpsertResult.Synced
                        }
                        if (collection == ForestSharedCollections.SOS_ALERTS && existingFields["status"] == "RESOLVED") {
                            return UpsertResult.Synced
                        }
                        // Use updateMask.fieldPaths so immutable createdAt/ownerUid stay server-identical
                        val writeRes = FirestoreRestFallback.upsertDocument(
                            projectId = state.config.projectId,
                            databaseId = dbId,
                            idToken = token,
                            docPath = path,
                            fields = safeUpdateFields,
                            moduleLabel = moduleLabel,
                            useUpdateMask = true
                        )
                        return when (writeRes) {
                            is RestCallResult.Success -> UpsertResult.Synced
                            is RestCallResult.Failure -> UpsertResult.Failed(writeRes.code, writeRes.message)
                        }
                    } else {
                        val writeRes = FirestoreRestFallback.upsertDocument(
                            projectId = state.config.projectId,
                            databaseId = dbId,
                            idToken = token,
                            docPath = path,
                            fields = safeCreateFields,
                            moduleLabel = moduleLabel,
                            useUpdateMask = false
                        )
                        return when (writeRes) {
                            is RestCallResult.Success -> UpsertResult.Synced
                            is RestCallResult.Failure -> UpsertResult.Failed(writeRes.code, writeRes.message)
                        }
                    }
                }
            }
        }

        val firstRes = attemptOnDatabase(state.effectiveDatabaseId)
        // If named database returned NOT_FOUND, automatically retry once on "(default)".
        if (firstRes is UpsertResult.Failed && firstRes.code == "NOT_FOUND" && state.effectiveDatabaseId != "(default)") {
            val fallbackRes = attemptOnDatabase("(default)")
            if (fallbackRes is UpsertResult.Synced) {
                state.effectiveDatabaseId = "(default)"
            }
            return fallbackRes
        }
        return firstRes
    }

    private suspend fun upsertFirestoreDoc(
        uid: String,
        collection: String,
        docId: String,
        createFields: Map<String, Any>,
        updateFields: Map<String, Any>,
        immutableCreateOnly: Boolean = false,
        moduleLabel: String = collection,
        allowTokenRefreshRetry: Boolean = true,
        transportState: SyncTransportState? = null
    ): UpsertResult {
        val safeDocId = sanitizeDocId(docId, collection.take(4))
        val path = ForestSharedCollections.docPath(collection, safeDocId)
        val currentUser = FirebaseSafeAccess.authOrNull(context)?.currentUser
            ?: return UpsertResult.Failed("UNAUTHENTICATED", com.example.data.remote.SafeFirestoreWrite.MSG_LOGIN_REQUIRED_GU)
        val safeCreateFields = com.example.data.remote.SafeFirestoreWrite.attachSafeMetadata(
            rawData = createFields,
            user = currentUser,
            defaultBeat = com.example.data.remote.SafeFirestoreWrite.DEFAULT_BEAT_NAME_GU,
            isCreate = true,
            includeOwnerUid = true
        )
        val safeUpdateFields = if (immutableCreateOnly) {
            sanitizeFirestorePayload(updateFields)
        } else {
            com.example.data.remote.SafeFirestoreWrite.attachSafeMetadata(
                rawData = updateFields,
                user = currentUser,
                defaultBeat = com.example.data.remote.SafeFirestoreWrite.DEFAULT_BEAT_NAME_GU,
                isCreate = false,
                includeOwnerUid = false
            )
        }

        if (transportState?.useRestFallback == true) {
            return upsertViaRestFallback(
                state = transportState,
                uid = uid,
                collection = collection,
                safeDocId = safeDocId,
                safeCreateFields = safeCreateFields,
                safeUpdateFields = safeUpdateFields,
                immutableCreateOnly = immutableCreateOnly,
                moduleLabel = moduleLabel
            )
        }

        val firestore = db ?: return if (transportState != null) {
            transportState.useRestFallback = true
            upsertViaRestFallback(transportState, uid, collection, safeDocId, safeCreateFields, safeUpdateFields, immutableCreateOnly, moduleLabel)
        } else {
            UpsertResult.Failed("UNAVAILABLE", "ક્લાઉડ ડેટાબેઝ ઉપલબ્ધ નથી.")
        }

        val sdkTimeoutMs = 10_000L
        return try {
            val docRef = firestore.collection(collection).document(safeDocId)
            if (immutableCreateOnly) {
                try {
                    withFirestoreTimeout(sdkTimeoutMs) {
                        docRef.set(safeCreateFields).await()
                    }
                } catch (createErr: Exception) {
                    if (createErr is CancellationException) throw createErr
                    if (isTimeoutError(createErr)) throw createErr
                    val errCode = extractFirestoreErrorCode(createErr)
                    if (errCode == "ALREADY_EXISTS") {
                        return UpsertResult.Synced
                    }
                    // On append-only audit_logs, updating an existing doc fails with PERMISSION_DENIED.
                    val alreadyExists = runCatching {
                        withFirestoreTimeout(sdkTimeoutMs) {
                            docRef.get().await().exists()
                        }
                    }.getOrDefault(false)
                    if (alreadyExists) {
                        return UpsertResult.Synced
                    }
                    throw createErr
                }
            } else {
                val snap = withFirestoreTimeout(sdkTimeoutMs) {
                    docRef.get().await()
                }
                if (snap.exists()) {
                    // Respect finalized immutable workflow states so non-admin devices don't stay stuck in FAILED.
                    if (collection == ForestSharedCollections.DIARY && snap.getString("workflowStatus") == "APPROVED") {
                        return UpsertResult.Synced
                    }
                    if (collection == ForestSharedCollections.SOS_ALERTS && snap.getString("status") == "RESOLVED") {
                        return UpsertResult.Synced
                    }
                    withFirestoreTimeout(sdkTimeoutMs) {
                        docRef.update(safeUpdateFields).await()
                    }
                } else {
                    withFirestoreTimeout(sdkTimeoutMs) {
                        docRef.set(safeCreateFields).await()
                    }
                }
            }
            UpsertResult.Synced
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val code = extractFirestoreErrorCode(e)
            // Automatically fall back to direct HTTPS REST API v1 when SDK gRPC hangs or fails
            // with DEADLINE_EXCEEDED, UNAVAILABLE, or NOT_FOUND!
            if (transportState != null && (isTimeoutError(e) || code == "UNAVAILABLE" || code == "NOT_FOUND")) {
                transportState.useRestFallback = true
                return upsertViaRestFallback(
                    state = transportState,
                    uid = uid,
                    collection = collection,
                    safeDocId = safeDocId,
                    safeCreateFields = safeCreateFields,
                    safeUpdateFields = safeUpdateFields,
                    immutableCreateOnly = immutableCreateOnly,
                    moduleLabel = moduleLabel
                )
            }
            if (!isTimeoutError(e) && allowTokenRefreshRetry && isAuthOrPermissionError(code)) {
                runCatching { com.example.data.remote.SafeFirestoreWrite.ensureUserProfileDocument(context) }
                val refreshed = fetchIdToken(forceRefresh = true)
                if (refreshed != null) {
                    transportState?.idToken = refreshed
                    return upsertFirestoreDoc(
                        uid = uid,
                        collection = collection,
                        docId = safeDocId,
                        createFields = safeCreateFields,
                        updateFields = safeUpdateFields,
                        immutableCreateOnly = immutableCreateOnly,
                        moduleLabel = moduleLabel,
                        allowTokenRefreshRetry = false,
                        transportState = transportState
                    )
                }
            }
            handleFirestoreError(e, OperationType.WRITE, path)
            UpsertResult.Failed(code, formatFirestoreErrorGujarati(e, moduleLabel))
        }
    }

    private fun parseAnyTimestampMillis(raw: Any?): Long {
        return when (raw) {
            is com.google.firebase.Timestamp -> raw.toDate().time
            is Date -> raw.time
            is Number -> raw.toLong()
            is String -> runCatching {
                val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
                fmt.timeZone = TimeZone.getTimeZone("UTC")
                fmt.parse(raw)?.time
            }.getOrNull() ?: runCatching {
                val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
                fmt.timeZone = TimeZone.getTimeZone("UTC")
                fmt.parse(raw)?.time
            }.getOrNull() ?: 0L
            else -> 0L
        }
    }

    /**
     * Fetches remote docId -> updatedAtMillis map for reconciliation so manual sync
     * can re-upload any local record missing in Firestore or older on the server
     * (even if locally marked SYNCED from an older Firebase project).
     */
    private suspend fun fetchRemoteUpdatedAtMap(
        uid: String,
        collection: String,
        label: String,
        transportState: SyncTransportState
    ): Map<String, Long>? {
        val path = collection
        if (!transportState.useRestFallback) {
            try {
                val snap = withFirestoreTimeout(10_000L) {
                    requireDb().collection(collection).get().await()
                }
                return snap.documents.associate { doc ->
                    val ts = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
                        ?: doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
                        ?: 0L
                    doc.id to ts
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val code = extractFirestoreErrorCode(e)
                if (isTimeoutError(e) || code == "DEADLINE_EXCEEDED" || code == "UNAVAILABLE" || code == "NOT_FOUND") {
                    transportState.useRestFallback = true
                } else {
                    return null
                }
            }
        }
        val token = transportState.idToken ?: fetchIdToken(forceRefresh = false)?.also { transportState.idToken = it }
            ?: return null
        return when (
            val res = FirestoreRestFallback.listCollection(
                projectId = transportState.config.projectId,
                databaseId = transportState.effectiveDatabaseId,
                idToken = token,
                collectionPath = path,
                moduleLabel = label
            )
        ) {
            is RestCallResult.Success -> res.data.associate { (docId, fields) ->
                val ts = parseAnyTimestampMillis(fields["updatedAt"]).takeIf { it > 0L }
                    ?: parseAnyTimestampMillis(fields["createdAt"])
                docId to ts
            }
            is RestCallResult.Failure -> null
        }
    }

    suspend fun syncPendingToCloud(
        uid: String,
        forceFullReconcile: Boolean = false,
        onProgress: (SyncProgress) -> Unit = {}
    ): Result<SyncSummary> {
        if (uid == UserSessionPreferences.LOCAL_MODE_UID || currentAuthUid() == null) {
            return Result.failure(IllegalStateException(com.example.data.remote.SafeFirestoreWrite.MSG_LOGIN_REQUIRED_GU))
        }
        if (db == null) {
            return Result.failure(IllegalStateException("ક્લાઉડ ડેટાબેઝ ઉપલબ્ધ નથી."))
        }
        return try {
            val authRes = com.example.data.remote.SafeFirestoreWrite.ensureAuthenticatedAndFreshToken(context, forceRefresh = true)
            val (user, freshToken) = authRes.getOrElse { return Result.failure(it) }
            val currentUid = user.uid
            check(currentUid == uid) { "લૉગિન થયેલ Google એકાઉન્ટ મેચ થતું નથી. ફરીથી લોગિન કરો." }
            // Ensure users/{uid} profile doc exists with valid role/email/status before syncing records
            runCatching { com.example.data.remote.SafeFirestoreWrite.ensureUserProfileDocument(context) }
            val transportState = SyncTransportState(
                config = FirebaseSafeAccess.getConfigInfo(context),
                idToken = freshToken
            )

            // Pre-load local records: either pending-only (fast background push) or ALL local
            // records reconciled against Firestore (manual "અત્યારે ક્લાઉડ સિંક કરો" button).
            val skewToleranceMs = 2_000L
            fun <T> selectForUpload(
                all: List<T>,
                remoteMap: Map<String, Long>?,
                idOf: (T) -> String,
                syncStatusOf: (T) -> String,
                updatedOf: (T) -> Long,
                immutable: Boolean = false
            ): List<T> {
                if (!forceFullReconcile) return all.filter { syncStatusOf(it) != SyncStatus.SYNCED }
                if (remoteMap == null) return all // If remote check failed, safely upload all local records
                return all.filter { item ->
                    val id = sanitizeDocId(idOf(item), "doc")
                    val remoteTs = remoteMap[id]
                    when {
                        syncStatusOf(item) != SyncStatus.SYNCED -> true
                        remoteTs == null -> true // Missing in Firestore (e.g., new project!)
                        immutable -> false
                        else -> updatedOf(item) > remoteTs + skewToleranceMs
                    }
                }
            }

            val allEmployees = dao.getAllEmployees(uid)
            val allAttendance = dao.getAllAttendance(uid)
            val allDiaries = dao.getAllDiaries(uid)
            val allDigitalDiaries = dao.getAllDigitalDiaries(uid)
            val allPatrols = dao.getAllPatrols(uid)
            val allWildlife = dao.getAllWildlife(uid)
            val allWaterPoints = dao.getAllWaterPoints(uid)
            val allWaterInspections = dao.getAllWaterInspections(uid)
            val allNakaRecords = dao.getAllNakaRecords(uid)
            val allIncidents = dao.getAllIncidents(uid)
            val allSosAlerts = dao.getAllSosAlerts(uid)
            val allTasks = dao.getAllTasks(uid)
            val allDocuments = dao.getAllDocuments(uid)
            val allVaultFolders = dao.getAllVaultFolders(uid)
            val allMapFolders = dao.getAllMapFolders(uid)
            val allMapLayers = dao.getAllMapLayers(uid)
            val allNotifications = dao.getAllNotifications(uid)
            val allAuditLogs = dao.getAllAuditLogs(uid)

            val checkedCount = allEmployees.size + allAttendance.size + allDiaries.size + allDigitalDiaries.size +
                allPatrols.size + allWildlife.size + allWaterPoints.size +
                allWaterInspections.size + allNakaRecords.size + allIncidents.size +
                allSosAlerts.size + allTasks.size + allDocuments.size + allVaultFolders.size +
                allMapFolders.size + allMapLayers.size +
                allNotifications.size + allAuditLogs.size

            val pendingEmployees = selectForUpload(allEmployees, if (forceFullReconcile && allEmployees.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.STAFF, "સ્ટાફ", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingAttendance = selectForUpload(allAttendance, if (forceFullReconcile && allAttendance.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.ATTENDANCE, "હાજરી", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingDiaries = selectForUpload(allDiaries, if (forceFullReconcile && allDiaries.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.DIARY, "ડાયરી", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingDigitalDiaries = selectForUpload(allDigitalDiaries, if (forceFullReconcile && allDigitalDiaries.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.DIGITAL_DIARY, "ડિજિટલ ડાયરી", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingPatrols = selectForUpload(allPatrols, if (forceFullReconcile && allPatrols.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.PATROLS, "પેટ્રોલિંગ", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingWildlife = selectForUpload(allWildlife, if (forceFullReconcile && allWildlife.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.SIGHTINGS, "જૈવવિવિધતા", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingWaterPoints = selectForUpload(allWaterPoints, if (forceFullReconcile && allWaterPoints.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.WATERPOINTS, "વોટર પોઈન્ટ", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingWaterInspections = selectForUpload(allWaterInspections, if (forceFullReconcile && allWaterInspections.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.WATER_INSPECTIONS, "પાણી તપાસ", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingNakaRecords = selectForUpload(allNakaRecords, if (forceFullReconcile && allNakaRecords.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.NAKA_RECORDS, "નાકા રજીસ્ટર", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingIncidents = selectForUpload(allIncidents, if (forceFullReconcile && allIncidents.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.INCIDENTS, "ઘટના/POR", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingSosAlerts = selectForUpload(allSosAlerts, if (forceFullReconcile && allSosAlerts.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.SOS_ALERTS, "SOS એલર્ટ", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingTasks = selectForUpload(allTasks, if (forceFullReconcile && allTasks.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.TASKS, "ટાસ્ક", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingDocuments = selectForUpload(allDocuments, if (forceFullReconcile && allDocuments.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.DOCUMENTS, "દસ્તાવેજ", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingVaultFolders = selectForUpload(allVaultFolders, if (forceFullReconcile && allVaultFolders.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.VAULT_FOLDERS, "દસ્તાવેજ ફોલ્ડર", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingMapFolders = selectForUpload(allMapFolders, if (forceFullReconcile && allMapFolders.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.MAP_FOLDERS, "GIS ફોલ્ડર", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingMapLayers = selectForUpload(allMapLayers, if (forceFullReconcile && allMapLayers.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.MAP_LAYERS, "GIS લેયર", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingNotifications = selectForUpload(allNotifications, if (forceFullReconcile && allNotifications.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.NOTIFICATIONS, "નોટિફિકેશન", transportState) else null, { it.id }, { it.syncStatus }, { it.updatedAtMillis })
            val pendingAuditLogs = selectForUpload(allAuditLogs, if (forceFullReconcile && allAuditLogs.isNotEmpty()) fetchRemoteUpdatedAtMap(uid, ForestSharedCollections.AUDIT_LOGS, "ઓડિટ લોગ", transportState) else null, { it.id }, { it.syncStatus }, { it.createdAtMillis }, immutable = true)

            val totalRecords = pendingEmployees.size + pendingAttendance.size + pendingDiaries.size + pendingDigitalDiaries.size +
                pendingPatrols.size + pendingWildlife.size + pendingWaterPoints.size +
                pendingWaterInspections.size + pendingNakaRecords.size + pendingIncidents.size +
                pendingSosAlerts.size + pendingTasks.size + pendingDocuments.size + pendingVaultFolders.size +
                pendingMapFolders.size + pendingMapLayers.size +
                pendingNotifications.size + pendingAuditLogs.size

            var uploaded = 0
            var failed = 0
            var processed = 0
            var lastError: String? = null
            val failedDetails = mutableListOf<String>()

            fun emitNext(label: String) {
                processed++
                val transportLabel = if (transportState.useRestFallback) "REST HTTPS" else "SDK"
                onProgress(SyncProgress(processed, totalRecords.coerceAtLeast(processed), label, transportLabel))
            }

            // Collect per-table updates safely after writing
            suspend fun handle(
                result: UpsertResult,
                markSynced: suspend () -> Unit,
                markFailed: suspend () -> Unit
            ) {
                when (result) {
                    is UpsertResult.Synced -> {
                        markSynced()
                        uploaded++
                    }
                    is UpsertResult.Failed -> {
                        markFailed()
                        failed++
                        lastError = result.message
                        if (failedDetails.size < 5 && result.message !in failedDetails) {
                            failedDetails.add(result.message)
                        }
                        // Fail-fast on hard timeout so the user isn't stuck waiting N * 15s
                        if (result.code == "DEADLINE_EXCEEDED") {
                            throw FirestoreTimeoutException(result.message)
                        }
                    }
                }
            }

            // 1. Employees
            for (e in pendingEmployees) {
                emitNext("સ્ટાફ")
                handle(
                    syncSingleEmployeeToCloud(uid, e, transportState),
                    markSynced = { dao.updateEmployeeSync(e.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateEmployeeSync(e.id, SyncStatus.PENDING) }
                )
            }

            // 2. Attendance
            for (a in pendingAttendance) {
                emitNext("હાજરી")
                handle(
                    syncSingleAttendanceToCloud(uid, a, transportState),
                    markSynced = { dao.updateAttendanceSync(a.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateAttendanceSync(a.id, SyncStatus.PENDING) }
                )
            }

            // 3. Daily Diaries
            for (d in pendingDiaries) {
                emitNext("ડાયરી")
                handle(
                    syncSingleDailyDiaryToCloud(uid, d, transportState),
                    markSynced = { dao.updateDiarySync(d.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateDiarySync(d.id, SyncStatus.PENDING) }
                )
            }

            // 3b. Digital Diary (/digital_diary)
            for (dd in pendingDigitalDiaries) {
                emitNext("ડિજિટલ ડાયરી")
                handle(
                    syncSingleDigitalDiaryToCloud(uid, dd, transportState),
                    markSynced = { dao.updateDigitalDiarySync(dd.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateDigitalDiarySync(dd.id, SyncStatus.PENDING) }
                )
            }

            // 4. Patrols
            for (p in pendingPatrols) {
                emitNext("પેટ્રોલિંગ")
                handle(
                    syncSinglePatrolToCloud(uid, p, transportState),
                    markSynced = { dao.updatePatrolSync(p.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updatePatrolSync(p.id, SyncStatus.PENDING) }
                )
            }

            // 5. Wildlife / Biodiversity Register Sightings
            for (w in pendingWildlife) {
                emitNext("જૈવવિવિધતા")
                handle(
                    syncSingleWildlifeToCloud(uid, w, transportState),
                    markSynced = { dao.updateWildlifeSync(w.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateWildlifeSync(w.id, SyncStatus.PENDING) }
                )
            }

            // 6. Water Points
            for (wp in pendingWaterPoints) {
                emitNext("વોટર પોઈન્ટ")
                handle(
                    syncSingleWaterPointToCloud(uid, wp, transportState),
                    markSynced = { dao.updateWaterPointSync(wp.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateWaterPointSync(wp.id, SyncStatus.PENDING) }
                )
            }

            // 7. Water Inspections
            for (wi in pendingWaterInspections) {
                emitNext("પાણી તપાસ")
                handle(
                    syncSingleWaterInspectionToCloud(uid, wi, transportState),
                    markSynced = { dao.updateWaterInspectionSync(wi.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateWaterInspectionSync(wi.id, SyncStatus.PENDING) }
                )
            }

            // 8. Naka Records
            for (n in pendingNakaRecords) {
                emitNext("નાકા રજીસ્ટર")
                handle(
                    syncSingleNakaRecordToCloud(uid, n, transportState),
                    markSynced = { dao.updateNakaRecordSync(n.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateNakaRecordSync(n.id, SyncStatus.PENDING) }
                )
            }

            // 9. Incidents
            for (inc in pendingIncidents) {
                emitNext("ઘટના/POR")
                handle(
                    syncSingleIncidentToCloud(uid, inc, transportState),
                    markSynced = { dao.updateIncidentSync(inc.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateIncidentSync(inc.id, SyncStatus.PENDING) }
                )
            }

            // 10. SOS Alerts
            for (sos in pendingSosAlerts) {
                emitNext("SOS એલર્ટ")
                handle(
                    syncSingleSosAlertToCloud(uid, sos, transportState),
                    markSynced = { dao.updateSosAlertSync(sos.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateSosAlertSync(sos.id, SyncStatus.PENDING) }
                )
            }

            // 11. Tasks
            for (t in pendingTasks) {
                emitNext("ટાસ્ક")
                handle(
                    syncSingleTaskToCloud(uid, t, transportState),
                    markSynced = { dao.updateTaskSync(t.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateTaskSync(t.id, SyncStatus.PENDING) }
                )
            }

            // 12. Documents
            for (doc in pendingDocuments) {
                emitNext("દસ્તાવેજ")
                handle(
                    syncSingleDocumentToCloud(uid, doc, transportState),
                    markSynced = { dao.updateDocumentSync(doc.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateDocumentSync(doc.id, SyncStatus.PENDING) }
                )
            }

            // 12b. Vault Folders
            for (fld in pendingVaultFolders) {
                emitNext("દસ્તાવેજ ફોલ્ડર")
                handle(
                    syncSingleVaultFolderToCloud(uid, fld, transportState),
                    markSynced = { dao.updateVaultFolderSync(fld.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateVaultFolderSync(fld.id, SyncStatus.PENDING) }
                )
            }

            // 12c. GIS Map Folders
            for (fld in pendingMapFolders) {
                emitNext("GIS ફોલ્ડર")
                handle(
                    syncSingleMapFolderToCloud(uid, fld, transportState),
                    markSynced = { dao.updateMapFolderSync(fld.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateMapFolderSync(fld.id, SyncStatus.PENDING) }
                )
            }

            // 12d. GIS Map Layers
            for (layer in pendingMapLayers) {
                emitNext("GIS લેયર")
                handle(
                    syncSingleMapLayerToCloud(uid, layer, transportState),
                    markSynced = { dao.updateMapLayerSync(layer.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateMapLayerSync(layer.id, SyncStatus.PENDING) }
                )
            }

            // 13. Notifications
            for (n in pendingNotifications) {
                emitNext("નોટિફિકેશન")
                handle(
                    syncSingleNotificationToCloud(uid, n, transportState),
                    markSynced = { dao.updateNotificationSync(n.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateNotificationSync(n.id, SyncStatus.PENDING) }
                )
            }

            // 14. Audit Logs (append-only)
            for (log in pendingAuditLogs) {
                emitNext("ઓડિટ લોગ")
                handle(
                    syncSingleAuditLogToCloud(uid, log, transportState),
                    markSynced = { dao.updateAuditLogSync(log.id, SyncStatus.SYNCED) },
                    markFailed = { dao.updateAuditLogSync(log.id, SyncStatus.PENDING) }
                )
            }

            if (failed == 0) {
                prefs.updateLastSyncTime(System.currentTimeMillis())
            }
            Result.success(
                SyncSummary(
                    uploadedCount = uploaded,
                    failedCount = failed,
                    lastError = lastError,
                    failedDetails = failedDetails,
                    usedRestFallback = transportState.useRestFallback,
                    checkedCount = checkedCount
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ForestSharedCollections.STAFF)
            Result.failure(Exception(formatFirestoreErrorGujarati(e, "ક્લાઉડ સિંક"), e))
        }
    }

    // --- Cloud Restore (Shared Global Firestore Collections -> Room) ---
    suspend fun restoreFromCloud(
        uid: String,
        onCloudStaffCount: (Int) -> Unit = {}
    ): Result<Int> {
        if (uid == UserSessionPreferences.LOCAL_MODE_UID || currentAuthUid() == null) {
            return Result.failure(IllegalStateException(com.example.data.remote.SafeFirestoreWrite.MSG_LOGIN_REQUIRED_GU))
        }
        if (db == null) {
            return Result.failure(IllegalStateException("ક્લાઉડ ડેટાબેઝ ઉપલબ્ધ નથી."))
        }
        return try {
            val authRes = com.example.data.remote.SafeFirestoreWrite.ensureAuthenticatedAndFreshToken(context, forceRefresh = true)
            val (user, freshToken) = authRes.getOrElse { return Result.failure(it) }
            val currentUid = user.uid
            check(currentUid == uid) { "લૉગિન થયેલ Google એકાઉન્ટ મેચ થતું નથી. ફરીથી લોગિન કરો." }
            runCatching { com.example.data.remote.SafeFirestoreWrite.ensureUserProfileDocument(context) }
            val transportState = SyncTransportState(
                config = FirebaseSafeAccess.getConfigInfo(context),
                idToken = freshToken
            )
            val userDoc = requireDb().collection(ForestSharedCollections.USERS).document(uid)
            var restored = 0
            val errors = mutableListOf<String>()

            // Restore Profile if present (non-fatal if missing or offline hiccup)
            runCatching {
                val profileSnap = withFirestoreTimeout(10_000L) {
                    userDoc.get().await()
                }
                if (profileSnap.exists()) {
                    val role = UserRole.safeValueOf(profileSnap.getString("role"))
                    prefs.saveProfile(
                        displayName = profileSnap.getString("displayName").orEmpty(),
                        role = role,
                        assignedBeat = profileSnap.getString("assignedBeat") ?: role.defaultBeat,
                        mobileNumber = profileSnap.getString("mobileNumber").orEmpty(),
                        foresterPhone = profileSnap.getString("foresterPhone").orEmpty(),
                        rfoPhone = profileSnap.getString("rfoPhone").orEmpty()
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
            }

            data class RemoteRow(
                val id: String,
                val data: Map<String, Any?>,
                val createdAtMillis: Long,
                val updatedAtMillis: Long
            ) {
                fun str(key: String): String = (data[key] as? String).orEmpty()
                fun dbl(key: String): Double = (data[key] as? Number)?.toDouble() ?: 0.0
                fun int(key: String, default: Int = 0): Int = (data[key] as? Number)?.toInt() ?: default
                fun long(key: String): Long = (data[key] as? Number)?.toLong() ?: 0L
                fun bool(key: String, default: Boolean = false): Boolean = (data[key] as? Boolean) ?: default
            }

            fun sdkTsMillis(doc: DocumentSnapshot, key: String): Long =
                doc.getTimestamp(key, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
                    ?: System.currentTimeMillis()

            suspend fun fetchCollectionRows(collection: String, label: String): List<RemoteRow>? {
                if (!transportState.useRestFallback) {
                    try {
                        val docs = withFirestoreTimeout(10_000L) {
                            requireDb().collection(collection).get().await().documents
                        }
                        return docs.map { doc ->
                            RemoteRow(
                                id = doc.id,
                                data = doc.data.orEmpty(),
                                createdAtMillis = sdkTsMillis(doc, "createdAt"),
                                updatedAtMillis = sdkTsMillis(doc, "updatedAt")
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        val code = extractFirestoreErrorCode(e)
                        if (isTimeoutError(e) || code == "DEADLINE_EXCEEDED" || code == "UNAVAILABLE" || code == "NOT_FOUND") {
                            transportState.useRestFallback = true
                        } else {
                            handleFirestoreError(e, OperationType.LIST, collection)
                            val msg = formatFirestoreErrorGujarati(e, "$label (/$collection)")
                            if (msg !in errors) errors.add(msg)
                            return null
                        }
                    }
                }
                val token = transportState.idToken ?: fetchIdToken(forceRefresh = false)?.also { transportState.idToken = it }
                if (token == null) {
                    val msg = "$label (/$collection): Google લોગિન ટોકન મળ્યું નથી [UNAUTHENTICATED]."
                    if (msg !in errors) errors.add(msg)
                    return null
                }
                return when (
                    val res = FirestoreRestFallback.listCollection(
                        projectId = transportState.config.projectId,
                        databaseId = transportState.effectiveDatabaseId,
                        idToken = token,
                        collectionPath = collection,
                        moduleLabel = "$label (/$collection)"
                    )
                ) {
                    is RestCallResult.Success -> {
                        val now = System.currentTimeMillis()
                        res.data.map { (docId, fields) ->
                            RemoteRow(
                                id = docId,
                                data = fields,
                                createdAtMillis = parseAnyTimestampMillis(fields["createdAt"]).takeIf { it > 0L } ?: now,
                                updatedAtMillis = parseAnyTimestampMillis(fields["updatedAt"]).takeIf { it > 0L } ?: now
                            )
                        }
                    }
                    is RestCallResult.Failure -> {
                        if (res.message !in errors) errors.add(res.message)
                        null
                    }
                }
            }

            suspend fun restoreCollection(
                collection: String,
                label: String,
                onCount: ((Int) -> Unit)? = null,
                block: suspend (RemoteRow) -> Unit
            ) {
                val rows = fetchCollectionRows(collection, label) ?: return
                onCount?.invoke(rows.size)
                rows.forEach { row ->
                    block(row)
                    restored++
                }
            }

            // 1. Restore Staff (/staff)
            restoreCollection(ForestSharedCollections.STAFF, "સ્ટાફ", onCount = onCloudStaffCount) { row ->
                val local = dao.getEmployeeById(row.id)
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                dao.upsertEmployee(
                    EmployeeEntity(
                        id = row.id,
                        ownerUid = uid,
                        name = row.str("name"),
                        mobileNumber = row.str("mobileNumber"),
                        staffType = row.str("staffType").ifBlank { "PERMANENT" },
                        postOrBeat = row.str("postOrBeat"),
                        designation = local?.designation.orEmpty(),
                        assignedBeat = local?.assignedBeat.orEmpty(),
                        employeeCode = local?.employeeCode.orEmpty(),
                        assignedDuty = row.str("assignedDuty"),
                        customDuties = local?.customDuties.orEmpty(),
                        joinDate = row.str("joinDate"),
                        currentBeatJoinDate = local?.currentBeatJoinDate.orEmpty(),
                        retirementDate = local?.retirementDate.orEmpty(),
                        bloodGroup = local?.bloodGroup.orEmpty(),
                        emergencyContactName = local?.emergencyContactName.orEmpty(),
                        emergencyContactPhone = local?.emergencyContactPhone.orEmpty(),
                        dailyWageRate = local?.dailyWageRate ?: 0.0,
                        status = row.str("status").ifBlank { "ACTIVE" },
                        photoPath = row.str("photoPath"),
                        employmentHistory = row.str("employmentHistory"),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = row.createdAtMillis,
                        updatedAtMillis = row.updatedAtMillis
                    )
                )
            }

            // 2. Restore Attendance (/attendance)
            val localAttMap = dao.getAllAttendance(uid).associateBy { it.id }
            restoreCollection(ForestSharedCollections.ATTENDANCE, "હાજરી") { row ->
                val local = localAttMap[row.id]
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                val rawStatus = row.str("status").ifBlank { "P" }
                val rawNotes = row.str("notes")
                val tagMatch = Regex("^\\[(CL|EL|ML)]\\s*").find(rawNotes)
                val restoredStatus = if (rawStatus == "L" && tagMatch != null) tagMatch.groupValues[1] else rawStatus
                val restoredNotes = if (rawStatus == "L" && tagMatch != null) rawNotes.removePrefix(tagMatch.value) else rawNotes
                dao.upsertAttendance(
                    AttendanceEntity(
                        id = row.id,
                        ownerUid = uid,
                        employeeId = row.str("employeeId"),
                        employeeName = row.str("employeeName"),
                        date = row.str("date"),
                        status = restoredStatus,
                        dutyAllocation = row.str("dutyAllocation"),
                        beat = row.str("beat"),
                        notes = restoredNotes,
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = row.createdAtMillis,
                        updatedAtMillis = row.updatedAtMillis
                    )
                )
            }

            // 3. Restore Diaries (/diary)
            val localDiaryMap = dao.getAllDiaries(uid).associateBy { it.id }
            restoreCollection(ForestSharedCollections.DIARY, "ડાયરી") { row ->
                val local = localDiaryMap[row.id]
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                dao.upsertDiary(
                    DailyDiaryEntity(
                        id = row.id,
                        ownerUid = uid,
                        date = row.str("date"),
                        post = row.str("post"),
                        employeeName = row.str("employeeName"),
                        dutyTime = row.str("dutyTime"),
                        patrolRoute = row.str("patrolRoute"),
                        patrolStartTime = row.str("patrolStartTime"),
                        patrolEndTime = row.str("patrolEndTime"),
                        startGps = row.str("startGps"),
                        endGps = row.str("endGps"),
                        patrolDistanceKm = row.dbl("patrolDistanceKm"),
                        dayWork = row.str("dayWork"),
                        wildlifeObservation = row.str("wildlifeObservation"),
                        waterPointStatus = row.str("waterPointStatus"),
                        fireLineWork = row.str("fireLineWork"),
                        feranu = row.str("feranu"),
                        otherNotes = row.str("otherNotes"),
                        photoPath = row.str("photoPath"),
                        workflowStatus = row.str("workflowStatus").ifBlank { "DRAFT" },
                        reviewedBy = row.str("reviewedBy"),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = row.createdAtMillis,
                        updatedAtMillis = row.updatedAtMillis
                    )
                )
            }

            // 3b. Restore Digital Diary (/digital_diary)
            val localDigitalDiaryMap = dao.getAllDigitalDiaries(uid).associateBy { it.id }
            restoreCollection(ForestSharedCollections.DIGITAL_DIARY, "ડિજિટલ ડાયરી") { row ->
                val local = localDigitalDiaryMap[row.id]
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                dao.upsertDigitalDiary(
                    DigitalDiaryEntity(
                        id = row.id,
                        ownerUid = uid,
                        date = row.str("date"),
                        time = row.str("time"),
                        title = row.str("title"),
                        beatOrLocation = row.str("beatOrLocation"),
                        content = row.str("content"),
                        attachmentsJson = row.str("attachmentsJson").ifBlank { "[]" },
                        isPinned = row.bool("isPinned"),
                        authorName = row.str("authorName"),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = row.createdAtMillis,
                        updatedAtMillis = row.updatedAtMillis
                    )
                )
            }

            // 4. Restore Patrols (/patrols)
            val localPatrolMap = dao.getAllPatrols(uid).associateBy { it.id }
            restoreCollection(ForestSharedCollections.PATROLS, "પેટ્રોલિંગ") { row ->
                val local = localPatrolMap[row.id]
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                val rawRoute = row.str("routePoints").ifBlank { "[]" }
                val isSmart = rawRoute.trimStart().startsWith("{")
                val baseEntity = PatrolSessionEntity(
                    id = row.id,
                    ownerUid = uid,
                    employeeName = row.str("employeeName"),
                    beat = row.str("beat"),
                    date = row.str("date"),
                    startTime = row.str("startTime"),
                    endTime = row.str("endTime"),
                    distanceKm = row.dbl("distanceKm"),
                    routePoints = rawRoute,
                    status = row.str("status").ifBlank { "COMPLETED" },
                    notes = row.str("notes"),
                    smartDataJson = if (isSmart) rawRoute else local?.smartDataJson.orEmpty(),
                    syncStatus = SyncStatus.SYNCED,
                    createdAtMillis = row.createdAtMillis,
                    updatedAtMillis = row.updatedAtMillis
                )
                val finalEntity = if (isSmart) {
                    val rec = com.example.util.SmartPatrolEngine.decodePatrolEntity(baseEntity)
                    baseEntity.copy(
                        role = rec.role,
                        totalDurationMinutes = rec.totalDurationMinutes,
                        coveragePercent = rec.coveragePercent,
                        integrityFlag = rec.integrityFlag,
                        integrityReason = rec.integrityReason
                    )
                } else {
                    baseEntity
                }
                dao.upsertPatrol(finalEntity)
            }

            // 5. Restore Wildlife & Biodiversity Register (/sightings)
            val localWildlifeMap = dao.getAllWildlife(uid).associateBy { it.id }
            restoreCollection(ForestSharedCollections.SIGHTINGS, "જૈવવિવિધતા") { row ->
                val local = localWildlifeMap[row.id]
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                dao.upsertWildlife(
                    WildlifeSightingEntity(
                        id = row.id,
                        ownerUid = uid,
                        species = row.str("species"),
                        maleCount = row.int("maleCount"),
                        femaleCount = row.int("femaleCount"),
                        cubsCount = row.int("cubsCount"),
                        totalCount = row.int("totalCount"),
                        date = row.str("date"),
                        time = row.str("time"),
                        location = row.str("location"),
                        beat = row.str("beat"),
                        latitude = row.dbl("latitude"),
                        longitude = row.dbl("longitude"),
                        observerName = row.str("observerName"),
                        behaviour = row.str("behaviour"),
                        photoPath = row.str("photoPath"),
                        videoPath = row.str("videoPath"),
                        notes = row.str("notes"),
                        aiAnalysis = row.str("aiAnalysis"),
                        restrictedLocation = row.bool("restrictedLocation"),
                        entryCategory = row.str("entryCategory").ifBlank { "ANIMALS" },
                        scientificName = row.str("scientificName"),
                        leavesDesc = row.str("leavesDesc"),
                        trunkBarkDesc = row.str("trunkBarkDesc"),
                        flowerDesc = row.str("flowerDesc"),
                        fruitSeedDesc = row.str("fruitSeedDesc"),
                        floweringMonths = row.str("floweringMonths"),
                        fruitingMonths = row.str("fruitingMonths"),
                        medicinalValue = row.str("medicinalValue"),
                        wildlifeUse = row.str("wildlifeUse"),
                        conservationStatus = row.str("conservationStatus"),
                        leafPhotoPath = row.str("leafPhotoPath"),
                        trunkPhotoPath = row.str("trunkPhotoPath"),
                        flowerPhotoPath = row.str("flowerPhotoPath"),
                        fruitPhotoPath = row.str("fruitPhotoPath"),
                        estimatedAge = row.str("estimatedAge"),
                        physicalCondition = row.str("physicalCondition"),
                        habitat = row.str("habitat"),
                        indirectSigns = row.str("indirectSigns"),
                        englishName = row.str("englishName"),
                        fieldIdMarks = row.str("fieldIdMarks"),
                        safetyBadge = row.str("safetyBadge").ifBlank { "COMMON" },
                        ecologicalUse = row.str("ecologicalUse"),
                        seasonality = row.str("seasonality"),
                        verificationStatus = row.str("verificationStatus").ifBlank { "PENDING" },
                        verifiedBy = row.str("verifiedBy"),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = row.createdAtMillis,
                        updatedAtMillis = row.updatedAtMillis
                    )
                )
            }

            // 6. Restore Water Points (/waterpoints) & Inspections (/water_inspections)
            val localWpMap = dao.getAllWaterPoints(uid).associateBy { it.id }
            restoreCollection(ForestSharedCollections.WATERPOINTS, "વોટર પોઈન્ટ") { row ->
                val local = localWpMap[row.id]
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                dao.upsertWaterPoint(
                    WaterPointEntity(
                        id = row.id,
                        ownerUid = uid,
                        name = row.str("name"),
                        beat = row.str("beat"),
                        latitude = row.dbl("latitude"),
                        longitude = row.dbl("longitude"),
                        waterLevel = row.str("waterLevel").ifBlank { "FULL" },
                        inspectionDate = row.str("inspectionDate"),
                        inspectorName = row.str("inspectorName"),
                        photoPath = row.str("photoPath"),
                        notes = row.str("notes"),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = row.createdAtMillis,
                        updatedAtMillis = row.updatedAtMillis
                    )
                )
            }

            val localWiMap = dao.getAllWaterInspections(uid).associateBy { it.id }
            restoreCollection(ForestSharedCollections.WATER_INSPECTIONS, "પાણી તપાસ") { row ->
                val local = localWiMap[row.id]
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                dao.upsertWaterInspection(
                    WaterInspectionEntity(
                        id = row.id,
                        ownerUid = uid,
                        waterPointId = row.str("waterPointId"),
                        waterPointName = row.str("waterPointName"),
                        beat = row.str("beat"),
                        waterLevel = row.str("waterLevel").ifBlank { "FULL" },
                        inspectionDate = row.str("inspectionDate"),
                        inspectorName = row.str("inspectorName"),
                        photoPath = row.str("photoPath"),
                        notes = row.str("notes"),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = row.createdAtMillis,
                        updatedAtMillis = row.updatedAtMillis
                    )
                )
            }

            // 7. Restore Naka, Incidents, SOS, Tasks, Documents, Notifications
            val localNakaMap = dao.getAllNakaRecords(uid).associateBy { it.id }
            restoreCollection(ForestSharedCollections.NAKA_RECORDS, "નાકા રજીસ્ટર") { row ->
                val local = localNakaMap[row.id]
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                dao.upsertNakaRecord(
                    NakaRecordEntity(
                        id = row.id,
                        ownerUid = uid,
                        date = row.str("date"),
                        time = row.str("time"),
                        vehicleNumber = row.str("vehicleNumber"),
                        vehicleType = row.str("vehicleType"),
                        visitorCount = row.int("visitorCount"),
                        visitPurpose = row.str("visitPurpose"),
                        entryTime = row.str("entryTime"),
                        exitTime = row.str("exitTime"),
                        suspiciousActivity = row.bool("suspiciousActivity"),
                        photoPath = row.str("photoPath"),
                        notes = row.str("notes"),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = row.createdAtMillis,
                        updatedAtMillis = row.updatedAtMillis
                    )
                )
            }

            val localIncMap = dao.getAllIncidents(uid).associateBy { it.id }
            restoreCollection(ForestSharedCollections.INCIDENTS, "ઘટના/POR") { row ->
                val local = localIncMap[row.id]
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                dao.upsertIncident(
                    IncidentEntity(
                        id = row.id,
                        ownerUid = uid,
                        incidentType = row.str("incidentType"),
                        dateTime = row.str("dateTime"),
                        location = row.str("location"),
                        latitude = row.dbl("latitude"),
                        longitude = row.dbl("longitude"),
                        details = row.str("details"),
                        vehiclePersonDetails = row.str("vehiclePersonDetails"),
                        photoPath = row.str("photoPath"),
                        preliminaryAction = row.str("preliminaryAction"),
                        reportingStaff = row.str("reportingStaff"),
                        recordCategory = row.str("recordCategory").ifBlank { "PRELIMINARY" },
                        porNumber = row.str("porNumber"),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = row.createdAtMillis,
                        updatedAtMillis = row.updatedAtMillis
                    )
                )
            }

            val localSosMap = dao.getAllSosAlerts(uid).associateBy { it.id }
            restoreCollection(ForestSharedCollections.SOS_ALERTS, "SOS એલર્ટ") { row ->
                val local = localSosMap[row.id]
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                dao.upsertSosAlert(
                    SosAlertEntity(
                        id = row.id,
                        ownerUid = uid,
                        category = row.str("category"),
                        dateTime = row.str("dateTime"),
                        latitude = row.dbl("latitude"),
                        longitude = row.dbl("longitude"),
                        reportingStaff = row.str("reportingStaff"),
                        photoPath = row.str("photoPath"),
                        message = row.str("message"),
                        status = row.str("status").ifBlank { "CREATED" },
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = row.createdAtMillis,
                        updatedAtMillis = row.updatedAtMillis
                    )
                )
            }

            val localTaskMap = dao.getAllTasks(uid).associateBy { it.id }
            restoreCollection(ForestSharedCollections.TASKS, "ટાસ્ક") { row ->
                val local = localTaskMap[row.id]
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                dao.upsertTask(
                    ForestTaskEntity(
                        id = row.id,
                        ownerUid = uid,
                        title = row.str("title"),
                        description = row.str("description"),
                        category = row.str("category"),
                        assignedTo = row.str("assignedTo"),
                        beat = row.str("beat"),
                        dueDate = row.str("dueDate"),
                        priority = row.str("priority").ifBlank { "MEDIUM" },
                        status = row.str("status").ifBlank { "PENDING" },
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = row.createdAtMillis,
                        updatedAtMillis = row.updatedAtMillis
                    )
                )
            }

            val localDocMap = dao.getAllDocuments(uid).associateBy { it.id }
            restoreCollection(ForestSharedCollections.DOCUMENTS, "દસ્તાવેજ") { row ->
                val local = localDocMap[row.id]
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                val remotePath = row.str("filePath")
                val keepLocalPath = local?.filePath?.takeIf { it.isNotBlank() && java.io.File(it).exists() } ?: remotePath
                val remotePdfName = row.str("pdfName")
                val remotePdfSize = row.long("pdfSizeBytes")
                val rawSummary = row.str("assetSummaryJson").ifBlank { local?.assetSummaryJson.orEmpty() }
                val mergedSummary = com.example.util.DocumentVaultHelper.mergeRemoteDownloadUrlIntoSummary(
                    rawSummaryJson = rawSummary,
                    topLevelDownloadUrl = row.str("downloadURL"),
                    fallbackPdfName = remotePdfName,
                    fallbackPdfSize = remotePdfSize
                )
                dao.upsertDocument(
                    ForestDocumentEntity(
                        id = row.id,
                        ownerUid = uid,
                        title = row.str("title"),
                        category = row.str("category"),
                        docNumber = row.str("docNumber"),
                        date = row.str("date"),
                        filePath = keepLocalPath,
                        notes = row.str("notes"),
                        customCategory = row.str("customCategory"),
                        beat = row.str("beat"),
                        isPinned = row.bool("isPinned"),
                        pdfName = remotePdfName,
                        pdfSizeBytes = remotePdfSize,
                        photoPathsJson = local?.photoPathsJson ?: "[]",
                        assetSummaryJson = mergedSummary,
                        folderId = row.str("folderId").takeIf { it.isNotBlank() },
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = row.createdAtMillis,
                        updatedAtMillis = row.updatedAtMillis
                    )
                )
            }

            val localFolderMap = dao.getAllVaultFolders(uid).associateBy { it.id }
            restoreCollection(ForestSharedCollections.VAULT_FOLDERS, "દસ્તાવેજ ફોલ્ડર") { row ->
                val local = localFolderMap[row.id]
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                val name = row.str("name").trim()
                if (name.isBlank()) return@restoreCollection
                dao.upsertVaultFolder(
                    VaultFolderEntity(
                        id = row.id,
                        ownerUid = uid,
                        name = name,
                        parentId = row.str("parentId").takeIf { it.isNotBlank() },
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = row.createdAtMillis,
                        updatedAtMillis = row.updatedAtMillis
                    )
                )
            }

            val localMapFolderMap = dao.getAllMapFolders(uid).associateBy { it.id }
            restoreCollection(ForestSharedCollections.MAP_FOLDERS, "GIS ફોલ્ડર") { row ->
                val local = localMapFolderMap[row.id]
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                val name = row.str("name").trim()
                if (name.isBlank()) return@restoreCollection
                dao.upsertMapFolder(
                    MapFolderEntity(
                        id = row.id,
                        ownerUid = uid,
                        name = name,
                        parentId = row.str("parentId").takeIf { it.isNotBlank() },
                        colorHex = row.str("color").ifBlank { "#0B3624" },
                        isExpanded = row.bool("isExpanded", true),
                        isVisible = row.bool("isVisible", true),
                        sortOrder = row.int("sortOrder", 0),
                        isDefaultSeed = row.bool("isDefaultSeed", false),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = row.createdAtMillis,
                        updatedAtMillis = row.updatedAtMillis
                    )
                )
            }

            val localMapLayerMap = dao.getAllMapLayers(uid).associateBy { it.id }
            restoreCollection(ForestSharedCollections.MAP_LAYERS, "GIS લેયર") { row ->
                val local = localMapLayerMap[row.id]
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                val name = row.str("name").trim()
                val folderId = row.str("folderId").trim()
                if (name.isBlank() || folderId.isBlank()) return@restoreCollection
                dao.upsertMapLayer(
                    MapLayerEntity(
                        id = row.id,
                        ownerUid = uid,
                        folderId = folderId,
                        name = name,
                        fileName = row.str("fileName"),
                        sourceType = row.str("sourceType").ifBlank { "KML" },
                        colorHex = row.str("color").ifBlank { "#D4AF37" },
                        isVisible = row.bool("isVisible", true),
                        placemarkCount = row.int("placemarkCount", 0),
                        lineCount = row.int("lineCount", 0),
                        polygonCount = row.int("polygonCount", 0),
                        featuresJson = row.str("featuresJson").ifBlank { local?.featuresJson ?: "{}" },
                        localRawPath = local?.localRawPath.orEmpty(),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = row.createdAtMillis,
                        updatedAtMillis = row.updatedAtMillis
                    )
                )
            }

            val localNotifMap = dao.getAllNotifications(uid).associateBy { it.id }
            restoreCollection(ForestSharedCollections.NOTIFICATIONS, "નોટિફિકેશન") { row ->
                val local = localNotifMap[row.id]
                if (local != null && local.syncStatus != SyncStatus.SYNCED && local.updatedAtMillis > row.updatedAtMillis) {
                    return@restoreCollection
                }
                dao.upsertNotification(
                    FieldNotificationEntity(
                        id = row.id,
                        ownerUid = uid,
                        title = row.str("title"),
                        body = row.str("body"),
                        category = row.str("category"),
                        dateTime = row.str("dateTime"),
                        read = row.bool("read"),
                        syncStatus = SyncStatus.SYNCED,
                        createdAtMillis = row.createdAtMillis,
                        updatedAtMillis = row.updatedAtMillis
                    )
                )
            }

            if (errors.isNotEmpty()) {
                val msg = if (restored > 0) {
                    "આંશિક રિસ્ટોર ($restored રેકોર્ડ સાચવાયા). ${errors.first()}"
                } else {
                    errors.first()
                }
                return Result.failure(Exception(msg))
            }

            prefs.updateLastSyncTime(System.currentTimeMillis())
            Result.success(restored)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, ForestSharedCollections.STAFF)
            Result.failure(Exception(formatFirestoreErrorGujarati(e, "ક્લાઉડ રિસ્ટોર"), e))
        }
    }

    // --- Manual Local JSON Backup & Restore ---
    suspend fun exportBackupJson(uid: String): String {
        val root = JSONObject()
        root.put("app", "KhodiyarRoundFieldApp")
        root.put("exportedAt", nowDateTime())
        root.put("employees", JSONArray().apply {
            dao.getAllEmployees(uid).forEach { e ->
                put(JSONObject().apply {
                    put("id", e.id); put("name", e.name); put("mobileNumber", e.mobileNumber)
                    put("staffType", e.staffType); put("postOrBeat", e.postOrBeat)
                    put("designation", e.designation); put("assignedBeat", e.assignedBeat)
                    put("employeeCode", e.employeeCode)
                    put("assignedDuty", e.assignedDuty); put("customDuties", e.customDuties)
                    put("joinDate", e.joinDate); put("currentBeatJoinDate", e.currentBeatJoinDate)
                    put("retirementDate", e.retirementDate)
                    put("bloodGroup", e.bloodGroup)
                    put("emergencyContactName", e.emergencyContactName)
                    put("emergencyContactPhone", e.emergencyContactPhone)
                    put("dailyWageRate", e.dailyWageRate)
                    put("status", e.status); put("employmentHistory", e.employmentHistory)
                })
            }
        })
        root.put("attendance", JSONArray().apply {
            dao.getAllAttendance(uid).forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id); put("employeeId", a.employeeId); put("employeeName", a.employeeName)
                    put("date", a.date); put("status", a.status); put("dutyAllocation", a.dutyAllocation)
                    put("beat", a.beat); put("notes", a.notes)
                })
            }
        })
        root.put("daily_diaries", JSONArray().apply {
            dao.getAllDiaries(uid).forEach { d ->
                put(JSONObject().apply {
                    put("id", d.id); put("date", d.date); put("post", d.post); put("employeeName", d.employeeName)
                    put("dutyTime", d.dutyTime); put("patrolRoute", d.patrolRoute)
                    put("patrolDistanceKm", d.patrolDistanceKm); put("dayWork", d.dayWork)
                    put("wildlifeObservation", d.wildlifeObservation); put("waterPointStatus", d.waterPointStatus)
                    put("fireLineWork", d.fireLineWork); put("feranu", d.feranu); put("otherNotes", d.otherNotes)
                    put("workflowStatus", d.workflowStatus)
                })
            }
        })
        root.put("wildlife", JSONArray().apply {
            dao.getAllWildlife(uid).forEach { w ->
                put(JSONObject().apply {
                    put("id", w.id); put("species", w.species); put("maleCount", w.maleCount)
                    put("femaleCount", w.femaleCount); put("cubsCount", w.cubsCount); put("totalCount", w.totalCount)
                    put("date", w.date); put("time", w.time); put("location", w.location); put("beat", w.beat)
                    put("latitude", w.latitude); put("longitude", w.longitude); put("observerName", w.observerName)
                    put("behaviour", w.behaviour); put("notes", w.notes); put("aiAnalysis", w.aiAnalysis)
                    put("restrictedLocation", w.restrictedLocation)
                    put("entryCategory", w.entryCategory); put("scientificName", w.scientificName)
                    put("leavesDesc", w.leavesDesc); put("trunkBarkDesc", w.trunkBarkDesc)
                    put("flowerDesc", w.flowerDesc); put("fruitSeedDesc", w.fruitSeedDesc)
                    put("floweringMonths", w.floweringMonths); put("fruitingMonths", w.fruitingMonths)
                    put("medicinalValue", w.medicinalValue); put("wildlifeUse", w.wildlifeUse)
                    put("conservationStatus", w.conservationStatus)
                    put("estimatedAge", w.estimatedAge); put("physicalCondition", w.physicalCondition)
                    put("habitat", w.habitat); put("indirectSigns", w.indirectSigns)
                    put("englishName", w.englishName); put("fieldIdMarks", w.fieldIdMarks)
                    put("safetyBadge", w.safetyBadge); put("ecologicalUse", w.ecologicalUse)
                    put("seasonality", w.seasonality); put("verificationStatus", w.verificationStatus)
                    put("verifiedBy", w.verifiedBy)
                })
            }
        })
        root.put("water_points", JSONArray().apply {
            dao.getAllWaterPoints(uid).forEach { wp ->
                put(JSONObject().apply {
                    put("id", wp.id); put("name", wp.name); put("beat", wp.beat)
                    put("latitude", wp.latitude); put("longitude", wp.longitude)
                    put("waterLevel", wp.waterLevel); put("inspectionDate", wp.inspectionDate)
                    put("inspectorName", wp.inspectorName); put("notes", wp.notes)
                })
            }
        })
        root.put("naka_records", JSONArray().apply {
            dao.getAllNakaRecords(uid).forEach { n ->
                put(JSONObject().apply {
                    put("id", n.id); put("date", n.date); put("time", n.time)
                    put("vehicleNumber", n.vehicleNumber); put("vehicleType", n.vehicleType)
                    put("visitorCount", n.visitorCount); put("visitPurpose", n.visitPurpose)
                    put("entryTime", n.entryTime); put("exitTime", n.exitTime)
                    put("suspiciousActivity", n.suspiciousActivity); put("notes", n.notes)
                })
            }
        })
        root.put("incidents", JSONArray().apply {
            dao.getAllIncidents(uid).forEach { inc ->
                put(JSONObject().apply {
                    put("id", inc.id); put("incidentType", inc.incidentType); put("dateTime", inc.dateTime)
                    put("location", inc.location); put("details", inc.details)
                    put("preliminaryAction", inc.preliminaryAction); put("reportingStaff", inc.reportingStaff)
                    put("recordCategory", inc.recordCategory); put("porNumber", inc.porNumber)
                })
            }
        })
        root.put("sos_alerts", JSONArray().apply {
            dao.getAllSosAlerts(uid).forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id); put("category", s.category); put("dateTime", s.dateTime)
                    put("latitude", s.latitude); put("longitude", s.longitude)
                    put("reportingStaff", s.reportingStaff); put("message", s.message); put("status", s.status)
                })
            }
        })
        return root.toString(2)
    }

    suspend fun importBackupJson(uid: String, jsonText: String): Result<Int> {
        return try {
            val root = JSONObject(jsonText)
            if (root.optString("app") != "KhodiyarRoundFieldApp") {
                return Result.failure(IllegalArgumentException("અમાન્ય બેકઅપ ફાઇલ ફોર્મેટ."))
            }
            val safeIdRegex = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
            fun safeId(raw: String, prefix: String): String =
                if (safeIdRegex.matches(raw)) raw else newId(prefix)

            val allowedStaffTypes = setOf("PERMANENT", "TEMPORARY")
            val allowedEmpStatuses = setOf("ACTIVE", "INACTIVE")
            val allowedAttStatuses = setOf("P", "A", "CL", "EL", "ML", "L", "OD", "WO", "HD")
            val allowedWaterLevels = setOf("FULL", "HALF", "LOW", "EMPTY")

            var count = 0
            val now = System.currentTimeMillis()
            root.optJSONArray("employees")?.let { arr ->
                val limit = minOf(arr.length(), 1000)
                for (i in 0 until limit) {
                    val o = arr.getJSONObject(i)
                    val name = o.optString("name").trim().take(120)
                    if (name.isBlank()) continue
                    val staffType = o.optString("staffType", "PERMANENT")
                    val status = o.optString("status", "ACTIVE")
                    dao.upsertEmployee(
                        EmployeeEntity(
                            id = safeId(o.optString("id"), "emp"),
                            ownerUid = uid,
                            name = name,
                            mobileNumber = o.optString("mobileNumber").take(25),
                            staffType = if (staffType in allowedStaffTypes) staffType else "PERMANENT",
                            postOrBeat = o.optString("postOrBeat").take(100),
                            designation = o.optString("designation").take(80),
                            assignedBeat = o.optString("assignedBeat").take(80),
                            employeeCode = o.optString("employeeCode").take(40),
                            assignedDuty = o.optString("assignedDuty").take(1500),
                            customDuties = o.optString("customDuties").take(500),
                            joinDate = o.optString("joinDate").take(30),
                            currentBeatJoinDate = o.optString("currentBeatJoinDate").take(30),
                            retirementDate = o.optString("retirementDate").take(30),
                            bloodGroup = o.optString("bloodGroup").take(16),
                            emergencyContactName = o.optString("emergencyContactName").take(120),
                            emergencyContactPhone = o.optString("emergencyContactPhone").take(25),
                            dailyWageRate = o.optDouble("dailyWageRate", 0.0).coerceAtLeast(0.0),
                            status = if (status in allowedEmpStatuses) status else "ACTIVE",
                            employmentHistory = o.optString("employmentHistory").take(4000),
                            syncStatus = SyncStatus.PENDING,
                            updatedAtMillis = now
                        )
                    )
                    count++
                }
            }
            root.optJSONArray("attendance")?.let { arr ->
                val limit = minOf(arr.length(), 5000)
                for (i in 0 until limit) {
                    val o = arr.getJSONObject(i)
                    val empId = o.optString("employeeId").take(128)
                    val date = o.optString("date").take(20)
                    if (empId.isBlank() || date.isBlank()) continue
                    val attStatus = o.optString("status", "P")
                    dao.upsertAttendance(
                        AttendanceEntity(
                            id = safeId(o.optString("id"), "att"),
                            ownerUid = uid,
                            employeeId = empId,
                            employeeName = o.optString("employeeName").take(120),
                            date = date,
                            status = if (attStatus in allowedAttStatuses) attStatus else "P",
                            dutyAllocation = o.optString("dutyAllocation").take(120),
                            beat = o.optString("beat").take(80),
                            notes = o.optString("notes").take(500),
                            syncStatus = SyncStatus.PENDING,
                            updatedAtMillis = now
                        )
                    )
                    count++
                }
            }
            root.optJSONArray("water_points")?.let { arr ->
                val limit = minOf(arr.length(), 1000)
                for (i in 0 until limit) {
                    val o = arr.getJSONObject(i)
                    val name = o.optString("name").trim().take(120)
                    if (name.isBlank()) continue
                    val level = o.optString("waterLevel", "FULL")
                    dao.upsertWaterPoint(
                        WaterPointEntity(
                            id = safeId(o.optString("id"), "wp"),
                            ownerUid = uid,
                            name = name,
                            beat = o.optString("beat").take(80),
                            latitude = o.optDouble("latitude", 0.0).coerceIn(-90.0, 90.0),
                            longitude = o.optDouble("longitude", 0.0).coerceIn(-180.0, 180.0),
                            waterLevel = if (level in allowedWaterLevels) level else "FULL",
                            inspectionDate = o.optString("inspectionDate").take(30),
                            inspectorName = o.optString("inspectorName").take(120),
                            notes = o.optString("notes").take(1000),
                            syncStatus = SyncStatus.PENDING,
                            updatedAtMillis = now
                        )
                    )
                    count++
                }
            }
            root.optJSONArray("wildlife")?.let { arr ->
                val allowedCategories = setOf("ANIMALS", "BIRDS", "REPTILES", "TREES", "SHRUBS_HERBS", "CLIMBERS", "GRASS", "INSECTS")
                val allowedBadges = setOf("RARE", "VENOMOUS", "MEDICINAL", "COMMON")
                val allowedVerify = setOf("PENDING", "VERIFIED")
                val limit = minOf(arr.length(), 5000)
                for (i in 0 until limit) {
                    val o = arr.getJSONObject(i)
                    val species = o.optString("species").trim().take(100)
                    if (species.isBlank()) continue
                    val rawCat = o.optString("entryCategory", "ANIMALS")
                    dao.upsertWildlife(
                        WildlifeSightingEntity(
                            id = safeId(o.optString("id"), "ws"),
                            ownerUid = uid,
                            species = species,
                            maleCount = o.optInt("maleCount").coerceIn(0, 500),
                            femaleCount = o.optInt("femaleCount").coerceIn(0, 500),
                            cubsCount = o.optInt("cubsCount").coerceIn(0, 500),
                            totalCount = o.optInt("totalCount").coerceIn(0, 1500),
                            date = o.optString("date").take(20),
                            time = o.optString("time").take(30),
                            location = o.optString("location").take(200),
                            beat = o.optString("beat").take(80),
                            latitude = o.optDouble("latitude", 0.0).coerceIn(-90.0, 90.0),
                            longitude = o.optDouble("longitude", 0.0).coerceIn(-180.0, 180.0),
                            observerName = o.optString("observerName").take(120),
                            behaviour = o.optString("behaviour").take(300),
                            notes = o.optString("notes").take(1000),
                            aiAnalysis = o.optString("aiAnalysis").take(3000),
                            restrictedLocation = o.optBoolean("restrictedLocation", false),
                            entryCategory = if (rawCat in allowedCategories) rawCat else "ANIMALS",
                            scientificName = o.optString("scientificName").take(150),
                            leavesDesc = o.optString("leavesDesc").take(500),
                            trunkBarkDesc = o.optString("trunkBarkDesc").take(500),
                            flowerDesc = o.optString("flowerDesc").take(500),
                            fruitSeedDesc = o.optString("fruitSeedDesc").take(500),
                            floweringMonths = o.optString("floweringMonths").take(200),
                            fruitingMonths = o.optString("fruitingMonths").take(200),
                            medicinalValue = o.optString("medicinalValue").take(1000),
                            wildlifeUse = o.optString("wildlifeUse").take(1000),
                            conservationStatus = o.optString("conservationStatus").take(80),
                            estimatedAge = o.optString("estimatedAge").take(80),
                            physicalCondition = o.optString("physicalCondition").take(80),
                            habitat = o.optString("habitat").take(500),
                            indirectSigns = o.optString("indirectSigns").take(500),
                            englishName = o.optString("englishName").take(150),
                            fieldIdMarks = o.optString("fieldIdMarks").take(1000),
                            safetyBadge = o.optString("safetyBadge", "COMMON").uppercase().takeIf { it in allowedBadges } ?: "COMMON",
                            ecologicalUse = o.optString("ecologicalUse").take(1000),
                            seasonality = o.optString("seasonality").take(120),
                            verificationStatus = o.optString("verificationStatus", "PENDING").uppercase().takeIf { it in allowedVerify } ?: "PENDING",
                            verifiedBy = o.optString("verifiedBy").take(120),
                            syncStatus = SyncStatus.PENDING,
                            updatedAtMillis = now
                        )
                    )
                    count++
                }
            }
            notifyLocalMutation()
            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeRemoteGeminiApiKey(): Flow<String?> = callbackFlow {
        val firestore = db
        if (firestore == null || currentAuthUid() == null) {
            close()
            return@callbackFlow
        }
        val registration = firestore.collection("app_config").document("ai_settings")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    return@addSnapshotListener
                }
                if (snapshot == null || !snapshot.exists()) {
                    trySend(null)
                    return@addSnapshotListener
                }
                val encryptedKey = snapshot.getString("encryptedKey").orEmpty()
                val iv = snapshot.getString("iv").orEmpty()
                val key = if (encryptedKey.isNotBlank() && iv.isNotBlank()) {
                    com.example.util.AiKeyCryptoHelper.decrypt(encryptedKey, iv)
                } else {
                    // Backward-compatible read fallback for any pre-existing legacy doc
                    snapshot.getString("geminiApiKey")
                        ?: snapshot.getString("apiKey")
                        ?: snapshot.getString("key")
                        ?: ""
                }
                trySend(key.trim())
            }
        awaitClose { registration.remove() }
    }

    suspend fun fetchRemoteGeminiApiKey(): String {
        val firestore = db ?: return ""
        if (currentAuthUid() == null) return ""
        return try {
            val doc = firestore.collection("app_config").document("ai_settings").get().await()
            if (!doc.exists()) return ""
            val encryptedKey = doc.getString("encryptedKey").orEmpty()
            val iv = doc.getString("iv").orEmpty()
            val key = if (encryptedKey.isNotBlank() && iv.isNotBlank()) {
                com.example.util.AiKeyCryptoHelper.decrypt(encryptedKey, iv)
            } else {
                doc.getString("geminiApiKey")
                    ?: doc.getString("apiKey")
                    ?: doc.getString("key")
                    ?: ""
            }
            key.trim()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ""
        }
    }

    suspend fun saveRemoteGeminiApiKey(
        apiKey: String,
        actorName: String,
        assignedBeat: String = UserRole.FORESTER.defaultBeat
    ): Boolean {
        val firestore = db ?: return false
        currentAuthUid() ?: return false
        return try {
            runCatching {
                com.example.data.remote.SafeFirestoreWrite.ensureUserProfileDocument(
                    context = context,
                    fallbackDisplayName = actorName,
                    fallbackRole = UserRole.FORESTER,
                    fallbackBeat = assignedBeat
                )
            }
            val aiConfigRef = firestore.collection("app_config").document("ai_settings")
            val trimmed = apiKey.trim()
            if (trimmed.isEmpty()) {
                aiConfigRef.delete().await()
                return true
            }
            val encrypted = com.example.util.AiKeyCryptoHelper.encrypt(trimmed) ?: return false
            val writeRes = com.example.data.remote.SafeFirestoreWrite.safeFirestoreWrite(
                context = context,
                db = firestore,
                collection = "app_config",
                docId = "ai_settings",
                rawData = mapOf(
                    "encryptedKey" to encrypted.encryptedKey,
                    "iv" to encrypted.iv,
                    "model" to com.example.data.remote.GeminiWildlifeAnalyzer.MODEL_ID,
                    "updatedBy" to actorName.take(120)
                ),
                isCreate = false,
                defaultBeat = assignedBeat,
                moduleLabel = "AI સેટિંગ્સ",
                useMerge = true
            )
            writeRes.isSuccess
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }
}
