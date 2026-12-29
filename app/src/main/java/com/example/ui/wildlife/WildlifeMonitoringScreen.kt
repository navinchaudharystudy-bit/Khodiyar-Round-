package com.example.ui.wildlife

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.FloraFieldObservationEntity
import com.example.data.local.FloraPhotoEntity
import com.example.data.local.FloraResearchProfileEntity
import com.example.data.local.LionPendingAiEntity
import com.example.data.local.LionProfileEntity
import com.example.data.local.LionSightingEntity
import com.example.data.local.WildlifeSightingEntity
import com.example.data.model.BiodiversityCatalogs
import com.example.data.model.BiodiversityCategory
import com.example.data.model.FloraKeyNormalizer
import com.example.data.model.FloraPhenologyCalendar
import com.example.data.model.ForestCatalogs
import com.example.data.model.PbrSafetyBadge
import com.example.data.preferences.OfficerSession
import com.example.data.remote.LionAiIdentificationResult
import com.example.data.remote.WildlifeAiObservation
import com.example.ui.components.EmptyFieldState
import com.example.ui.components.GujaratiVoiceTextField
import com.example.ui.components.LegalReportPreviewDialog
import com.example.ui.lion.LionBiometricHomeScreen
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.FloraEncyclopediaExporter
import com.example.util.LegalReportDocument
import com.example.util.LegalReportFormatter
import com.example.util.ReportAndExportEngine
import com.example.viewmodel.AiAnalysisUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

internal fun BiodiversityCategory.uiIcon(): ImageVector = when (this) {
    BiodiversityCategory.ANIMALS -> Icons.Filled.Pets
    BiodiversityCategory.BIRDS -> Icons.Filled.FlutterDash
    BiodiversityCategory.REPTILES -> Icons.Filled.PestControl
    BiodiversityCategory.TREES -> Icons.Filled.Park
    BiodiversityCategory.SHRUBS_HERBS -> Icons.Filled.LocalFlorist
    BiodiversityCategory.CLIMBERS -> Icons.Filled.Eco
    BiodiversityCategory.GRASS -> Icons.Filled.Grass
    BiodiversityCategory.INSECTS -> Icons.Filled.BugReport
}

@Composable
fun WildlifeMonitoringScreen(
    session: OfficerSession,
    sightings: List<WildlifeSightingEntity>,
    beatBoundaries: List<BeatBoundaryEntity> = emptyList(),
    aiState: AiAnalysisUiState,
    onSaveSighting: (WildlifeSightingEntity) -> Unit,
    onToggleVerify: (WildlifeSightingEntity, Boolean) -> Unit = { _, _ -> },
    onDeleteSighting: (String) -> Unit,
    onAnalyzePhoto: (Bitmap, String, String) -> Unit,
    onIdentifySpecies: suspend (Bitmap, String, String) -> Result<WildlifeAiObservation>,
    onSaveGeminiApiKey: (String) -> Unit = {},
    onResetAi: () -> Unit,
    onShowMessage: (String) -> Unit,
    floraProfiles: List<FloraResearchProfileEntity> = emptyList(),
    floraPhotos: List<FloraPhotoEntity> = emptyList(),
    floraObservations: List<FloraFieldObservationEntity> = emptyList(),
    isFloraResearchLoading: Boolean = false,
    floraResearchError: String? = null,
    onEnsureFloraProfile: (suspend (WildlifeSightingEntity) -> FloraResearchProfileEntity)? = null,
    onRunFloraDeepResearch: (FloraResearchProfileEntity) -> Unit = {},
    onVerifyFloraProfile: (FloraResearchProfileEntity, Boolean) -> Unit = { _, _ -> },
    onAddFloraPhoto: (FloraPhotoEntity) -> Unit = {},
    onDeleteFloraPhoto: (String) -> Unit = {},
    onAddFloraObservation: (FloraFieldObservationEntity) -> Unit = {},
    onDeleteFloraObservation: (String) -> Unit = {},
    onClearFloraResearchError: () -> Unit = {},
    onAddToDailyDiary: ((date: String, beat: String, wildlifeObs: String, otherNotes: String, photoPath: String) -> Unit)? = null,
    accessLevel: com.example.data.model.AccessLevel = com.example.data.model.AccessLevel.fromWireKey(session.accessLevel)
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var learningModeActive by remember { mutableStateOf(false) }

    // Null means "બધા" across all categories; otherwise one of the BiodiversityCategory tabs
    var selectedCategory by remember { mutableStateOf<BiodiversityCategory?>(BiodiversityCategory.ANIMALS) }
    var searchQuery by remember { mutableStateOf("") }
    var beatFilter by remember { mutableStateOf("બધા") }
    var monthFilter by remember { mutableStateOf("બધા મહિના") }

    // Advanced Flora Encyclopedia filters
    var showAdvancedFloraFilters by remember { mutableStateOf(false) }
    var floraFamilyFilter by remember { mutableStateOf("બધા") }
    var floraTraitFilter by remember { mutableStateOf("બધા") } // બધા, દુર્લભ, સ્થાનિક, ઔષધીય
    var floraStatusFilter by remember { mutableStateOf("બધા") }
    var floraFloweringFilter by remember { mutableStateOf("બધા") }
    var floraFruitingFilter by remember { mutableStateOf("બધા") }

    var showFormDialog by remember { mutableStateOf(false) }
    var editingSighting by remember { mutableStateOf<WildlifeSightingEntity?>(null) }
    var formInitialCategory by remember { mutableStateOf(BiodiversityCategory.ANIMALS) }
    var formInitialPhotoPath by remember { mutableStateOf("") }
    var formInitialAiObservation by remember { mutableStateOf<WildlifeAiObservation?>(null) }
    var showAiSheetDialog by remember { mutableStateOf(false) }

    val perms = remember(accessLevel) { com.example.data.model.RbacPolicy.permissionsFor(accessLevel) }
    val isSuperOrAdmin = accessLevel == com.example.data.model.AccessLevel.SUPER_ADMIN ||
        accessLevel == com.example.data.model.AccessLevel.OFFICER ||
        accessLevel == com.example.data.model.AccessLevel.ADMIN ||
        session.role.canManageStaff

    // Active Digital Botanical Profile modal state
    var activeFloraProfileId by remember { mutableStateOf<String?>(null) }
    var cachedOpenedFloraProfile by remember { mutableStateOf<FloraResearchProfileEntity?>(null) }
    var wildlifeLegalDoc by remember { mutableStateOf<LegalReportDocument?>(null) }

    val currentMonthName = remember {
        BiodiversityCatalogs.currentGujaratiMonth(Calendar.getInstance().get(Calendar.MONTH))
    }

    val floraProfilesByKey = remember(floraProfiles) {
        floraProfiles.associateBy {
            if (it.speciesKey.isNotBlank()) it.speciesKey
            else FloraKeyNormalizer.buildSpeciesKey(it.gujaratiName, it.scientificName)
        }
    }

    val availableFamilies = remember(floraProfiles) {
        floraProfiles
            .map { it.family.trim() }
            .filter { it.isNotBlank() && it != "અજ્ઞાત" }
            .distinct()
            .sorted()
    }

    val availableConservationStatuses = remember(floraProfiles, sightings) {
        val dynamic = (floraProfiles.map { it.iucnStatus.trim() } + sightings.map { it.conservationStatus.trim() })
            .filter { it.isNotBlank() && it != "-" && it != "અજ્ઞાત" }
        (BiodiversityCatalogs.conservationStatuses + dynamic).distinct()
    }

    val isFloraContextActive = selectedCategory?.isFlora == true || selectedCategory == null
    val hasActiveAdvancedFloraFilters =
        floraFamilyFilter != "બધા" ||
            floraTraitFilter != "બધા" ||
            floraStatusFilter != "બધા" ||
            floraFloweringFilter != "બધા" ||
            floraFruitingFilter != "બધા"

    val categoryCounts = remember(sightings) {
        BiodiversityCategory.entries.associateWith { cat ->
            sightings.count { BiodiversityCategory.safeFromCode(it.entryCategory) == cat }
        }
    }

    val floraTotalCount = remember(sightings) {
        sightings.count { BiodiversityCategory.safeFromCode(it.entryCategory).isFlora }
    }
    val faunaTotalCount = sightings.size - floraTotalCount

    val filteredRecords = remember(
        sightings,
        selectedCategory,
        beatFilter,
        monthFilter,
        searchQuery,
        floraProfilesByKey,
        floraFamilyFilter,
        floraTraitFilter,
        floraStatusFilter,
        floraFloweringFilter,
        floraFruitingFilter,
        hasActiveAdvancedFloraFilters
    ) {
        val q = searchQuery.trim()
        // First apply existing PBR category/beat/month filter; let search query also match Flora encyclopedia fields
        val base = ReportAndExportEngine.filterBiodiversityRecords(
            records = sightings,
            category = selectedCategory,
            beatFilter = beatFilter,
            monthFilter = monthFilter,
            searchQuery = ""
        )
        base.filter { record ->
            val cat = BiodiversityCategory.safeFromCode(record.entryCategory)
            val linkedProfile = if (cat.isFlora) {
                floraProfilesByKey[FloraKeyNormalizer.buildSpeciesKey(record.species, record.scientificName)]
                    ?: floraProfiles.firstOrNull { it.linkedSightingId == record.id }
            } else null

            // Match text query across legacy record + enriched botanical profile
            val matchesQuery = if (q.isBlank()) true else {
                listOf(
                    record.species,
                    record.englishName,
                    record.scientificName,
                    record.medicinalValue,
                    record.fieldIdMarks,
                    record.indirectSigns,
                    record.leavesDesc,
                    record.flowerDesc,
                    record.fruitSeedDesc,
                    record.notes,
                    record.location,
                    record.beat,
                    linkedProfile?.family.orEmpty(),
                    linkedProfile?.genus.orEmpty(),
                    linkedProfile?.localName.orEmpty(),
                    linkedProfile?.hindiName.orEmpty(),
                    linkedProfile?.sanskritName.orEmpty(),
                    linkedProfile?.englishName.orEmpty()
                ).any { it.contains(q, ignoreCase = true) }
            }

            if (!matchesQuery) return@filter false

            if (!hasActiveAdvancedFloraFilters) return@filter true
            if (!cat.isFlora) return@filter false

            val matchesFamily = floraFamilyFilter == "બધા" ||
                (linkedProfile?.family?.equals(floraFamilyFilter, ignoreCase = true) == true)

            val matchesTrait = when (floraTraitFilter) {
                "દુર્લભ" -> PbrSafetyBadge.safeFromCode(record.safetyBadge) == PbrSafetyBadge.RARE ||
                    record.conservationStatus.contains("દુર્લભ", ignoreCase = true) ||
                    linkedProfile?.rarityStatus?.contains("દુર્લભ", ignoreCase = true) == true ||
                    linkedProfile?.rarityStatus?.contains("rare", ignoreCase = true) == true
                "સ્થાનિક" -> record.conservationStatus.contains("સ્થાનિક", ignoreCase = true) ||
                    linkedProfile?.nativeStatus?.contains("સ્થાનિક", ignoreCase = true) == true ||
                    linkedProfile?.nativeStatus?.contains("native", ignoreCase = true) == true ||
                    linkedProfile?.endemicStatus?.contains("endemic", ignoreCase = true) == true ||
                    linkedProfile?.endemicStatus?.contains("સ્થાનિક", ignoreCase = true) == true
                "ઔષધીય" -> PbrSafetyBadge.safeFromCode(record.safetyBadge) == PbrSafetyBadge.MEDICINAL ||
                    record.medicinalValue.isNotBlank() ||
                    (linkedProfile?.ayurvedicUse?.isNotBlank() == true && linkedProfile.ayurvedicUse != "અજ્ઞાત") ||
                    (linkedProfile?.traditionalUse?.isNotBlank() == true && linkedProfile.traditionalUse != "અજ્ઞાત")
                else -> true
            }

            val matchesStatus = floraStatusFilter == "બધા" ||
                record.conservationStatus.contains(floraStatusFilter, ignoreCase = true) ||
                linkedProfile?.iucnStatus?.contains(floraStatusFilter, ignoreCase = true) == true

            val cal = linkedProfile?.let { FloraPhenologyCalendar.fromJson(it.phenologyJson) }
            val floweringMonthIndex = BiodiversityCatalogs.gujaratiMonths.indexOf(floraFloweringFilter) + 1
            val matchesFlowering = floraFloweringFilter == "બધા" ||
                record.floweringMonths.contains(floraFloweringFilter, ignoreCase = true) ||
                (floweringMonthIndex in 1..12 && cal?.floweringMonths?.contains(floweringMonthIndex) == true)

            val fruitingMonthIndex = BiodiversityCatalogs.gujaratiMonths.indexOf(floraFruitingFilter) + 1
            val matchesFruiting = floraFruitingFilter == "બધા" ||
                record.fruitingMonths.contains(floraFruitingFilter, ignoreCase = true) ||
                (fruitingMonthIndex in 1..12 && cal?.fruitingMonths?.contains(fruitingMonthIndex) == true)

            matchesFamily && matchesTrait && matchesStatus && matchesFlowering && matchesFruiting
        }
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            ReportAndExportEngine.writePbrBiodiversityPdfReport(
                                context = context,
                                outputStream = os,
                                records = filteredRecords,
                                categoryLabel = selectedCategory?.gujaratiTitle ?: "બધી કેટેગરી",
                                beatFilter = beatFilter,
                                monthFilter = monthFilter,
                                officerName = session.displayName.ifBlank { session.role.badgeTitle }
                            )
                        } ?: error("ફાઇલ ખોલી શકાઈ નહીં")
                    }
                }
                res.fold(
                    onSuccess = { onShowMessage("PBR PDF રજીસ્ટર સફળતાપૂર્વક સેવ થયું (${filteredRecords.size} નોંધ).") },
                    onFailure = { onShowMessage("PDF એક્સપોર્ટમાં ભૂલ: ${it.localizedMessage ?: ""}") }
                )
            }
        }
    }

    val excelExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val (headers, rows) = ReportAndExportEngine.buildPbrExcelTable(filteredRecords)
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            ReportAndExportEngine.writeXlsxReport(os, "જૈવવિવિધતા_PBR", headers, rows)
                        } ?: error("ફાઇલ ખોલી શકાઈ નહીં")
                    }
                }
                res.fold(
                    onSuccess = { onShowMessage("PBR Excel (.xlsx) ફાઇલ સફળતાપૂર્વક સેવ થઈ (${filteredRecords.size} નોંધ).") },
                    onFailure = { onShowMessage("Excel એક્સપોર્ટમાં ભૂલ: ${it.localizedMessage ?: ""}") }
                )
            }
        }
    }

    val floraEncyclopediaExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val matchingKeys = filteredRecords
                    .filter { BiodiversityCategory.safeFromCode(it.entryCategory).isFlora }
                    .map { FloraKeyNormalizer.buildSpeciesKey(it.species, it.scientificName) }
                    .toSet()
                val profilesToExport = if (hasActiveAdvancedFloraFilters || searchQuery.isNotBlank() || beatFilter != "બધા" || monthFilter != "બધા મહિના") {
                    floraProfiles.filter { it.speciesKey in matchingKeys }
                } else {
                    floraProfiles
                }.ifEmpty { floraProfiles }

                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val (headers, rows) = FloraEncyclopediaExporter.buildFloraEncyclopediaExcelTable(
                            profiles = profilesToExport,
                            observations = floraObservations,
                            photos = floraPhotos
                        )
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            ReportAndExportEngine.writeXlsxReport(os, "વૃક્ષ_જ્ઞાનકોશ_Flora", headers, rows)
                        } ?: error("ફાઇલ ખોલી શકાઈ નહીં")
                    }
                }
                res.fold(
                    onSuccess = { onShowMessage("Flora જ્ઞાનકોશ Excel (.xlsx) સેવ થઈ (${profilesToExport.size} વૃક્ષ પ્રોફાઇલ).") },
                    onFailure = { onShowMessage("Flora Excel એક્સપોર્ટમાં ભૂલ: ${it.localizedMessage ?: ""}") }
                )
            }
        }
    }

    val bottomNavInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(modifier = Modifier.fillMaxSize().background(HrmsExecBg)) {
        // 1. Unified Horizontal Scrollable Category Tabs + "બધા" Pill with accurate vector icons
        Surface(
            color = Color.White,
            shadowElevation = 1.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PbrUniformChip(
                        label = "બધા",
                        count = sightings.size,
                        iconRes = R.drawable.ic_pbr_all,
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        testTag = "cat_tab_all"
                    )
                    BiodiversityCategory.entries.forEach { cat ->
                        val count = categoryCounts[cat] ?: 0
                        PbrUniformChip(
                            label = cat.gujaratiTitle,
                            count = count,
                            iconRes = cat.uiIconRes(),
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            testTag = "cat_tab_${cat.code.lowercase()}"
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = HrmsExecBorder)
            }
        }

        // 1b. Learning Mode Toggle Strip ("શીખવાનો મોડ (Field Guide)")
        Surface(
            color = GirnarLionGoldSoft.copy(alpha = 0.45f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.MenuBook, contentDescription = null, tint = ForestDeepGreen, modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = "શીખવાનો મોડ (Field Guide)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = ForestDeepGreen
                        )
                        Text(
                            text = "નવા વનરક્ષકો માટે ફ્લેશકાર્ડ ઓળખ ગાઈડ",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF4A2B00)
                        )
                    }
                }
                Switch(
                    checked = learningModeActive,
                    onCheckedChange = { learningModeActive = it },
                    modifier = Modifier.testTag("pbr_learning_mode_toggle")
                )
            }
        }

        if (learningModeActive) {
            PbrLearningModeView(
                records = filteredRecords,
                onExitLearningMode = { learningModeActive = false },
                modifier = Modifier.weight(1f)
            )
            return@Column
        }

        // 2. Main Register Content
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 88.dp + bottomNavInset),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // VVIP Forest Green PBR Hero Banner
            item {
                Card(shape = RoundedCornerShape(18.dp)) {
                    Box(modifier = Modifier.fillMaxWidth().height(116.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.img_wildlife_banner_1796784661570),
                            contentDescription = "ગિરનાર જૈવવિવિધતા રજીસ્ટર",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(ForestDeepGreen.copy(alpha = 0.92f), ForestDeepGreen.copy(alpha = 0.55f))
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "જૈવવિવિધતા રજીસ્ટર (PBR)",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "પ્રાણીસૃષ્ટિ: $faunaTotalCount • વનસ્પતિ: $floraTotalCount • કુલ નોંધ: ${sightings.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = GirnarLionGoldSoft,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "ગુજરાત વન વિભાગ • ગિરનાર વન્યજીવ અભયારણ્ય",
                                style = MaterialTheme.typography.labelSmall,
                                color = ForestMintSoft
                            )
                        }
                    }
                }
            }

            // Primary Action Bar: + નવી નોંધ ઉમેરો, AI ઓળખ, PBR PDF, PBR Excel
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (session.role.canRecordWildlife || perms.canCreate) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    editingSighting = null
                                    formInitialCategory = selectedCategory ?: BiodiversityCategory.ANIMALS
                                    formInitialPhotoPath = ""
                                    formInitialAiObservation = null
                                    showFormDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HeaderDeepGreen,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1.35f)
                                    .heightIn(min = 48.dp)
                                    .testTag("add_wildlife_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "નવી નોંધ ઉમેરો",
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    onResetAi()
                                    showAiSheetDialog = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("open_ai_species_identifier_btn")
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("AI ઓળખ", maxLines = 1)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (filteredRecords.isEmpty()) {
                                    onShowMessage("PDF માટે કોઈ નોંધ ઉપલબ્ધ નથી.")
                                } else {
                                    pdfExportLauncher.launch("Khodiyar_PBR_${DateTimeHelper.todayIso()}.pdf")
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("export_pbr_pdf_btn")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp), tint = SosEmergencyRed)
                            Spacer(Modifier.width(4.dp))
                            Text("PBR PDF", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                if (filteredRecords.isEmpty()) {
                                    onShowMessage("Excel માટે કોઈ નોંધ ઉપલબ્ધ નથી.")
                                } else {
                                    excelExportLauncher.launch("Khodiyar_PBR_${DateTimeHelper.todayIso()}.xlsx")
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("export_pbr_excel_btn")
                        ) {
                            Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(16.dp), tint = ForestLeafGreen)
                            Spacer(Modifier.width(4.dp))
                            Text("PBR Excel", maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            wildlifeLegalDoc = LegalReportFormatter.buildWildlifeReport(
                                sightings = filteredRecords,
                                officerName = session.displayName.ifBlank { LegalReportFormatter.DEFAULT_OFFICER_NAME },
                                beatLabel = session.assignedBeat.ifBlank { LegalReportFormatter.DEFAULT_BEAT }
                            )
                        },
                        border = androidx.compose.foundation.BorderStroke(1.dp, HeaderRoyalGold),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("wildlife_legal_report_btn")
                    ) {
                        Icon(
                            Icons.Filled.Gavel,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = HeaderDeepGreen
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "કાયદાકીય અહેવાલ (A4 PDF)",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen,
                            maxLines = 1
                        )
                    }

                    if (isFloraContextActive) {
                        OutlinedButton(
                            onClick = {
                                if (floraProfiles.isEmpty()) {
                                    onShowMessage("Flora જ્ઞાનકોશ માટે પહેલા કોઈ વૃક્ષની 'વિગત જુઓ' ખોલીને પ્રોફાઇલ બનાવો.")
                                } else {
                                    floraEncyclopediaExcelLauncher.launch("Gujarat_Forest_Flora_Encyclopedia_${DateTimeHelper.todayIso()}.xlsx")
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("export_flora_encyclopedia_excel_btn")
                        ) {
                            Icon(
                                Icons.Filled.MenuBook,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = HrmsOfficialGreen
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "વૃક્ષ જ્ઞાનકોશ Excel (.xlsx) • ${floraProfiles.size} પ્રોફાઇલ",
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                color = ForestDeepGreen,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Search Box + Beat Filter + Month Filter
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GujaratiVoiceTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = "શોધો (ગુજરાતી/અંગ્રેજી/વૈજ્ઞાનિક નામ, Family, ઔષધીય ઉપયોગ)",
                        singleLine = true,
                        testTagName = "biodiversity_search_input",
                        onVoiceError = onShowMessage,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "બીટ:",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen
                        )
                        (listOf("બધા") + ForestCatalogs.beats).forEach { b ->
                            PbrUniformChip(
                                label = b,
                                selected = beatFilter == b,
                                onClick = { beatFilter = b }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "મહિનો:",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen
                        )
                        PbrUniformChip(
                            label = "બધા મહિના",
                            selected = monthFilter == "બધા મહિના",
                            onClick = { monthFilter = "બધા મહિના" }
                        )
                        PbrUniformChip(
                            label = "ચાલુ ($currentMonthName)",
                            selected = monthFilter == currentMonthName,
                            onClick = { monthFilter = currentMonthName }
                        )
                        BiodiversityCatalogs.gujaratiMonths.filter { it != currentMonthName }.forEach { m ->
                            PbrUniformChip(
                                label = m,
                                selected = monthFilter == m,
                                onClick = { monthFilter = m }
                            )
                        }
                    }

                    if (isFloraContextActive) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PbrUniformChip(
                                label = if (hasActiveAdvancedFloraFilters) "અદ્યતન વનસ્પતિ ફિલ્ટર (સક્રિય)" else "અદ્યતન વનસ્પતિ ફિલ્ટર",
                                selected = showAdvancedFloraFilters || hasActiveAdvancedFloraFilters,
                                onClick = { showAdvancedFloraFilters = !showAdvancedFloraFilters },
                                testTag = "toggle_advanced_flora_filters_btn"
                            )
                            if (hasActiveAdvancedFloraFilters) {
                                TextButton(
                                    onClick = {
                                        floraFamilyFilter = "બધા"
                                        floraTraitFilter = "બધા"
                                        floraStatusFilter = "બધા"
                                        floraFloweringFilter = "બધા"
                                        floraFruitingFilter = "બધા"
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("reset_flora_filters_btn")
                                ) {
                                    Text("રીસેટ", color = SosEmergencyRed, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        if (showAdvancedFloraFilters) {
                            Surface(
                                color = Color.White,
                                border = androidx.compose.foundation.BorderStroke(1.dp, HrmsExecBorder),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    // Trait Filter: Rare / Native / Medicinal
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("લક્ષણ:", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                                        listOf("બધા", "દુર્લભ", "સ્થાનિક", "ઔષધીય").forEach { trait ->
                                            PbrUniformChip(
                                                label = trait,
                                                selected = floraTraitFilter == trait,
                                                onClick = { floraTraitFilter = trait }
                                            )
                                        }
                                    }

                                    // Family Filter
                                    if (availableFamilies.isNotEmpty()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Family:", fontFamily = HeaderEnglishSansFamily, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                                            (listOf("બધા") + availableFamilies).forEach { fam ->
                                                PbrUniformChip(
                                                    label = fam,
                                                    selected = floraFamilyFilter == fam,
                                                    onClick = { floraFamilyFilter = fam }
                                                )
                                            }
                                        }
                                    }

                                    // Conservation Status Filter
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("સંરક્ષણ:", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                                        (listOf("બધા") + availableConservationStatuses).forEach { status ->
                                            PbrUniformChip(
                                                label = status,
                                                selected = floraStatusFilter == status,
                                                onClick = { floraStatusFilter = status }
                                            )
                                        }
                                    }

                                    // Flowering Season Filter
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("ફૂલ ઋતુ:", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                                        (listOf("બધા") + BiodiversityCatalogs.gujaratiMonths).forEach { m ->
                                            PbrUniformChip(
                                                label = m,
                                                selected = floraFloweringFilter == m,
                                                onClick = { floraFloweringFilter = m }
                                            )
                                        }
                                    }

                                    // Fruiting Season Filter
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("ફળ ઋતુ:", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                                        (listOf("બધા") + BiodiversityCatalogs.gujaratiMonths).forEach { m ->
                                            PbrUniformChip(
                                                label = m,
                                                selected = floraFruitingFilter == m,
                                                onClick = { floraFruitingFilter = m }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Results Count
            item {
                Text(
                    text = "ફિલ્ટર મુજબ નોંધ: ${filteredRecords.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (filteredRecords.isEmpty()) {
                item {
                    val emptyCat = selectedCategory
                    EmptyFieldState(
                        icon = emptyCat?.uiIcon() ?: Icons.Filled.Park,
                        title = if (emptyCat != null) "${emptyCat.gujaratiTitle} માટે કોઈ નોંધ નથી" else "કોઈ જૈવવિવિધતા નોંધ નથી",
                        subtitle = "'+ નવી નોંધ ઉમેરો' અથવા 'AI ઓળખ' વડે વૈજ્ઞાનિક નામ અને Geo-Tagged ફોટો સાથે નોંધ ઉમેરો."
                    )
                }
            } else {
                items(filteredRecords, key = { it.id }) { item ->
                    val itemCat = BiodiversityCategory.safeFromCode(item.entryCategory)
                    BiodiversityEntryCard(
                        sighting = item,
                        beatBoundaries = beatBoundaries,
                        canViewRestrictedGps = session.role.canViewRestrictedWildlifeGps || isSuperOrAdmin,
                        canVerify = perms.canApprove || isSuperOrAdmin,
                        canEdit = perms.canEditAll || isSuperOrAdmin,
                        canDelete = perms.canDelete || isSuperOrAdmin,
                        onToggleVerify = { verified -> onToggleVerify(item, verified) },
                        onEdit = {
                            editingSighting = item
                            formInitialCategory = BiodiversityCategory.safeFromCode(item.entryCategory)
                            formInitialPhotoPath = item.photoPath
                            formInitialAiObservation = null
                            showFormDialog = true
                        },
                        onViewDetails = if (itemCat.isFlora && onEnsureFloraProfile != null) {
                            {
                                onClearFloraResearchError()
                                scope.launch {
                                    runCatching { onEnsureFloraProfile(item) }
                                        .onSuccess { profile ->
                                            cachedOpenedFloraProfile = profile
                                            activeFloraProfileId = profile.id
                                        }
                                        .onFailure {
                                            onShowMessage("બોટનિકલ પ્રોફાઇલ ખોલવામાં ભૂલ: ${it.localizedMessage ?: ""}")
                                        }
                                }
                            }
                        } else null,
                        onDelete = { onDeleteSighting(item.id) }
                    )
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showFormDialog) {
        BiodiversityFormDialog(
            session = session,
            beatBoundaries = beatBoundaries,
            initialCategory = formInitialCategory,
            initialPhotoPath = formInitialPhotoPath,
            initialAiObservation = formInitialAiObservation,
            editingEntity = editingSighting,
            onIdentifyWithAi = onIdentifySpecies,
            onSaveGeminiApiKey = onSaveGeminiApiKey,
            onShowMessage = onShowMessage,
            onDismiss = {
                editingSighting = null
                showFormDialog = false
            },
            onSave = { entity ->
                onSaveSighting(entity)
                selectedCategory = BiodiversityCategory.safeFromCode(entity.entryCategory)
                editingSighting = null
                showFormDialog = false
            },
            onAddToDailyDiary = onAddToDailyDiary
        )
    }

    if (showAiSheetDialog) {
        BiodiversityAiSheetDialog(
            session = session,
            existingEntries = sightings,
            categoryHint = selectedCategory,
            aiState = aiState,
            onAnalyzePhoto = onAnalyzePhoto,
            onSaveGeminiApiKey = onSaveGeminiApiKey,
            onResetAi = onResetAi,
            onShowMessage = onShowMessage,
            onOpenFormWithAi = { path, obs ->
                showAiSheetDialog = false
                formInitialCategory = BiodiversityCategory.safeFromCode(obs.categoryCode)
                formInitialPhotoPath = path
                formInitialAiObservation = obs
                showFormDialog = true
            },
            onDismiss = { showAiSheetDialog = false }
        )
    }

    val liveActiveFloraProfile = remember(activeFloraProfileId, floraProfiles, cachedOpenedFloraProfile) {
        val targetId = activeFloraProfileId ?: return@remember null
        floraProfiles.firstOrNull { it.id == targetId }
            ?: cachedOpenedFloraProfile?.takeIf { it.id == targetId }
    }

    if (liveActiveFloraProfile != null) {
        val profilePhotos = remember(floraPhotos, liveActiveFloraProfile.id) {
            floraPhotos.filter { it.treeId == liveActiveFloraProfile.id }
        }
        val profileObservations = remember(floraObservations, liveActiveFloraProfile.id) {
            floraObservations.filter { it.treeId == liveActiveFloraProfile.id }
        }
        FloraProfileDetailDialog(
            profile = liveActiveFloraProfile,
            photos = profilePhotos,
            observations = profileObservations,
            session = session,
            isResearchLoading = isFloraResearchLoading,
            researchError = floraResearchError,
            onRunDeepResearch = { onRunFloraDeepResearch(liveActiveFloraProfile) },
            onToggleVerify = { verified -> onVerifyFloraProfile(liveActiveFloraProfile, verified) },
            onAddPhoto = onAddFloraPhoto,
            onDeletePhoto = onDeleteFloraPhoto,
            onAddObservation = onAddFloraObservation,
            onDeleteObservation = onDeleteFloraObservation,
            onShowMessage = onShowMessage,
            onDismiss = {
                onClearFloraResearchError()
                activeFloraProfileId = null
                cachedOpenedFloraProfile = null
            }
        )
    }

    wildlifeLegalDoc?.let { doc ->
        LegalReportPreviewDialog(
            document = doc,
            onDismiss = { wildlifeLegalDoc = null },
            onSaveToDiary = onAddToDailyDiary?.let { cb ->
                { text -> cb(DateTimeHelper.todayIso(), session.assignedBeat, text.take(1800), "", "") }
            },
            onShowMessage = onShowMessage
        )
    }
}
