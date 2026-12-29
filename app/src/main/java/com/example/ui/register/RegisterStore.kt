package com.example.ui.register

import android.content.Context
import com.example.data.remote.FirebaseSafeAccess
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Offline-first local JSON store with non-blocking Firestore sync (`field_registers` inside `khodiyarroundfieldapp`).
 * Zero changes to any existing Room table or existing Firestore collection.
 */
object RegisterStore {

    private const val DIR_NAME = "field_registers_store"
    private const val FILE_HADBAN = "hadban.json"
    private const val FILE_RESCUE = "rescue.json"
    private const val FILE_MARAAN = "maraan.json"
    private const val FILE_OBS = "wildlife_obs.json"
    private const val FILE_PROFILES = "wildlife_profiles.json"
    private const val FILE_CUSTOM_DEFS = "custom_defs.json"
    private const val FILE_CUSTOM_ENTRIES = "custom_entries.json"
    private const val FILE_OPTIONS = "custom_dropdown_options.json"
    const val CLOUD_COLLECTION = "field_registers"

    private fun dir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    private fun readArray(context: Context, name: String): JSONArray {
        val f = File(dir(context), name)
        if (!f.exists()) return JSONArray()
        return runCatching { JSONArray(f.readText(Charsets.UTF_8)) }.getOrDefault(JSONArray())
    }

    private fun writeArray(context: Context, name: String, arr: JSONArray) {
        val tmp = File(dir(context), "$name.tmp")
        val target = File(dir(context), name)
        tmp.writeText(arr.toString(), Charsets.UTF_8)
        tmp.renameTo(target)
    }

    @Synchronized
    fun loadSnapshot(context: Context): RegistersSnapshot {
        val hadban = buildList {
            val a = readArray(context, FILE_HADBAN)
            for (i in 0 until a.length()) a.optJSONObject(i)?.let { add(BoundaryPillarEntry.fromJson(it)) }
        }.sortedByDescending { it.updatedAtMillis }

        val rescue = buildList {
            val a = readArray(context, FILE_RESCUE)
            for (i in 0 until a.length()) a.optJSONObject(i)?.let { add(RescueEntry.fromJson(it)) }
        }.sortedByDescending { it.updatedAtMillis }

        val maraan = buildList {
            val a = readArray(context, FILE_MARAAN)
            for (i in 0 until a.length()) a.optJSONObject(i)?.let { add(MaraanEntry.fromJson(it)) }
        }.sortedByDescending { it.updatedAtMillis }

        val obs = buildList {
            val a = readArray(context, FILE_OBS)
            for (i in 0 until a.length()) a.optJSONObject(i)?.let { add(WildlifeObservationEntry.fromJson(it)) }
        }.sortedByDescending { it.updatedAtMillis }

        val profiles = buildList {
            val a = readArray(context, FILE_PROFILES)
            for (i in 0 until a.length()) a.optJSONObject(i)?.let { add(WildlifeProfileEntry.fromJson(it)) }
        }.sortedByDescending { it.updatedAtMillis }

        val defs = buildList {
            val a = readArray(context, FILE_CUSTOM_DEFS)
            for (i in 0 until a.length()) a.optJSONObject(i)?.let { add(CustomRegisterDef.fromJson(it)) }
        }.sortedBy { it.createdAtMillis }

        val customEntries = buildList {
            val a = readArray(context, FILE_CUSTOM_ENTRIES)
            for (i in 0 until a.length()) a.optJSONObject(i)?.let { add(CustomRegisterEntry.fromJson(it)) }
        }.sortedByDescending { it.updatedAtMillis }

        val optFile = File(dir(context), FILE_OPTIONS)
        val options = if (optFile.exists()) {
            runCatching {
                val obj = JSONObject(optFile.readText(Charsets.UTF_8))
                buildMap<String, List<String>> {
                    obj.keys().forEach { key ->
                        val arr = obj.optJSONArray(key) ?: JSONArray()
                        val list = buildList {
                            for (i in 0 until arr.length()) {
                                arr.optString(i)?.takeIf { it.isNotBlank() }?.let(::add)
                            }
                        }
                        put(key, list)
                    }
                }
            }.getOrDefault(emptyMap())
        } else emptyMap()

        return RegistersSnapshot(hadban, rescue, maraan, obs, profiles, defs, customEntries, options)
    }

    @Synchronized
    fun addDropdownOption(context: Context, key: String, value: String): RegistersSnapshot {
        val clean = value.trim()
        if (clean.isBlank()) return loadSnapshot(context)
        val snap = loadSnapshot(context)
        val existing = snap.customOptions[key].orEmpty()
        if (existing.any { it.equals(clean, ignoreCase = true) }) return snap
        val updatedMap = snap.customOptions.toMutableMap().apply { put(key, existing + clean) }
        val obj = JSONObject()
        updatedMap.forEach { (k, list) ->
            obj.put(k, JSONArray().apply { list.forEach(::put) })
        }
        File(dir(context), FILE_OPTIONS).writeText(obj.toString(), Charsets.UTF_8)
        return loadSnapshot(context)
    }

    @Synchronized
    fun saveHadban(context: Context, item: BoundaryPillarEntry): RegistersSnapshot {
        val updated = loadSnapshot(context).hadban.filterNot { it.id == item.id } + item.copy(updatedAtMillis = System.currentTimeMillis())
        writeArray(context, FILE_HADBAN, JSONArray().apply { updated.forEach { put(it.toJson()) } })
        return loadSnapshot(context)
    }

    @Synchronized
    fun deleteHadban(context: Context, id: String): RegistersSnapshot {
        val updated = loadSnapshot(context).hadban.filterNot { it.id == id }
        writeArray(context, FILE_HADBAN, JSONArray().apply { updated.forEach { put(it.toJson()) } })
        return loadSnapshot(context)
    }

    @Synchronized
    fun saveRescue(context: Context, item: RescueEntry): RegistersSnapshot {
        val updated = loadSnapshot(context).rescue.filterNot { it.id == item.id } + item.copy(updatedAtMillis = System.currentTimeMillis())
        writeArray(context, FILE_RESCUE, JSONArray().apply { updated.forEach { put(it.toJson()) } })
        return loadSnapshot(context)
    }

    @Synchronized
    fun deleteRescue(context: Context, id: String): RegistersSnapshot {
        val updated = loadSnapshot(context).rescue.filterNot { it.id == id }
        writeArray(context, FILE_RESCUE, JSONArray().apply { updated.forEach { put(it.toJson()) } })
        return loadSnapshot(context)
    }

    @Synchronized
    fun saveMaraan(context: Context, item: MaraanEntry): RegistersSnapshot {
        val updated = loadSnapshot(context).maraan.filterNot { it.id == item.id } + item.copy(updatedAtMillis = System.currentTimeMillis())
        writeArray(context, FILE_MARAAN, JSONArray().apply { updated.forEach { put(it.toJson()) } })
        return loadSnapshot(context)
    }

    @Synchronized
    fun deleteMaraan(context: Context, id: String): RegistersSnapshot {
        val updated = loadSnapshot(context).maraan.filterNot { it.id == id }
        writeArray(context, FILE_MARAAN, JSONArray().apply { updated.forEach { put(it.toJson()) } })
        return loadSnapshot(context)
    }

    @Synchronized
    fun saveWildlifeObs(context: Context, item: WildlifeObservationEntry): RegistersSnapshot {
        val updated = loadSnapshot(context).wildlifeObs.filterNot { it.id == item.id } + item.copy(updatedAtMillis = System.currentTimeMillis())
        writeArray(context, FILE_OBS, JSONArray().apply { updated.forEach { put(it.toJson()) } })
        return loadSnapshot(context)
    }

    @Synchronized
    fun deleteWildlifeObs(context: Context, id: String): RegistersSnapshot {
        val updated = loadSnapshot(context).wildlifeObs.filterNot { it.id == id }
        writeArray(context, FILE_OBS, JSONArray().apply { updated.forEach { put(it.toJson()) } })
        return loadSnapshot(context)
    }

    @Synchronized
    fun saveWildlifeProfile(context: Context, item: WildlifeProfileEntry): RegistersSnapshot {
        val updated = loadSnapshot(context).wildlifeProfiles.filterNot { it.id == item.id } + item.copy(updatedAtMillis = System.currentTimeMillis())
        writeArray(context, FILE_PROFILES, JSONArray().apply { updated.forEach { put(it.toJson()) } })
        return loadSnapshot(context)
    }

    @Synchronized
    fun saveCustomDef(context: Context, def: CustomRegisterDef): RegistersSnapshot {
        val updated = loadSnapshot(context).customDefs.filterNot { it.id == def.id } + def
        writeArray(context, FILE_CUSTOM_DEFS, JSONArray().apply { updated.forEach { put(it.toJson()) } })
        return loadSnapshot(context)
    }

    @Synchronized
    fun deleteCustomDef(context: Context, defId: String): RegistersSnapshot {
        val snap = loadSnapshot(context)
        val defs = snap.customDefs.filterNot { it.id == defId }
        val entries = snap.customEntries.filterNot { it.registerId == defId }
        writeArray(context, FILE_CUSTOM_DEFS, JSONArray().apply { defs.forEach { put(it.toJson()) } })
        writeArray(context, FILE_CUSTOM_ENTRIES, JSONArray().apply { entries.forEach { put(it.toJson()) } })
        return loadSnapshot(context)
    }

    @Synchronized
    fun saveCustomEntry(context: Context, item: CustomRegisterEntry): RegistersSnapshot {
        val updated = loadSnapshot(context).customEntries.filterNot { it.id == item.id } + item.copy(updatedAtMillis = System.currentTimeMillis())
        writeArray(context, FILE_CUSTOM_ENTRIES, JSONArray().apply { updated.forEach { put(it.toJson()) } })
        return loadSnapshot(context)
    }

    @Synchronized
    fun deleteCustomEntry(context: Context, id: String): RegistersSnapshot {
        val updated = loadSnapshot(context).customEntries.filterNot { it.id == id }
        writeArray(context, FILE_CUSTOM_ENTRIES, JSONArray().apply { updated.forEach { put(it.toJson()) } })
        return loadSnapshot(context)
    }

    /**
     * Best-effort background sync to Firestore `field_registers/{docId}` without blocking offline saves.
     */
    suspend fun pushCloudRecord(
        context: Context,
        ownerUid: String,
        registerType: String,
        recordId: String,
        payloadJson: String
    ) = withContext(Dispatchers.IO) {
        val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return@withContext
        val authUid = FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid ?: return@withContext
        val safeDocId = "${registerType}_$recordId".replace(Regex("[^a-zA-Z0-9_\\-.]"), "_").take(150)
        runCatching {
            val map = mapOf(
                "registerType" to registerType,
                "recordId" to recordId,
                "payloadJson" to payloadJson.take(45_000),
                "ownerUid" to ownerUid.ifBlank { authUid },
                "createdBy" to authUid,
                "syncStatus" to "SYNCED",
                "updatedAt" to Timestamp.now()
            )
            db.collection(CLOUD_COLLECTION).document(safeDocId).set(map)
        }
    }

    suspend fun deleteCloudRecord(context: Context, registerType: String, recordId: String) = withContext(Dispatchers.IO) {
        val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return@withContext
        FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid ?: return@withContext
        val safeDocId = "${registerType}_$recordId".replace(Regex("[^a-zA-Z0-9_\\-.]"), "_").take(150)
        runCatching {
            db.collection(CLOUD_COLLECTION).document(safeDocId).delete()
        }
    }
}
