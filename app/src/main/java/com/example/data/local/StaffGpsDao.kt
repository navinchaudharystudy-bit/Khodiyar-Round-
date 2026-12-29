package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StaffGpsDao {
    // --- Locations (Offline-first Queue + History) ---
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLocationIgnoreDuplicate(entity: StaffGpsLocationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocations(entities: List<StaffGpsLocationEntity>)

    @Query("SELECT * FROM staff_gps_locations WHERE ownerUid = :uid AND timestamp BETWEEN :startMillis AND :endMillis ORDER BY timestamp ASC")
    fun observeLocationsForOwnerInRange(uid: String, startMillis: Long, endMillis: Long): Flow<List<StaffGpsLocationEntity>>

    @Query("SELECT * FROM staff_gps_locations WHERE timestamp BETWEEN :startMillis AND :endMillis ORDER BY timestamp ASC")
    fun observeAllLocationsInRange(startMillis: Long, endMillis: Long): Flow<List<StaffGpsLocationEntity>>

    @Query("SELECT * FROM staff_gps_locations WHERE staffId = :staffId AND timestamp BETWEEN :startMillis AND :endMillis ORDER BY timestamp ASC")
    suspend fun getLocationsForStaffInRange(staffId: String, startMillis: Long, endMillis: Long): List<StaffGpsLocationEntity>

    @Query("SELECT * FROM staff_gps_locations WHERE timestamp BETWEEN :startMillis AND :endMillis ORDER BY timestamp ASC")
    suspend fun getAllLocationsInRange(startMillis: Long, endMillis: Long): List<StaffGpsLocationEntity>

    @Query("SELECT * FROM staff_gps_locations WHERE ownerUid = :uid AND syncStatus != 'SYNCED' ORDER BY timestamp ASC LIMIT :limit")
    suspend fun getUnsyncedLocations(uid: String, limit: Int = 50): List<StaffGpsLocationEntity>

    @Query("SELECT * FROM staff_gps_locations WHERE syncStatus != 'SYNCED' ORDER BY timestamp ASC LIMIT :limit")
    suspend fun getAnyUnsyncedLocations(limit: Int = 50): List<StaffGpsLocationEntity>

    @Query("UPDATE staff_gps_locations SET syncStatus = :status WHERE uniqueLocationId IN (:ids)")
    suspend fun updateLocationsSyncStatus(ids: List<String>, status: String)

    @Query("SELECT COUNT(*) FROM staff_gps_locations WHERE staffId = :staffId AND syncStatus = 'PENDING'")
    fun observePendingCountForStaff(staffId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM staff_gps_locations WHERE staffId = :staffId AND syncStatus = 'SYNCED'")
    fun observeSyncedCountForStaff(staffId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM staff_gps_locations WHERE staffId = :staffId AND syncStatus = 'FAILED'")
    fun observeFailedCountForStaff(staffId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM staff_gps_locations WHERE syncStatus = 'PENDING'")
    fun observeTotalPendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM staff_gps_locations WHERE syncStatus = 'SYNCED'")
    fun observeTotalSyncedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM staff_gps_locations WHERE syncStatus = 'FAILED'")
    fun observeTotalFailedCount(): Flow<Int>

    @Query("SELECT * FROM staff_gps_locations WHERE staffId = :staffId ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestLocationForStaff(staffId: String): StaffGpsLocationEntity?

    // --- Live Status Beacons ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStatus(entity: StaffGpsStatusEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStatuses(entities: List<StaffGpsStatusEntity>)

    @Query("SELECT * FROM staff_gps_status ORDER BY lastLocationAt DESC, staffName ASC")
    fun observeAllStatuses(): Flow<List<StaffGpsStatusEntity>>

    @Query("SELECT * FROM staff_gps_status WHERE staffId = :staffId LIMIT 1")
    fun observeStatusByStaff(staffId: String): Flow<StaffGpsStatusEntity?>

    @Query("SELECT * FROM staff_gps_status WHERE staffId = :staffId LIMIT 1")
    suspend fun getStatusByStaff(staffId: String): StaffGpsStatusEntity?

    // --- Daily Reports ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReport(entity: GpsDailyReportEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReports(entities: List<GpsDailyReportEntity>)

    @Query("SELECT * FROM gps_daily_reports ORDER BY reportDate DESC, createdAtMillis DESC LIMIT 200")
    fun observeAllReports(): Flow<List<GpsDailyReportEntity>>

    @Query("SELECT * FROM gps_daily_reports WHERE ownerUid = :uid OR staffId = :uid ORDER BY reportDate DESC, createdAtMillis DESC LIMIT 100")
    fun observeReportsForUser(uid: String): Flow<List<GpsDailyReportEntity>>
}
