package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Raw 24x7 staff GPS point stored in Room offline-first queue before batched Firestore upload.
 * uniqueLocationId guarantees zero duplicate uploads on reconnect retries.
 */
@Entity(
    tableName = "staff_gps_locations",
    indices = [
        Index(value = ["ownerUid", "timestamp"]),
        Index(value = ["staffId", "timestamp"]),
        Index(value = ["syncStatus"])
    ]
)
data class StaffGpsLocationEntity(
    @PrimaryKey val uniqueLocationId: String,
    val ownerUid: String,
    val staffId: String,
    val staffName: String,
    val designation: String,
    val beatId: String,
    val deviceId: String,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val speed: Float,
    val heading: Float,
    val altitude: Double,
    val timestamp: Long,
    val batteryLevel: Int = -1,
    val networkStatus: String = "OFFLINE",
    val syncStatus: String = "PENDING", // PENDING | SYNCED | FAILED
    val isDriftFiltered: Boolean = false
)

/**
 * Latest known GPS beacon & tracking health status per staff member.
 */
@Entity(tableName = "staff_gps_status")
data class StaffGpsStatusEntity(
    @PrimaryKey val staffId: String,
    val ownerUid: String,
    val staffName: String,
    val designation: String,
    val beatId: String,
    val deviceId: String,
    val isTrackingActive: Boolean = false,
    val consentGiven: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracy: Float = 0f,
    val speed: Float = 0f,
    val heading: Float = 0f,
    val altitude: Double = 0.0,
    val lastLocationAt: Long = 0L,
    val lastSyncAt: Long = 0L,
    val batteryLevel: Int = -1,
    val networkStatus: String = "OFFLINE",
    val permissionState: String = "UNKNOWN",
    val routeColorHex: String = "#14452F",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Generated 24-hour (or manual range) GPS summary report stored locally & synced to Firestore.
 */
@Entity(tableName = "gps_daily_reports")
data class GpsDailyReportEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val reportDate: String, // YYYY-MM-DD (Asia/Kolkata)
    val scope: String, // INDIVIDUAL | TEAM
    val staffId: String, // "TEAM_ALL" for combined report
    val staffName: String,
    val designation: String,
    val beatId: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val totalRecords: Int,
    val validRecords: Int,
    val totalDistanceKm: Double,
    val movementDurationMinutes: Int,
    val trackedSpanMinutes: Int,
    val firstLat: Double,
    val firstLng: Double,
    val lastLat: Double,
    val lastLng: Double,
    val lastSyncAt: Long,
    val missingIntervalsCount: Int,
    val avgAccuracyMeters: Float,
    val offlineRecordsCount: Int,
    val stoppageCount: Int,
    val outOfBeatCount: Int,
    val generatedBy: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val syncStatus: String = "PENDING"
)
