package com.example.service

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.KhodiyarDatabase
import com.example.data.remote.FirebaseSafeAccess
import com.example.data.repository.ForestSharedCollections
import com.example.data.repository.StaffGpsRepository
import com.example.util.StaffGpsAnalyticsEngine
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Batched, duplicate-safe Firestore uploader for offline-queued GPS fixes & status beacons.
 * Uses uniqueLocationId as the Firestore document ID so retries never duplicate records.
 * Never deletes unsynced records from Room.
 */
class StaffGpsSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val authRes = com.example.data.remote.SafeFirestoreWrite.ensureAuthenticatedAndFreshToken(applicationContext, forceRefresh = true)
        val (user, _) = authRes.getOrElse { return Result.success() }
        val uid = user.uid
        val db = FirebaseSafeAccess.firestoreOrNull(applicationContext) ?: return Result.success()
        val dao = KhodiyarDatabase.getInstance(applicationContext).staffGpsDao()

        var uploadedAny = false
        var hadFailure = false

        // 1. Push pending/failed GPS points in safe batches of 25
        while (true) {
            val batchRows = dao.getUnsyncedLocations(uid, BATCH_SIZE)
            if (batchRows.isEmpty()) break
            val ids = batchRows.map { it.uniqueLocationId }
            val success = runCatching {
                val writeBatch = db.batch()
                batchRows.forEach { pt ->
                    val docId = StaffGpsRepository.sanitizeDocId(pt.uniqueLocationId)
                    val ref = db.collection(ForestSharedCollections.STAFF_GPS_LOCATIONS)
                        .document(docId)
                    val payload = mapOf(
                        "uniqueLocationId" to pt.uniqueLocationId,
                        "ownerUid" to uid,
                        "staffId" to pt.staffId,
                        "staffName" to pt.staffName,
                        "designation" to pt.designation,
                        "beatId" to pt.beatId,
                        "deviceId" to pt.deviceId,
                        "latitude" to pt.latitude,
                        "longitude" to pt.longitude,
                        "accuracy" to pt.accuracy.toDouble(),
                        "speed" to pt.speed.toDouble(),
                        "heading" to pt.heading.toDouble(),
                        "altitude" to pt.altitude,
                        "timestamp" to pt.timestamp,
                        "batteryLevel" to pt.batteryLevel,
                        "networkStatus" to pt.networkStatus,
                        "isDriftFiltered" to pt.isDriftFiltered,
                        "syncedAtMillis" to System.currentTimeMillis(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    writeBatch.set(ref, payload, SetOptions.merge())
                }
                writeBatch.commit().await()
            }.isSuccess

            if (success) {
                dao.updateLocationsSyncStatus(ids, "SYNCED")
                uploadedAny = true
            } else {
                dao.updateLocationsSyncStatus(ids, "PENDING")
                hadFailure = true
                break
            }
            if (batchRows.size < BATCH_SIZE) break
        }

        // 2. Push current staff beacon status
        val prefs = StaffGpsTrackingPrefs.read(applicationContext)
        val staffId = prefs.staffId.ifBlank { uid }
        val status = dao.getStatusByStaff(staffId)
        if (status != null) {
            val syncedNow = if (uploadedAny) System.currentTimeMillis() else status.lastSyncAt
            val payload = mapOf(
                "staffId" to status.staffId,
                "ownerUid" to uid,
                "staffName" to status.staffName,
                "designation" to status.designation,
                "beatId" to status.beatId,
                "deviceId" to status.deviceId,
                "isTrackingActive" to status.isTrackingActive,
                "consentGiven" to status.consentGiven,
                "latitude" to status.latitude,
                "longitude" to status.longitude,
                "accuracy" to status.accuracy.toDouble(),
                "speed" to status.speed.toDouble(),
                "heading" to status.heading.toDouble(),
                "altitude" to status.altitude,
                "lastLocationAt" to status.lastLocationAt,
                "lastSyncAt" to syncedNow,
                "batteryLevel" to status.batteryLevel,
                "networkStatus" to status.networkStatus,
                "permissionState" to status.permissionState,
                "routeColorHex" to status.routeColorHex,
                "updatedAtMillis" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val ok = runCatching {
                db.collection(ForestSharedCollections.STAFF_GPS_STATUS)
                    .document(StaffGpsRepository.sanitizeDocId(status.staffId))
                    .set(payload, SetOptions.merge())
                    .await()
            }.isSuccess
            if (ok && uploadedAny) {
                dao.upsertStatus(status.copy(lastSyncAt = syncedNow, updatedAtMillis = syncedNow))
            }
        }

        return if (hadFailure) Result.retry() else Result.success()
    }

    companion object {
        private const val BATCH_SIZE = 25
        private const val UNIQUE_ONE_TIME = "staff_gps_sync_one_time"
        private const val UNIQUE_PERIODIC = "staff_gps_sync_periodic"

        private fun networkConstraints() = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        fun enqueueOneTime(context: Context) {
            val req = OneTimeWorkRequestBuilder<StaffGpsSyncWorker>()
                .setConstraints(networkConstraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_ONE_TIME, ExistingWorkPolicy.KEEP, req)
        }

        fun enqueuePeriodic(context: Context) {
            val req = PeriodicWorkRequestBuilder<StaffGpsSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(networkConstraints())
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(UNIQUE_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}

/**
 * In-app automatic 24-hour Asia/Kolkata daily GPS report worker.
 * Runs as a resilient local companion alongside the deployable Cloud Functions Scheduler.
 */
class StaffGpsDailyReportWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = StaffGpsTrackingPrefs.read(applicationContext)
        val tz = TimeZone.getTimeZone("Asia/Kolkata")
        val nowCal = Calendar.getInstance(tz)
        val nowMs = nowCal.timeInMillis
        val todayStr = StaffGpsAnalyticsEngine.formatIstDate(nowMs)
        if (StaffGpsTrackingPrefs.getLastAutoReportDate(applicationContext) == todayStr) {
            return Result.success()
        }

        // Only auto-generate once IST time passes configured schedule hour:minute (or after 23:00 fallback)
        val currentMinutes = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
        val targetMinutes = prefs.autoReportHourIst * 60 + prefs.autoReportMinuteIst
        if (currentMinutes < targetMinutes) return Result.success()

        val startCal = Calendar.getInstance(tz).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMs = startCal.timeInMillis
        val endMs = nowMs

        val dbRoom = KhodiyarDatabase.getInstance(applicationContext)
        val gpsDao = dbRoom.staffGpsDao()
        val staffId = prefs.staffId.ifBlank { prefs.ownerUid.ifBlank { return Result.success() } }
        val ownerUid = prefs.ownerUid.ifBlank { staffId }
        val boundaries = dbRoom.forestDao().getAllBeatBoundaries(ownerUid)
        val points = gpsDao.getLocationsForStaffInRange(staffId, startMs, endMs)
        if (points.isEmpty()) return Result.success()

        val reportId = "AUTO_${todayStr}_${StaffGpsRepository.sanitizeDocId(staffId)}"
        val report = StaffGpsAnalyticsEngine.buildReportEntity(
            id = reportId,
            ownerUid = ownerUid,
            reportDate = todayStr,
            scope = "INDIVIDUAL",
            staffId = staffId,
            staffName = prefs.staffName.ifBlank { "વન સ્ટાફ" },
            designation = prefs.designation.ifBlank { "વન રક્ષક" },
            beatId = prefs.beatId.ifBlank { "ખોડિયાર રાઉન્ડ" },
            startMillis = startMs,
            endMillis = endMs,
            points = points,
            boundaries = boundaries,
            generatedBy = "AUTO_IST_SCHEDULER"
        )
        gpsDao.upsertReport(report)

        val fs = FirebaseSafeAccess.firestoreOrNull(applicationContext)
        val authUid = FirebaseSafeAccess.authOrNull(applicationContext)?.currentUser?.uid
        if (fs != null && authUid != null) {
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
                context = applicationContext,
                db = fs,
                collection = ForestSharedCollections.GPS_DAILY_REPORTS,
                docId = report.id,
                rawData = payload,
                isCreate = false,
                defaultBeat = report.beatId,
                moduleLabel = "GPS રિપોર્ટ",
                useMerge = true,
                includeOwnerUidOnMerge = false
            ).isSuccess
            if (ok) {
                gpsDao.upsertReport(report.copy(syncStatus = "SYNCED"))
            }
        }
        StaffGpsTrackingPrefs.setLastAutoReportDate(applicationContext, todayStr)
        return Result.success()
    }

    companion object {
        private const val UNIQUE_DAILY_WORK = "staff_gps_daily_report_ist"

        fun enqueuePeriodic(context: Context) {
            val req = PeriodicWorkRequestBuilder<StaffGpsDailyReportWorker>(1, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(UNIQUE_DAILY_WORK, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
