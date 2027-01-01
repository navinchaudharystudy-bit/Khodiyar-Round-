package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ForestDao {
    // --- Employees ---
    @Query("SELECT * FROM employees WHERE ownerUid = :uid ORDER BY status ASC, staffType ASC, name ASC")
    fun observeEmployees(uid: String): Flow<List<EmployeeEntity>>

    @Query("SELECT * FROM employees WHERE ownerUid = :uid")
    suspend fun getAllEmployees(uid: String): List<EmployeeEntity>

    @Query("SELECT * FROM employees WHERE id = :id LIMIT 1")
    suspend fun getEmployeeById(id: String): EmployeeEntity?

    @Query("SELECT * FROM employees WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedEmployees(uid: String): List<EmployeeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEmployee(entity: EmployeeEntity)

    @Query("UPDATE employees SET syncStatus = :status WHERE id = :id")
    suspend fun updateEmployeeSync(id: String, status: String)

    @Query("DELETE FROM employees WHERE id = :id AND ownerUid = :uid")
    suspend fun deleteEmployee(id: String, uid: String)

    // --- Attendance ---
    @Query("SELECT * FROM attendance WHERE ownerUid = :uid ORDER BY date DESC, employeeName ASC")
    fun observeAttendance(uid: String): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM attendance WHERE ownerUid = :uid")
    suspend fun getAllAttendance(uid: String): List<AttendanceEntity>

    @Query("SELECT * FROM attendance WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedAttendance(uid: String): List<AttendanceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttendance(entity: AttendanceEntity)

    @Query("UPDATE attendance SET syncStatus = :status WHERE id = :id")
    suspend fun updateAttendanceSync(id: String, status: String)

    // --- Daily Diaries ---
    @Query("SELECT * FROM daily_diaries WHERE ownerUid = :uid ORDER BY date DESC, updatedAtMillis DESC")
    fun observeDiaries(uid: String): Flow<List<DailyDiaryEntity>>

    @Query("SELECT * FROM daily_diaries WHERE ownerUid = :uid")
    suspend fun getAllDiaries(uid: String): List<DailyDiaryEntity>

    @Query("SELECT * FROM daily_diaries WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedDiaries(uid: String): List<DailyDiaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDiary(entity: DailyDiaryEntity)

    @Query("DELETE FROM daily_diaries WHERE id = :id AND ownerUid = :uid")
    suspend fun deleteDiary(id: String, uid: String)

    @Query("UPDATE daily_diaries SET syncStatus = :status WHERE id = :id")
    suspend fun updateDiarySync(id: String, status: String)

    // --- Digital Diary ---
    @Query("SELECT * FROM digital_diary WHERE ownerUid = :uid ORDER BY isPinned DESC, date DESC, updatedAtMillis DESC")
    fun observeDigitalDiaries(uid: String): Flow<List<DigitalDiaryEntity>>

    @Query("SELECT * FROM digital_diary WHERE ownerUid = :uid")
    suspend fun getAllDigitalDiaries(uid: String): List<DigitalDiaryEntity>

    @Query("SELECT * FROM digital_diary WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedDigitalDiaries(uid: String): List<DigitalDiaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDigitalDiary(entity: DigitalDiaryEntity)

    @Query("DELETE FROM digital_diary WHERE id = :id AND ownerUid = :uid")
    suspend fun deleteDigitalDiary(id: String, uid: String)

    @Query("UPDATE digital_diary SET syncStatus = :status WHERE id = :id")
    suspend fun updateDigitalDiarySync(id: String, status: String)

    // --- Patrols ---
    @Query("SELECT * FROM patrols WHERE ownerUid = :uid ORDER BY createdAtMillis DESC")
    fun observePatrols(uid: String): Flow<List<PatrolSessionEntity>>

    @Query("SELECT * FROM patrols WHERE ownerUid = :uid")
    suspend fun getAllPatrols(uid: String): List<PatrolSessionEntity>

    @Query("SELECT * FROM patrols WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedPatrols(uid: String): List<PatrolSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPatrol(entity: PatrolSessionEntity)

    @Query("UPDATE patrols SET syncStatus = :status WHERE id = :id")
    suspend fun updatePatrolSync(id: String, status: String)

    // --- Wildlife Sightings ---
    @Query("SELECT * FROM wildlife_sightings WHERE ownerUid = :uid ORDER BY date DESC, createdAtMillis DESC")
    fun observeWildlife(uid: String): Flow<List<WildlifeSightingEntity>>

    @Query("SELECT * FROM wildlife_sightings WHERE ownerUid = :uid")
    suspend fun getAllWildlife(uid: String): List<WildlifeSightingEntity>

    @Query("SELECT * FROM wildlife_sightings WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedWildlife(uid: String): List<WildlifeSightingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWildlife(entity: WildlifeSightingEntity)

    @Query("DELETE FROM wildlife_sightings WHERE id = :id AND ownerUid = :uid")
    suspend fun deleteWildlife(id: String, uid: String)

    @Query("UPDATE wildlife_sightings SET syncStatus = :status WHERE id = :id")
    suspend fun updateWildlifeSync(id: String, status: String)

    // --- Water Points & Inspections ---
    @Query("SELECT * FROM water_points WHERE ownerUid = :uid ORDER BY name ASC")
    fun observeWaterPoints(uid: String): Flow<List<WaterPointEntity>>

    @Query("SELECT * FROM water_points WHERE ownerUid = :uid")
    suspend fun getAllWaterPoints(uid: String): List<WaterPointEntity>

    @Query("SELECT * FROM water_points WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedWaterPoints(uid: String): List<WaterPointEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWaterPoint(entity: WaterPointEntity)

    @Query("UPDATE water_points SET syncStatus = :status WHERE id = :id")
    suspend fun updateWaterPointSync(id: String, status: String)

    @Query("SELECT * FROM water_inspections WHERE ownerUid = :uid ORDER BY createdAtMillis DESC")
    fun observeWaterInspections(uid: String): Flow<List<WaterInspectionEntity>>

    @Query("SELECT * FROM water_inspections WHERE ownerUid = :uid")
    suspend fun getAllWaterInspections(uid: String): List<WaterInspectionEntity>

    @Query("SELECT * FROM water_inspections WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedWaterInspections(uid: String): List<WaterInspectionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWaterInspection(entity: WaterInspectionEntity)

    @Query("UPDATE water_inspections SET syncStatus = :status WHERE id = :id")
    suspend fun updateWaterInspectionSync(id: String, status: String)

    // --- Naka Records ---
    @Query("SELECT * FROM naka_records WHERE ownerUid = :uid ORDER BY date DESC, createdAtMillis DESC")
    fun observeNakaRecords(uid: String): Flow<List<NakaRecordEntity>>

    @Query("SELECT * FROM naka_records WHERE ownerUid = :uid")
    suspend fun getAllNakaRecords(uid: String): List<NakaRecordEntity>

    @Query("SELECT * FROM naka_records WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedNakaRecords(uid: String): List<NakaRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNakaRecord(entity: NakaRecordEntity)

    @Query("UPDATE naka_records SET syncStatus = :status WHERE id = :id")
    suspend fun updateNakaRecordSync(id: String, status: String)

    // --- Incidents & POR ---
    @Query("SELECT * FROM incidents WHERE ownerUid = :uid ORDER BY createdAtMillis DESC")
    fun observeIncidents(uid: String): Flow<List<IncidentEntity>>

    @Query("SELECT * FROM incidents WHERE ownerUid = :uid")
    suspend fun getAllIncidents(uid: String): List<IncidentEntity>

    @Query("SELECT * FROM incidents WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedIncidents(uid: String): List<IncidentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIncident(entity: IncidentEntity)

    @Query("UPDATE incidents SET syncStatus = :status WHERE id = :id")
    suspend fun updateIncidentSync(id: String, status: String)

    // --- SOS Alerts ---
    @Query("SELECT * FROM sos_alerts WHERE ownerUid = :uid ORDER BY createdAtMillis DESC")
    fun observeSosAlerts(uid: String): Flow<List<SosAlertEntity>>

    @Query("SELECT * FROM sos_alerts WHERE ownerUid = :uid")
    suspend fun getAllSosAlerts(uid: String): List<SosAlertEntity>

    @Query("SELECT * FROM sos_alerts WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedSosAlerts(uid: String): List<SosAlertEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSosAlert(entity: SosAlertEntity)

    @Query("UPDATE sos_alerts SET syncStatus = :status WHERE id = :id")
    suspend fun updateSosAlertSync(id: String, status: String)

    // --- Tasks ---
    @Query("SELECT * FROM tasks WHERE ownerUid = :uid ORDER BY status ASC, createdAtMillis DESC")
    fun observeTasks(uid: String): Flow<List<ForestTaskEntity>>

    @Query("SELECT * FROM tasks WHERE ownerUid = :uid")
    suspend fun getAllTasks(uid: String): List<ForestTaskEntity>

    @Query("SELECT * FROM tasks WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedTasks(uid: String): List<ForestTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(entity: ForestTaskEntity)

    @Query("UPDATE tasks SET syncStatus = :status WHERE id = :id")
    suspend fun updateTaskSync(id: String, status: String)

    @Query("DELETE FROM tasks WHERE id = :id AND ownerUid = :uid")
    suspend fun deleteTask(id: String, uid: String)

    // --- Documents ---
    @Query("SELECT * FROM documents WHERE ownerUid = :uid ORDER BY isPinned DESC, updatedAtMillis DESC, createdAtMillis DESC")
    fun observeDocuments(uid: String): Flow<List<ForestDocumentEntity>>

    @Query("SELECT * FROM documents WHERE ownerUid = :uid")
    suspend fun getAllDocuments(uid: String): List<ForestDocumentEntity>

    @Query("SELECT * FROM documents WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedDocuments(uid: String): List<ForestDocumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocument(entity: ForestDocumentEntity)

    @Query("DELETE FROM documents WHERE id = :id AND ownerUid = :uid")
    suspend fun deleteDocument(id: String, uid: String)

    @Query("UPDATE documents SET syncStatus = :status WHERE id = :id")
    suspend fun updateDocumentSync(id: String, status: String)

    // --- Vault Folders (Unlimited Nested Folder Tree) ---
    @Query("SELECT * FROM vault_folders WHERE ownerUid = :uid ORDER BY name COLLATE NOCASE ASC")
    fun observeVaultFolders(uid: String): Flow<List<VaultFolderEntity>>

    @Query("SELECT * FROM vault_folders WHERE ownerUid = :uid")
    suspend fun getAllVaultFolders(uid: String): List<VaultFolderEntity>

    @Query("SELECT * FROM vault_folders WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedVaultFolders(uid: String): List<VaultFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVaultFolder(entity: VaultFolderEntity)

    @Query("DELETE FROM vault_folders WHERE id = :id AND ownerUid = :uid")
    suspend fun deleteVaultFolder(id: String, uid: String)

    @Query("UPDATE vault_folders SET syncStatus = :status WHERE id = :id")
    suspend fun updateVaultFolderSync(id: String, status: String)

    // --- Notifications ---
    @Query("SELECT * FROM notifications WHERE ownerUid = :uid ORDER BY createdAtMillis DESC")
    fun observeNotifications(uid: String): Flow<List<FieldNotificationEntity>>

    @Query("SELECT * FROM notifications WHERE ownerUid = :uid")
    suspend fun getAllNotifications(uid: String): List<FieldNotificationEntity>

    @Query("SELECT * FROM notifications WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedNotifications(uid: String): List<FieldNotificationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotification(entity: FieldNotificationEntity)

    @Query("UPDATE notifications SET syncStatus = :status WHERE id = :id")
    suspend fun updateNotificationSync(id: String, status: String)

    // --- Audit Logs ---
    @Query("SELECT * FROM audit_logs WHERE ownerUid = :uid ORDER BY createdAtMillis DESC LIMIT 200")
    fun observeAuditLogs(uid: String): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs WHERE ownerUid = :uid")
    suspend fun getAllAuditLogs(uid: String): List<AuditLogEntity>

    @Query("SELECT * FROM audit_logs WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedAuditLogs(uid: String): List<AuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(entity: AuditLogEntity)

    @Query("UPDATE audit_logs SET syncStatus = :status WHERE id = :id")
    suspend fun updateAuditLogSync(id: String, status: String)

    // --- Beat Boundaries (KML / GeoJSON / GPS Border Points) ---
    @Query("SELECT * FROM beat_boundaries WHERE ownerUid = :uid ORDER BY beatName ASC")
    fun observeBeatBoundaries(uid: String): Flow<List<BeatBoundaryEntity>>

    @Query("SELECT * FROM beat_boundaries WHERE ownerUid = :uid")
    suspend fun getAllBeatBoundaries(uid: String): List<BeatBoundaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBeatBoundary(entity: BeatBoundaryEntity)

    @Query("DELETE FROM beat_boundaries WHERE id = :id AND ownerUid = :uid")
    suspend fun deleteBeatBoundary(id: String, uid: String)

    // --- GIS Map Folders (Infinite Recursive Folder Tree) ---
    @Query("SELECT * FROM map_folders WHERE ownerUid = :uid ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    fun observeMapFolders(uid: String): Flow<List<MapFolderEntity>>

    @Query("SELECT * FROM map_folders WHERE ownerUid = :uid ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    suspend fun getAllMapFolders(uid: String): List<MapFolderEntity>

    @Query("SELECT * FROM map_folders WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedMapFolders(uid: String): List<MapFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMapFolder(entity: MapFolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMapFolders(entities: List<MapFolderEntity>)

    @Query("DELETE FROM map_folders WHERE id = :id AND ownerUid = :uid")
    suspend fun deleteMapFolder(id: String, uid: String)

    @Query("UPDATE map_folders SET syncStatus = :status WHERE id = :id")
    suspend fun updateMapFolderSync(id: String, status: String)

    // --- GIS Map Layers (Uploaded KML/KMZ/GeoJSON/GPX/CSV Files) ---
    @Query("SELECT * FROM map_layers WHERE ownerUid = :uid ORDER BY createdAtMillis DESC, name COLLATE NOCASE ASC")
    fun observeMapLayers(uid: String): Flow<List<MapLayerEntity>>

    @Query("SELECT * FROM map_layers WHERE ownerUid = :uid ORDER BY createdAtMillis DESC, name COLLATE NOCASE ASC")
    suspend fun getAllMapLayers(uid: String): List<MapLayerEntity>

    @Query("SELECT * FROM map_layers WHERE ownerUid = :uid AND syncStatus != 'SYNCED'")
    suspend fun getUnsyncedMapLayers(uid: String): List<MapLayerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMapLayer(entity: MapLayerEntity)

    @Query("DELETE FROM map_layers WHERE id = :id AND ownerUid = :uid")
    suspend fun deleteMapLayer(id: String, uid: String)

    @Query("UPDATE map_layers SET syncStatus = :status WHERE id = :id")
    suspend fun updateMapLayerSync(id: String, status: String)

    // --- Global Pending Sync Counter ---
    @Query(
        """
        SELECT 
          (SELECT COUNT(*) FROM employees WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM attendance WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM daily_diaries WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM digital_diary WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM patrols WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM wildlife_sightings WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM water_points WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM water_inspections WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM naka_records WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM incidents WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM sos_alerts WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM tasks WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM documents WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM vault_folders WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM map_folders WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM map_layers WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM notifications WHERE ownerUid = :uid AND syncStatus != 'SYNCED') +
          (SELECT COUNT(*) FROM audit_logs WHERE ownerUid = :uid AND syncStatus != 'SYNCED')
        """
    )
    fun observePendingSyncCount(uid: String): Flow<Int>

    @Query(
        """
        SELECT 
          (SELECT COUNT(*) FROM employees WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM attendance WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM daily_diaries WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM digital_diary WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM patrols WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM wildlife_sightings WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM water_points WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM water_inspections WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM naka_records WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM incidents WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM sos_alerts WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM tasks WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM documents WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM vault_folders WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM map_folders WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM map_layers WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM notifications WHERE ownerUid = :uid AND syncStatus = 'FAILED') +
          (SELECT COUNT(*) FROM audit_logs WHERE ownerUid = :uid AND syncStatus = 'FAILED')
        """
    )
    fun observeFailedSyncCount(uid: String): Flow<Int>

    // --- Adopt Offline Local-Mode Records Into Signed-In Google Account ---
    @Query("UPDATE OR IGNORE employees SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptEmployees(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE attendance SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptAttendance(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE daily_diaries SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptDiaries(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE digital_diary SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptDigitalDiaries(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE patrols SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptPatrols(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE wildlife_sightings SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptWildlife(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE water_points SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptWaterPoints(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE water_inspections SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptWaterInspections(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE naka_records SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptNakaRecords(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE incidents SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptIncidents(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE sos_alerts SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptSosAlerts(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE tasks SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptTasks(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE documents SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptDocuments(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE vault_folders SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptVaultFolders(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE notifications SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptNotifications(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE audit_logs SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptAuditLogs(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE beat_boundaries SET ownerUid = :newUid WHERE ownerUid = :oldUid")
    suspend fun adoptBeatBoundaries(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE map_folders SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptMapFolders(oldUid: String, newUid: String): Int

    @Query("UPDATE OR IGNORE map_layers SET ownerUid = :newUid, syncStatus = 'PENDING' WHERE ownerUid = :oldUid")
    suspend fun adoptMapLayers(oldUid: String, newUid: String): Int
}
