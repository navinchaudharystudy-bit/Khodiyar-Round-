package com.example.data.repository

import android.content.Context
import com.example.data.model.AccessLevel
import com.example.data.model.RbacPolicy
import com.example.data.model.UserAccessRecord
import com.example.data.preferences.UserSessionPreferences
import com.example.data.remote.FirebaseSafeAccess
import com.example.data.remote.SecurityAuditLogger
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

class UserAccessRepository(
    private val context: Context,
    private val prefs: UserSessionPreferences
) {
    companion object {
        const val COLLECTION_USER_ACCESS = "app_user_access"
    }

    private fun firestoreOrNull(): FirebaseFirestore? = FirebaseSafeAccess.firestoreOrNull(context)

    suspend fun submitAccessRequest(record: UserAccessRecord): Result<Unit> {
        val now = System.currentTimeMillis()
        val withLogin = record.copy(
            lastLoginAtMillis = if (record.lastLoginAtMillis > 0L) record.lastLoginAtMillis else now,
            updatedAtMillis = now
        )
        // Save locally in cache first for offline resilience
        runCatching { upsertLocalCache(withLogin) }
        val db = firestoreOrNull() ?: return Result.success(Unit)
        val isSuperAdmin = RbacPolicy.isSuperAdminEmail(withLogin.email)
        val data = hashMapOf<String, Any?>(
            "uid" to withLogin.uid,
            "email" to withLogin.email.trim(),
            "displayName" to withLogin.displayName.trim().take(120),
            "requestedRole" to withLogin.requestedRole.wireKey,
            "accessLevel" to if (isSuperAdmin) AccessLevel.SUPER_ADMIN.wireKey else AccessLevel.PENDING.wireKey,
            "verificationStatus" to if (isSuperAdmin) UserAccessRecord.STATUS_APPROVED else UserAccessRecord.STATUS_PENDING,
            "mobileNumber" to withLogin.mobileNumber.trim().take(25),
            "assignedBeat" to withLogin.assignedBeat.trim().take(100),
            "designation" to withLogin.designation.trim().take(100),
            "remarks" to withLogin.remarks.trim().take(500),
            "lastLoginAtMillis" to withLogin.lastLoginAtMillis,
            "updatedAtMillis" to now
        )
        return com.example.data.remote.SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = db,
            collection = COLLECTION_USER_ACCESS,
            docId = withLogin.uid,
            rawData = data,
            isCreate = false,
            defaultBeat = withLogin.assignedBeat.ifBlank { com.example.data.remote.SafeFirestoreWrite.DEFAULT_BEAT_NAME_GU },
            moduleLabel = "યુઝર એક્સેસ",
            useMerge = true,
            includeOwnerUidOnMerge = false
        )
    }

    suspend fun fetchAccessRecord(uid: String): UserAccessRecord? {
        if (uid.isBlank()) return null
        val db = firestoreOrNull() ?: return loadLocalCache().firstOrNull { it.uid == uid }
        return try {
            val snap = db.collection(COLLECTION_USER_ACCESS).document(uid).get().await()
            if (!snap.exists()) return null
            val rec = parseDocument(snap.id, snap.data.orEmpty())
            runCatching { upsertLocalCache(rec) }
            rec
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            loadLocalCache().firstOrNull { it.uid == uid }
        }
    }

    fun observeMyAccessRecord(uid: String): Flow<UserAccessRecord?> = callbackFlow {
        val db = firestoreOrNull()
        if (db == null || uid.isBlank()) {
            trySend(loadLocalCache().firstOrNull { it.uid == uid })
            close()
            return@callbackFlow
        }
        val listener = db.collection(COLLECTION_USER_ACCESS)
            .document(uid)
            .addSnapshotListener { snap, error ->
                if (error != null) return@addSnapshotListener
                if (snap != null && snap.exists()) {
                    trySend(parseDocument(snap.id, snap.data.orEmpty()))
                } else {
                    trySend(null)
                }
            }
        awaitClose { listener.remove() }
    }

    fun observeAllAccessRecords(): Flow<List<UserAccessRecord>> = callbackFlow {
        val cached = loadLocalCache()
        if (cached.isNotEmpty()) trySend(cached)

        val db = firestoreOrNull()
        if (db == null) {
            close()
            return@callbackFlow
        }
        val listener = db.collection(COLLECTION_USER_ACCESS)
            .addSnapshotListener { snap, error ->
                if (error != null) return@addSnapshotListener
                val items = snap?.documents?.mapNotNull { doc ->
                    runCatching { parseDocument(doc.id, doc.data.orEmpty()) }.getOrNull()
                }.orEmpty().sortedWith(
                    compareBy<UserAccessRecord> {
                        when (it.verificationStatus) {
                            UserAccessRecord.STATUS_APPROVED -> 0
                            UserAccessRecord.STATUS_PENDING -> 1
                            UserAccessRecord.STATUS_REJECTED -> 2
                            else -> 3
                        }
                    }.thenByDescending { maxOf(it.lastLoginAtMillis, it.updatedAtMillis) }
                )
                trySend(items)
            }
        awaitClose { listener.remove() }
    }

    suspend fun cacheAccessList(items: List<UserAccessRecord>) {
        runCatching { saveLocalCache(items) }
    }

    suspend fun updateUserAccess(
        targetUid: String,
        newLevel: AccessLevel,
        newStatus: String,
        remarks: String,
        actorLevel: AccessLevel = AccessLevel.SUPER_ADMIN,
        changedBy: String = actorLevel.gujaratiTitle
    ): Result<Unit> {
        if (actorLevel != AccessLevel.SUPER_ADMIN) {
            return Result.failure(IllegalAccessException(com.example.data.model.RolePasswordPolicy.ERR_ONLY_SUPER_ADMIN_CAN_REMOVE))
        }
        val existingList = loadLocalCache().toMutableList()
        val idx = existingList.indexOfFirst { it.uid == targetUid }
        val targetInfo = existingList.getOrNull(idx)
        val now = System.currentTimeMillis()
        if (idx >= 0) {
            existingList[idx] = existingList[idx].copy(
                accessLevel = newLevel,
                verificationStatus = newStatus,
                remarks = remarks.trim(),
                updatedAtMillis = now
            )
            runCatching { saveLocalCache(existingList) }
        }
        val db = firestoreOrNull() ?: return Result.success(Unit)
        val updates = hashMapOf<String, Any?>(
            "accessLevel" to newLevel.wireKey,
            "verificationStatus" to newStatus,
            "remarks" to remarks.trim().take(500),
            "updatedBy" to changedBy.trim().ifBlank { actorLevel.gujaratiTitle }.take(120),
            "updatedAtMillis" to now
        )
        val res = com.example.data.remote.SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = db,
            collection = COLLECTION_USER_ACCESS,
            docId = targetUid,
            rawData = updates,
            isCreate = false,
            moduleLabel = "યુઝર એક્સેસ",
            useMerge = true,
            includeOwnerUidOnMerge = false
        )
        if (res.isSuccess) {
            val action = when (newStatus) {
                UserAccessRecord.STATUS_APPROVED -> "APPROVE_USER"
                UserAccessRecord.STATUS_REJECTED -> "REJECT_USER"
                else -> "UPDATE_USER_ACCESS"
            }
            val label = targetInfo?.displayName?.ifBlank { targetInfo.email }.orEmpty().ifBlank { targetUid }
            SecurityAuditLogger.logEvent(
                context = context,
                action = action,
                actorLevel = actorLevel,
                changedBy = changedBy,
                targetRole = newLevel.wireKey,
                targetUid = targetUid,
                summary = "એકાઉન્ટ '$label' ની સ્થિતિ '${newStatus}' અને રોલ '${newLevel.gujaratiTitle}' કર્યો."
            )
        }
        return res
    }

    /**
     * Permanently revokes / removes a logged-in account.
     * STRICTLY restricted to SUPER_ADMIN in both code and Firestore rules.
     * Marks Firestore status as `removed` so the target device auto-logs out immediately.
     */
    suspend fun removeUserAccount(
        actorLevel: AccessLevel,
        targetUid: String,
        targetEmail: String,
        targetName: String,
        changedBy: String,
        remarks: String = "સુપર એડમિન દ્વારા એકાઉન્ટ દૂર કરવામાં આવ્યું"
    ): Result<Unit> {
        if (actorLevel != AccessLevel.SUPER_ADMIN) {
            return Result.failure(
                IllegalAccessException(com.example.data.model.RolePasswordPolicy.ERR_ONLY_SUPER_ADMIN_CAN_REMOVE)
            )
        }
        if (RbacPolicy.isSuperAdminEmail(targetEmail)) {
            return Result.failure(
                IllegalAccessException("સુપર એડમિન એકાઉન્ટ દૂર કરી શકાતું નથી.")
            )
        }
        val now = System.currentTimeMillis()
        val safeRemarks = remarks.trim().ifBlank { "સુપર એડમિન દ્વારા એકાઉન્ટ દૂર કરવામાં આવ્યું" }.take(500)
        val existingList = loadLocalCache().toMutableList()
        val idx = existingList.indexOfFirst { it.uid == targetUid }
        if (idx >= 0) {
            existingList[idx] = existingList[idx].copy(
                accessLevel = AccessLevel.PENDING,
                verificationStatus = UserAccessRecord.STATUS_REMOVED,
                remarks = safeRemarks,
                updatedAtMillis = now
            )
            runCatching { saveLocalCache(existingList) }
        }
        val db = firestoreOrNull() ?: return Result.success(Unit)
        val updates = hashMapOf<String, Any?>(
            "accessLevel" to AccessLevel.PENDING.wireKey,
            "verificationStatus" to UserAccessRecord.STATUS_REMOVED,
            "remarks" to safeRemarks,
            "removedBy" to changedBy.trim().ifBlank { actorLevel.gujaratiTitle }.take(120),
            "removedAtMillis" to now,
            "updatedAtMillis" to now
        )
        val res = com.example.data.remote.SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = db,
            collection = COLLECTION_USER_ACCESS,
            docId = targetUid,
            rawData = updates,
            isCreate = false,
            moduleLabel = "એકાઉન્ટ દૂર",
            useMerge = true,
            includeOwnerUidOnMerge = false
        )
        if (res.isSuccess) {
            SecurityAuditLogger.logEvent(
                context = context,
                action = "REMOVE_ACCOUNT",
                actorLevel = actorLevel,
                changedBy = changedBy,
                targetUid = targetUid,
                summary = "એકાઉન્ટ દૂર/બ્લોક કર્યું: ${targetName.ifBlank { targetEmail }} ($targetEmail). નોંધ: $safeRemarks"
            )
        }
        return res
    }

    private fun parseDocument(id: String, map: Map<String, Any>): UserAccessRecord {
        val email = (map["email"] as? String).orEmpty()
        val levelRaw = (map["accessLevel"] as? String).orEmpty()
        val requestedRaw = (map["requestedRole"] as? String).orEmpty()
        val statusRaw = (map["verificationStatus"] as? String).orEmpty()
            .ifBlank { UserAccessRecord.STATUS_PENDING }
        return UserAccessRecord(
            uid = (map["uid"] as? String).orEmpty().ifBlank { id },
            email = email,
            displayName = (map["displayName"] as? String).orEmpty(),
            requestedRole = AccessLevel.fromWireKey(requestedRaw),
            accessLevel = if (RbacPolicy.isSuperAdminEmail(email)) {
                AccessLevel.SUPER_ADMIN
            } else {
                AccessLevel.fromWireKey(levelRaw)
            },
            verificationStatus = if (RbacPolicy.isSuperAdminEmail(email)) {
                UserAccessRecord.STATUS_APPROVED
            } else {
                statusRaw
            },
            mobileNumber = (map["mobileNumber"] as? String).orEmpty(),
            assignedBeat = (map["assignedBeat"] as? String).orEmpty(),
            designation = (map["designation"] as? String).orEmpty(),
            remarks = (map["remarks"] as? String).orEmpty(),
            lastLoginAtMillis = (map["lastLoginAtMillis"] as? Number)?.toLong() ?: 0L,
            updatedAtMillis = (map["updatedAtMillis"] as? Number)?.toLong() ?: 0L
        )
    }

    private suspend fun upsertLocalCache(record: UserAccessRecord) {
        val list = loadLocalCache().toMutableList()
        list.removeAll { it.uid == record.uid }
        list.add(0, record)
        saveLocalCache(list.take(100))
    }

    private suspend fun loadLocalCache(): List<UserAccessRecord> {
        val raw = runCatching { prefs.getCachedAccessUsersJson() }.getOrDefault("")
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val uid = o.optString("uid")
                    if (uid.isBlank()) continue
                    add(
                        UserAccessRecord(
                            uid = uid,
                            email = o.optString("email"),
                            displayName = o.optString("displayName"),
                            requestedRole = AccessLevel.fromWireKey(o.optString("requestedRole")),
                            accessLevel = AccessLevel.fromWireKey(o.optString("accessLevel")),
                            verificationStatus = o.optString("verificationStatus", UserAccessRecord.STATUS_PENDING),
                            mobileNumber = o.optString("mobileNumber"),
                            assignedBeat = o.optString("assignedBeat"),
                            designation = o.optString("designation"),
                            remarks = o.optString("remarks"),
                            lastLoginAtMillis = o.optLong("lastLoginAtMillis", 0L),
                            updatedAtMillis = o.optLong("updatedAtMillis", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun saveLocalCache(items: List<UserAccessRecord>) {
        val arr = JSONArray()
        items.forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("uid", rec.uid)
                    put("email", rec.email)
                    put("displayName", rec.displayName)
                    put("requestedRole", rec.requestedRole.wireKey)
                    put("accessLevel", rec.accessLevel.wireKey)
                    put("verificationStatus", rec.verificationStatus)
                    put("mobileNumber", rec.mobileNumber)
                    put("assignedBeat", rec.assignedBeat)
                    put("designation", rec.designation)
                    put("remarks", rec.remarks)
                    put("lastLoginAtMillis", rec.lastLoginAtMillis)
                    put("updatedAtMillis", rec.updatedAtMillis)
                }
            )
        }
        prefs.saveCachedAccessUsersJson(arr.toString())
    }
}
