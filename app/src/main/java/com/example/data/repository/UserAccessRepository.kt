package com.example.data.repository

import android.content.Context
import com.example.data.model.AccessLevel
import com.example.data.model.RbacPolicy
import com.example.data.model.UserAccessRecord
import com.example.data.preferences.UserSessionPreferences
import com.example.data.remote.FirebaseSafeAccess
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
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
        // Save locally in cache first for offline resilience
        runCatching { upsertLocalCache(record) }
        val db = firestoreOrNull() ?: return Result.success(Unit)
        val isSuperAdmin = RbacPolicy.isSuperAdminEmail(record.email)
        val data = hashMapOf<String, Any?>(
            "uid" to record.uid,
            "email" to record.email.trim(),
            "displayName" to record.displayName.trim().take(120),
            "requestedRole" to record.requestedRole.wireKey,
            "accessLevel" to if (isSuperAdmin) AccessLevel.SUPER_ADMIN.wireKey else AccessLevel.PENDING.wireKey,
            "verificationStatus" to if (isSuperAdmin) UserAccessRecord.STATUS_APPROVED else UserAccessRecord.STATUS_PENDING,
            "mobileNumber" to record.mobileNumber.trim().take(25),
            "assignedBeat" to record.assignedBeat.trim().take(100),
            "remarks" to record.remarks.trim().take(500),
            "updatedAtMillis" to System.currentTimeMillis()
        )
        return com.example.data.remote.SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = firestoreOrNull(),
            collection = COLLECTION_USER_ACCESS,
            docId = record.uid,
            rawData = data,
            isCreate = false,
            defaultBeat = record.assignedBeat.ifBlank { com.example.data.remote.SafeFirestoreWrite.DEFAULT_BEAT_NAME_GU },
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
                            UserAccessRecord.STATUS_PENDING -> 0
                            UserAccessRecord.STATUS_APPROVED -> 1
                            else -> 2
                        }
                    }.thenByDescending { it.updatedAtMillis }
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
        remarks: String
    ): Result<Unit> {
        val existingList = loadLocalCache().toMutableList()
        val idx = existingList.indexOfFirst { it.uid == targetUid }
        if (idx >= 0) {
            existingList[idx] = existingList[idx].copy(
                accessLevel = newLevel,
                verificationStatus = newStatus,
                remarks = remarks.trim(),
                updatedAtMillis = System.currentTimeMillis()
            )
            runCatching { saveLocalCache(existingList) }
        }
        val db = firestoreOrNull() ?: return Result.success(Unit)
        val updates = hashMapOf<String, Any?>(
            "accessLevel" to newLevel.wireKey,
            "verificationStatus" to newStatus,
            "remarks" to remarks.trim().take(500),
            "updatedAtMillis" to System.currentTimeMillis()
        )
        return com.example.data.remote.SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = firestoreOrNull(),
            collection = COLLECTION_USER_ACCESS,
            docId = targetUid,
            rawData = updates,
            isCreate = false,
            moduleLabel = "યુઝર એક્સેસ",
            useMerge = true,
            includeOwnerUidOnMerge = false
        )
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
            remarks = (map["remarks"] as? String).orEmpty(),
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
                            remarks = o.optString("remarks"),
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
                    put("remarks", rec.remarks)
                    put("updatedAtMillis", rec.updatedAtMillis)
                }
            )
        }
        prefs.saveCachedAccessUsersJson(arr.toString())
    }
}
