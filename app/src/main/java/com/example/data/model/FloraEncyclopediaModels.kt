package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject

enum class FloraPhotoCategory(
    val code: String,
    val gujaratiTitle: String,
    val englishTitle: String
) {
    FULL_TREE("FULL_TREE", "આખા વૃક્ષનો ફોટો", "Full Tree"),
    LEAVES("LEAVES", "પાંદડાંનો ફોટો", "Leaves"),
    TRUNK("TRUNK", "થડનો ફોટો", "Trunk"),
    BARK("BARK", "છાલનો ફોટો", "Bark"),
    FLOWER("FLOWER", "ફૂલનો ફોટો", "Flower"),
    FRUIT("FRUIT", "ફળનો ફોટો", "Fruit"),
    SEEDS("SEEDS", "બીજનો ફોટો", "Seeds"),
    ROOTS("ROOTS", "મૂળનો ફોટો", "Roots"),
    GERMINATION("GERMINATION", "અંકુરણનો ફોટો", "Germination"),
    SEEDLING("SEEDLING", "નાનાં છોડનો ફોટો", "Seedling"),
    HABITAT("HABITAT", "કુદરતી રહેઠાણ", "Habitat"),
    DISEASE_PEST("DISEASE_PEST", "રોગ અને જીવાત", "Disease & Pest");

    companion object {
        fun safeFromCode(raw: String?): FloraPhotoCategory =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: FULL_TREE
    }
}

enum class FloraPhotoSourceType(
    val code: String,
    val gujaratiLabel: String
) {
    OFFICIAL_FIELD("OFFICIAL_FIELD", "અધિકૃત ફિલ્ડ ફોટો"),
    REFERENCE("REFERENCE", "સંદર્ભ (Reference) ફોટો");

    companion object {
        fun safeFromCode(raw: String?): FloraPhotoSourceType =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: OFFICIAL_FIELD
    }
}

enum class FloraPhenologyEvent(
    val key: String,
    val gujaratiLabel: String,
    val shortLabel: String,
    val colorHex: Long
) {
    LEAF_FALL("leafFall", "પાનખરનો સમય", "પાનખર", 0xFFD97706),
    NEW_LEAVES("newLeaves", "નવાં પાંદડાં", "નવાં પાન", 0xFF16A34A),
    FLOWERING("flowering", "ફૂલ આવવાનો સમય", "ફૂલ", 0xFFDB2777),
    FRUITING("fruiting", "ફળ આવવાનો સમય", "ફળ", 0xFFEA580C),
    SEED_RIPENING("seedRipening", "બીજ પાકવાનો સમય", "બીજ પાકવું", 0xFF7C3AED),
    GERMINATION("germination", "બીજ અંકુરણ", "અંકુરણ", 0xFF0284C7);
}

data class FloraPhenologyCalendar(
    val leafFallMonths: Set<Int> = emptySet(),
    val newLeavesMonths: Set<Int> = emptySet(),
    val floweringMonths: Set<Int> = emptySet(),
    val fruitingMonths: Set<Int> = emptySet(),
    val seedRipeningMonths: Set<Int> = emptySet(),
    val germinationMonths: Set<Int> = emptySet()
) {
    fun monthsFor(event: FloraPhenologyEvent): Set<Int> = when (event) {
        FloraPhenologyEvent.LEAF_FALL -> leafFallMonths
        FloraPhenologyEvent.NEW_LEAVES -> newLeavesMonths
        FloraPhenologyEvent.FLOWERING -> floweringMonths
        FloraPhenologyEvent.FRUITING -> fruitingMonths
        FloraPhenologyEvent.SEED_RIPENING -> seedRipeningMonths
        FloraPhenologyEvent.GERMINATION -> germinationMonths
    }

    fun hasAnyData(): Boolean =
        leafFallMonths.isNotEmpty() || newLeavesMonths.isNotEmpty() ||
            floweringMonths.isNotEmpty() || fruitingMonths.isNotEmpty() ||
            seedRipeningMonths.isNotEmpty() || germinationMonths.isNotEmpty()

    fun toJson(): String {
        val obj = JSONObject()
        fun putMonths(key: String, months: Set<Int>) {
            obj.put(key, JSONArray(months.filter { it in 1..12 }.sorted()))
        }
        putMonths("leafFall", leafFallMonths)
        putMonths("newLeaves", newLeavesMonths)
        putMonths("flowering", floweringMonths)
        putMonths("fruiting", fruitingMonths)
        putMonths("seedRipening", seedRipeningMonths)
        putMonths("germination", germinationMonths)
        return obj.toString()
    }

    companion object {
        fun fromJson(raw: String): FloraPhenologyCalendar {
            if (raw.isBlank()) return FloraPhenologyCalendar()
            return runCatching {
                val obj = JSONObject(raw)
                fun readMonths(key: String): Set<Int> {
                    val arr = obj.optJSONArray(key) ?: return emptySet()
                    val result = mutableSetOf<Int>()
                    for (i in 0 until arr.length()) {
                        val m = arr.optInt(i, -1)
                        if (m in 1..12) result.add(m)
                    }
                    return result
                }
                FloraPhenologyCalendar(
                    leafFallMonths = readMonths("leafFall"),
                    newLeavesMonths = readMonths("newLeaves"),
                    floweringMonths = readMonths("flowering"),
                    fruitingMonths = readMonths("fruiting"),
                    seedRipeningMonths = readMonths("seedRipening"),
                    germinationMonths = readMonths("germination")
                )
            }.getOrDefault(FloraPhenologyCalendar())
        }

        fun parseGujaratiMonthNames(raw: String): Set<Int> {
            if (raw.isBlank()) return emptySet()
            val result = mutableSetOf<Int>()
            BiodiversityCatalogs.gujaratiMonths.forEachIndexed { idx, name ->
                if (raw.contains(name, ignoreCase = true)) {
                    result.add(idx + 1)
                }
            }
            return result
        }
    }
}

data class FloraResearchReference(
    val sourceName: String,
    val referenceUrl: String = "",
    val publicationYear: String = "",
    val verifiedStatus: String = "UNVERIFIED", // VERIFIED, UNVERIFIED, AI_ESTIMATED
    val note: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("sourceName", sourceName)
        .put("referenceUrl", referenceUrl)
        .put("publicationYear", publicationYear)
        .put("verifiedStatus", verifiedStatus)
        .put("note", note)

    companion object {
        fun fromJson(obj: JSONObject): FloraResearchReference = FloraResearchReference(
            sourceName = obj.optString("sourceName", "").ifBlank { "અજ્ઞાત સ્ત્રોત" },
            referenceUrl = obj.optString("referenceUrl", ""),
            publicationYear = obj.optString("publicationYear", ""),
            verifiedStatus = obj.optString("verifiedStatus", "UNVERIFIED"),
            note = obj.optString("note", "")
        )
    }
}

data class FloraDeepResearchPayload(
    val scientificSummary: String = "",
    val taxonomicHistory: String = "",
    val botanicalCharacteristics: String = "",
    val habitatSummary: String = "",
    val globalDistribution: String = "",
    val indianDistribution: String = "",
    val gujaratDistribution: String = "",
    val girGirnarInfo: String = "",
    val girGirnarLocalVerified: Boolean = false,
    val seasonalBehaviour: String = "",
    val ecologicalImportance: String = "",
    val medicinalUses: String = "",
    val economicImportance: String = "",
    val wildlifeAssociations: String = "",
    val conservationStatusSummary: String = "",
    val threatsSummary: String = "",
    val researchPapers: List<String> = emptyList(),
    val importantFacts: List<String> = emptyList(),
    val officialVsEstimatedNote: String = "",
    val references: List<FloraResearchReference> = emptyList(),
    val lastUpdatedDate: String = ""
) {
    fun toJson(): String {
        val refsArr = JSONArray()
        references.forEach { refsArr.put(it.toJson()) }
        return JSONObject()
            .put("scientificSummary", scientificSummary)
            .put("taxonomicHistory", taxonomicHistory)
            .put("botanicalCharacteristics", botanicalCharacteristics)
            .put("habitatSummary", habitatSummary)
            .put("globalDistribution", globalDistribution)
            .put("indianDistribution", indianDistribution)
            .put("gujaratDistribution", gujaratDistribution)
            .put("girGirnarInfo", girGirnarInfo)
            .put("girGirnarLocalVerified", girGirnarLocalVerified)
            .put("seasonalBehaviour", seasonalBehaviour)
            .put("ecologicalImportance", ecologicalImportance)
            .put("medicinalUses", medicinalUses)
            .put("economicImportance", economicImportance)
            .put("wildlifeAssociations", wildlifeAssociations)
            .put("conservationStatusSummary", conservationStatusSummary)
            .put("threatsSummary", threatsSummary)
            .put("researchPapers", JSONArray(researchPapers))
            .put("importantFacts", JSONArray(importantFacts))
            .put("officialVsEstimatedNote", officialVsEstimatedNote)
            .put("references", refsArr)
            .put("lastUpdatedDate", lastUpdatedDate)
            .toString()
    }

    companion object {
        fun fromJson(raw: String): FloraDeepResearchPayload? {
            if (raw.isBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                fun readStringList(key: String): List<String> {
                    val arr = obj.optJSONArray(key) ?: return emptyList()
                    return (0 until arr.length()).mapNotNull { i ->
                        arr.optString(i, "").trim().takeIf { it.isNotBlank() }
                    }
                }
                val refs = mutableListOf<FloraResearchReference>()
                obj.optJSONArray("references")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { refs.add(FloraResearchReference.fromJson(it)) }
                    }
                }
                FloraDeepResearchPayload(
                    scientificSummary = obj.optString("scientificSummary"),
                    taxonomicHistory = obj.optString("taxonomicHistory"),
                    botanicalCharacteristics = obj.optString("botanicalCharacteristics"),
                    habitatSummary = obj.optString("habitatSummary"),
                    globalDistribution = obj.optString("globalDistribution"),
                    indianDistribution = obj.optString("indianDistribution"),
                    gujaratDistribution = obj.optString("gujaratDistribution"),
                    girGirnarInfo = obj.optString("girGirnarInfo"),
                    girGirnarLocalVerified = obj.optBoolean("girGirnarLocalVerified", false),
                    seasonalBehaviour = obj.optString("seasonalBehaviour"),
                    ecologicalImportance = obj.optString("ecologicalImportance"),
                    medicinalUses = obj.optString("medicinalUses"),
                    economicImportance = obj.optString("economicImportance"),
                    wildlifeAssociations = obj.optString("wildlifeAssociations"),
                    conservationStatusSummary = obj.optString("conservationStatusSummary"),
                    threatsSummary = obj.optString("threatsSummary"),
                    researchPapers = readStringList("researchPapers"),
                    importantFacts = readStringList("importantFacts"),
                    officialVsEstimatedNote = obj.optString("officialVsEstimatedNote"),
                    references = refs,
                    lastUpdatedDate = obj.optString("lastUpdatedDate")
                )
            }.getOrNull()
        }
    }
}

object FloraKeyNormalizer {
    fun buildSpeciesKey(gujaratiName: String, scientificName: String): String {
        val sci = scientificName.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_")
        if (sci.length >= 4) return "sci_$sci".take(96)
        val guj = gujaratiName.trim().lowercase().replace(Regex("\\s+"), "_")
        return "guj_${guj.hashCode().toUInt().toString(16)}"
    }

    val prioritySources = listOf(
        "Kew – Plants of the World Online",
        "Botanical Survey of India",
        "India Biodiversity Portal",
        "GBIF",
        "IUCN Red List",
        "CITES"
    )

    val treeConditions = listOf(
        "તંદુરસ્ત",
        "વૃદ્ધ / પરિપક્વ",
        "નાનું / રોપો",
        "રોગ / જીવાત અસરગ્રસ્ત",
        "સુકાઈ રહેલું",
        "ક્ષતિગ્રસ્ત / ભાંગેલું"
    )
}
