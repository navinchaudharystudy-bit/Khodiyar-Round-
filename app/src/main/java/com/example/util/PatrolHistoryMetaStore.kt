package com.example.util

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight local metadata store for patrol history management (custom title/note, bin/soft-delete)
 * so existing Room schema and /patrols records remain untouched while supporting full drawer actions.
 */
data class PatrolHistoryMeta(
    val customTitle: String = "",
    val customNote: String = "",
    val isBinned: Boolean = false,
    val binnedAtMillis: Long = 0L,
    val visitedMarkerIndices: Set<Int> = emptySet()
)

object PatrolHistoryMetaStore {
    private const val PREFS_NAME = "patrol_history_meta_prefs"
    private const val KEY_MAP = "meta_map_json"

    fun loadAll(context: Context): Map<String, PatrolHistoryMeta> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_MAP, "{}") ?: "{}"
        return runCatching {
            val root = JSONObject(raw)
            val result = mutableMapOf<String, PatrolHistoryMeta>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val obj = root.optJSONObject(id) ?: continue
                val visitedArr = obj.optJSONArray("visited")
                val visited = buildSet {
                    if (visitedArr != null) {
                        for (i in 0 until visitedArr.length()) {
                            add(visitedArr.optInt(i))
                        }
                    }
                }
                result[id] = PatrolHistoryMeta(
                    customTitle = obj.optString("customTitle", ""),
                    customNote = obj.optString("customNote", ""),
                    isBinned = obj.optBoolean("isBinned", false),
                    binnedAtMillis = obj.optLong("binnedAtMillis", 0L),
                    visitedMarkerIndices = visited
                )
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun saveAll(context: Context, map: Map<String, PatrolHistoryMeta>) {
        val root = JSONObject()
        map.forEach { (id, meta) ->
            root.put(id, JSONObject().apply {
                put("customTitle", meta.customTitle)
                put("customNote", meta.customNote)
                put("isBinned", meta.isBinned)
                put("binnedAtMillis", meta.binnedAtMillis)
                put("visited", JSONArray(meta.visitedMarkerIndices.toList()))
            })
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MAP, root.toString())
            .apply()
    }

    fun updateTitleAndNote(
        context: Context,
        patrolId: String,
        title: String,
        note: String
    ): Map<String, PatrolHistoryMeta> {
        val map = loadAll(context).toMutableMap()
        val existing = map[patrolId] ?: PatrolHistoryMeta()
        map[patrolId] = existing.copy(customTitle = title.trim(), customNote = note.trim())
        saveAll(context, map)
        return map
    }

    fun setBinned(
        context: Context,
        patrolIds: Collection<String>,
        binned: Boolean
    ): Map<String, PatrolHistoryMeta> {
        val map = loadAll(context).toMutableMap()
        val now = if (binned) System.currentTimeMillis() else 0L
        patrolIds.forEach { id ->
            val existing = map[id] ?: PatrolHistoryMeta()
            map[id] = existing.copy(isBinned = binned, binnedAtMillis = now)
        }
        saveAll(context, map)
        return map
    }

    fun removePermanently(
        context: Context,
        patrolIds: Collection<String>
    ): Map<String, PatrolHistoryMeta> {
        val map = loadAll(context).toMutableMap()
        patrolIds.forEach { map.remove(it) }
        saveAll(context, map)
        return map
    }
}
