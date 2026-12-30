package com.example.util

import android.content.Context
import com.example.data.local.ForestDocumentEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

enum class PillarConditionStatus(val code: String, val labelGu: String, val colorHex: String) {
    GOOD("GOOD", "સારો", "#16A34A"),
    DAMAGED("DAMAGED", "ક્ષતિગ્રસ્ત", "#DC2626"),
    PAINT_PENDING("PAINT_PENDING", "રંગકામ બાકી", "#F59E0B");

    companion object {
        fun fromCode(code: String?): PillarConditionStatus {
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: GOOD
        }
    }
}

data class StoredKmlPillar(
    val id: String,
    val beatName: String,
    val name: String,
    val description: String = "",
    val lat: Double,
    val lng: Double
)

data class PillarStatusRecord(
    val docId: String,
    val beatName: String,
    val pillarName: String,
    val status: PillarConditionStatus,
    val note: String = "",
    val photoPath: String = "",
    val updatedDate: String = "",
    val updatedBy: String = ""
)

object KmlPillarStore {

    const val PILLAR_DOC_CATEGORY = "PILLAR_STATUS"
    private const val STORE_FILE_NAME = "kml_pillars.json"

    private fun storeFile(context: Context): File = File(context.filesDir, STORE_FILE_NAME)

    fun savePillarsForBeat(
        context: Context,
        beatName: String,
        placemarks: List<KmlPillarPlacemark>
    ): List<StoredKmlPillar> {
        val current = loadAllPillars(context).filterNot { it.beatName == beatName }
        val safeBeat = beatName.replace(Regex("[^a-zA-Z0-9_]"), "_").ifBlank { "beat" }
        val added = placemarks.mapIndexed { idx, pm ->
            val safeName = pm.name.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "${idx + 1}" }
            StoredKmlPillar(
                id = "pillar_${safeBeat}_${safeName}_${idx}",
                beatName = beatName,
                name = pm.name.trim().ifBlank { "${idx + 1}" },
                description = pm.description,
                lat = pm.lat,
                lng = pm.lng
            )
        }
        val merged = current + added
        persistAll(context, merged)
        return merged
    }

    fun clearPillarsForBeat(context: Context, beatName: String): List<StoredKmlPillar> {
        val remaining = loadAllPillars(context).filterNot { it.beatName == beatName }
        persistAll(context, remaining)
        return remaining
    }

    fun addSinglePillar(
        context: Context,
        beatName: String,
        name: String,
        description: String,
        lat: Double,
        lng: Double
    ): List<StoredKmlPillar> {
        val current = loadAllPillars(context)
        val safeBeat = beatName.replace(Regex("[^a-zA-Z0-9_]"), "_").ifBlank { "beat" }
        val safeName = name.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "${current.size + 1}" }
        val entry = StoredKmlPillar(
            id = "pillar_manual_${safeBeat}_${safeName}_${System.currentTimeMillis()}",
            beatName = beatName,
            name = name.trim().ifBlank { "BP-${current.size + 1}" },
            description = description.trim(),
            lat = lat,
            lng = lng
        )
        val updated = current + entry
        persistAll(context, updated)
        return updated
    }

    fun loadAllPillars(context: Context): List<StoredKmlPillar> {
        val file = storeFile(context)
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val lat = obj.optDouble("lat", Double.NaN)
                    val lng = obj.optDouble("lng", Double.NaN)
                    if (!lat.isFinite() || !lng.isFinite()) continue
                    add(
                        StoredKmlPillar(
                            id = obj.optString("id", "pillar_$i"),
                            beatName = obj.optString("beatName"),
                            name = obj.optString("name", "${i + 1}"),
                            description = obj.optString("description"),
                            lat = lat,
                            lng = lng
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistAll(context: Context, list: List<StoredKmlPillar>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { p ->
                arr.put(
                    JSONObject()
                        .put("id", p.id)
                        .put("beatName", p.beatName)
                        .put("name", p.name)
                        .put("description", p.description)
                        .put("lat", p.lat)
                        .put("lng", p.lng)
                )
            }
            storeFile(context).writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    /**
     * Builds a deterministic Firestore-synced ForestDocumentEntity for a pillar condition status.
     * Uses the global shared /documents collection so changes sync across all devices automatically.
     */
    fun buildStatusDocumentEntity(
        pillar: StoredKmlPillar,
        status: PillarConditionStatus,
        note: String,
        photoPath: String,
        dateIso: String,
        updatedBy: String
    ): ForestDocumentEntity {
        val safeBeatKey = pillar.beatName.hashCode().toUInt().toString(16)
        val safePillarKey = pillar.name.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "pin" }
        val docId = "pillar_${safeBeatKey}_$safePillarKey".take(96)
        val payload = JSONObject()
            .put("beatName", pillar.beatName)
            .put("pillarName", pillar.name)
            .put("status", status.code)
            .put("statusGu", status.labelGu)
            .put("note", note.trim().take(600))
            .put("lat", pillar.lat)
            .put("lng", pillar.lng)
            .put("updatedBy", updatedBy.take(80))
            .toString()

        return ForestDocumentEntity(
            id = docId,
            ownerUid = "",
            title = "${pillar.beatName} • થાંભલો નં. ${pillar.name}".take(180),
            category = PILLAR_DOC_CATEGORY,
            docNumber = pillar.name.take(70),
            date = dateIso,
            filePath = photoPath.take(480),
            notes = payload.take(1900)
        )
    }

    /**
     * Decodes all synced pillar condition documents into a lookup map keyed by "beatName|pillarName".
     */
    fun parsePillarStatuses(documents: List<ForestDocumentEntity>): Map<String, PillarStatusRecord> {
        val map = mutableMapOf<String, PillarStatusRecord>()
        documents.filter { it.category == PILLAR_DOC_CATEGORY }.forEach { doc ->
            runCatching {
                val obj = JSONObject(doc.notes)
                val beat = obj.optString("beatName")
                val pillarName = obj.optString("pillarName", doc.docNumber)
                val status = PillarConditionStatus.fromCode(obj.optString("status"))
                val rec = PillarStatusRecord(
                    docId = doc.id,
                    beatName = beat,
                    pillarName = pillarName,
                    status = status,
                    note = obj.optString("note"),
                    photoPath = doc.filePath,
                    updatedDate = doc.date,
                    updatedBy = obj.optString("updatedBy")
                )
                map["$beat|$pillarName"] = rec
            }
        }
        return map
    }

    /**
     * Formats Decimal Degrees to DMS string e.g. 21°30'41.60"N 70°27'10.74"E
     */
    fun formatDms(lat: Double, lng: Double): String {
        fun single(value: Double, pos: String, neg: String): String {
            val dir = if (value >= 0) pos else neg
            val absVal = abs(value)
            val deg = floor(absVal).toInt()
            val minFull = (absVal - deg) * 60.0
            val min = floor(minFull).toInt()
            val sec = (minFull - min) * 60.0
            return String.format(Locale.US, "%d°%02d'%05.2f\"%s", deg, min, sec, dir)
        }
        return "${single(lat, "N", "S")} ${single(lng, "E", "W")}"
    }
}
