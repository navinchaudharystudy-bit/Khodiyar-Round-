package com.example.util

import android.content.Context
import com.example.data.remote.FirebaseSafeAccess
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Editable Naka / Home checkpoint configuration.
 * Persisted offline in SharedPreferences and synced to Firestore settings/nakaConfig.
 */
data class NakaConfig(
    val name: String = DEFAULT_NAME,
    val lat: Double = DEFAULT_LAT,
    val lng: Double = DEFAULT_LNG,
    val description: String = "",
    val updatedAtMillis: Long = 0L
) {
    companion object {
        const val DEFAULT_NAME = "ખોડિયાર નાકા ચેકપોસ્ટ"
        const val DEFAULT_LAT = 21.5290
        const val DEFAULT_LNG = 70.5190
    }
}

object EditableNakaStore {
    private const val PREFS_NAME = "khodiyar_naka_config"
    private const val KEY_NAME = "naka_name"
    private const val KEY_LAT = "naka_lat"
    private const val KEY_LNG = "naka_lng"
    private const val KEY_DESC = "naka_description"
    private const val KEY_UPDATED_AT = "naka_updated_at"
    private const val KEY_PENDING_SYNC = "naka_pending_sync"

    private const val SETTINGS_COLLECTION = "settings"
    private const val DOC_ID = "nakaConfig"

    fun loadLocal(context: Context): NakaConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val name = prefs.getString(KEY_NAME, NakaConfig.DEFAULT_NAME)?.takeIf { it.isNotBlank() }
            ?: NakaConfig.DEFAULT_NAME
        val lat = prefs.getString(KEY_LAT, null)?.toDoubleOrNull()
            ?.takeIf { it.isFinite() && it in -90.0..90.0 }
            ?: NakaConfig.DEFAULT_LAT
        val lng = prefs.getString(KEY_LNG, null)?.toDoubleOrNull()
            ?.takeIf { it.isFinite() && it in -180.0..180.0 }
            ?: NakaConfig.DEFAULT_LNG
        val desc = prefs.getString(KEY_DESC, "").orEmpty()
        val updated = prefs.getLong(KEY_UPDATED_AT, 0L)
        return NakaConfig(
            name = name,
            lat = lat,
            lng = lng,
            description = desc,
            updatedAtMillis = updated
        )
    }

    fun saveLocal(context: Context, config: NakaConfig, markPendingSync: Boolean = true) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_NAME, config.name.trim().ifBlank { NakaConfig.DEFAULT_NAME })
            .putString(KEY_LAT, config.lat.toString())
            .putString(KEY_LNG, config.lng.toString())
            .putString(KEY_DESC, config.description.trim())
            .putLong(KEY_UPDATED_AT, config.updatedAtMillis)
            .putBoolean(KEY_PENDING_SYNC, markPendingSync)
            .apply()
    }

    fun hasPendingSync(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PENDING_SYNC, false)
    }

    suspend fun saveAndSync(context: Context, config: NakaConfig, updatedBy: String): Boolean {
        val clean = config.copy(
            name = config.name.trim().ifBlank { NakaConfig.DEFAULT_NAME }.take(160),
            description = config.description.trim().take(600),
            updatedAtMillis = System.currentTimeMillis()
        )
        saveLocal(context, clean, markPendingSync = true)
        return syncToCloud(context, clean, updatedBy)
    }

    suspend fun syncPendingIfNeeded(context: Context, updatedBy: String): Boolean {
        if (!hasPendingSync(context)) return false
        return syncToCloud(context, loadLocal(context), updatedBy)
    }

    private suspend fun syncToCloud(context: Context, config: NakaConfig, updatedBy: String): Boolean {
        val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return false
        val user = FirebaseSafeAccess.authOrNull(context)?.currentUser ?: return false
        return runCatching {
            val payload = hashMapOf<String, Any>(
                "name" to config.name,
                "lat" to config.lat,
                "lng" to config.lng,
                "description" to config.description,
                "updatedAtMillis" to config.updatedAtMillis,
                "updatedBy" to updatedBy.take(120),
                "ownerUid" to user.uid
            )
            db.collection(SETTINGS_COLLECTION)
                .document(DOC_ID)
                .set(payload, SetOptions.merge())
                .await()
            saveLocal(context, config, markPendingSync = false)
            true
        }.getOrDefault(false)
    }

    fun observe(context: Context): Flow<NakaConfig> = callbackFlow {
        val appCtx = context.applicationContext
        trySend(loadLocal(appCtx))
        val db = FirebaseSafeAccess.firestoreOrNull(appCtx)
        if (db == null) {
            awaitClose { }
            return@callbackFlow
        }
        val listener = db.collection(SETTINGS_COLLECTION)
            .document(DOC_ID)
            .addSnapshotListener { snapshot, _ ->
                if (snapshot == null || !snapshot.exists()) return@addSnapshotListener
                val name = snapshot.getString("name")?.takeIf { it.isNotBlank() } ?: NakaConfig.DEFAULT_NAME
                val lat = snapshot.getDouble("lat")?.takeIf { it.isFinite() && it in -90.0..90.0 }
                    ?: NakaConfig.DEFAULT_LAT
                val lng = snapshot.getDouble("lng")?.takeIf { it.isFinite() && it in -180.0..180.0 }
                    ?: NakaConfig.DEFAULT_LNG
                val desc = snapshot.getString("description").orEmpty()
                val remoteUpdated = snapshot.getLong("updatedAtMillis") ?: 0L
                val local = loadLocal(appCtx)
                if (!hasPendingSync(appCtx) && remoteUpdated >= local.updatedAtMillis) {
                    val synced = NakaConfig(name, lat, lng, desc, remoteUpdated)
                    saveLocal(appCtx, synced, markPendingSync = false)
                    trySend(synced)
                }
            }
        awaitClose { listener.remove() }
    }
}
