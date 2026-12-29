package com.example.data.remote

import android.content.Context
import com.example.data.model.ForestCatalogs
import com.example.data.repository.ForestSharedCollections
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class VaultCategoryItem(
    val id: String,
    val name: String,
    val isDefault: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Offline-first + Cloud-synced dynamic Document Vault category manager.
 * Local persistence: SharedPreferences JSON (instant offline access).
 * Cloud persistence: Firestore `khodiyarroundfieldapp` -> `/vault_categories`.
 */
object VaultCategoryManager {
    const val ADD_NEW_SENTINEL = "+ અન્ય (નવી શ્રેણી ઉમેરો)"

    private const val PREFS_NAME = "vault_categories_prefs"
    private const val KEY_LIST = "categories_json"
    private const val KEY_SEEDED = "categories_seeded_v1"

    private fun defaultSeedItems(): List<VaultCategoryItem> {
        return ForestCatalogs.documentCategories
            .filter { !it.startsWith("અન્ય") }
            .mapIndexed { idx, label ->
                VaultCategoryItem(
                    id = "def_cat_${idx + 1}",
                    name = label.trim(),
                    isDefault = true,
                    updatedAtMillis = 0L
                )
            }
    }

    fun loadCategories(context: Context): List<VaultCategoryItem> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_LIST, null)
        if (raw.isNullOrBlank()) {
            val seeds = defaultSeedItems()
            if (!prefs.getBoolean(KEY_SEEDED, false)) {
                saveLocal(context, seeds)
                prefs.edit().putBoolean(KEY_SEEDED, true).apply()
            }
            return seeds
        }
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("name").trim()
                    if (id.isNotBlank() && name.isNotBlank()) {
                        add(
                            VaultCategoryItem(
                                id = id,
                                name = name,
                                isDefault = obj.optBoolean("isDefault", false),
                                updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
                            )
                        )
                    }
                }
            }.ifEmpty { defaultSeedItems() }
        }.getOrElse { defaultSeedItems() }
    }

    private fun saveLocal(context: Context, list: List<VaultCategoryItem>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("isDefault", item.isDefault)
                    put("updatedAtMillis", item.updatedAtMillis)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, arr.toString())
            .putBoolean(KEY_SEEDED, true)
            .apply()
    }

    fun dropdownOptions(items: List<VaultCategoryItem>): List<String> =
        items.map { it.name }.distinct() + ADD_NEW_SENTINEL

    suspend fun syncFromCloud(context: Context): List<VaultCategoryItem> = withContext(Dispatchers.IO) {
        val local = loadCategories(context)
        val authUid = FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid
            ?: return@withContext local
        if (authUid.isBlank()) return@withContext local
        val firestore = FirebaseSafeAccess.firestoreOrNull(context) ?: return@withContext local

        return@withContext runCatching {
            val snap = firestore
                .collection(ForestSharedCollections.VAULT_CATEGORIES)
                .get()
                .await()
            if (snap.isEmpty) {
                local
            } else {
                val remoteItems = snap.documents.mapNotNull { doc ->
                    val name = doc.getString("name")?.trim().orEmpty()
                    if (name.isBlank()) null
                    else VaultCategoryItem(
                        id = doc.id,
                        name = name,
                        isDefault = doc.getBoolean("isDefault") ?: false,
                        updatedAtMillis = doc.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis()
                    )
                }
                val mergedMap = LinkedHashMap<String, VaultCategoryItem>()
                local.forEach { mergedMap[it.id] = it }
                remoteItems.forEach { mergedMap[it.id] = it }
                val merged = mergedMap.values.toList()
                saveLocal(context, merged)
                merged
            }
        }.getOrDefault(local)
    }

    suspend fun addCategory(context: Context, rawName: String): Pair<List<VaultCategoryItem>, VaultCategoryItem?> {
        val clean = rawName.trim().take(140)
        if (clean.isBlank()) return loadCategories(context) to null

        val current = loadCategories(context)
        val duplicate = current.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        if (duplicate != null) return current to duplicate

        val id = "cat_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val item = VaultCategoryItem(
            id = id,
            name = clean,
            isDefault = false,
            updatedAtMillis = System.currentTimeMillis()
        )
        val updated = current + item
        saveLocal(context, updated)

        withContext(Dispatchers.IO) {
            SafeFirestoreWrite.safeFirestoreWrite(
                context = context,
                db = FirebaseSafeAccess.firestoreOrNull(context),
                collection = ForestSharedCollections.VAULT_CATEGORIES,
                docId = id,
                rawData = mapOf(
                    "name" to clean,
                    "isDefault" to false
                ),
                isCreate = true,
                moduleLabel = "દસ્તાવેજ શ્રેણી",
                useMerge = true
            )
        }
        return updated to item
    }

    suspend fun renameCategory(context: Context, id: String, rawNewName: String): List<VaultCategoryItem> {
        val clean = rawNewName.trim().take(140)
        val current = loadCategories(context)
        if (clean.isBlank()) return current

        val target = current.firstOrNull { it.id == id } ?: return current
        val updatedItem = target.copy(name = clean, updatedAtMillis = System.currentTimeMillis())
        val updated = current.map { if (it.id == id) updatedItem else it }
        saveLocal(context, updated)

        withContext(Dispatchers.IO) {
            SafeFirestoreWrite.safeFirestoreWrite(
                context = context,
                db = FirebaseSafeAccess.firestoreOrNull(context),
                collection = ForestSharedCollections.VAULT_CATEGORIES,
                docId = id,
                rawData = mapOf(
                    "name" to clean,
                    "isDefault" to target.isDefault
                ),
                isCreate = false,
                moduleLabel = "દસ્તાવેજ શ્રેણી",
                useMerge = true,
                includeOwnerUidOnMerge = false
            )
        }
        return updated
    }

    suspend fun deleteCategory(context: Context, id: String): List<VaultCategoryItem> {
        val current = loadCategories(context)
        val updated = current.filterNot { it.id == id }
        saveLocal(context, updated)

        withContext(Dispatchers.IO) {
            val auth = FirebaseSafeAccess.authOrNull(context)
            val firestore = FirebaseSafeAccess.firestoreOrNull(context)
            if (auth?.currentUser != null && firestore != null) {
                runCatching {
                    firestore.collection(ForestSharedCollections.VAULT_CATEGORIES)
                        .document(id)
                        .delete()
                        .await()
                }
            }
        }
        return updated
    }
}
