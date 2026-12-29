package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.data.model.RbacPolicy
import com.example.data.model.UserRole
import com.example.data.repository.ForestSharedCollections
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Shared authentication check, token refresh, profile auto-initialization, and
 * resilient Firestore write helper used across ALL modules of khodiyarroundfieldapp.
 */
object SafeFirestoreWrite {
    private const val TAG = "SafeFirestoreWrite"
    const val MSG_LOGIN_REQUIRED_GU = "સિંક કરવા માટે કૃપા કરીને પહેલા Google થી લોગિન કરો."
    const val DEFAULT_BEAT_NAME_GU = "દુબડી બીટ"
    private const val WRITE_TIMEOUT_MS = 12_000L

    /**
     * Verifies auth.currentUser exists and refreshes the Firebase ID token.
     * Never throws raw unauthenticated errors; returns a clear Gujarati message.
     */
    suspend fun ensureAuthenticatedAndFreshToken(
        context: Context,
        forceRefresh: Boolean = true
    ): Result<Pair<FirebaseUser, String>> {
        val user = FirebaseSafeAccess.authOrNull(context)?.currentUser
            ?: return Result.failure(IllegalStateException(MSG_LOGIN_REQUIRED_GU))
        return try {
            val token = withFirestoreTimeout(10_000L) {
                user.getIdToken(forceRefresh).await()?.token
            }
            if (token.isNullOrBlank()) {
                Result.failure(IllegalStateException("Google લોગિન ટોકન મળ્યું નથી [UNAUTHENTICATED]. કૃપા કરીને ફરીથી Google લોગિન કરો."))
            } else {
                Result.success(user to token)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val code = extractFirestoreErrorCode(e)
            val fallbackCached = if (forceRefresh && code == "UNAVAILABLE") {
                runCatching {
                    withFirestoreTimeout(6_000L) {
                        user.getIdToken(false).await()?.token
                    }
                }.getOrNull()
            } else null
            if (!fallbackCached.isNullOrBlank()) {
                Result.success(user to fallbackCached)
            } else {
                Result.failure(Exception(formatFirestoreCodeGujarati(code, "ઓથેન્ટિકેશન", e.localizedMessage), e))
            }
        }
    }

    /**
     * Automatically ensures `users/{uid}` exists in Firestore right after Google Sign-In
     * (and before sync) so Firestore Security Rules never reject a user due to a missing
     * profile or empty role. Uses SetOptions.merge() and never overwrites an existing role.
     */
    suspend fun ensureUserProfileDocument(
        context: Context,
        fallbackDisplayName: String = "",
        fallbackRole: UserRole? = null,
        fallbackBeat: String = ""
    ): Result<Unit> {
        val authRes = ensureAuthenticatedAndFreshToken(context, forceRefresh = true)
        val (user, idToken) = authRes.getOrElse { return Result.failure(it) }
        val db = FirebaseSafeAccess.firestoreOrNull(context)
            ?: return Result.failure(IllegalStateException("ક્લાઉડ ડેટાબેઝ ઉપલબ્ધ નથી."))

        val isSuperAdmin = RbacPolicy.isSuperAdminEmail(user.email)
        val safeRole = when {
            isSuperAdmin -> UserRole.FORESTER.name
            fallbackRole != null -> fallbackRole.name
            else -> UserRole.BEAT_1_GUARD.name
        }
        val safeName = fallbackDisplayName.trim()
            .ifBlank { user.displayName?.trim().orEmpty() }
            .ifBlank { user.email?.substringBefore("@").orEmpty() }
            .ifBlank { "વન કર્મચારી" }
            .take(120)
        val safeBeat = fallbackBeat.trim().ifBlank { DEFAULT_BEAT_NAME_GU }.take(80)
        val safeEmail = user.email.orEmpty().trim().take(200)
        val safeStatus = if (isSuperAdmin) "approved" else "active"

        return try {
            val docRef = db.collection(ForestSharedCollections.USERS).document(user.uid)
            val snap = runCatching {
                withFirestoreTimeout(10_000L) { docRef.get().await() }
            }.getOrNull()

            if (snap == null || !snap.exists()) {
                val createMap = sanitizeFirestorePayload(
                    mapOf(
                        "userId" to user.uid,
                        "uid" to user.uid,
                        "email" to safeEmail,
                        "userEmail" to safeEmail,
                        "displayName" to safeName,
                        "name" to safeName,
                        "role" to safeRole,
                        "status" to safeStatus,
                        "assignedBeat" to safeBeat,
                        "beatName" to safeBeat,
                        "createdBy" to user.uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                withFirestoreTimeout(WRITE_TIMEOUT_MS) {
                    docRef.set(createMap, SetOptions.merge()).await()
                }
            } else {
                val patch = LinkedHashMap<String, Any?>()
                if (snap.getString("userId").isNullOrBlank()) patch["userId"] = user.uid
                if (snap.getString("uid").isNullOrBlank()) patch["uid"] = user.uid
                if (snap.getString("email").isNullOrBlank() && safeEmail.isNotBlank()) patch["email"] = safeEmail
                if (snap.getString("userEmail").isNullOrBlank() && safeEmail.isNotBlank()) patch["userEmail"] = safeEmail
                if (snap.getString("displayName").isNullOrBlank()) patch["displayName"] = safeName
                if (snap.getString("name").isNullOrBlank()) patch["name"] = snap.getString("displayName").orEmpty().ifBlank { safeName }
                if (snap.getString("role").isNullOrBlank()) patch["role"] = safeRole
                if (snap.getString("status").isNullOrBlank()) patch["status"] = safeStatus
                if (snap.getString("assignedBeat").isNullOrBlank()) patch["assignedBeat"] = safeBeat
                if (snap.getString("beatName").isNullOrBlank()) patch["beatName"] = snap.getString("assignedBeat").orEmpty().ifBlank { safeBeat }
                if (snap.getString("createdBy").isNullOrBlank()) patch["createdBy"] = user.uid
                if (snap.get("createdAt") == null) patch["createdAt"] = FieldValue.serverTimestamp()
                if (patch.isNotEmpty()) {
                    patch["updatedAt"] = FieldValue.serverTimestamp()
                    withFirestoreTimeout(WRITE_TIMEOUT_MS) {
                        docRef.set(sanitizeFirestorePayload(patch), SetOptions.merge()).await()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val code = extractFirestoreErrorCode(e)
            // REST fallback if SDK gRPC times out or is unavailable
            if (isTimeoutError(e) || code == "UNAVAILABLE" || code == "NOT_FOUND") {
                val cfg = FirebaseSafeAccess.getConfigInfo(context)
                val fallbackFields = sanitizeFirestorePayload(
                    mapOf(
                        "userId" to user.uid,
                        "uid" to user.uid,
                        "email" to safeEmail,
                        "userEmail" to safeEmail,
                        "displayName" to safeName,
                        "name" to safeName,
                        "role" to safeRole,
                        "status" to safeStatus,
                        "assignedBeat" to safeBeat,
                        "beatName" to safeBeat,
                        "createdBy" to user.uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val rest = FirestoreRestFallback.upsertDocument(
                    projectId = cfg.projectId,
                    databaseId = cfg.databaseId,
                    idToken = idToken,
                    docPath = ForestSharedCollections.docPath(ForestSharedCollections.USERS, user.uid),
                    fields = fallbackFields,
                    moduleLabel = "પ્રોફાઇલ",
                    useUpdateMask = true
                )
                return when (rest) {
                    is RestCallResult.Success -> Result.success(Unit)
                    is RestCallResult.Failure -> Result.failure(Exception(rest.message))
                }
            }
            Log.w(TAG, "ensureUserProfileDocument failed [$code]: ${e.message}")
            Result.failure(Exception(formatFirestoreErrorGujarati(e, "પ્રોફાઇલ"), e))
        }
    }

    /**
     * Attaches standard audit/ownership metadata and sanitizes null / "undefined" values
     * before writing any document to Firestore.
     */
    fun attachSafeMetadata(
        rawData: Map<String, Any?>,
        user: FirebaseUser,
        defaultBeat: String = DEFAULT_BEAT_NAME_GU,
        isCreate: Boolean,
        includeOwnerUid: Boolean = isCreate
    ): Map<String, Any> {
        val merged = LinkedHashMap<String, Any?>()
        merged.putAll(rawData)

        // Strip null or literal "undefined" values early (strings become "")
        for ((k, v) in rawData) {
            when {
                v == null -> merged.remove(k)
                v is String && v.trim().equals("undefined", ignoreCase = true) -> merged[k] = ""
            }
        }

        val existingBeat = listOf("beatName", "beat", "beatId", "assignedBeat", "post", "beatOrLocation")
            .firstNotNullOfOrNull { key ->
                (merged[key] as? String)?.trim()?.takeIf { it.isNotBlank() && !it.equals("undefined", true) }
            }
        val safeBeat = (existingBeat ?: defaultBeat).ifBlank { DEFAULT_BEAT_NAME_GU }.take(120)

        if ((merged["createdBy"] as? String).isNullOrBlank()) {
            merged["createdBy"] = user.uid
        }
        val email = user.email.orEmpty().trim().take(200)
        if ((merged["userEmail"] as? String).isNullOrBlank() && email.isNotBlank()) {
            merged["userEmail"] = email
        }
        if ((merged["beatName"] as? String).isNullOrBlank()) {
            merged["beatName"] = safeBeat
        }
        if (includeOwnerUid && (merged["ownerUid"] as? String).isNullOrBlank()) {
            merged["ownerUid"] = user.uid
        }
        if (isCreate && merged["createdAt"] == null) {
            merged["createdAt"] = FieldValue.serverTimestamp()
        }
        merged["updatedAt"] = FieldValue.serverTimestamp()

        return sanitizeFirestorePayload(merged)
    }

    /**
     * Unified safe Firestore write/merge helper:
     * 1. Verifies auth.currentUser (returns clear Gujarati login message if missing)
     * 2. Refreshes ID token via getIdToken(true)
     * 3. Strips nulls/"undefined" and attaches createdBy, userEmail, beatName, updatedAt
     * 4. Uses SetOptions.merge() (or update) with timeout safety
     * 5. Retries once with a freshly forced token on PERMISSION_DENIED/UNAUTHENTICATED
     * 6. Falls back to Firestore REST v1 HTTPS on gRPC timeout/UNAVAILABLE/NOT_FOUND
     */
    suspend fun safeFirestoreWrite(
        context: Context,
        db: FirebaseFirestore?,
        collection: String,
        docId: String,
        rawData: Map<String, Any?>,
        isCreate: Boolean = false,
        defaultBeat: String = DEFAULT_BEAT_NAME_GU,
        moduleLabel: String = collection,
        useMerge: Boolean = true,
        includeOwnerUidOnMerge: Boolean = false,
        forceRefreshToken: Boolean = true,
        allowRetry: Boolean = true
    ): Result<Unit> {
        val safeDocId = docId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        if (safeDocId.isBlank()) {
            return Result.failure(IllegalArgumentException("$moduleLabel: અમાન્ય દસ્તાવેજ ID."))
        }

        val authRes = ensureAuthenticatedAndFreshToken(context, forceRefresh = forceRefreshToken)
        val (user, idToken) = authRes.getOrElse { return Result.failure(it) }

        val firestore = db ?: FirebaseSafeAccess.firestoreOrNull(context)
        val payload = attachSafeMetadata(
            rawData = rawData,
            user = user,
            defaultBeat = defaultBeat,
            isCreate = isCreate,
            includeOwnerUid = isCreate || includeOwnerUidOnMerge
        )

        if (firestore == null) {
            return writeViaRest(context, idToken, collection, safeDocId, payload, moduleLabel, useUpdateMask = !isCreate && useMerge)
        }

        val path = ForestSharedCollections.docPath(collection, safeDocId)
        return try {
            val docRef = firestore.collection(collection).document(safeDocId)
            withFirestoreTimeout(WRITE_TIMEOUT_MS) {
                if (useMerge) {
                    docRef.set(payload, SetOptions.merge()).await()
                } else {
                    docRef.set(payload).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val code = extractFirestoreErrorCode(e)
            if (isTimeoutError(e) || code == "UNAVAILABLE" || code == "NOT_FOUND") {
                return writeViaRest(context, idToken, collection, safeDocId, payload, moduleLabel, useUpdateMask = !isCreate && useMerge)
            }
            if (allowRetry && isAuthOrPermissionError(code)) {
                Log.w(TAG, "Retrying $path after $code with forced token refresh")
                // Ensure user profile doc exists in case rules depend on users/{uid}
                runCatching { ensureUserProfileDocument(context) }
                return safeFirestoreWrite(
                    context = context,
                    db = firestore,
                    collection = collection,
                    docId = safeDocId,
                    rawData = rawData,
                    isCreate = isCreate,
                    defaultBeat = defaultBeat,
                    moduleLabel = moduleLabel,
                    useMerge = useMerge,
                    includeOwnerUidOnMerge = includeOwnerUidOnMerge,
                    forceRefreshToken = true,
                    allowRetry = false
                )
            }
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(Exception(formatFirestoreErrorGujarati(e, moduleLabel), e))
        }
    }

    private suspend fun writeViaRest(
        context: Context,
        idToken: String,
        collection: String,
        safeDocId: String,
        payload: Map<String, Any>,
        moduleLabel: String,
        useUpdateMask: Boolean
    ): Result<Unit> {
        val cfg = FirebaseSafeAccess.getConfigInfo(context)
        val path = ForestSharedCollections.docPath(collection, safeDocId)
        val res = FirestoreRestFallback.upsertDocument(
            projectId = cfg.projectId,
            databaseId = cfg.databaseId,
            idToken = idToken,
            docPath = path,
            fields = payload,
            moduleLabel = moduleLabel,
            useUpdateMask = useUpdateMask
        )
        return when (res) {
            is RestCallResult.Success -> Result.success(Unit)
            is RestCallResult.Failure -> Result.failure(Exception(res.message))
        }
    }
}
