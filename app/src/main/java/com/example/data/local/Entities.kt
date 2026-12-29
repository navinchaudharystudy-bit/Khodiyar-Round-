package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object SyncStatus {
    const val PENDING = "PENDING"
    const val SYNCED = "SYNCED"
    const val FAILED = "FAILED"
}

@Entity(tableName = "employees")
data class EmployeeEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val name: String,
    val mobileNumber: String = "",
    val staffType: String = "PERMANENT",
    val postOrBeat: String = "",
    val assignedDuty: String = "",
    val joinDate: String = "",
    val status: String = "ACTIVE",
    val photoPath: String = "",
    val employmentHistory: String = "",
    val designation: String = "",
    val assignedBeat: String = "",
    val employeeCode: String = "",
    val currentBeatJoinDate: String = "",
    val retirementDate: String = "",
    val bloodGroup: String = "",
    val emergencyContactName: String = "",
    val emergencyContactPhone: String = "",
    val dailyWageRate: Double = 0.0,
    val customDuties: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun effectiveDesignation(): String {
        if (designation.isNotBlank()) return designation
        return when {
            postOrBeat.contains("•") -> postOrBeat.substringBefore("•").trim()
            postOrBeat.contains("વનપાલ") -> "વનપાલ (Forester)"
            postOrBeat.contains("નાકા") -> "નાકા ગાર્ડ"
            postOrBeat.contains("ટ્રેકર") -> "ટ્રેકર"
            postOrBeat.contains("લેબર") -> "લેબર"
            postOrBeat.contains("વન રક્ષક") || postOrBeat.contains("બીટ") -> "વન રક્ષક (Beat Guard)"
            else -> postOrBeat.ifBlank { "વન રક્ષક (Beat Guard)" }
        }
    }

    fun effectiveBeat(): String {
        if (assignedBeat.isNotBlank()) return com.example.data.model.ForestCatalogs.normalizeBeatName(assignedBeat)
        return when {
            postOrBeat.contains("•") -> com.example.data.model.ForestCatalogs.normalizeBeatName(postOrBeat.substringAfter("•").trim())
            postOrBeat.contains("દુબડી") || postOrBeat.contains("બીટ-1") -> "દુબડી બીટ"
            postOrBeat.contains("સામુદ્રી") || postOrBeat.contains("બીટ-2") -> "સામુદ્રી બીટ"
            postOrBeat.contains("વિછૂડા") || postOrBeat.contains("બીટ-3") -> "વિછૂડા બીટ"
            postOrBeat.contains("નાકા") -> "નાકા પોસ્ટ"
            else -> "ખોડિયાર રાઉન્ડ (તમામ બીટ)"
        }
    }
}

@Entity(
    tableName = "attendance",
    indices = [Index(value = ["ownerUid", "employeeId", "date"], unique = true)]
)
data class AttendanceEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val employeeId: String,
    val employeeName: String,
    val date: String, // yyyy-MM-dd
    val status: String, // P, A, L, OD, WO, HD
    val dutyAllocation: String = "",
    val beat: String = "",
    val notes: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "daily_diaries")
data class DailyDiaryEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val date: String,
    val post: String,
    val employeeName: String,
    val dutyTime: String = "",
    val patrolRoute: String = "",
    val feranu: String = "",
    val patrolStartTime: String = "",
    val patrolEndTime: String = "",
    val startGps: String = "",
    val endGps: String = "",
    val patrolDistanceKm: Double = 0.0,
    val dayWork: String = "",
    val wildlifeObservation: String = "",
    val waterPointStatus: String = "",
    val fireLineWork: String = "",
    val otherNotes: String = "",
    val photoPath: String = "",
    val workflowStatus: String = "DRAFT", // DRAFT, SUBMITTED, REVIEWED, APPROVED
    val reviewedBy: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "digital_diary")
data class DigitalDiaryEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val date: String,
    val time: String = "",
    val title: String,
    val beatOrLocation: String = "",
    val content: String = "",
    val attachmentsJson: String = "[]", // JSON array of {id, kind(PHOTO|PDF), name, localPath, downloadUrl, sizeBytes}
    val isPinned: Boolean = false,
    val authorName: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "patrols")
data class PatrolSessionEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val employeeName: String,
    val beat: String,
    val date: String,
    val startTime: String = "",
    val endTime: String = "",
    val distanceKm: Double = 0.0,
    val routePoints: String = "[]", // JSON array of [lat, lng, ts]
    val status: String = "ACTIVE", // ACTIVE, PAUSED, COMPLETED
    val notes: String = "",
    val role: String = "",
    val totalDurationMinutes: Int = 0,
    val coveragePercent: Double = 0.0,
    val integrityFlag: Boolean = false,
    val integrityReason: String = "",
    val smartDataJson: String = "", // Full sanitized SmartPatrolRecord JSON
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "wildlife_sightings")
data class WildlifeSightingEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val species: String,
    val maleCount: Int = 0,
    val femaleCount: Int = 0,
    val cubsCount: Int = 0,
    val totalCount: Int = 0,
    val date: String,
    val time: String = "",
    val location: String = "",
    val beat: String,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val observerName: String,
    val behaviour: String = "",
    val photoPath: String = "",
    val videoPath: String = "",
    val notes: String = "",
    val aiAnalysis: String = "",
    val restrictedLocation: Boolean = false,
    // --- Biodiversity Register Extensions (Flora & Fauna) ---
    val entryCategory: String = "ANIMALS", // ANIMALS, BIRDS, REPTILES, TREES, SHRUBS_HERBS, CLIMBERS
    val scientificName: String = "",
    // Flora-specific scientific fields
    val leavesDesc: String = "",
    val trunkBarkDesc: String = "",
    val flowerDesc: String = "",
    val fruitSeedDesc: String = "",
    val floweringMonths: String = "",
    val fruitingMonths: String = "",
    val medicinalValue: String = "",
    val wildlifeUse: String = "",
    val conservationStatus: String = "",
    val leafPhotoPath: String = "",
    val trunkPhotoPath: String = "",
    val flowerPhotoPath: String = "",
    val fruitPhotoPath: String = "",
    // Fauna-specific field details
    val estimatedAge: String = "",
    val physicalCondition: String = "",
    val habitat: String = "",
    val indirectSigns: String = "",
    // --- Enhanced PBR Register Fields (v8) ---
    val englishName: String = "",
    val fieldIdMarks: String = "",
    val safetyBadge: String = "COMMON", // RARE, VENOMOUS, MEDICINAL, COMMON
    val ecologicalUse: String = "",
    val seasonality: String = "", // ચોમાસું, શિયાળો, ઉનાળો
    val verificationStatus: String = "PENDING", // PENDING, VERIFIED
    val verifiedBy: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "water_points")
data class WaterPointEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val name: String,
    val beat: String,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val waterLevel: String = "FULL", // FULL, HALF, LOW, EMPTY
    val inspectionDate: String,
    val inspectorName: String = "",
    val photoPath: String = "",
    val notes: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "water_inspections")
data class WaterInspectionEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val waterPointId: String,
    val waterPointName: String,
    val beat: String = "",
    val waterLevel: String = "FULL",
    val inspectionDate: String,
    val inspectorName: String = "",
    val photoPath: String = "",
    val notes: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "naka_records")
data class NakaRecordEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val date: String,
    val time: String = "",
    val vehicleNumber: String,
    val vehicleType: String,
    val visitorCount: Int = 1,
    val visitPurpose: String = "",
    val entryTime: String = "",
    val exitTime: String = "",
    val suspiciousActivity: Boolean = false,
    val photoPath: String = "",
    val notes: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "incidents")
data class IncidentEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val incidentType: String,
    val dateTime: String,
    val location: String,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val details: String = "",
    val vehiclePersonDetails: String = "",
    val photoPath: String = "",
    val preliminaryAction: String = "",
    val reportingStaff: String,
    val recordCategory: String = "PRELIMINARY", // PRELIMINARY, OFFICIAL_POR
    val porNumber: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "sos_alerts")
data class SosAlertEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val category: String,
    val dateTime: String,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val reportingStaff: String,
    val photoPath: String = "",
    val message: String = "",
    val status: String = "CREATED", // CREATED, PENDING, ACKNOWLEDGED, ACTION_TAKEN, RESOLVED
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "tasks")
data class ForestTaskEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val title: String,
    val description: String = "",
    val category: String,
    val assignedTo: String = "",
    val beat: String = "",
    val dueDate: String = "",
    val priority: String = "MEDIUM", // LOW, MEDIUM, HIGH, URGENT
    val status: String = "PENDING", // PENDING, IN_PROGRESS, COMPLETED
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "documents")
data class ForestDocumentEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val title: String,
    val category: String,
    val docNumber: String = "",
    val date: String,
    val filePath: String = "",
    val notes: String = "",
    val customCategory: String = "",
    val beat: String = "",
    val isPinned: Boolean = false,
    val pdfName: String = "",
    val pdfSizeBytes: Long = 0L,
    val photoPathsJson: String = "[]",
    val assetSummaryJson: String = "",
    val folderId: String? = null, // null = Main Root
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "vault_folders")
data class VaultFolderEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val name: String,
    val parentId: String? = null, // null = Main Root
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "notifications")
data class FieldNotificationEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val title: String,
    val body: String,
    val category: String,
    val dateTime: String,
    val read: Boolean = false,
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val action: String,
    val module: String,
    val actorName: String,
    val actorRole: String,
    val summary: String = "",
    val dateTime: String,
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "beat_boundaries")
data class BeatBoundaryEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val beatName: String, // બીટ-1, બીટ-2, બીટ-3
    val colorHex: String = "#00897B",
    val sourceType: String = "GPS_MARKED", // KML, GEOJSON, GPS_MARKED
    val pointsJson: String = "[]", // JSON array of {lat, lng} (primary ring)
    val layerKind: String = "BEAT_BOUNDARY", // BEAT_BOUNDARY, GRID_2X2, MIXED
    val gridCellsJson: String = "[]", // JSON array of {id, points:[{lat,lng}]}
    val multiPolygonsJson: String = "[]", // JSON array of [{lat,lng},...]
    val lineStringsJson: String = "[]", // JSON array of [{lat,lng},...]
    val updatedBy: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "map_folders",
    indices = [Index(value = ["ownerUid"]), Index(value = ["parentId"])]
)
data class MapFolderEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val name: String,
    val parentId: String? = null, // null = Root folder (unlimited recursive depth)
    val colorHex: String = "#0B3624",
    val isExpanded: Boolean = true,
    val isVisible: Boolean = true,
    val sortOrder: Int = 0,
    val isDefaultSeed: Boolean = false,
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "map_layers",
    indices = [Index(value = ["ownerUid"]), Index(value = ["folderId"])]
)
data class MapLayerEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val folderId: String,
    val name: String,
    val fileName: String = "",
    val sourceType: String = "KML", // KML, KMZ, GEOJSON, GPX, CSV
    val colorHex: String = "#D4AF37",
    val isVisible: Boolean = true,
    val placemarkCount: Int = 0,
    val lineCount: Int = 0,
    val polygonCount: Int = 0,
    val featuresJson: String = "{}", // Compact JSON { placemarks, lines, polygons }
    val localRawPath: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

