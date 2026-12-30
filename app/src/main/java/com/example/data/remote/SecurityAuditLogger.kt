package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.data.model.AccessLevel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Append-only security audit logger for RBAC password changes, sub-option/હોદો edits,
 * account approvals, rejections, and account removals.
 * Writes directly to Firestore `audit_logs` collection with date, time, and changedBy.
 * NEVER logs plaintext PINs or passwords.
 */
object SecurityAuditLogger {
    private const val TAG = "SecurityAuditLogger"
    private const val COLLECTION_AUDIT_LOGS = "audit_logs"

    suspend fun logEvent(
        context: Context,
        action: String,
        actorLevel: AccessLevel,
        changedBy: String,
        summary: String,
        targetRole: String = "",
        targetUid: String = ""
    ) {
        val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return
        val nowMillis = System.currentTimeMillis()
        val dateTimeStr = runCatching {
            SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(Date(nowMillis))
        }.getOrDefault("")
        val safeChangedBy = changedBy.trim().ifBlank { actorLevel.gujaratiTitle }.take(160)
        val docId = "sec_log_${nowMillis}_${UUID.randomUUID().toString().take(6)}"

        val payload = hashMapOf<String, Any?>(
            "action" to action.take(120),
            "module" to "RBAC_SECURITY",
            "actorName" to safeChangedBy,
            "actorRole" to actorLevel.wireKey,
            "changedBy" to safeChangedBy,
            "targetRole" to targetRole.take(80),
            "targetUid" to targetUid.take(160),
            "summary" to summary.take(1900),
            "dateTime" to dateTimeStr,
            "createdAtMillis" to nowMillis
        )
        runCatching {
            SafeFirestoreWrite.safeFirestoreWrite(
                context = context,
                db = db,
                collection = COLLECTION_AUDIT_LOGS,
                docId = docId,
                rawData = payload,
                isCreate = true,
                moduleLabel = "સુરક્ષા ઓડિટ લોગ",
                useMerge = false,
                includeOwnerUidOnMerge = false
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to write security audit log: ${err.message}")
        }
    }
}
