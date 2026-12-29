package com.example.data.remote

import android.util.Log
import com.example.data.local.FloraResearchProfileEntity
import com.example.data.model.FloraDeepResearchPayload
import com.example.data.model.FloraPhenologyCalendar
import com.example.data.model.FloraResearchReference
import com.example.util.AiKeyCryptoHelper
import com.example.util.DateTimeHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

data class FloraDeepResearchResult(
    val research: FloraDeepResearchPayload,
    val mergedProfile: FloraResearchProfileEntity
)

object GeminiFloraResearchEngine {
    private const val TAG = "GeminiFloraResearch"

    suspend fun runDeepResearch(
        analyzer: GeminiWildlifeAnalyzer,
        currentProfile: FloraResearchProfileEntity
    ): Result<FloraDeepResearchResult> {
        return try {
            val apiKey = analyzer.resolveGeminiApiKey()
            if (apiKey.isBlank()) {
                return Result.failure(
                    MissingGeminiApiKeyException(
                        "Gemini API Key સેટ કરેલ નથી. કૃપા કરીને વનપાલ (Super Admin) ને સેટિંગ્સમાંથી API Key સેવ કરવા વિનંતી કરો."
                    )
                )
            }

            val payload = buildResearchRequestJson(
                gujaratiName = currentProfile.gujaratiName,
                englishName = currentProfile.englishName,
                scientificName = currentProfile.scientificName
            )
            val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
            val request = Request.Builder()
                .url("${GeminiWildlifeAnalyzer.BASE_URL}?key=$encodedKey")
                .post(payload.toRequestBody(GeminiWildlifeAnalyzer.JSON_MEDIA_TYPE))
                .build()

            val responseBody = withContext(Dispatchers.IO) {
                GeminiWildlifeAnalyzer.httpClient.newCall(request).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val apiErrorMsg = runCatching {
                            JSONObject(bodyStr).optJSONObject("error")?.optString("message", "").orEmpty()
                        }.getOrDefault("")
                        when (resp.code) {
                            400, 401, 403 -> throw IllegalArgumentException(
                                "Gemini API Key અમાન્ય છે અથવા પરવાનગી નથી (HTTP ${resp.code})."
                            )
                            429 -> throw IllegalStateException(
                                "Gemini API લિમિટ (Quota) પૂરી થઈ ગઈ છે (HTTP 429). થોડી વાર પછી ફરી પ્રયાસ કરો."
                            )
                            else -> throw IllegalStateException(
                                "AI સંશોધન ભૂલ (HTTP ${resp.code}): ${apiErrorMsg.ifBlank { resp.message }}"
                            )
                        }
                    }
                    bodyStr
                }
            }

            val rawText = GeminiWildlifeAnalyzer.extractCandidateText(responseBody)
            if (rawText.isBlank()) {
                return Result.failure(IllegalStateException("AI તરફથી ખાલી સંશોધન જવાબ મળ્યો."))
            }

            Result.success(parseDeepResearchResponse(rawText, currentProfile))
        } catch (e: CancellationException) {
            throw e
        } catch (e: MissingGeminiApiKeyException) {
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "Flora deep research failed (${e::class.simpleName}): ${e.message}")
            val safeMsg = AiKeyCryptoHelper.sanitizeErrorMessage(e.localizedMessage)
            Result.failure(Exception(safeMsg.ifBlank { "AI Deep Research માં ભૂલ આવી." }))
        }
    }

    private fun buildResearchRequestJson(
        gujaratiName: String,
        englishName: String,
        scientificName: String
    ): String {
        val systemText = """
            તમે ગુજરાત વન વિભાગ માટેના વનસ્પતિશાસ્ત્ર (Botany) સંશોધન સહાયક છો.
            તમારે આપેલા વૃક્ષ માટે સચોટ, વૈજ્ઞાનિક અને પ્રમાણભૂત સંશોધન JSON તૈયાર કરવાનું છે.
            કડક નિયમો:
            1. ખોટી અથવા કાલ્પનિક માહિતી ક્યારેય બનાવશો નહીં. જ્યાં માહિતી ઉપલબ્ધ કે ચકાસાયેલી ન હોય ત્યાં 'અજ્ઞાત' લખો.
            2. ગીર / ગીરનારમાં સ્થાનિક હાજરી અંગે જો તમને ખાતરી ન હોય તો girGirnarLocalVerified = false રાખો અને સ્પષ્ટ લખો કે 'સ્થાનિક વન વિભાગની ચકાસણી બાકી'.
            3. પ્રાથમિક સ્ત્રોતો: Kew – Plants of the World Online (powo.science.kew.org), Botanical Survey of India (bsi.gov.in), India Biodiversity Portal (indiabiodiversity.org), GBIF (gbif.org), IUCN Red List (iucnredlist.org), CITES (cites.org), અને વૈજ્ઞાનિક જર્નલ્સ.
            4. ઔષધીય ઉપયોગો માટે માત્ર વૈજ્ઞાનિક/આયુર્વેદિક સંદર્ભ આધારિત માહિતી આપો અને medicinalReferences માં સ્ત્રોત લખો.
            5. કાનૂની/IUCN/CITES સ્થિતિ માત્ર જાણીતા અધિકૃત આંકડા મુજબ જ લખો; ન ખબર હોય તો 'ચકાસણી બાકી' લખો.
            6. તમામ લખાણ શુદ્ધ ગુજરાતીમાં (જરૂર પડે ત્યાં વૈજ્ઞાનિક/Latin શબ્દો કૌંસમાં) આપો. કાચા * (સ્ટાર) ક્યારેય ન વાપરો.
        """.trimIndent()

        val userPrompt = buildString {
            appendLine("આ વૃક્ષ માટે સંપૂર્ણ Digital Botanical Encyclopedia અને Deep Research Profile તૈયાર કરો:")
            appendLine("• ગુજરાતી નામ: $gujaratiName")
            if (englishName.isNotBlank()) appendLine("• English Name: $englishName")
            if (scientificName.isNotBlank()) appendLine("• Scientific Name: $scientificName")
            appendLine("12 મહિનાનું Phenology Calendar (મહિના 1 થી 12 સુધીના integer arrays) પણ સામેલ કરો.")
        }

        fun s(desc: String) = JSONObject().put("type", "STRING").put("description", desc)
        fun intArr(desc: String) = JSONObject()
            .put("type", "ARRAY")
            .put("description", desc)
            .put("items", JSONObject().put("type", "INTEGER"))
        fun strArr(desc: String) = JSONObject()
            .put("type", "ARRAY")
            .put("description", desc)
            .put("items", JSONObject().put("type", "STRING"))

        val refObjSchema = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("sourceName", s("Official source name e.g. Kew POWO, BSI, IUCN Red List, India Biodiversity Portal, GBIF, CITES"))
                    .put("referenceUrl", s("Official URL if known or empty string"))
                    .put("publicationYear", s("Year if known or empty string"))
                    .put("verifiedStatus", s("UNVERIFIED or AI_ESTIMATED"))
                    .put("note", s("Short Gujarati note on what this source supports"))
            )
            .put("required", JSONArray(listOf("sourceName", "verifiedStatus")))

        val props = JSONObject()
            .put("englishName", s("Standard English name"))
            .put("scientificName", s("Latin binomial name"))
            .put("localName", s("Local Saurashtra/Gujarati names"))
            .put("hindiName", s("Hindi name"))
            .put("sanskritName", s("Sanskrit name"))
            .put("family", s("Botanical Family"))
            .put("genus", s("Botanical Genus"))
            .put("speciesEpithet", s("Species epithet"))
            .put("subspecies", s("Subspecies/Variety or અજ્ઞાત"))
            .put("synonyms", s("Known scientific synonyms"))
            .put("nativeStatus", s("Native / Introduced status in India & Gujarat"))
            .put("taxonomicClassification", s("Order, Family, Genus summary"))
            .put("treeType", s("Deciduous/Evergreen/Semi-evergreen etc in Gujarati"))
            .put("heightRange", s("Height range in meters"))
            .put("trunkDiameter", s("Trunk diameter range"))
            .put("girth", s("Typical girth"))
            .put("avgAge", s("Average age"))
            .put("maxLifespan", s("Max lifespan"))
            .put("rootStructure", s("Root system description"))
            .put("trunkStructure", s("Trunk morphology"))
            .put("barkDesc", s("Bark color & texture"))
            .put("leafShape", s("Leaf shape"))
            .put("leafSize", s("Leaf length & width"))
            .put("leafArrangement", s("Opposite/Alternate/Spiral etc"))
            .put("flowerStructure", s("Flower description"))
            .put("fruitStructure", s("Fruit description"))
            .put("seedStructure", s("Seed description"))
            .put("growthRate", s("Slow/Moderate/Fast"))
            .put("indiaDistribution", s("Indian distribution"))
            .put("gujaratDistribution", s("Gujarat distribution"))
            .put("saurashtraDistribution", s("Saurashtra distribution"))
            .put("girGirnarAvailability", s("Availability in Gir/Girnar; state clearly if unverified locally"))
            .put("girGirnarLocalVerified", JSONObject().put("type", "BOOLEAN"))
            .put("naturalHabitat", s("Natural habitat"))
            .put("forestType", s("Forest type"))
            .put("soilType", s("Soil type"))
            .put("soilPh", s("Soil pH range or અજ્ઞાત"))
            .put("rainfallReq", s("Annual rainfall requirement"))
            .put("tempTolerance", s("Temperature tolerance"))
            .put("altitudeRange", s("Altitude range"))
            .put("waterReq", s("Water requirement"))
            .put("droughtTolerance", s("Drought tolerance"))
            .put("leafFallMonths", intArr("Month numbers 1-12 for leaf fall; empty if unknown"))
            .put("newLeavesMonths", intArr("Month numbers 1-12 for new leaves; empty if unknown"))
            .put("floweringMonths", intArr("Month numbers 1-12 for flowering; empty if unknown"))
            .put("fruitingMonths", intArr("Month numbers 1-12 for fruiting; empty if unknown"))
            .put("seedRipeningMonths", intArr("Month numbers 1-12 for seed ripening; empty if unknown"))
            .put("germinationMonths", intArr("Month numbers 1-12 for germination; empty if unknown"))
            .put("carbonSequestration", s("Carbon sequestration value"))
            .put("erosionControl", s("Soil erosion control"))
            .put("soilFertility", s("Soil fertility impact"))
            .put("pollinationValue", s("Pollination role"))
            .put("beeImportance", s("Importance for bees"))
            .put("butterflyImportance", s("Importance for butterflies"))
            .put("birdUse", s("Food/shelter for birds"))
            .put("mammalUse", s("Food/shelter for mammals"))
            .put("wildlifeRelations", s("Overall wildlife associations"))
            .put("biodiversityRole", s("Role in biodiversity"))
            .put("ayurvedicUse", s("Ayurvedic uses based on published texts"))
            .put("traditionalUse", s("Traditional medicinal uses"))
            .put("leafUse", s("Use of leaves"))
            .put("barkUse", s("Use of bark"))
            .put("rootUse", s("Use of roots"))
            .put("flowerUse", s("Use of flowers"))
            .put("fruitSeedUse", s("Use of fruits & seeds"))
            .put("timberUse", s("Timber uses"))
            .put("economicImportance", s("Economic importance"))
            .put("medicinalReferences", s("Scientific references supporting medicinal claims"))
            .put("iucnStatus", s("IUCN Red List status or ચકાસણી બાકી"))
            .put("citesStatus", s("CITES appendix status or લાગુ પડતું નથી / ચકાસણી બાકી"))
            .put("rarityStatus", s("Rare / Common / Local status in Gujarat"))
            .put("endemicStatus", s("Endemic status"))
            .put("mainThreats", s("Main threats"))
            .put("diseasesPests", s("Major diseases & pests"))
            .put("naturalRegeneration", s("Natural regeneration"))
            .put("conservationMethods", s("Conservation methods"))
            .put("afforestationUse", s("Suitability for afforestation"))
            .put("scientificSummary", s("Detailed scientific overview in Gujarati"))
            .put("taxonomicHistory", s("Taxonomic history in Gujarati"))
            .put("botanicalCharacteristics", s("Summary of botanical characteristics in Gujarati"))
            .put("habitatSummary", s("Summary of habitat in Gujarati"))
            .put("globalDistribution", s("Global distribution in Gujarati"))
            .put("seasonalBehaviour", s("Seasonal phenology summary in Gujarati"))
            .put("officialVsEstimatedNote", s("Clear Gujarati note separating officially known vs AI-estimated details"))
            .put("researchPapers", strArr("Notable published research papers / botanical floras"))
            .put("importantFacts", strArr("3-6 notable botanical facts in Gujarati"))
            .put(
                "references",
                JSONObject()
                    .put("type", "ARRAY")
                    .put("items", refObjSchema)
            )

        val generationConfig = JSONObject()
            .put("responseMimeType", "application/json")
            .put(
                "responseSchema",
                JSONObject()
                    .put("type", "OBJECT")
                    .put("properties", props)
                    .put(
                        "required",
                        JSONArray(
                            listOf(
                                "scientificName",
                                "family",
                                "genus",
                                "scientificSummary",
                                "iucnStatus",
                                "officialVsEstimatedNote",
                                "references"
                            )
                        )
                    )
            )
            .put("temperature", 0.2)
            .put("maxOutputTokens", 8192)

        return JSONObject()
            .put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText)))
            )
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
                )
            )
            .put("generationConfig", generationConfig)
            .toString()
    }

    private fun parseDeepResearchResponse(
        rawText: String,
        current: FloraResearchProfileEntity
    ): FloraDeepResearchResult {
        val cleaned = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val json = JSONObject(cleaned)

        fun readMonths(key: String): Set<Int> {
            val arr = json.optJSONArray(key) ?: return emptySet()
            return buildSet {
                for (i in 0 until arr.length()) {
                    val m = arr.optInt(i, -1)
                    if (m in 1..12) add(m)
                }
            }
        }

        fun readStrList(key: String): List<String> {
            val arr = json.optJSONArray(key) ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                arr.optString(i, "").trim().takeIf { it.isNotBlank() }
            }
        }

        val refs = mutableListOf<FloraResearchReference>()
        json.optJSONArray("references")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let {
                    val parsed = FloraResearchReference.fromJson(it)
                    val safeStatus = if (parsed.verifiedStatus.equals("AI_ESTIMATED", ignoreCase = true)) {
                        "AI_ESTIMATED"
                    } else {
                        "UNVERIFIED"
                    }
                    refs.add(
                        parsed.copy(
                            sourceName = parsed.sourceName.replace("*", "").trim(),
                            note = parsed.note.replace("*", "").trim(),
                            referenceUrl = parsed.referenceUrl.trim(),
                            verifiedStatus = safeStatus
                        )
                    )
                }
            }
        }
        if (refs.isEmpty()) {
            refs.add(
                FloraResearchReference(
                    sourceName = "AI અંદાજિત સંશોધન (ચકાસણી બાકી)",
                    verifiedStatus = "AI_ESTIMATED",
                    note = "આ માહિતી Kew POWO / BSI / IUCN પરથી વન વિભાગ દ્વારા ચકાસવી જરૂરી છે."
                )
            )
        }

        val existingCal = FloraPhenologyCalendar.fromJson(current.phenologyJson)
        val mergedCal = FloraPhenologyCalendar(
            leafFallMonths = readMonths("leafFallMonths").ifEmpty { existingCal.leafFallMonths },
            newLeavesMonths = readMonths("newLeavesMonths").ifEmpty { existingCal.newLeavesMonths },
            floweringMonths = readMonths("floweringMonths").ifEmpty { existingCal.floweringMonths },
            fruitingMonths = readMonths("fruitingMonths").ifEmpty { existingCal.fruitingMonths },
            seedRipeningMonths = readMonths("seedRipeningMonths").ifEmpty { existingCal.seedRipeningMonths },
            germinationMonths = readMonths("germinationMonths").ifEmpty { existingCal.germinationMonths }
        )

        fun pick(key: String, existing: String): String =
            json.optString(key, "").trim().replace("*", "").ifBlank { existing }

        val today = DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso())
        val research = FloraDeepResearchPayload(
            scientificSummary = json.optString("scientificSummary").replace("*", "").trim(),
            taxonomicHistory = json.optString("taxonomicHistory").replace("*", "").trim(),
            botanicalCharacteristics = json.optString("botanicalCharacteristics").replace("*", "").trim(),
            habitatSummary = json.optString("habitatSummary").replace("*", "").trim(),
            globalDistribution = json.optString("globalDistribution").replace("*", "").trim(),
            indianDistribution = json.optString("indiaDistribution").replace("*", "").trim(),
            gujaratDistribution = json.optString("gujaratDistribution").replace("*", "").trim(),
            girGirnarInfo = json.optString("girGirnarAvailability").replace("*", "").trim(),
            girGirnarLocalVerified = false, // Never auto-mark local presence verified without officer review
            seasonalBehaviour = json.optString("seasonalBehaviour").replace("*", "").trim(),
            ecologicalImportance = listOf(
                json.optString("carbonSequestration"),
                json.optString("biodiversityRole"),
                json.optString("wildlifeRelations")
            ).filter { it.isNotBlank() }.joinToString(" • ").replace("*", ""),
            medicinalUses = json.optString("ayurvedicUse").replace("*", "").trim(),
            economicImportance = json.optString("economicImportance").replace("*", "").trim(),
            wildlifeAssociations = json.optString("wildlifeRelations").replace("*", "").trim(),
            conservationStatusSummary = "${json.optString("iucnStatus")} | CITES: ${json.optString("citesStatus")}".replace("*", ""),
            threatsSummary = json.optString("mainThreats").replace("*", "").trim(),
            researchPapers = readStrList("researchPapers").map { it.replace("*", "") },
            importantFacts = readStrList("importantFacts").map { it.replace("*", "") },
            officialVsEstimatedNote = json.optString("officialVsEstimatedNote")
                .replace("*", "")
                .ifBlank { "AI દ્વારા તૈયાર કરેલ પ્રાથમિક વૈજ્ઞાનિક માહિતી છે. સ્થાનિક ગીર/ગીરનાર ઉપલબ્ધતા અને કાનૂની સંરક્ષણ સ્થિતિ અધિકૃત સ્ત્રોત (POWO/BSI/IUCN) પરથી ચકાસવી." },
            references = refs,
            lastUpdatedDate = today
        )

        val merged = current.copy(
            englishName = pick("englishName", current.englishName),
            scientificName = pick("scientificName", current.scientificName),
            localName = pick("localName", current.localName),
            hindiName = pick("hindiName", current.hindiName),
            sanskritName = pick("sanskritName", current.sanskritName),
            family = pick("family", current.family),
            genus = pick("genus", current.genus),
            speciesEpithet = pick("speciesEpithet", current.speciesEpithet),
            subspecies = pick("subspecies", current.subspecies),
            synonyms = pick("synonyms", current.synonyms),
            nativeStatus = pick("nativeStatus", current.nativeStatus),
            taxonomicClassification = pick("taxonomicClassification", current.taxonomicClassification),
            treeType = pick("treeType", current.treeType),
            heightRange = pick("heightRange", current.heightRange),
            trunkDiameter = pick("trunkDiameter", current.trunkDiameter),
            girth = pick("girth", current.girth),
            avgAge = pick("avgAge", current.avgAge),
            maxLifespan = pick("maxLifespan", current.maxLifespan),
            rootStructure = pick("rootStructure", current.rootStructure),
            trunkStructure = pick("trunkStructure", current.trunkStructure),
            barkDesc = pick("barkDesc", current.barkDesc),
            leafShape = pick("leafShape", current.leafShape),
            leafSize = pick("leafSize", current.leafSize),
            leafArrangement = pick("leafArrangement", current.leafArrangement),
            flowerStructure = pick("flowerStructure", current.flowerStructure),
            fruitStructure = pick("fruitStructure", current.fruitStructure),
            seedStructure = pick("seedStructure", current.seedStructure),
            growthRate = pick("growthRate", current.growthRate),
            indiaDistribution = pick("indiaDistribution", current.indiaDistribution),
            gujaratDistribution = pick("gujaratDistribution", current.gujaratDistribution),
            saurashtraDistribution = pick("saurashtraDistribution", current.saurashtraDistribution),
            girGirnarAvailability = pick("girGirnarAvailability", current.girGirnarAvailability),
            naturalHabitat = pick("naturalHabitat", current.naturalHabitat),
            forestType = pick("forestType", current.forestType),
            soilType = pick("soilType", current.soilType),
            soilPh = pick("soilPh", current.soilPh),
            rainfallReq = pick("rainfallReq", current.rainfallReq),
            tempTolerance = pick("tempTolerance", current.tempTolerance),
            altitudeRange = pick("altitudeRange", current.altitudeRange),
            waterReq = pick("waterReq", current.waterReq),
            droughtTolerance = pick("droughtTolerance", current.droughtTolerance),
            phenologyJson = mergedCal.toJson(),
            carbonSequestration = pick("carbonSequestration", current.carbonSequestration),
            erosionControl = pick("erosionControl", current.erosionControl),
            soilFertility = pick("soilFertility", current.soilFertility),
            pollinationValue = pick("pollinationValue", current.pollinationValue),
            beeImportance = pick("beeImportance", current.beeImportance),
            butterflyImportance = pick("butterflyImportance", current.butterflyImportance),
            birdUse = pick("birdUse", current.birdUse),
            mammalUse = pick("mammalUse", current.mammalUse),
            wildlifeRelations = pick("wildlifeRelations", current.wildlifeRelations),
            biodiversityRole = pick("biodiversityRole", current.biodiversityRole),
            ayurvedicUse = pick("ayurvedicUse", current.ayurvedicUse),
            traditionalUse = pick("traditionalUse", current.traditionalUse),
            leafUse = pick("leafUse", current.leafUse),
            barkUse = pick("barkUse", current.barkUse),
            rootUse = pick("rootUse", current.rootUse),
            flowerUse = pick("flowerUse", current.flowerUse),
            fruitSeedUse = pick("fruitSeedUse", current.fruitSeedUse),
            timberUse = pick("timberUse", current.timberUse),
            economicImportance = pick("economicImportance", current.economicImportance),
            medicinalReferences = pick("medicinalReferences", current.medicinalReferences),
            iucnStatus = pick("iucnStatus", current.iucnStatus),
            citesStatus = pick("citesStatus", current.citesStatus),
            rarityStatus = pick("rarityStatus", current.rarityStatus),
            endemicStatus = pick("endemicStatus", current.endemicStatus),
            mainThreats = pick("mainThreats", current.mainThreats),
            diseasesPests = pick("diseasesPests", current.diseasesPests),
            naturalRegeneration = pick("naturalRegeneration", current.naturalRegeneration),
            conservationMethods = pick("conservationMethods", current.conservationMethods),
            afforestationUse = pick("afforestationUse", current.afforestationUse),
            aiResearchJson = research.toJson(),
            researchLastUpdated = today
        )

        return FloraDeepResearchResult(research = research, mergedProfile = merged)
    }
}
