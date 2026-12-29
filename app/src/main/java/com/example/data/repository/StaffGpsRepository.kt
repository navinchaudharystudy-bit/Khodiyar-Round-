package com.example.data.repository

import android.content.Context
import com.example.data.local.AuditLogEntity
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.EmployeeEntity
import com.example.data.local.GpsDailyReportEntity
import com.example.data.local.KhodiyarDatabase
import com.example.data.local.StaffGpsLocationEntity
import com.example.data.local.StaffGpsStatusEntity
import com.example.data.remote.FirebaseSafeAccess
import com.example.service.StaffGpsSyncWorker
import com.example.service.StaffGpsTrackingPrefs
import com.example.service.StaffGpsTrackingService
import com.example.util.StaffGpsAnalyticsEngine
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

data class GpsTrackingRemoteConfig(
    val intervalMs: Long = StaffGpsTrackingPrefs.DEFAULT_INTERVAL_MS,
    val minDistanceMeters: Float = StaffGpsTrackingPrefs.DEFAULT_MIN_DISTANCE_METERS,
    val autoReportHourIst: Int = StaffGpsTrackingPrefs.DEFAULT_REPORT_HOUR_IST,
    val autoReportMinuteIst: Int = StaffGpsTrackingPrefs.DEFAULT_REPORT_MINUTE_IST,
    val updatedBy: String = ""
)

class StaffGpsRepository(private val context: Context) {

    private val dbRoom = KhodiyarDatabase.getInstance(context)
    private val gpsDao = dbRoom.staffGpsDao()
    private val forestDao = dbRoom.forestDao()
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var statusReg: ListenerRegistration? = null
    private var reportsReg: ListenerRegistration? = null
    private var configReg: ListenerRegistration? = null

    private val _remoteConfig = MutableStateFlow(loadLocalConfig())
    val remoteConfig: StateFlow<GpsTrackingRemoteConfig> = _remoteConfig.asStateFlow()

    val allStatuses: Flow<List<StaffGpsStatusEntity>> = gpsDao.observeAllStatuses()
    val allReports: Flow<List<GpsDailyReportEntity>> = gpsDao.observeAllReports()

    fun observeStatusForStaff(staffId: String): Flow<StaffGpsStatusEntity?> =
        gpsDao.observeStatusByStaff(staffId)

    fun observeReportsForUser(uid: String): Flow<List<GpsDailyReportEntity>> =
        gpsDao.observeReportsForUser(uid)

    fun observeLocationsInRange(
        isAdminOrForester: Boolean,
        ownerUid: String,
        startMillis: Long,
        endMillis: Long
    ): Flow<List<StaffGpsLocationEntity>> =
        if (isAdminOrForester) gpsDao.observeAllLocationsInRange(startMillis, endMillis)
        else gpsDao.observeLocationsForOwnerInRange(ownerUid, startMillis, endMillis)

    fun observePendingCount(staffId: String): Flow<Int> = gpsDao.observePendingCountForStaff(staffId)
    fun observeSyncedCount(staffId: String): Flow<Int> = gpsDao.observeSyncedCountForStaff(staffId)
    fun observeFailedCount(staffId: String): Flow<Int> = gpsDao.observeFailedCountForStaff(staffId)
    fun observeTotalPendingCount(): Flow<Int> = gpsDao.observeTotalPendingCount()
    fun observeTotalSyncedCount(): Flow<Int> = gpsDao.observeTotalSyncedCount()
    fun observeTotalFailedCount(): Flow<Int> = gpsDao.observeTotalFailedCount()
    fun observeEmployees(ownerUid: String): Flow<List<EmployeeEntity>> = forestDao.observeEmployees(ownerUid)
    fun observeBeatBoundaries(ownerUid: String): Flow<List<BeatBoundaryEntity>> = forestDao.observeBeatBoundaries(ownerUid)

    private fun loadLocalConfig(): GpsTrackingRemoteConfig {
        val p = StaffGpsTrackingPrefs.read(context)
        return GpsTrackingRemoteConfig(p.intervalMs, p.minDistanceMeters, p.autoReportHourIst, p.autoReportMinuteIst)
    }

    fun startListeners(isAdminOrForester: Boolean) {
        stopListeners()
        val fs = FirebaseSafeAccess.firestoreOrNull(context) ?: return
        val authUid = FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid ?: return

        val statusQuery = if (isAdminOrForester) {
            fs.collection(ForestSharedCollections.STAFF_GPS_STATUS).limit(100)
        } else {
            fs.collection(ForestSharedCollections.STAFF_GPS_STATUS).whereEqualTo("ownerUid", authUid).limit(5)
        }
        statusReg = statusQuery.addSnapshotListener { snap, _ ->
            val items = snap?.documents?.map(::mapStatusDoc).orEmpty()
            if (items.isNotEmpty()) repoScope.launch { gpsDao.upsertStatuses(items) }
        }

        val reportsQuery = if (isAdminOrForester) {
            fs.collection(ForestSharedCollections.GPS_DAILY_REPORTS)
                .orderBy("createdAtMillis", Query.Direction.DESCENDING)
                .limit(120)
        } else {
            fs.collection(ForestSharedCollections.GPS_DAILY_REPORTS)
                .whereEqualTo("ownerUid", authUid)
                .limit(60)
        }
        reportsReg = reportsQuery.addSnapshotListener { snap, _ ->
            val items = snap?.documents?.map(::mapReportDoc).orEmpty()
            if (items.isNotEmpty()) repoScope.launch { gpsDao.upsertReports(items) }
        }

        configReg = fs.collection(ForestSharedCollections.APP_CONFIG)
            .document(ForestSharedCollections.GPS_TRACKING_CONFIG)
            .addSnapshotListener { doc, _ ->
                if (doc == null || !doc.exists()) return@addSnapshotListener
                val intervalMs = (doc.getLong("intervalMs") ?: StaffGpsTrackingPrefs.DEFAULT_INTERVAL_MS)
                    .coerceIn(15_000L, 15 * 60_000L)
                val minDist = (doc.getDouble("minDistanceMeters") ?: 100.0).toFloat().coerceIn(10f, 1_000f)
                val hour = (doc.getLong("autoReportHourIst") ?: 23L).toInt().coerceIn(0, 23)
                val minute = (doc.getLong("autoReportMinuteIst") ?: 55L).toInt().coerceIn(0, 59)
                _remoteConfig.value = GpsTrackingRemoteConfig(
                    intervalMs, minDist, hour, minute, doc.getString("updatedBy").orEmpty()
                )
                StaffGpsTrackingPrefs.updateTrackingConfig(context, intervalMs, minDist, hour, minute)
                StaffGpsTrackingService.refreshConfig(context)
            }
    }

    fun stopListeners() {
        statusReg?.remove(); statusReg = null
        reportsReg?.remove(); reportsReg = null
        configReg?.remove(); configReg = null
    }

    suspend fun pullLocationsFromCloud(
        isAdminOrForester: Boolean,
        startMillis: Long,
        endMillis: Long,
        staffIdFilter: String? = null
    ): Int = withContext(Dispatchers.IO) {
        val fs = FirebaseSafeAccess.firestoreOrNull(context) ?: return@withContext 0
        val authUid = FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid ?: return@withContext 0
        runCatching {
            var q: Query = fs.collection(ForestSharedCollections.STAFF_GPS_LOCATIONS)
                .whereGreaterThanOrEqualTo("timestamp", startMillis)
                .whereLessThanOrEqualTo("timestamp", endMillis)
            if (!isAdminOrForester) q = q.whereEqualTo("ownerUid", authUid)
            else if (!staffIdFilter.isNullOrBlank()) q = q.whereEqualTo("staffId", staffIdFilter)

            val snap = q.orderBy("timestamp", Query.Direction.ASCENDING).limit(1_500).get().await()
            val items = snap.documents.mapNotNull(::mapLocationDoc)
            if (items.isNotEmpty()) gpsDao.upsertLocations(items)
            items.size
        }.getOrDefault(0)
    }

    suspend fun saveTrackingConfig(
        intervalSeconds: Int,
        minDistanceMeters: Float,
        autoReportHourIst: Int,
        autoReportMinuteIst: Int,
        updatedBy: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val intervalMs = intervalSeconds.coerceIn(15, 900) * 1000L
        StaffGpsTrackingPrefs.updateTrackingConfig(context, intervalMs, minDistanceMeters, autoReportHourIst, autoReportMinuteIst)
        _remoteConfig.value = GpsTrackingRemoteConfig(intervalMs, minDistanceMeters, autoReportHourIst, autoReportMinuteIst, updatedBy)
        StaffGpsTrackingService.refreshConfig(context)
        return@withContext com.example.data.remote.SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = FirebaseSafeAccess.firestoreOrNull(context),
            collection = ForestSharedCollections.APP_CONFIG,
            docId = ForestSharedCollections.GPS_TRACKING_CONFIG,
            rawData = mapOf(
                "intervalMs" to intervalMs,
                "minDistanceMeters" to minDistanceMeters.toDouble(),
                "autoReportHourIst" to autoReportHourIst,
                "autoReportMinuteIst" to autoReportMinuteIst,
                "updatedBy" to updatedBy
            ),
            isCreate = false,
            moduleLabel = "GPS સેટિંગ્સ",
            useMerge = true,
            includeOwnerUidOnMerge = false
        )
    }

    suspend fun generateAndSaveReport(
        ownerUid: String,
        scope: String,
        staffId: String,
        staffName: String,
        designation: String,
        beatId: String,
        startMillis: Long,
        endMillis: Long,
        boundaries: List<BeatBoundaryEntity>,
        generatedBy: String
    ): Pair<GpsDailyReportEntity, List<StaffGpsLocationEntity>> = withContext(Dispatchers.IO) {
        val raw = if (scope == "TEAM") gpsDao.getAllLocationsInRange(startMillis, endMillis)
        else gpsDao.getLocationsForStaffInRange(staffId, startMillis, endMillis)
        val filtered = if (beatId.isBlank() || beatId == "ALL") raw
        else raw.filter { it.beatId.contains(beatId, true) || beatId.contains(it.beatId, true) }

        val dateStr = StaffGpsAnalyticsEngine.formatIstDate(endMillis)
        val safeKey = sanitizeDocId(if (scope == "TEAM") "TEAM_ALL" else staffId)
        val reportId = "RPT_${dateStr}_${safeKey}_${UUID.randomUUID().toString().take(6)}"
        val report = StaffGpsAnalyticsEngine.buildReportEntity(
            id = reportId,
            ownerUid = ownerUid,
            reportDate = dateStr,
            scope = scope,
            staffId = if (scope == "TEAM") "TEAM_ALL" else staffId,
            staffName = staffName,
            designation = designation,
            beatId = beatId.ifBlank { "ખોડિયાર રાઉન્ડ" },
            startMillis = startMillis,
            endMillis = endMillis,
            points = filtered,
            boundaries = boundaries,
            generatedBy = generatedBy
        )
        gpsDao.upsertReport(report)
        pushReportToCloud(report)
        report to filtered
    }

    private suspend fun pushReportToCloud(report: GpsDailyReportEntity) {
        val payload = mapOf(
            "id" to report.id,
            "reportDate" to report.reportDate,
            "scope" to report.scope,
            "staffId" to report.staffId,
            "staffName" to report.staffName,
            "designation" to report.designation,
            "beatId" to report.beatId,
            "startTimeMillis" to report.startTimeMillis,
            "endTimeMillis" to report.endTimeMillis,
            "totalRecords" to report.totalRecords,
            "validRecords" to report.validRecords,
            "totalDistanceKm" to report.totalDistanceKm,
            "movementDurationMinutes" to report.movementDurationMinutes,
            "trackedSpanMinutes" to report.trackedSpanMinutes,
            "firstLat" to report.firstLat,
            "firstLng" to report.firstLng,
            "lastLat" to report.lastLat,
            "lastLng" to report.lastLng,
            "lastSyncAt" to report.lastSyncAt,
            "missingIntervalsCount" to report.missingIntervalsCount,
            "avgAccuracyMeters" to report.avgAccuracyMeters.toDouble(),
            "offlineRecordsCount" to report.offlineRecordsCount,
            "stoppageCount" to report.stoppageCount,
            "outOfBeatCount" to report.outOfBeatCount,
            "generatedBy" to report.generatedBy,
            "createdAtMillis" to report.createdAtMillis
        )
        val ok = com.example.data.remote.SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = FirebaseSafeAccess.firestoreOrNull(context),
            collection = ForestSharedCollections.GPS_DAILY_REPORTS,
            docId = report.id,
            rawData = payload,
            isCreate = false,
            defaultBeat = report.beatId,
            moduleLabel = "GPS રિપોર્ટ",
            useMerge = true,
            includeOwnerUidOnMerge = false
        ).isSuccess
        if (ok) gpsDao.upsertReport(report.copy(syncStatus = "SYNCED"))
    }

    suspend fun recordConsentAuditLog(
        ownerUid: String,
        actorName: String,
        actorRole: String,
        enabled: Boolean,
        note: String
    ) = withContext(Dispatchers.IO) {
        val action = if (enabled) "GPS_TRACKING_STARTED" else "GPS_TRACKING_STOPPED"
        val id = "gps_audit_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val nowStr = StaffGpsAnalyticsEngine.formatIstDateTime(System.currentTimeMillis())
        forestDao.insertAuditLog(
            AuditLogEntity(
                id = id,
                ownerUid = ownerUid,
                action = action,
                module = "STAFF_GPS_TRACKING",
                actorName = actorName,
                actorRole = actorRole,
                summary = note,
                dateTime = nowStr,
                syncStatus = "PENDING"
            )
        )
        com.example.data.remote.SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = FirebaseSafeAccess.firestoreOrNull(context),
            collection = ForestSharedCollections.AUDIT_LOGS,
            docId = id,
            rawData = mapOf(
                "action" to action,
                "module" to "STAFF_GPS_TRACKING",
                "actorName" to actorName.trim().ifBlank { "વન કર્મચારી" }.take(120),
                "actorRole" to actorRole.trim().ifBlank { "STAFF" }.take(80),
                "summary" to note.trim().take(1000),
                "dateTime" to nowStr
            ),
            isCreate = true,
            moduleLabel = "ઓડિટ લોગ",
            useMerge = false
        )
    }

    fun triggerImmediateSync() = StaffGpsSyncWorker.enqueueOneTime(context)

    private fun mapStatusDoc(doc: DocumentSnapshot): StaffGpsStatusEntity {
        val sid = doc.getString("staffId") ?: doc.id
        return StaffGpsStatusEntity(
            staffId = sid,
            ownerUid = doc.getString("ownerUid").orEmpty(),
            staffName = doc.getString("staffName").orEmpty(),
            designation = doc.getString("designation").orEmpty(),
            beatId = doc.getString("beatId").orEmpty(),
            deviceId = doc.getString("deviceId").orEmpty(),
            isTrackingActive = doc.getBoolean("isTrackingActive") ?: false,
            consentGiven = doc.getBoolean("consentGiven") ?: false,
            latitude = doc.getDouble("latitude") ?: 0.0,
            longitude = doc.getDouble("longitude") ?: 0.0,
            accuracy = (doc.getDouble("accuracy") ?: 0.0).toFloat(),
            speed = (doc.getDouble("speed") ?: 0.0).toFloat(),
            heading = (doc.getDouble("heading") ?: 0.0).toFloat(),
            altitude = doc.getDouble("altitude") ?: 0.0,
            lastLocationAt = doc.getLong("lastLocationAt") ?: 0L,
            lastSyncAt = doc.getLong("lastSyncAt") ?: 0L,
            batteryLevel = (doc.getLong("batteryLevel") ?: -1L).toInt(),
            networkStatus = doc.getString("networkStatus").orEmpty().ifBlank { "OFFLINE" },
            permissionState = doc.getString("permissionState").orEmpty().ifBlank { "UNKNOWN" },
            routeColorHex = doc.getString("routeColorHex").orEmpty().ifBlank { StaffGpsAnalyticsEngine.pickRouteColorHex(sid) },
            updatedAtMillis = doc.getLong("updatedAtMillis") ?: System.currentTimeMillis()
        )
    }

    private fun mapReportDoc(doc: DocumentSnapshot) = GpsDailyReportEntity(
        id = doc.getString("id") ?: doc.id,
        ownerUid = doc.getString("ownerUid").orEmpty(),
        reportDate = doc.getString("reportDate").orEmpty(),
        scope = doc.getString("scope").orEmpty().ifBlank { "INDIVIDUAL" },
        staffId = doc.getString("staffId").orEmpty(),
        staffName = doc.getString("staffName").orEmpty(),
        designation = doc.getString("designation").orEmpty(),
        beatId = doc.getString("beatId").orEmpty(),
        startTimeMillis = doc.getLong("startTimeMillis") ?: 0L,
        endTimeMillis = doc.getLong("endTimeMillis") ?: 0L,
        totalRecords = (doc.getLong("totalRecords") ?: 0L).toInt(),
        validRecords = (doc.getLong("validRecords") ?: 0L).toInt(),
        totalDistanceKm = doc.getDouble("totalDistanceKm") ?: 0.0,
        movementDurationMinutes = (doc.getLong("movementDurationMinutes") ?: 0L).toInt(),
        trackedSpanMinutes = (doc.getLong("trackedSpanMinutes") ?: 0L).toInt(),
        firstLat = doc.getDouble("firstLat") ?: 0.0,
        firstLng = doc.getDouble("firstLng") ?: 0.0,
        lastLat = doc.getDouble("lastLat") ?: 0.0,
        lastLng = doc.getDouble("lastLng") ?: 0.0,
        lastSyncAt = doc.getLong("lastSyncAt") ?: 0L,
        missingIntervalsCount = (doc.getLong("missingIntervalsCount") ?: 0L).toInt(),
        avgAccuracyMeters = (doc.getDouble("avgAccuracyMeters") ?: 0.0).toFloat(),
        offlineRecordsCount = (doc.getLong("offlineRecordsCount") ?: 0L).toInt(),
        stoppageCount = (doc.getLong("stoppageCount") ?: 0L).toInt(),
        outOfBeatCount = (doc.getLong("outOfBeatCount") ?: 0L).toInt(),
        generatedBy = doc.getString("generatedBy").orEmpty(),
        createdAtMillis = doc.getLong("createdAtMillis") ?: System.currentTimeMillis(),
        syncStatus = "SYNCED"
    )

    private fun mapLocationDoc(d: DocumentSnapshot): StaffGpsLocationEntity? {
        val lat = d.getDouble("latitude") ?: return null
        val lng = d.getDouble("longitude") ?: return null
        val ts = d.getLong("timestamp") ?: return null
        return StaffGpsLocationEntity(
            uniqueLocationId = d.getString("uniqueLocationId") ?: d.id,
            ownerUid = d.getString("ownerUid").orEmpty(),
            staffId = d.getString("staffId").orEmpty(),
            staffName = d.getString("staffName").orEmpty(),
            designation = d.getString("designation").orEmpty(),
            beatId = d.getString("beatId").orEmpty(),
            deviceId = d.getString("deviceId").orEmpty(),
            latitude = lat,
            longitude = lng,
            accuracy = (d.getDouble("accuracy") ?: 0.0).toFloat(),
            speed = (d.getDouble("speed") ?: 0.0).toFloat(),
            heading = (d.getDouble("heading") ?: 0.0).toFloat(),
            altitude = d.getDouble("altitude") ?: 0.0,
            timestamp = ts,
            batteryLevel = (d.getLong("batteryLevel") ?: -1L).toInt(),
            networkStatus = d.getString("networkStatus").orEmpty().ifBlank { "ONLINE" },
            syncStatus = "SYNCED",
            isDriftFiltered = d.getBoolean("isDriftFiltered") ?: false
        )
    }

    companion object {
        fun sanitizeDocId(raw: String): String =
            raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80).ifBlank { "staff_local" }
    }
}
