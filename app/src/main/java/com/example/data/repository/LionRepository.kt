package com.example.data.repository

import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.ForestDao
import com.example.data.local.FieldNotificationEntity
import com.example.data.local.LionCatalogs
import com.example.data.local.LionDao
import com.example.data.local.LionPendingAiEntity
import com.example.data.local.LionProfileEntity
import com.example.data.local.LionSightingEntity
import com.example.util.DateTimeHelper
import com.example.util.GeoFenceAndBoundaryEngine
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class LionRepository(
    private val lionDao: LionDao,
    private val forestDao: ForestDao
) {
    fun observeProfiles(uid: String): Flow<List<LionProfileEntity>> = lionDao.observeProfiles(uid)
    fun observeAllSightings(uid: String): Flow<List<LionSightingEntity>> = lionDao.observeAllSightings(uid)
    fun observePendingAi(uid: String): Flow<List<LionPendingAiEntity>> = lionDao.observePendingAi(uid)

    suspend fun saveProfile(profile: LionProfileEntity, uid: String): LionProfileEntity {
        val id = profile.id.trim().uppercase().ifBlank {
            val existingIds = lionDao.getAllProfiles(uid).map { it.id }
            LionCatalogs.generateUniqueLionId(profile.sex, existingIds)
        }
        val toSave = profile.copy(
            id = id,
            ownerUid = uid,
            updatedAtMillis = System.currentTimeMillis()
        )
        lionDao.upsertProfile(toSave)
        return toSave
    }

    suspend fun deleteProfile(lionId: String, uid: String) {
        lionDao.deleteSightingsForLion(lionId, uid)
        lionDao.deleteProfile(lionId, uid)
    }

    /**
     * Logs a confirmed sighting, automatically evaluates 100m Revenue Buffer Alert against beat boundaries,
     * updates the lion's latest health status if flagged, and records a FieldNotificationEntity on urgent alerts.
     */
    suspend fun logSighting(
        sighting: LionSightingEntity,
        uid: String,
        beatBoundaries: List<BeatBoundaryEntity>,
        lionName: String
    ): LionSightingEntity {
        val eval = GeoFenceAndBoundaryEngine.evaluatePointAgainstBoundaries(
            sighting.latitude,
            sighting.longitude,
            beatBoundaries
        )
        val isRevAlert = eval.isRevenueAlert
        val revMsg = if (isRevAlert) eval.alertMessage else ""
        val vetAlert = sighting.vetAlertFlag || LionCatalogs.isVetAlertHealth(sighting.healthAtSighting)
        val finalId = sighting.id.ifBlank { "ls_${UUID.randomUUID().toString().replace("-", "").take(14)}" }

        val finalEntity = sighting.copy(
            id = finalId,
            ownerUid = uid,
            date = sighting.date.ifBlank { DateTimeHelper.todayIso() },
            time = sighting.time.ifBlank { DateTimeHelper.currentTime() },
            isRevenueAlert = isRevAlert,
            revenueAlertMessage = revMsg,
            vetAlertFlag = vetAlert,
            createdAtMillis = if (sighting.createdAtMillis > 0L) sighting.createdAtMillis else System.currentTimeMillis()
        )
        lionDao.upsertSighting(finalEntity)

        // Sync lion's current health status if a veterinary warning was raised
        if (sighting.lionId.isNotBlank() && vetAlert) {
            lionDao.getProfileById(sighting.lionId, uid)?.let { existing ->
                if (existing.healthStatus != sighting.healthAtSighting && sighting.healthAtSighting.isNotBlank()) {
                    lionDao.upsertProfile(
                        existing.copy(
                            healthStatus = sighting.healthAtSighting,
                            updatedAtMillis = System.currentTimeMillis()
                        )
                    )
                }
            }
        }

        // Push notifications for 100m Revenue Alert or Veterinary Health Alert
        if (isRevAlert) {
            forestDao.upsertNotification(
                FieldNotificationEntity(
                    id = "notif_rev_${UUID.randomUUID().toString().take(10)}",
                    ownerUid = uid,
                    title = "🚨 ૧૦૦ મીટર રેવન્યુ એરિયા એલર્ટ — ${sighting.lionId} ${lionName.ifBlank { "" }}".trim(),
                    body = revMsg,
                    category = "REVENUE_ALERT",
                    dateTime = "${finalEntity.date} ${finalEntity.time}",
                    read = false,
                    createdAtMillis = System.currentTimeMillis()
                )
            )
        }
        if (vetAlert) {
            forestDao.upsertNotification(
                FieldNotificationEntity(
                    id = "notif_vet_${UUID.randomUUID().toString().take(10)}",
                    ownerUid = uid,
                    title = "🩺 AI આરોગ્ય ચેતવણી — ${sighting.lionId} (${finalEntity.healthAtSighting})",
                    body = finalEntity.aiMatchReasons.ifBlank { finalEntity.notes.ifBlank { "તાત્કાલિક વેટરનરી ચકાસણી જરૂરી છે." } },
                    category = "VET_ALERT",
                    dateTime = "${finalEntity.date} ${finalEntity.time}",
                    read = false,
                    createdAtMillis = System.currentTimeMillis()
                )
            )
        }
        return finalEntity
    }

    suspend fun enqueuePendingAi(item: LionPendingAiEntity, uid: String): LionPendingAiEntity {
        val toSave = item.copy(
            id = item.id.ifBlank { "lpai_${UUID.randomUUID().toString().replace("-", "").take(12)}" },
            ownerUid = uid,
            status = "PENDING",
            createdAtMillis = System.currentTimeMillis()
        )
        lionDao.upsertPendingAi(toSave)
        return toSave
    }

    suspend fun updatePendingAiStatus(item: LionPendingAiEntity, status: String, errorMessage: String = "") {
        lionDao.upsertPendingAi(item.copy(status = status, errorMessage = errorMessage))
    }

    suspend fun removePendingAi(id: String, uid: String) {
        lionDao.deletePendingAi(id, uid)
    }
}
