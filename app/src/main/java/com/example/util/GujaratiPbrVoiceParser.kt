package com.example.util

import com.example.data.model.ForestCatalogs
import com.example.data.model.PbrSafetyBadge

data class ParsedPbrVoiceNotes(
    val rawTranscript: String,
    val speciesName: String? = null,
    val englishName: String? = null,
    val fieldIdMarks: String? = null,
    val medicinalValue: String? = null,
    val ecologicalUse: String? = null,
    val seasonality: Set<String> = emptySet(),
    val safetyBadge: PbrSafetyBadge? = null,
    val beat: String? = null,
    val extraNotes: String? = null
) {
    fun extractedFieldsCount(): Int = listOfNotNull(
        speciesName,
        englishName,
        fieldIdMarks,
        medicinalValue,
        ecologicalUse,
        safetyBadge,
        beat,
        seasonality.takeIf { it.isNotEmpty() }
    ).size
}

object GujaratiPbrVoiceParser {

    fun parse(transcript: String): ParsedPbrVoiceNotes {
        val text = transcript.trim()
        if (text.isBlank()) return ParsedPbrVoiceNotes(rawTranscript = "")

        val lower = text.lowercase()

        // 1. Detect Beat
        val detectedBeat = ForestCatalogs.beats.firstOrNull { b ->
            val key = b.replace("બીટ", "").replace("નાકા", "").trim()
            lower.contains(key.lowercase()) || lower.contains(b.lowercase())
        } ?: when {
            lower.contains("દુબડી") || lower.contains("dubdi") -> "દુબડી બીટ"
            lower.contains("સામુદ્રી") || lower.contains("samudri") -> "સામુદ્રી બીટ"
            lower.contains("વિછુડા") || lower.contains("વિછૂડા") || lower.contains("vichhuda") -> "વિછૂડા બીટ"
            lower.contains("ખોડિયાર") || lower.contains("નાકા") -> "ખોડિયાર નાકા"
            else -> null
        }

        // 2. Detect Seasonality
        val seasons = mutableSetOf<String>()
        if (lower.contains("ચોમાસ") || lower.contains("વરસાદ") || lower.contains("monsoon")) seasons.add("ચોમાસું")
        if (lower.contains("શિયાળ") || lower.contains("ઠંડી") || lower.contains("winter")) seasons.add("શિયાળો")
        if (lower.contains("ઉનાળ") || lower.contains("ગરમી") || lower.contains("summer")) seasons.add("ઉનાળો")

        // 3. Detect Safety Badge
        val badge = when {
            lower.contains("ઝેરી") || lower.contains("વિષ") || lower.contains("poison") || lower.contains("venom") ->
                PbrSafetyBadge.VENOMOUS
            lower.contains("દુર્લભ") || lower.contains("સંકટગ્રસ્ત") || lower.contains("rare") || lower.contains("લુપ્ત") ->
                PbrSafetyBadge.RARE
            lower.contains("ઔષધ") || lower.contains("દવા") || lower.contains("આયુર્વેદ") || lower.contains("medicinal") ->
                PbrSafetyBadge.MEDICINAL
            lower.contains("સામાન્ય") || lower.contains("common") ->
                PbrSafetyBadge.COMMON
            else -> null
        }

        // 4. Split clauses to extract structured notes
        val clauses = text
            .split(Regex("[.,;।\n]+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        var speciesName: String? = null
        var englishName: String? = null
        val idMarksList = mutableListOf<String>()
        val medicinalList = mutableListOf<String>()
        val ecologicalList = mutableListOf<String>()
        val leftoverList = mutableListOf<String>()

        for (clause in clauses) {
            val cLower = clause.lowercase()
            when {
                cLower.startsWith("નામ ") || cLower.startsWith("પ્રજાતિ ") || cLower.contains("નામ છે") -> {
                    speciesName = clause
                        .replace(Regex("^(નામ|પ્રજાતિ)[:\\s-]+"), "")
                        .replace(Regex("\\s*નામ છે\\s*$"), "")
                        .trim()
                        .takeIf { it.isNotBlank() }
                }
                cLower.contains("અંગ્રેજી") || cLower.contains("english") -> {
                    englishName = clause
                        .replace(Regex(".*?(અંગ્રેજી નામ|અંગ્રેજી|english)[:\\s-]*", RegexOption.IGNORE_CASE), "")
                        .trim()
                        .takeIf { it.isNotBlank() }
                }
                cLower.contains("ઓળખ") || cLower.contains("પાન") || cLower.contains("છાલ") ||
                    cLower.contains("ફૂલ") || cLower.contains("અવાજ") || cLower.contains("પગમાર્ક") ||
                    cLower.contains("પગલા") || cLower.contains("નિશાની") || cLower.contains("આકાર") ||
                    cLower.contains("રંગ") -> {
                    idMarksList.add(clause)
                }
                cLower.contains("ઔષધ") || cLower.contains("દવા") || cLower.contains("ઉપચાર") ||
                    cLower.contains("રોગ") || cLower.contains("ઉપયોગ") && !cLower.contains("વન્યજીવ") -> {
                    medicinalList.add(clause)
                }
                cLower.contains("વન્યજીવ") || cLower.contains("ખોરાક") || cLower.contains("આશ્રય") ||
                    cLower.contains("પક્ષી") || cLower.contains("માળો") || cLower.contains("જમીન") ||
                    cLower.contains("પર્યાવરણ") -> {
                    ecologicalList.add(clause)
                }
                else -> leftoverList.add(clause)
            }
        }

        // Fallback: if no explicit ID marks/uses found, place full transcript in extraNotes
        val finalFieldMarks = idMarksList.joinToString("; ").takeIf { it.isNotBlank() }
        val finalMedicinal = medicinalList.joinToString("; ").takeIf { it.isNotBlank() }
        val finalEcological = ecologicalList.joinToString("; ").takeIf { it.isNotBlank() }
        val finalExtra = if (finalFieldMarks == null && finalMedicinal == null && finalEcological == null && speciesName == null) {
            text
        } else {
            leftoverList.joinToString(". ").takeIf { it.isNotBlank() }
        }

        return ParsedPbrVoiceNotes(
            rawTranscript = text,
            speciesName = speciesName,
            englishName = englishName,
            fieldIdMarks = finalFieldMarks,
            medicinalValue = finalMedicinal,
            ecologicalUse = finalEcological,
            seasonality = seasons,
            safetyBadge = badge,
            beat = detectedBeat,
            extraNotes = finalExtra
        )
    }
}
