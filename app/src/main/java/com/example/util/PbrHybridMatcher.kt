package com.example.util

import com.example.data.local.WildlifeSightingEntity
import com.example.data.remote.WildlifeAiObservation

data class PbrHybridMatchResult(
    val matchedEntry: WildlifeSightingEntity,
    val matchReasonGujarati: String,
    val confidenceScore: Int
)

object PbrHybridMatcher {

    private fun normalize(value: String): String =
        value.trim()
            .lowercase()
            .replace(Regex("[()\\[\\],.:;/\\-_]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun findBestMatch(
        obs: WildlifeAiObservation,
        existingEntries: List<WildlifeSightingEntity>
    ): PbrHybridMatchResult? {
        if (existingEntries.isEmpty()) return null

        val aiSci = normalize(obs.scientificName)
        val aiGuj = normalize(obs.probableSpecies)
        val aiEng = normalize(obs.englishName)

        var bestEntry: WildlifeSightingEntity? = null
        var bestScore = 0
        var bestReason = ""

        for (entry in existingEntries) {
            val eSci = normalize(entry.scientificName)
            val eGuj = normalize(entry.species)
            val eEng = normalize(entry.englishName)

            var score = 0
            var reason = ""

            // 1. Exact or genus+species scientific name match (highest confidence)
            if (aiSci.length >= 4 && eSci.length >= 4) {
                when {
                    aiSci == eSci -> {
                        score = 98
                        reason = "વૈજ્ઞાનિક નામ ચોક્કસ મેળ ખાય છે (${entry.scientificName})"
                    }
                    aiSci.contains(eSci) || eSci.contains(aiSci) -> {
                        score = 90
                        reason = "વૈજ્ઞાનિક નામ આંશિક મેળ ખાય છે (${entry.scientificName})"
                    }
                    else -> {
                        val aiParts = aiSci.split(" ")
                        val eParts = eSci.split(" ")
                        if (aiParts.size >= 2 && eParts.size >= 2 && aiParts[0] == eParts[0] && aiParts[1] == eParts[1]) {
                            score = 95
                            reason = "વૈજ્ઞાનિક નામ મેળ ખાય છે (${entry.scientificName})"
                        }
                    }
                }
            }

            // 2. Gujarati local name match
            if (score < 90 && aiGuj.length >= 2 && eGuj.length >= 2) {
                when {
                    aiGuj == eGuj -> {
                        score = 92
                        reason = "સ્થાનિક ગુજરાતી નામ મેળ ખાય છે (${entry.species})"
                    }
                    aiGuj.contains(eGuj) || eGuj.contains(aiGuj) -> {
                        score = maxOf(score, 82)
                        if (reason.isBlank()) reason = "ગુજરાતી નામ સમાન છે (${entry.species})"
                    }
                }
            }

            // 3. English common name match
            if (score < 88 && aiEng.length >= 3 && eEng.length >= 3) {
                when {
                    aiEng == eEng -> {
                        score = 88
                        reason = "અંગ્રેજી નામ મેળ ખાય છે (${entry.englishName})"
                    }
                    aiEng.contains(eEng) || eEng.contains(aiEng) -> {
                        score = maxOf(score, 78)
                        if (reason.isBlank()) reason = "અંગ્રેજી નામ સમાન છે (${entry.englishName})"
                    }
                }
            }

            // Prefer verified record if score ties
            val isBetter = score > bestScore ||
                (score == bestScore && score > 0 &&
                    entry.verificationStatus == "VERIFIED" &&
                    bestEntry?.verificationStatus != "VERIFIED")

            if (isBetter) {
                bestScore = score
                bestEntry = entry
                bestReason = reason
            }
        }

        val winner = bestEntry ?: return null
        if (bestScore < 75) return null
        return PbrHybridMatchResult(
            matchedEntry = winner,
            matchReasonGujarati = bestReason,
            confidenceScore = bestScore
        )
    }
}
