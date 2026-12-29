package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import java.util.Collections

data class FirebaseConfigInfo(
    val projectId: String,
    val databaseId: String,
    val configuredDatabaseId: String,
    val isAutoDefaultFallback: Boolean
)

object FirebaseSafeAccess {
    private const val TAG = "FirebaseSafeAccess"
    const val PRIMARY_PROJECT_ID = "khodiyarroundfieldapp"
    private val configuredInstances = Collections.synchronizedSet(mutableSetOf<String>())

    fun isInitialized(context: Context): Boolean {
        return try {
            val appContext = context.applicationContext
            if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                true
            } else {
                FirebaseApp.initializeApp(appContext) != null
            }
        } catch (e: Exception) {
            Log.w(TAG, "FirebaseApp not configured on this build: ${e.message}")
            false
        }
    }

    fun getConfigInfo(context: Context): FirebaseConfigInfo {
        val appContext = context.applicationContext
        val projectId = try {
            if (isInitialized(appContext)) {
                FirebaseApp.getInstance().options.projectId.orEmpty()
            } else ""
        } catch (_: Exception) {
            ""
        }
        val configuredDbId = try {
            appContext.getString(R.string.firestore_database_id).trim()
        } catch (_: Exception) {
            "(default)"
        }.ifBlank { "(default)" }

        // Always route khodiyarroundfieldapp (and any legacy ai-studio-* id) to the "(default)"
        // Firestore database so sync never stalls with DEADLINE_EXCEEDED on a non-existent DB.
        val useAutoDefault = configuredDbId.startsWith("ai-studio-") ||
            (projectId.equals(PRIMARY_PROJECT_ID, ignoreCase = true) && configuredDbId != "(default)")

        val effectiveDbId = if (useAutoDefault) "(default)" else configuredDbId
        return FirebaseConfigInfo(
            projectId = projectId.ifBlank { PRIMARY_PROJECT_ID },
            databaseId = effectiveDbId,
            configuredDatabaseId = configuredDbId,
            isAutoDefaultFallback = useAutoDefault
        )
    }

    fun authOrNull(context: Context): FirebaseAuth? {
        return try {
            if (!isInitialized(context)) return null
            Firebase.auth
        } catch (e: Exception) {
            Log.w(TAG, "FirebaseAuth unavailable: ${e.message}")
            null
        }
    }

    fun authOrNullNoContext(): FirebaseAuth? {
        return try {
            Firebase.auth
        } catch (_: Exception) {
            null
        }
    }

    fun firestoreOrNull(context: Context): FirebaseFirestore? {
        return try {
            if (!isInitialized(context)) return null
            val info = getConfigInfo(context)
            val instance = if (info.databaseId == "(default)") {
                FirebaseFirestore.getInstance()
            } else {
                FirebaseFirestore.getInstance(info.databaseId)
            }
            // Use in-memory cache in Firestore SDK because Room DB is already our offline-first
            // single source of truth; this prevents locked/corrupted local Firestore persistence cache.
            val key = "${info.projectId}/${info.databaseId}"
            if (configuredInstances.add(key)) {
                runCatching {
                    val settings = FirebaseFirestoreSettings.Builder()
                        .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                        .build()
                    instance.firestoreSettings = settings
                }.onFailure { err ->
                    Log.w(TAG, "Could not apply MemoryCacheSettings for $key: ${err.message}")
                }
            }
            instance
        } catch (e: Exception) {
            Log.w(TAG, "Firestore unavailable: ${e.message}")
            null
        }
    }
}
