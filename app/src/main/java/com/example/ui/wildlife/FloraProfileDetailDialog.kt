package com.example.ui.wildlife

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.FloraFieldObservationEntity
import com.example.data.local.FloraPhotoEntity
import com.example.data.local.FloraResearchProfileEntity
import com.example.data.model.FloraDeepResearchPayload
import com.example.data.model.FloraPhenologyCalendar
import com.example.data.preferences.OfficerSession
import com.example.ui.components.SafeModalDialogProperties
import com.example.ui.components.safeModalBackdropPadding
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.FloraEncyclopediaExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class FloraDetailTab(val label: String) {
    IDENTITY("ઓળખ"),
    HABITAT("વસવાટ"),
    CALENDAR("ઋતુચક્ર"),
    ECO_MED("ઉપયોગ"),
    GALLERY("ફોટો"),
    RESEARCH("AI સંશોધન"),
    OBSERVATIONS("અવલોકન")
}

@Composable
fun FloraProfileDetailDialog(
    profile: FloraResearchProfileEntity,
    photos: List<FloraPhotoEntity>,
    observations: List<FloraFieldObservationEntity>,
    session: OfficerSession,
    isResearchLoading: Boolean,
    researchError: String?,
    onRunDeepResearch: () -> Unit,
    onToggleVerify: (Boolean) -> Unit,
    onAddPhoto: (FloraPhotoEntity) -> Unit,
    onDeletePhoto: (String) -> Unit,
    onAddObservation: (FloraFieldObservationEntity) -> Unit,
    onDeleteObservation: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(FloraDetailTab.IDENTITY) }
    val research = remember(profile.aiResearchJson) { FloraDeepResearchPayload.fromJson(profile.aiResearchJson) }
    val calendar = remember(profile.phenologyJson) { FloraPhenologyCalendar.fromJson(profile.phenologyJson) }
    val isVerified = profile.researchVerifiedStatus == "VERIFIED"

    val singlePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            FloraEncyclopediaExporter.writeSingleTreePdf(
                                context = context,
                                outputStream = os,
                                profile = profile,
                                photos = photos,
                                observations = observations
                            )
                        } ?: error("ફાઇલ ખોલી શકાઈ નહીં")
                    }
                }
                res.fold(
                    onSuccess = { onShowMessage("'${profile.gujaratiName}' PDF સંપૂર્ણ એક્સપોર્ટ થઈ ગઈ ✓") },
                    onFailure = { onShowMessage("PDF એક્સપોર્ટમાં ભૂલ: ${it.localizedMessage ?: ""}") }
                )
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = SafeModalDialogProperties
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .safeModalBackdropPadding(horizontal = 12.dp, minTop = 16.dp, minBottom = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .fillMaxHeight(0.82f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.40f)),
                color = HrmsExecBg
            ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(color = HeaderDeepGreen, shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.gujaratiName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = GujaratiFontFamily
                                )
                                if (profile.englishName.isNotBlank() || profile.scientificName.isNotBlank()) {
                                    Text(
                                        text = listOf(profile.englishName, profile.scientificName).filter { it.isNotBlank() }.joinToString(" • "),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = HeroPillGoldBg,
                                        fontStyle = FontStyle.Italic
                                    )
                                }
                                Text(
                                    text = "Tree ID: ${profile.id.take(18)} • ${if (isVerified) "✓ પ્રમાણિત" else "ચકાસણી બાકી"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                            }
                        }

                        // Quick Action Strip: AI Deep Research + PDF + Verify
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    activeTab = FloraDetailTab.RESEARCH
                                    onRunDeepResearch()
                                },
                                enabled = !isResearchLoading,
                                colors = ButtonDefaults.buttonColors(containerColor = HrmsExecGold, contentColor = Color(0xFF1F1600)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1.3f).heightIn(min = 48.dp).testTag("flora_ai_deep_research_btn")
                            ) {
                                if (isResearchLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = HeaderDeepGreen)
                                } else {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (research != null) "Update Research" else "AI Deep Research",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val safeName = profile.scientificName.ifBlank { profile.id }.replace(Regex("[^a-zA-Z0-9_]"), "_")
                                    singlePdfLauncher.launch("Flora_${safeName}_${DateTimeHelper.todayIso()}.pdf")
                                },
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(0.7f).heightIn(min = 48.dp).testTag("flora_single_pdf_btn")
                            ) {
                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                Spacer(Modifier.width(4.dp))
                                Text("PDF", color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    }
                }

                // 7 Scrollable Section Tabs
                Surface(color = Color.White, tonalElevation = 2.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FloraDetailTab.entries.forEach { tab ->
                            val selected = tab == activeTab
                            Surface(
                                color = if (selected) HrmsOfficialGreen else Color(0xFFF1F5F9),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable { activeTab = tab }
                                    .testTag("flora_tab_${tab.name.lowercase()}")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                    Text(
                                        text = when (tab) {
                                            FloraDetailTab.GALLERY -> "${tab.label} (${photos.size})"
                                            FloraDetailTab.OBSERVATIONS -> "${tab.label} (${observations.size})"
                                            else -> tab.label
                                        },
                                        color = if (selected) Color.White else ForestDeepGreen,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = GujaratiFontFamily
                                    )
                                }
                            }
                        }
                    }
                }

                // Tab Content Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (activeTab) {
                        FloraDetailTab.IDENTITY -> {
                            InfoSectionCard("A. વૈજ્ઞાનિક ઓળખ (Botanical Identity)") {
                                KeyValueRow("ગુજરાતી નામ", profile.gujaratiName)
                                KeyValueRow("અંગ્રેજી નામ (English)", profile.englishName)
                                KeyValueRow("વૈજ્ઞાનિક નામ", profile.scientificName)
                                KeyValueRow("સ્થાનિક નામ", profile.localName)
                                KeyValueRow("હિન્દી નામ", profile.hindiName)
                                KeyValueRow("સંસ્કૃત નામ", profile.sanskritName)
                                KeyValueRow("Family", profile.family)
                                KeyValueRow("Genus", profile.genus)
                                KeyValueRow("Species", profile.speciesEpithet)
                                KeyValueRow("Subspecies", profile.subspecies)
                                KeyValueRow("Synonyms", profile.synonyms)
                                KeyValueRow("Native / Introduced", profile.nativeStatus)
                                KeyValueRow("Taxonomic Classification", profile.taxonomicClassification)
                            }
                            InfoSectionCard("B. બાહ્ય લક્ષણો (Detailed Morphology)") {
                                KeyValueRow("વૃક્ષનો પ્રકાર", profile.treeType)
                                KeyValueRow("વૃક્ષની ઊંચાઈ", profile.heightRange)
                                KeyValueRow("થડનો વ્યાસ", profile.trunkDiameter)
                                KeyValueRow("Girth (ઘેરાવો)", profile.girth)
                                KeyValueRow("સરેરાશ ઉંમર", profile.avgAge)
                                KeyValueRow("મહત્તમ આયુષ્ય", profile.maxLifespan)
                                KeyValueRow("મૂળની રચના", profile.rootStructure)
                                KeyValueRow("થડની રચના", profile.trunkStructure)
                                KeyValueRow("છાલનો રંગ અને રચના", profile.barkDesc)
                                KeyValueRow("પાંદડાંનો આકાર", profile.leafShape)
                                KeyValueRow("પાંદડાંની લંબાઈ-પહોળાઈ", profile.leafSize)
                                KeyValueRow("પાંદડાંની ગોઠવણી", profile.leafArrangement)
                                KeyValueRow("ફૂલની રચના", profile.flowerStructure)
                                KeyValueRow("ફળની રચના", profile.fruitStructure)
                                KeyValueRow("બીજની રચના", profile.seedStructure)
                                KeyValueRow("વૃદ્ધિનો દર", profile.growthRate)
                            }
                        }

                        FloraDetailTab.HABITAT -> {
                            InfoSectionCard("C. રહેઠાણ અને વિતરણ (Habitat & Distribution)") {
                                KeyValueRow("ભારતનું વિતરણ", profile.indiaDistribution)
                                KeyValueRow("ગુજરાતનું વિતરણ", profile.gujaratDistribution)
                                KeyValueRow("સૌરાષ્ટ્રમાં વિતરણ", profile.saurashtraDistribution)
                                Surface(
                                    color = if (profile.girGirnarLocalVerified) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = if (profile.girGirnarLocalVerified) "✓ ગીર / ગીરનાર ઉપલબ્ધતા (સ્થાનિક પ્રમાણિત)" else "⚠️ ગીર / ગીરનાર ઉપલબ્ધતા (સ્થાનિક ચકાસણી બાકી)",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = GujaratiFontFamily,
                                            color = if (profile.girGirnarLocalVerified) ForestDeepGreen else Color(0xFF92400E)
                                        )
                                        Text(
                                            text = profile.girGirnarAvailability.ifBlank { "સ્થાનિક સ્તરે પ્રમાણિત નથી — વન વિભાગની ચકાસણી બાકી." },
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = GujaratiFontFamily
                                        )
                                    }
                                }
                                KeyValueRow("કુદરતી રહેઠાણ", profile.naturalHabitat)
                                KeyValueRow("જંગલનો પ્રકાર", profile.forestType)
                                KeyValueRow("જમીનનો પ્રકાર", profile.soilType)
                                KeyValueRow("જમીનનું pH", profile.soilPh)
                                KeyValueRow("વાર્ષિક વરસાદ", profile.rainfallReq)
                                KeyValueRow("તાપમાન અનુકૂળતા", profile.tempTolerance)
                                KeyValueRow("ઊંચાઈ (Altitude)", profile.altitudeRange)
                                KeyValueRow("પાણીની જરૂરિયાત", profile.waterReq)
                                KeyValueRow("દુષ્કાળ સહનશક્તિ", profile.droughtTolerance)
                            }
                            InfoSectionCard("G. સંરક્ષણ અને જોખમો (Conservation & Threats)") {
                                KeyValueRow("IUCN Status", profile.iucnStatus.ifBlank { "ચકાસણી બાકી" })
                                KeyValueRow("CITES Status", profile.citesStatus.ifBlank { "ચકાસણી બાકી" })
                                KeyValueRow("દુર્લભ / સામાન્ય / સ્થાનિક", profile.rarityStatus)
                                KeyValueRow("Endemic Status", profile.endemicStatus)
                                KeyValueRow("મુખ્ય જોખમો", profile.mainThreats)
                                KeyValueRow("રોગ અને જીવાત", profile.diseasesPests)
                                KeyValueRow("કુદરતી પુનઃઉત્પાદન", profile.naturalRegeneration)
                                KeyValueRow("સંરક્ષણની પદ્ધતિઓ", profile.conservationMethods)
                                KeyValueRow("પુનઃવનીકરણમાં ઉપયોગિતા", profile.afforestationUse)
                            }
                        }

                        FloraDetailTab.CALENDAR -> {
                            FloraPhenologyCalendarView(calendar = calendar)
                        }

                        FloraDetailTab.ECO_MED -> {
                            InfoSectionCard("E. પર્યાવરણીય મહત્ત્વ (Ecological Importance)") {
                                KeyValueRow("Carbon Sequestration", profile.carbonSequestration)
                                KeyValueRow("જમીનનું ધોવાણ અટકાવવું", profile.erosionControl)
                                KeyValueRow("જમીનની ફળદ્રુપતા", profile.soilFertility)
                                KeyValueRow("પરાગનયન ઉપયોગિતા", profile.pollinationValue)
                                KeyValueRow("મધમાખીઓ માટે મહત્ત્વ", profile.beeImportance)
                                KeyValueRow("પતંગિયાઓ માટે મહત્ત્વ", profile.butterflyImportance)
                                KeyValueRow("પક્ષીઓ માટે ખોરાક/આશ્રય", profile.birdUse)
                                KeyValueRow("સસ્તન પ્રાણીઓ માટે ખોરાક", profile.mammalUse)
                                KeyValueRow("વન્યજીવ સંબંધો", profile.wildlifeRelations)
                                KeyValueRow("જૈવવિવિધતામાં યોગદાન", profile.biodiversityRole)
                            }
                            InfoSectionCard("F. ઔષધીય અને આર્થિક મહત્ત્વ") {
                                KeyValueRow("આયુર્વેદિક ઉપયોગ", profile.ayurvedicUse)
                                KeyValueRow("પરંપરાગત ઔષધીય ઉપયોગ", profile.traditionalUse)
                                KeyValueRow("પાંદડાંનો ઉપયોગ", profile.leafUse)
                                KeyValueRow("છાલનો ઉપયોગ", profile.barkUse)
                                KeyValueRow("મૂળનો ઉપયોગ", profile.rootUse)
                                KeyValueRow("ફૂલનો ઉપયોગ", profile.flowerUse)
                                KeyValueRow("ફળ અને બીજનો ઉપયોગ", profile.fruitSeedUse)
                                KeyValueRow("લાકડાનો ઉપયોગ", profile.timberUse)
                                KeyValueRow("આર્થિક મહત્ત્વ", profile.economicImportance)
                                KeyValueRow("વૈજ્ઞાનિક સંદર્ભો (ફરજિયાત)", profile.medicinalReferences.ifBlank { "ચકાસાયેલ વૈજ્ઞાનિક સંદર્ભ ઉમેરવાનો બાકી" })
                            }
                        }

                        FloraDetailTab.GALLERY -> {
                            FloraPhotoGallerySection(
                                treeId = profile.id,
                                photos = photos,
                                session = session,
                                onAddPhoto = onAddPhoto,
                                onDeletePhoto = onDeletePhoto,
                                onShowMessage = onShowMessage
                            )
                        }

                        FloraDetailTab.RESEARCH -> {
                            if (isResearchLoading) {
                                Surface(color = Color.White, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        CircularProgressIndicator(modifier = Modifier.size(26.dp), color = HrmsOfficialGreen)
                                        Text("AI Deep Research (Kew POWO / BSI / IBP / GBIF / IUCN) તૈયાર થઈ રહ્યું છે...", fontFamily = GujaratiFontFamily)
                                    }
                                }
                            }
                            if (!researchError.isNullOrBlank()) {
                                Surface(color = SosEmergencyContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(researchError, color = HeaderSosRed, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                                }
                            }
                            if (research == null && !isResearchLoading) {
                                Surface(color = Color.White, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(Icons.Filled.Biotech, contentDescription = null, tint = HrmsOfficialGreen, modifier = Modifier.size(36.dp))
                                        Text("હજુ AI Deep Research તૈયાર નથી", fontWeight = FontWeight.Bold, fontFamily = GujaratiFontFamily, color = ForestDeepGreen)
                                        Text(
                                            text = "ઉપરના 'AI Deep Research' બટન પર ક્લિક કરીને Kew POWO, BSI, India Biodiversity Portal, GBIF, IUCN અને CITES આધારિત સંપૂર્ણ વૈજ્ઞાનિક પ્રોફાઇલ તૈયાર કરો.",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = GujaratiFontFamily
                                        )
                                    }
                                }
                            } else if (research != null) {
                                Surface(color = Color(0xFFFEF3C7), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "છેલ્લું અપડેટ: ${research.lastUpdatedDate} • ${research.officialVsEstimatedNote}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = GujaratiFontFamily,
                                        color = Color(0xFF78350F),
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                                InfoSectionCard("વૈજ્ઞાનિક સારાંશ અને વર્ગીકરણ ઇતિહાસ") {
                                    KeyValueRow("Scientific Summary", research.scientificSummary)
                                    KeyValueRow("Taxonomic History", research.taxonomicHistory)
                                    KeyValueRow("Botanical Characteristics", research.botanicalCharacteristics)
                                    KeyValueRow("Global Distribution", research.globalDistribution)
                                    KeyValueRow("Seasonal Behaviour", research.seasonalBehaviour)
                                }
                                if (research.importantFacts.isNotEmpty()) {
                                    InfoSectionCard("મહત્ત્વપૂર્ણ વૈજ્ઞાનિક તથ્યો (Important Facts)") {
                                        research.importantFacts.forEach { fact ->
                                            Text("• $fact", style = MaterialTheme.typography.bodySmall, fontFamily = GujaratiFontFamily)
                                        }
                                    }
                                }
                                if (research.researchPapers.isNotEmpty()) {
                                    InfoSectionCard("Research Papers & Botanical Floras") {
                                        research.researchPapers.forEach { paper ->
                                            Text("• $paper", style = MaterialTheme.typography.bodySmall, fontFamily = GujaratiFontFamily)
                                        }
                                    }
                                }
                                InfoSectionCard("વૈજ્ઞાનિક સંદર્ભો (References)") {
                                    research.references.forEach { ref ->
                                        Surface(color = HrmsExecBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text(ref.sourceName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, color = ForestDeepGreen, modifier = Modifier.weight(1f))
                                                    Surface(
                                                        color = if (ref.verifiedStatus == "VERIFIED") Color(0xFFDCFCE7) else Color(0xFFE2E8F0),
                                                        shape = RoundedCornerShape(50)
                                                    ) {
                                                        Text(
                                                            text = ref.verifiedStatus,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (ref.verifiedStatus == "VERIFIED") ForestDeepGreen else Color(0xFF334155),
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                if (ref.publicationYear.isNotBlank()) {
                                                    Text("વર્ષ: ${ref.publicationYear}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569))
                                                }
                                                if (ref.note.isNotBlank()) {
                                                    Text(ref.note, style = MaterialTheme.typography.bodySmall, fontFamily = GujaratiFontFamily)
                                                }
                                                val safeRefUri = remember(ref.referenceUrl) {
                                                    runCatching {
                                                        val u = Uri.parse(ref.referenceUrl.trim())
                                                        val scheme = u.scheme?.lowercase()
                                                        if ((scheme == "https" || scheme == "http") && !u.host.isNullOrBlank()) u else null
                                                    }.getOrNull()
                                                }
                                                if (safeRefUri != null) {
                                                    Text(
                                                        text = ref.referenceUrl.trim(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = StatusWaterBlue,
                                                        modifier = Modifier
                                                            .heightIn(min = 48.dp)
                                                            .wrapContentHeight(Alignment.CenterVertically)
                                                            .clickable {
                                                                runCatching {
                                                                    context.startActivity(Intent(Intent.ACTION_VIEW, safeRefUri))
                                                                }.onFailure {
                                                                    onShowMessage("આ લિંક ખોલવા માટે બ્રાઉઝર ઉપલબ્ધ નથી.")
                                                                }
                                                            }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        FloraDetailTab.OBSERVATIONS -> {
                            FloraObservationsSection(
                                treeId = profile.id,
                                observations = observations,
                                session = session,
                                onAddObservation = onAddObservation,
                                onDeleteObservation = onDeleteObservation,
                                onShowMessage = onShowMessage
                            )
                        }
                    }
                }

                // Bottom Admin Verification Footer
                if (session.role.canManageStaff) {
                    Surface(color = Color.White, shadowElevation = 4.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isVerified) "પ્રમાણિત કરનાર: ${profile.researchVerifiedBy.ifBlank { "Admin" }}" else "Admin ચકાસણી બાકી",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = GujaratiFontFamily,
                                color = if (isVerified) ForestLeafGreen else Color(0xFF64748B)
                            )
                            Button(
                                onClick = { onToggleVerify(!isVerified) },
                                colors = ButtonDefaults.buttonColors(containerColor = if (isVerified) Color(0xFF64748B) else HrmsOfficialGreen),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("flora_profile_verify_btn")
                            ) {
                                Text(if (isVerified) "ચકાસણી રદ કરો" else "✓ પ્રમાણિત કરો (Verify)", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun InfoSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, HrmsOfficialGreen.copy(alpha = 0.2f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                fontFamily = GujaratiFontFamily,
                color = ForestDeepGreen
            )
            HorizontalDivider(color = Color(0xFFE2E8F0))
            content()
        }
    }
}

@Composable
private fun KeyValueRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            fontFamily = GujaratiFontFamily,
            color = HrmsOfficialGreen
        )
        Text(
            text = value.ifBlank { "અજ્ઞાત" },
            style = MaterialTheme.typography.bodySmall,
            fontFamily = GujaratiFontFamily,
            color = Color(0xFF1E293B)
        )
    }
}
