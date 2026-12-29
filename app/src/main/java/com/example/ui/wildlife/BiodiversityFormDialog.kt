package com.example.ui.wildlife

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.WildlifeSightingEntity
import com.example.data.model.BiodiversityCatalogs
import com.example.data.model.BiodiversityCategory
import com.example.data.model.ForestCatalogs
import com.example.data.model.PbrSafetyBadge
import com.example.data.model.UserRole
import com.example.data.preferences.OfficerSession
import com.example.data.remote.WildlifeAiObservation
import com.example.ui.components.AddToDailyDiaryToggle
import com.example.ui.components.GujaratiVoiceTextField
import com.example.ui.components.SafeModalDialogProperties
import com.example.ui.components.safeModalBackdropPadding
import com.example.ui.components.safeCenteredModalFooterPadding
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.GeoFenceAndBoundaryEngine
import com.example.util.GeoFenceZoneStatus
import com.example.util.GujaratiPbrVoiceParser
import com.example.util.LocationHelper
import com.example.util.PhotoWatermarkHelper
import com.example.util.PhotoWatermarkMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BiodiversityFormDialog(
    session: OfficerSession,
    beatBoundaries: List<BeatBoundaryEntity>,
    initialCategory: BiodiversityCategory,
    initialPhotoPath: String = "",
    initialAiObservation: WildlifeAiObservation? = null,
    editingEntity: WildlifeSightingEntity? = null,
    onIdentifyWithAi: suspend (Bitmap, String, String) -> Result<WildlifeAiObservation>,
    onSaveGeminiApiKey: (String) -> Unit = {},
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (WildlifeSightingEntity) -> Unit,
    onAddToDailyDiary: ((date: String, beat: String, wildlifeObs: String, otherNotes: String, photoPath: String) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEditing = editingEntity != null
    var addToDailyDiary by remember { mutableStateOf(false) }

    var category by remember(editingEntity, initialAiObservation, initialCategory) {
        mutableStateOf(
            editingEntity?.let { BiodiversityCategory.safeFromCode(it.entryCategory) }
                ?: initialAiObservation?.let { BiodiversityCategory.safeFromCode(it.categoryCode) }
                ?: initialCategory
        )
    }

    val initialEntries = remember(category) { BiodiversityCatalogs.entriesFor(category) }
    var species by remember(editingEntity) {
        mutableStateOf(
            editingEntity?.species
                ?: initialAiObservation?.probableSpecies?.takeIf { it.isNotBlank() }
                ?: initialEntries.first().gujaratiName
        )
    }
    var scientificName by remember(editingEntity) {
        mutableStateOf(
            editingEntity?.scientificName
                ?: initialAiObservation?.scientificName?.takeIf { it.isNotBlank() }
                ?: initialEntries.first().scientificName
        )
    }

    // Fauna fields + custom option lists
    var maleCount by remember(editingEntity) { mutableStateOf(editingEntity?.maleCount?.toString() ?: "0") }
    var femaleCount by remember(editingEntity) { mutableStateOf(editingEntity?.femaleCount?.toString() ?: "0") }
    var cubsCount by remember(editingEntity) { mutableStateOf(editingEntity?.cubsCount?.toString() ?: "0") }
    var floraCount by remember(editingEntity) { mutableStateOf((editingEntity?.totalCount ?: 1).coerceAtLeast(1).toString()) }
    var estimatedAge by remember(editingEntity) {
        mutableStateOf(editingEntity?.estimatedAge?.takeIf { it.isNotBlank() } ?: BiodiversityCatalogs.faunaEstimatedAges.first())
    }
    var physicalCondition by remember(editingEntity) {
        mutableStateOf(editingEntity?.physicalCondition?.takeIf { it.isNotBlank() } ?: BiodiversityCatalogs.faunaPhysicalConditions.first())
    }
    var customPhysicalOptions by remember { mutableStateOf<List<String>>(emptyList()) }
    var showCustomPhysicalInput by remember { mutableStateOf(false) }
    var customPhysicalText by remember { mutableStateOf("") }

    var behaviour by remember(editingEntity) { mutableStateOf(editingEntity?.behaviour ?: initialAiObservation?.habitatAndBehaviour.orEmpty()) }
    var habitat by remember(editingEntity) { mutableStateOf(editingEntity?.habitat.orEmpty()) }
    var indirectSigns by remember(editingEntity) { mutableStateOf(editingEntity?.indirectSigns ?: initialAiObservation?.pugmarkDescription.orEmpty()) }
    var customSignOptions by remember { mutableStateOf<List<String>>(emptyList()) }
    var showCustomSignInput by remember { mutableStateOf(false) }
    var customSignText by remember { mutableStateOf("") }

    var videoPath by remember(editingEntity) { mutableStateOf(editingEntity?.videoPath.orEmpty()) }
    var restricted by remember(editingEntity) { mutableStateOf(editingEntity?.restrictedLocation ?: true) }

    // Flora fields
    var leavesDesc by remember(editingEntity) { mutableStateOf(editingEntity?.leavesDesc ?: initialAiObservation?.leavesDesc.orEmpty()) }
    var trunkBarkDesc by remember(editingEntity) { mutableStateOf(editingEntity?.trunkBarkDesc ?: initialAiObservation?.trunkBarkDesc.orEmpty()) }
    var flowerDesc by remember(editingEntity) { mutableStateOf(editingEntity?.flowerDesc ?: initialAiObservation?.flowerDesc.orEmpty()) }
    var fruitSeedDesc by remember(editingEntity) { mutableStateOf(editingEntity?.fruitSeedDesc ?: initialAiObservation?.fruitSeedDesc.orEmpty()) }
    var selectedFloweringMonths by remember(editingEntity) {
        mutableStateOf(parseCommaSelections(editingEntity?.floweringMonths ?: initialAiObservation?.floweringMonths.orEmpty()))
    }
    var selectedFruitingMonths by remember(editingEntity) {
        mutableStateOf(parseCommaSelections(editingEntity?.fruitingMonths ?: initialAiObservation?.fruitingMonths.orEmpty()))
    }
    var medicinalValue by remember(editingEntity) { mutableStateOf(editingEntity?.medicinalValue ?: initialAiObservation?.medicinalValue.orEmpty()) }
    var wildlifeUse by remember(editingEntity) { mutableStateOf(editingEntity?.wildlifeUse ?: initialAiObservation?.wildlifeUse.orEmpty()) }
    var englishName by remember(editingEntity) { mutableStateOf(editingEntity?.englishName ?: initialAiObservation?.englishName.orEmpty()) }
    var fieldIdMarks by remember(editingEntity) { mutableStateOf(editingEntity?.fieldIdMarks ?: initialAiObservation?.fieldIdMarks.orEmpty()) }
    var safetyBadge by remember(editingEntity) {
        mutableStateOf(PbrSafetyBadge.safeFromCode(editingEntity?.safetyBadge ?: initialAiObservation?.safetyBadge))
    }
    var ecologicalUse by remember(editingEntity) { mutableStateOf(editingEntity?.ecologicalUse ?: initialAiObservation?.ecologicalUse.orEmpty()) }
    var selectedSeasons by remember(editingEntity) {
        mutableStateOf(parseCommaSelections(editingEntity?.seasonality ?: initialAiObservation?.seasonality.orEmpty()))
    }
    var conservationStatus by remember(editingEntity) {
        mutableStateOf(
            editingEntity?.conservationStatus?.takeIf { it.isNotBlank() }
                ?: initialAiObservation?.conservationStatus?.takeIf { it.isNotBlank() }
                ?: "સામાન્ય"
        )
    }

    // Multi-photo paths (pipe-delimited, auto-compressed + Geo-Tag watermarked)
    var photoPath by remember(editingEntity) { mutableStateOf(editingEntity?.photoPath ?: initialPhotoPath) }
    var leafPhotoPath by remember(editingEntity) { mutableStateOf(editingEntity?.leafPhotoPath.orEmpty()) }
    var trunkPhotoPath by remember(editingEntity) { mutableStateOf(editingEntity?.trunkPhotoPath.orEmpty()) }
    var flowerPhotoPath by remember(editingEntity) { mutableStateOf(editingEntity?.flowerPhotoPath.orEmpty()) }
    var fruitPhotoPath by remember(editingEntity) { mutableStateOf(editingEntity?.fruitPhotoPath.orEmpty()) }

    // Common metadata
    var date by remember(editingEntity) { mutableStateOf(editingEntity?.date?.takeIf { it.isNotBlank() } ?: DateTimeHelper.todayIso()) }
    var time by remember(editingEntity) { mutableStateOf(editingEntity?.time?.takeIf { it.isNotBlank() } ?: DateTimeHelper.currentTime()) }
    var location by remember(editingEntity) { mutableStateOf(editingEntity?.location.orEmpty()) }
    var beat by remember(editingEntity) { mutableStateOf(editingEntity?.beat?.takeIf { it.isNotBlank() } ?: session.assignedBeat) }
    var lat by remember(editingEntity) { mutableDoubleStateOf(editingEntity?.latitude ?: 0.0) }
    var lng by remember(editingEntity) { mutableDoubleStateOf(editingEntity?.longitude ?: 0.0) }
    var observerName by remember(editingEntity) { mutableStateOf(editingEntity?.observerName?.takeIf { it.isNotBlank() } ?: session.displayName) }
    var notes by remember(editingEntity) { mutableStateOf(editingEntity?.notes.orEmpty()) }
    var aiSummary by remember(editingEntity) { mutableStateOf(editingEntity?.aiAnalysis ?: initialAiObservation?.toFormattedGujaratiSummary().orEmpty()) }

    // Built-in AI Species Identifier inside form
    val isForester = session.role == UserRole.FORESTER || session.role == UserRole.OFFICER
    var isAiAnalyzing by remember { mutableStateOf(false) }
    var pendingAiCameraFile by remember { mutableStateOf<File?>(null) }
    var showFormApiKeyBox by remember { mutableStateOf(false) }
    var formApiKeyInput by remember { mutableStateOf("") }
    var showFormApiKeyText by remember { mutableStateOf(false) }

    fun applyAiObservation(obs: WildlifeAiObservation, stampedPath: String) {
        val detectedCat = BiodiversityCategory.safeFromCode(obs.categoryCode)
        category = detectedCat
        if (obs.probableSpecies.isNotBlank()) species = obs.probableSpecies
        if (obs.englishName.isNotBlank()) englishName = obs.englishName
        if (obs.scientificName.isNotBlank()) scientificName = obs.scientificName
        if (obs.fieldIdMarks.isNotBlank()) fieldIdMarks = obs.fieldIdMarks
        if (obs.safetyBadge.isNotBlank()) safetyBadge = PbrSafetyBadge.safeFromCode(obs.safetyBadge)
        if (obs.ecologicalUse.isNotBlank()) ecologicalUse = obs.ecologicalUse
        val parsedSeasons = parseCommaSelections(obs.seasonality)
        if (parsedSeasons.isNotEmpty()) selectedSeasons = parsedSeasons
        if (obs.conservationStatus.isNotBlank()) conservationStatus = obs.conservationStatus
        if (detectedCat.isFlora) {
            if (obs.leavesDesc.isNotBlank()) leavesDesc = obs.leavesDesc
            if (obs.trunkBarkDesc.isNotBlank()) trunkBarkDesc = obs.trunkBarkDesc
            if (obs.flowerDesc.isNotBlank()) flowerDesc = obs.flowerDesc
            if (obs.fruitSeedDesc.isNotBlank()) fruitSeedDesc = obs.fruitSeedDesc
            val fl = parseCommaSelections(obs.floweringMonths)
            if (fl.isNotEmpty()) selectedFloweringMonths = fl
            val fr = parseCommaSelections(obs.fruitingMonths)
            if (fr.isNotEmpty()) selectedFruitingMonths = fr
            if (obs.medicinalValue.isNotBlank()) medicinalValue = obs.medicinalValue
            if (obs.wildlifeUse.isNotBlank()) wildlifeUse = obs.wildlifeUse
        } else {
            if (obs.habitatAndBehaviour.isNotBlank()) behaviour = obs.habitatAndBehaviour
            if (obs.pugmarkDescription.isNotBlank()) indirectSigns = obs.pugmarkDescription
            if (obs.visibleFeatures.isNotBlank() && notes.isBlank()) notes = obs.visibleFeatures
        }
        val existingPhotos = parseMultiPhotoPaths(photoPath)
        photoPath = joinMultiPhotoPaths(if (stampedPath in existingPhotos) existingPhotos else existingPhotos + stampedPath)
        aiSummary = obs.toFormattedGujaratiSummary()
    }

    val voiceAutoParseLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull().orEmpty().trim()
            if (spoken.isNotBlank()) {
                val parsed = GujaratiPbrVoiceParser.parse(spoken)
                parsed.speciesName?.let { species = it }
                parsed.englishName?.let { englishName = it }
                parsed.fieldIdMarks?.let {
                    fieldIdMarks = if (fieldIdMarks.isBlank()) it else "$fieldIdMarks; $it"
                }
                parsed.medicinalValue?.let {
                    medicinalValue = if (medicinalValue.isBlank()) it else "$medicinalValue; $it"
                }
                parsed.ecologicalUse?.let {
                    ecologicalUse = if (ecologicalUse.isBlank()) it else "$ecologicalUse; $it"
                }
                if (parsed.seasonality.isNotEmpty()) {
                    selectedSeasons = selectedSeasons + parsed.seasonality
                }
                parsed.safetyBadge?.let { safetyBadge = it }
                parsed.beat?.let { beat = it }
                parsed.extraNotes?.let {
                    notes = if (notes.isBlank()) it else "$notes\n$it"
                }
                val n = parsed.extractedFieldsCount()
                onShowMessage(
                    if (n > 0) "અવાજમાંથી $n વિગત આપમેળે ફોર્મમાં ભરાઈ ગઈ ✓"
                    else "અવાજ નોંધ 'વધારાની ફિલ્ડ નોંધ' માં ઉમેરાઈ."
                )
            }
        }
    }

    suspend fun resolveWatermarkMeta(): PhotoWatermarkMeta {
        var resolvedLat = lat
        var resolvedLng = lng
        if (resolvedLat == 0.0 && resolvedLng == 0.0 && LocationHelper.hasLocationPermission(context)) {
            LocationHelper.getCurrentLocation(context)?.let {
                resolvedLat = it.latitude
                resolvedLng = it.longitude
                lat = resolvedLat
                lng = resolvedLng
            }
        }
        return PhotoWatermarkMeta(
            date = DateTimeHelper.formatDisplayDate(date),
            time = time,
            latitude = resolvedLat,
            longitude = resolvedLng,
            beatName = beat,
            staffName = observerName.ifBlank { session.displayName }
        )
    }

    fun runAiOnSavedPath(savedPath: String) {
        scope.launch {
            isAiAnalyzing = true
            val bmp = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(savedPath) }
            if (bmp == null) {
                isAiAnalyzing = false
                onShowMessage("ફોટો વાંચવામાં ભૂલ આવી.")
                return@launch
            }
            val res = onIdentifyWithAi(bmp, category.gujaratiTitle, location)
            isAiAnalyzing = false
            res.fold(
                onSuccess = { obs ->
                    applyAiObservation(obs, savedPath)
                    onShowMessage("AI દ્વારા પ્રજાતિ ઓળખાઈ: ${obs.probableSpecies}")
                },
                onFailure = { err ->
                    val existing = parseMultiPhotoPaths(photoPath)
                    photoPath = joinMultiPhotoPaths(if (savedPath in existing) existing else existing + savedPath)
                    val msg = err.message ?: "AI ઓળખ નિષ્ફળ ગઈ."
                    if (isForester && (err is com.example.data.remote.MissingGeminiApiKeyException || msg.contains("API Key"))) {
                        showFormApiKeyBox = true
                    }
                    onShowMessage(msg)
                }
            )
        }
    }

    val aiCameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = pendingAiCameraFile
        if (ok && file != null && file.exists()) {
            isAiAnalyzing = true
            scope.launch {
                val meta = resolveWatermarkMeta()
                val stamped = withContext(Dispatchers.IO) {
                    PhotoWatermarkHelper.stampWatermarkOnExistingFile(context, file.absolutePath, meta)
                }
                if (stamped != null) runAiOnSavedPath(stamped) else isAiAnalyzing = false
            }
        }
    }

    val aiGalleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            isAiAnalyzing = true
            scope.launch {
                val meta = resolveWatermarkMeta()
                val stamped = withContext(Dispatchers.IO) {
                    PhotoWatermarkHelper.saveWatermarkedPhotoFromUri(context, uri, meta)
                }
                if (stamped != null) runAiOnSavedPath(stamped) else isAiAnalyzing = false
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            videoPath = uri.toString()
            onShowMessage("વિડિઓ સફળતાપૂર્વક જોડાયો.")
        }
    }

    val gpsPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) {
            scope.launch {
                LocationHelper.getCurrentLocation(context)?.let { lat = it.latitude; lng = it.longitude }
            }
        }
    }

    val faunaTotal = (maleCount.toIntOrNull() ?: 0) + (femaleCount.toIntOrNull() ?: 0) + (cubsCount.toIntOrNull() ?: 0)
    val geoFenceEval = remember(lat, lng, beatBoundaries, category) {
        if (category.isFauna) {
            GeoFenceAndBoundaryEngine.evaluatePointAgainstBoundaries(lat, lng, beatBoundaries)
        } else {
            com.example.util.GeoFenceEvaluation(GeoFenceZoneStatus.NO_BOUNDARY)
        }
    }

    val catalogEntries = remember(category) { BiodiversityCatalogs.entriesFor(category) }
    val catalogNames = remember(catalogEntries) { catalogEntries.map { it.gujaratiName } }
    val physicalOptions = remember(customPhysicalOptions) {
        (BiodiversityCatalogs.faunaPhysicalConditions.filter { it != "અન્ય" } + customPhysicalOptions).distinct()
    }
    val signOptions = remember(customSignOptions) {
        (BiodiversityCatalogs.faunaIndirectSigns + customSignOptions).distinct()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = SafeModalDialogProperties
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .safeModalBackdropPadding(horizontal = 10.dp, minTop = 14.dp, minBottom = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .fillMaxHeight(0.82f),
                shape = RoundedCornerShape(20.dp),
                color = HrmsExecBg,
                border = BorderStroke(1.dp, HrmsExecBorder),
                shadowElevation = 8.dp
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Official Deep Forest Green Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(HeaderDeepGreen)
                            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isEditing) "જૈવવિવિધતા રજીસ્ટર — નોંધ સુધારો" else "જૈવવિવિધતા રજીસ્ટર — નવી નોંધ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 15.5.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (category.isFlora) "વનસ્પતિ ફોર્મ (Flora • ${category.gujaratiTitle})"
                                else "પ્રાણીસૃષ્ટિ ફોર્મ (Fauna • ${category.gujaratiTitle})",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                color = HeroPillGoldBg
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(HeaderRoyalGold)
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 1. Category Selector Pills (FlowRow — zero clipping!)
                        PbrFormSectionBanner("કેટેગરી પસંદ કરો *")
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BiodiversityCategory.entries.forEach { cat ->
                                PbrUniformChip(
                                    label = cat.gujaratiTitle,
                                    iconRes = cat.uiIconRes(),
                                    selected = category == cat,
                                    onClick = {
                                        category = cat
                                        val firstEntry = BiodiversityCatalogs.entriesFor(cat).first()
                                        species = firstEntry.gujaratiName
                                        scientificName = firstEntry.scientificName
                                    }
                                )
                            }
                        }

                        // 2. Gemini AI Auto-Fill Banner
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.55f))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "AI પ્રજાતિ ઓળખ (ફોટો દ્વારા ઓટો-ફિલ)",
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 13.sp,
                                        color = HeaderDeepGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "અજાણ્યા પાન, ફૂલ, વૃક્ષ, પક્ષી, સાપ કે પ્રાણીનો ફોટો લો — AI નામ, વૈજ્ઞાનિક નામ અને પ્રાથમિક માહિતી જાતે ભરી દેશે.",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 11.5.sp,
                                    color = HrmsExecSlate
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                val (file, uri) = PhotoWatermarkHelper.createCameraCaptureFile(context)
                                                pendingAiCameraFile = file
                                                aiCameraLauncher.launch(uri)
                                            }.onFailure { onShowMessage("કેમેરા ખોલવામાં ભૂલ આવી.") }
                                        },
                                        enabled = !isAiAnalyzing,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, HeaderDeepGreen),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = HeaderDeepGreen,
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .height(40.dp)
                                            .testTag("form_ai_camera_btn")
                                    ) {
                                        Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("કેમેરા AI", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            aiGalleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        enabled = !isAiAnalyzing,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, HeaderDeepGreen),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = Color.White,
                                            contentColor = HeaderDeepGreen
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .height(40.dp)
                                            .testTag("form_ai_gallery_btn")
                                    ) {
                                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("ગેલેરી AI", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                                if (isAiAnalyzing) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = HeaderDeepGreen)
                                        Text("AI દ્વારા પ્રજાતિની ઓળખ થઈ રહી છે...", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp, color = HeaderDeepGreen)
                                    }
                                }
                                if (aiSummary.isNotBlank()) {
                                    Text(
                                        text = "⚠️ ${WildlifeAiObservation.AI_DISCLAIMER_GUJARATI}",
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF92400E),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (isForester && showFormApiKeyBox) {
                                    OutlinedTextField(
                                        value = formApiKeyInput,
                                        onValueChange = { formApiKeyInput = it },
                                        label = { Text("Gemini API Key (AIza...)") },
                                        singleLine = true,
                                        visualTransformation = if (showFormApiKeyText) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            IconButton(onClick = { showFormApiKeyText = !showFormApiKeyText }) {
                                                Icon(
                                                    imageVector = if (showFormApiKeyText) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                    contentDescription = if (showFormApiKeyText) "API Key છુપાવો" else "API Key બતાવો"
                                                )
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            if (formApiKeyInput.isNotBlank()) {
                                                onSaveGeminiApiKey(formApiKeyInput.trim())
                                                formApiKeyInput = ""
                                                showFormApiKeyText = false
                                                showFormApiKeyBox = false
                                            }
                                        },
                                        enabled = formApiKeyInput.isNotBlank(),
                                        colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Text("API Key સેવ કરો", fontFamily = GujaratiFontFamily)
                                    }
                                }
                            }
                        }

                        // 2b. Gujarati Voice-to-Text Smart Auto-Fill Button
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "gu-IN")
                                        putExtra(RecognizerIntent.EXTRA_PROMPT, "બોલો: નામ, ઓળખની ચાવી, ઔષધીય ઉપયોગ, ઋતુ, સુરક્ષા બેજ, બીટ...")
                                    }
                                    voiceAutoParseLauncher.launch(intent)
                                }.onFailure {
                                    onShowMessage("આ ફોનમાં ગુજરાતી વોઇસ ટાઇપિંગ ઉપલબ્ધ નથી.")
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HeaderDeepGreen.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.White,
                                contentColor = HeaderDeepGreen
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pbr_voice_autofill_btn")
                        ) {
                            Icon(Icons.Filled.Mic, contentDescription = "ગુજરાતી બોલીને ફોર્મ ભરો", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ગુજરાતી વોઇસ-ટુ-ફોર્મ (બોલીને વિગતો ભરો)", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                        }

                        // 3. Common Gujarati Name, English Name & Scientific Name (with + અન્ય custom input!)
                        PbrFormSectionBanner("પ્રજાતિની ઓળખ અને વૈજ્ઞાનિક નામ")
                        PbrDropdownWithCustom(
                            label = "સામાન્ય પ્રજાતિ પસંદ કરો (${category.gujaratiTitle})",
                            selectedValue = species,
                            options = catalogNames,
                            onSelected = { chosen ->
                                species = chosen
                                val sci = BiodiversityCatalogs.scientificNameFor(category, chosen)
                                if (sci.isNotBlank()) scientificName = sci
                            },
                            customInputLabel = "અન્ય પ્રજાતિનું નામ લખો",
                            testTagPrefix = "pbr_species"
                        )
                        GujaratiVoiceTextField(
                            value = species,
                            onValueChange = { species = it },
                            label = "સામાન્ય ગુજરાતી નામ *",
                            singleLine = true,
                            testTagName = "biodiversity_species_input",
                            onVoiceError = onShowMessage,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = englishName,
                            onValueChange = { englishName = it },
                            label = { Text("અંગ્રેજી નામ (English Name)", fontFamily = GujaratiFontFamily) },
                            placeholder = { Text("દા.ત. Teak / Asiatic Lion", fontFamily = HeaderEnglishSansFamily) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, focusedBorderColor = HeaderDeepGreen, unfocusedBorderColor = HrmsExecBorder),
                            modifier = Modifier.fillMaxWidth().testTag("biodiversity_english_input")
                        )
                        OutlinedTextField(
                            value = scientificName,
                            onValueChange = { scientificName = it },
                            label = { Text("વૈજ્ઞાનિક નામ (Scientific Name)", fontFamily = GujaratiFontFamily) },
                            placeholder = { Text("દા.ત. Tectona grandis / Panthera leo persica", fontFamily = HeaderEnglishSansFamily) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, focusedBorderColor = HeaderDeepGreen, unfocusedBorderColor = HrmsExecBorder),
                            modifier = Modifier.fillMaxWidth().testTag("biodiversity_scientific_input")
                        )

                        // Safety / Status Badge Selector — Strict Uniform Rule
                        PbrFormSectionBanner("સુરક્ષા / સ્થિતિ અને ઋતુ (Seasonality)")
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PbrSafetyBadge.entries.forEach { b ->
                                PbrUniformChip(
                                    label = b.gujaratiLabel,
                                    selected = safetyBadge == b,
                                    onClick = { safetyBadge = b },
                                    testTag = "pbr_badge_${b.code.lowercase()}"
                                )
                            }
                        }

                        Text("ઋતુ:", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = HeaderDeepGreen)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BiodiversityCatalogs.pbrSeasons.forEach { season ->
                                PbrUniformChip(
                                    label = season,
                                    selected = season in selectedSeasons,
                                    onClick = { selectedSeasons = toggleSetItem(selectedSeasons, season) }
                                )
                            }
                        }

                        GujaratiVoiceTextField(
                            value = fieldIdMarks,
                            onValueChange = { fieldIdMarks = it },
                            label = "ઓળખની ચાવી (Field ID Marks - પાન, છાલ, અવાજ, પગમાર્ક)",
                            minLines = 2,
                            testTagName = "biodiversity_field_id_marks",
                            onVoiceError = onShowMessage,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (category.isFlora) {
                            // ================= (A) FLORA FORM =================
                            OutlinedTextField(
                                value = floraCount,
                                onValueChange = { floraCount = it.filter(Char::isDigit) },
                                label = { Text("નોંધેલ નમૂના / વૃક્ષની સંખ્યા", fontFamily = GujaratiFontFamily) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, focusedBorderColor = HeaderDeepGreen, unfocusedBorderColor = HrmsExecBorder),
                                modifier = Modifier.fillMaxWidth()
                            )

                            PbrFormSectionBanner("ભાગોની ઓળખ (Morphology)")
                            GujaratiVoiceTextField(value = leavesDesc, onValueChange = { leavesDesc = it }, label = "પાન (Leaves - આકાર, કદ, પ્રકાર)", onVoiceError = onShowMessage, modifier = Modifier.fillMaxWidth())
                            GujaratiVoiceTextField(value = trunkBarkDesc, onValueChange = { trunkBarkDesc = it }, label = "થડ અને છાલ (Trunk & Bark - રંગ, બનાવટ)", onVoiceError = onShowMessage, modifier = Modifier.fillMaxWidth())
                            GujaratiVoiceTextField(value = flowerDesc, onValueChange = { flowerDesc = it }, label = "ફૂલ (Flower - રંગ, આકાર, ગુચ્છ)", onVoiceError = onShowMessage, modifier = Modifier.fillMaxWidth())
                            GujaratiVoiceTextField(value = fruitSeedDesc, onValueChange = { fruitSeedDesc = it }, label = "ફળ અને બીજ (Fruit & Seeds)", onVoiceError = onShowMessage, modifier = Modifier.fillMaxWidth())

                            PbrFormSectionBanner("ઋતુચક્ર (Phenology - મહિના મુજબ)")
                            Text("ફૂલ આવવાનો સમય (Flowering Season)", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = HeaderDeepGreen)
                            MonthUniformFlowRow(
                                selectedMonths = selectedFloweringMonths,
                                onToggleMonth = { m -> selectedFloweringMonths = toggleSetItem(selectedFloweringMonths, m) }
                            )
                            Text("ફળ આવવાનો સમય (Fruiting Season)", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = HeaderDeepGreen)
                            MonthUniformFlowRow(
                                selectedMonths = selectedFruitingMonths,
                                onToggleMonth = { m -> selectedFruitingMonths = toggleSetItem(selectedFruitingMonths, m) }
                            )

                            PbrFormSectionBanner("ઉપયોગિતા અને સંરક્ષણ સ્થિતિ")
                            GujaratiVoiceTextField(value = medicinalValue, onValueChange = { medicinalValue = it }, label = "ઔષધીય ઉપયોગ (Medicinal Value)", minLines = 2, onVoiceError = onShowMessage, modifier = Modifier.fillMaxWidth())
                            GujaratiVoiceTextField(value = ecologicalUse, onValueChange = { ecologicalUse = it }, label = "ઇકોલોજીકલ ઉપયોગ (પર્યાવરણ / જમીન / પરાગનયન)", minLines = 2, onVoiceError = onShowMessage, modifier = Modifier.fillMaxWidth())
                            GujaratiVoiceTextField(value = wildlifeUse, onValueChange = { wildlifeUse = it }, label = "વન્યજીવો માટે ખોરાક / આશ્રય", minLines = 2, onVoiceError = onShowMessage, modifier = Modifier.fillMaxWidth())
                            Text("સંરક્ષણ સ્થિતિ (Conservation Status)", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = HeaderDeepGreen)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BiodiversityCatalogs.conservationStatuses.forEach { st ->
                                    PbrUniformChip(
                                        label = st,
                                        selected = conservationStatus == st,
                                        onClick = { conservationStatus = st }
                                    )
                                }
                            }

                            PbrFormSectionBanner("મલ્ટી-એંગલ Geo-Tagged ફોટો અને વિડિઓ")
                            MultiAngleGeoTaggedPhotoSlot(
                                title = "૧. આખા વૃક્ષ / છોડ / વેલાનો ફોટો",
                                photoPathsRaw = photoPath,
                                lat = lat, lng = lng, beat = beat,
                                staffName = observerName.ifBlank { session.displayName },
                                onPhotosChanged = { photoPath = it }, onMessage = onShowMessage
                            )
                            MultiAngleGeoTaggedPhotoSlot(
                                title = "૨. પાન (Leaves) નો ફોટો",
                                photoPathsRaw = leafPhotoPath,
                                lat = lat, lng = lng, beat = beat,
                                staffName = observerName.ifBlank { session.displayName },
                                onPhotosChanged = { leafPhotoPath = it }, onMessage = onShowMessage
                            )
                            MultiAngleGeoTaggedPhotoSlot(
                                title = "૩. થડ / છાલ (Trunk & Bark) નો ફોટો",
                                photoPathsRaw = trunkPhotoPath,
                                lat = lat, lng = lng, beat = beat,
                                staffName = observerName.ifBlank { session.displayName },
                                onPhotosChanged = { trunkPhotoPath = it }, onMessage = onShowMessage
                            )
                            MultiAngleGeoTaggedPhotoSlot(
                                title = "૪. ફૂલ (Flower) નો ફોટો",
                                photoPathsRaw = flowerPhotoPath,
                                lat = lat, lng = lng, beat = beat,
                                staffName = observerName.ifBlank { session.displayName },
                                onPhotosChanged = { flowerPhotoPath = it }, onMessage = onShowMessage
                            )
                            MultiAngleGeoTaggedPhotoSlot(
                                title = "૫. ફળ / બીજ (Fruit & Seed) નો ફોટો",
                                photoPathsRaw = fruitPhotoPath,
                                lat = lat, lng = lng, beat = beat,
                                staffName = observerName.ifBlank { session.displayName },
                                onPhotosChanged = { fruitPhotoPath = it }, onMessage = onShowMessage
                            )
                            SingleOptionalVideoRow(
                                videoPath = videoPath,
                                onPickVideo = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                                onRemoveVideo = { videoPath = "" }
                            )
                        } else {
                            // ================= (B) FAUNA FORM =================
                            PbrFormSectionBanner("વસ્તી, ઉંમર અને શારીરિક સ્થિતિ")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = maleCount, onValueChange = { maleCount = it.filter(Char::isDigit) }, label = { Text("નર", fontFamily = GujaratiFontFamily) }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, focusedBorderColor = HeaderDeepGreen, unfocusedBorderColor = HrmsExecBorder), modifier = Modifier.weight(1f))
                                OutlinedTextField(value = femaleCount, onValueChange = { femaleCount = it.filter(Char::isDigit) }, label = { Text("માદા", fontFamily = GujaratiFontFamily) }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, focusedBorderColor = HeaderDeepGreen, unfocusedBorderColor = HrmsExecBorder), modifier = Modifier.weight(1f))
                                OutlinedTextField(value = cubsCount, onValueChange = { cubsCount = it.filter(Char::isDigit) }, label = { Text("બચ્ચાં", fontFamily = GujaratiFontFamily) }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, focusedBorderColor = HeaderDeepGreen, unfocusedBorderColor = HrmsExecBorder), modifier = Modifier.weight(1f))
                            }
                            Text(
                                text = "કુલ સંખ્યા (ઓટો): $faunaTotal",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = HeaderDeepGreen,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )

                            PbrDropdownWithCustom(
                                label = "અંદાજિત ઉંમર",
                                selectedValue = estimatedAge,
                                options = BiodiversityCatalogs.faunaEstimatedAges,
                                onSelected = { estimatedAge = it },
                                customInputLabel = "અન્ય ઉંમર વિગત લખો",
                                testTagPrefix = "pbr_age"
                            )

                            Text("શારીરિક સ્થિતિ", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = HeaderDeepGreen)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                physicalOptions.forEach { cond ->
                                    PbrUniformChip(
                                        label = cond,
                                        selected = physicalCondition == cond,
                                        onClick = {
                                            physicalCondition = cond
                                            showCustomPhysicalInput = false
                                        }
                                    )
                                }
                                PbrUniformChip(
                                    label = PBR_CUSTOM_OPTION_LABEL,
                                    selected = showCustomPhysicalInput,
                                    onClick = { showCustomPhysicalInput = !showCustomPhysicalInput },
                                    testTag = "pbr_physical_custom_chip"
                                )
                            }
                            if (showCustomPhysicalInput) {
                                PbrInlineCustomAdder(
                                    value = customPhysicalText,
                                    onValueChange = { customPhysicalText = it },
                                    placeholder = "અન્ય શારીરિક સ્થિતિ લખો",
                                    testTagPrefix = "pbr_physical",
                                    onAdd = {
                                        val trimmed = customPhysicalText.trim()
                                        if (trimmed.isNotEmpty()) {
                                            if (trimmed !in customPhysicalOptions) customPhysicalOptions = customPhysicalOptions + trimmed
                                            physicalCondition = trimmed
                                            customPhysicalText = ""
                                            showCustomPhysicalInput = false
                                        }
                                    }
                                )
                            }

                            PbrFormSectionBanner("વર્તણૂક, રહેઠાણ અને નિશાનીઓ")
                            GujaratiVoiceTextField(
                                value = behaviour,
                                onValueChange = { behaviour = it },
                                label = "વર્તણૂક (શિકાર, આરામ, પાણી પીતા, ચાલતું)",
                                testTagName = "wildlife_behaviour_input",
                                onVoiceError = onShowMessage,
                                modifier = Modifier.fillMaxWidth()
                            )
                            GujaratiVoiceTextField(
                                value = habitat,
                                onValueChange = { habitat = it },
                                label = "રહેઠાણ (ગીચ જંગલ, માળો, દર, નદી કાંઠો, ઘાસિયું મેદાન)",
                                onVoiceError = onShowMessage,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("પરોક્ષ નિશાનીઓ (Indirect Signs)", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = HeaderDeepGreen)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                signOptions.forEach { sign ->
                                    val selected = sign in parseCommaSelections(indirectSigns)
                                    PbrUniformChip(
                                        label = sign,
                                        selected = selected,
                                        onClick = {
                                            val set = toggleSetItem(parseCommaSelections(indirectSigns), sign)
                                            indirectSigns = set.joinToString(", ")
                                        }
                                    )
                                }
                                PbrUniformChip(
                                    label = PBR_CUSTOM_OPTION_LABEL,
                                    selected = showCustomSignInput,
                                    onClick = { showCustomSignInput = !showCustomSignInput },
                                    testTag = "pbr_sign_custom_chip"
                                )
                            }
                            if (showCustomSignInput) {
                                PbrInlineCustomAdder(
                                    value = customSignText,
                                    onValueChange = { customSignText = it },
                                    placeholder = "અન્ય નિશાની લખો",
                                    testTagPrefix = "pbr_sign",
                                    onAdd = {
                                        val trimmed = customSignText.trim()
                                        if (trimmed.isNotEmpty()) {
                                            if (trimmed !in customSignOptions) customSignOptions = customSignOptions + trimmed
                                            val set = parseCommaSelections(indirectSigns) + trimmed
                                            indirectSigns = set.joinToString(", ")
                                            customSignText = ""
                                            showCustomSignInput = false
                                        }
                                    }
                                )
                            }
                            GujaratiVoiceTextField(
                                value = indirectSigns,
                                onValueChange = { indirectSigns = it },
                                label = "નિશાનીઓની વિગત (પગલાં, વિષ્ટા, અવાજ, કાંચળી)",
                                onVoiceError = onShowMessage,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, HrmsExecBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                                    Checkbox(
                                        checked = restricted,
                                        onCheckedChange = { restricted = it },
                                        colors = CheckboxDefaults.colors(checkedColor = HeaderDeepGreen)
                                    )
                                    Text("સંવેદનશીલ GPS લોકેશન ગોપનીય રાખો", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, color = HrmsExecSlateDark)
                                }
                            }

                            PbrFormSectionBanner("ઉપયોગિતા (ઔષધીય / ઇકોલોજીકલ - વૈકલ્પિક)")
                            GujaratiVoiceTextField(value = medicinalValue, onValueChange = { medicinalValue = it }, label = "ઔષધીય મહત્વ (જો હોય તો)", onVoiceError = onShowMessage, modifier = Modifier.fillMaxWidth())
                            GujaratiVoiceTextField(value = ecologicalUse, onValueChange = { ecologicalUse = it }, label = "ઇકોલોજીકલ ભૂમિકા (જૈવચક્ર / શિકાર / પરાગનયન)", onVoiceError = onShowMessage, modifier = Modifier.fillMaxWidth())

                            PbrFormSectionBanner("મલ્ટી-એંગલ Geo-Tagged ફોટો અને વિડિઓ")
                            MultiAngleGeoTaggedPhotoSlot(
                                title = "૧. પૂર્ણ દ્રશ્ય (Full View)",
                                photoPathsRaw = photoPath,
                                lat = lat, lng = lng, beat = beat,
                                staffName = observerName.ifBlank { session.displayName },
                                onPhotosChanged = { photoPath = it }, onMessage = onShowMessage
                            )
                            MultiAngleGeoTaggedPhotoSlot(
                                title = "૨. ક્લોઝ-અપ / વિશેષ અંગ",
                                photoPathsRaw = leafPhotoPath,
                                lat = lat, lng = lng, beat = beat,
                                staffName = observerName.ifBlank { session.displayName },
                                onPhotosChanged = { leafPhotoPath = it }, onMessage = onShowMessage
                            )
                            MultiAngleGeoTaggedPhotoSlot(
                                title = "૩. પગમાર્ક / નિશાનીઓ (Tracks / Signs)",
                                photoPathsRaw = fruitPhotoPath,
                                lat = lat, lng = lng, beat = beat,
                                staffName = observerName.ifBlank { session.displayName },
                                onPhotosChanged = { fruitPhotoPath = it }, onMessage = onShowMessage
                            )
                            SingleOptionalVideoRow(
                                videoPath = videoPath,
                                onPickVideo = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                                onRemoveVideo = { videoPath = "" }
                            )
                        }

                        // 4. Common Location, Beat (+ custom), GPS & 100m Revenue Geo-Fence Alert
                        PbrFormSectionBanner("સ્થળ, તારીખ, બીટ અને High-Accuracy GPS")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("તારીખ", fontFamily = GujaratiFontFamily) }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, focusedBorderColor = HeaderDeepGreen, unfocusedBorderColor = HrmsExecBorder), modifier = Modifier.weight(1f))
                            OutlinedTextField(value = time, onValueChange = { time = it }, label = { Text("સમય", fontFamily = GujaratiFontFamily) }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, focusedBorderColor = HeaderDeepGreen, unfocusedBorderColor = HrmsExecBorder), modifier = Modifier.weight(1f))
                        }
                        PbrDropdownWithCustom(
                            label = "બીટ",
                            selectedValue = beat,
                            options = ForestCatalogs.beats,
                            onSelected = { beat = it },
                            customInputLabel = "અન્ય બીટનું નામ લખો",
                            testTagPrefix = "pbr_beat"
                        )
                        GujaratiVoiceTextField(
                            value = location,
                            onValueChange = { location = it },
                            label = "સ્થળ / કંપાર્ટમેન્ટ વિગત",
                            singleLine = true,
                            testTagName = "wildlife_location_input",
                            onVoiceError = onShowMessage,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedButton(
                            onClick = {
                                if (LocationHelper.hasLocationPermission(context)) {
                                    scope.launch { LocationHelper.getCurrentLocation(context)?.let { lat = it.latitude; lng = it.longitude } }
                                } else {
                                    gpsPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HeaderDeepGreen),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = HeaderDeepGreen),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("wildlife_capture_gps_btn")
                        ) {
                            Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (lat != 0.0 || lng != 0.0) "High-Accuracy GPS: ${String.format(Locale.US, "%.5f, %.5f", lat, lng)}"
                                else "લાઇવ High-Accuracy GPS કેપ્ચર કરો",
                                fontFamily = if (lat != 0.0 || lng != 0.0) HeaderEnglishSansFamily else GujaratiFontFamily,
                                fontSize = 13.sp,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }

                        if (geoFenceEval.isRevenueAlert) {
                            Surface(
                                color = SosEmergencyRed,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().testTag("wildlife_revenue_alert_box")
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Filled.WarningAmber, contentDescription = "રેવન્યુ એરિયા એલર્ટ", tint = Color.White)
                                        Text("રેવન્યુ એરિયા એલર્ટ!", fontFamily = GujaratiFontFamily, fontSize = 14.sp, color = Color.White, fontWeight = FontWeight.ExtraBold)
                                    }
                                    Text(geoFenceEval.alertMessage, fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, color = Color.White)
                                }
                            }
                        } else if (geoFenceEval.status == GeoFenceZoneStatus.INSIDE_SAFE) {
                            Surface(
                                color = ForestLeafGreen.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ForestLeafGreen.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = ForestLeafGreen, modifier = Modifier.size(16.dp))
                                    Text(geoFenceEval.alertMessage, fontFamily = GujaratiFontFamily, fontSize = 11.5.sp, color = ForestLeafGreen, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = observerName,
                            onValueChange = { observerName = it },
                            label = { Text("અવલોકનકાર / નોંધનારનું નામ *", fontFamily = GujaratiFontFamily) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, focusedBorderColor = HeaderDeepGreen, unfocusedBorderColor = HrmsExecBorder),
                            modifier = Modifier.fillMaxWidth()
                        )
                        GujaratiVoiceTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = "વધારાની ફિલ્ડ નોંધ",
                            minLines = 2,
                            testTagName = "wildlife_notes_input",
                            onVoiceError = onShowMessage,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (onAddToDailyDiary != null) {
                            AddToDailyDiaryToggle(
                                checked = addToDailyDiary,
                                onCheckedChange = { addToDailyDiary = it },
                                testTag = "pbr_add_to_diary_checkbox"
                            )
                        }
                    }

                    // Safe-Area Sticky Save / Cancel Bar
                    HorizontalDivider(thickness = 1.dp, color = HrmsExecBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.White)
                            .safeCenteredModalFooterPadding(horizontal = 14.dp, top = 10.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HrmsExecBorder),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = HrmsExecSlateDark),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("રદ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                if (species.isBlank()) {
                                    onShowMessage("કૃપા કરીને પ્રજાતિનું નામ દાખલ કરો.")
                                    return@Button
                                }
                                if (observerName.isBlank()) {
                                    onShowMessage("અવલોકનકારનું નામ જરૂરી છે.")
                                    return@Button
                                }
                                val resolvedTotal = if (category.isFlora) {
                                    (floraCount.toIntOrNull() ?: 1).coerceAtLeast(1)
                                } else {
                                    faunaTotal.coerceAtLeast(1)
                                }
                                onSave(
                                    WildlifeSightingEntity(
                                        id = editingEntity?.id.orEmpty(),
                                        ownerUid = editingEntity?.ownerUid.orEmpty(),
                                        species = species.trim(),
                                        maleCount = if (category.isFlora) 0 else (maleCount.toIntOrNull() ?: 0),
                                        femaleCount = if (category.isFlora) 0 else (femaleCount.toIntOrNull() ?: 0),
                                        cubsCount = if (category.isFlora) 0 else (cubsCount.toIntOrNull() ?: 0),
                                        totalCount = resolvedTotal,
                                        date = date,
                                        time = time,
                                        location = location.trim(),
                                        beat = beat,
                                        latitude = lat,
                                        longitude = lng,
                                        observerName = observerName.trim(),
                                        behaviour = behaviour.trim(),
                                        photoPath = photoPath,
                                        videoPath = videoPath,
                                        notes = notes.trim(),
                                        aiAnalysis = aiSummary,
                                        restrictedLocation = if (category.isFlora) false else restricted,
                                        entryCategory = category.code,
                                        scientificName = scientificName.trim(),
                                        leavesDesc = leavesDesc.trim(),
                                        trunkBarkDesc = trunkBarkDesc.trim(),
                                        flowerDesc = flowerDesc.trim(),
                                        fruitSeedDesc = fruitSeedDesc.trim(),
                                        floweringMonths = selectedFloweringMonths.joinToString(", "),
                                        fruitingMonths = selectedFruitingMonths.joinToString(", "),
                                        medicinalValue = medicinalValue.trim(),
                                        wildlifeUse = wildlifeUse.trim(),
                                        conservationStatus = conservationStatus,
                                        leafPhotoPath = leafPhotoPath,
                                        trunkPhotoPath = trunkPhotoPath,
                                        flowerPhotoPath = flowerPhotoPath,
                                        fruitPhotoPath = fruitPhotoPath,
                                        estimatedAge = if (category.isFlora) "" else estimatedAge,
                                        physicalCondition = if (category.isFlora) "" else physicalCondition,
                                        habitat = habitat.trim(),
                                        indirectSigns = indirectSigns.trim(),
                                        englishName = englishName.trim(),
                                        fieldIdMarks = fieldIdMarks.trim(),
                                        safetyBadge = safetyBadge.code,
                                        ecologicalUse = ecologicalUse.trim(),
                                        seasonality = selectedSeasons.joinToString(", "),
                                        verificationStatus = editingEntity?.verificationStatus ?: "PENDING",
                                        verifiedBy = editingEntity?.verifiedBy.orEmpty()
                                    )
                                )
                                if (addToDailyDiary) {
                                    onAddToDailyDiary?.invoke(
                                        date,
                                        beat,
                                        "${species.trim()} (સંખ્યા: $resolvedTotal)${if (location.isNotBlank()) " • ${location.trim()}" else ""}",
                                        notes.trim(),
                                        photoPath
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen, contentColor = Color.White),
                            modifier = Modifier.weight(1.4f).heightIn(min = 48.dp).testTag("save_biodiversity_btn")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("રજીસ્ટરમાં સાચવો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthUniformFlowRow(
    selectedMonths: Set<String>,
    onToggleMonth: (String) -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BiodiversityCatalogs.gujaratiMonths.forEach { month ->
            PbrUniformChip(
                label = month,
                selected = month in selectedMonths,
                onClick = { onToggleMonth(month) }
            )
        }
    }
}

@Composable
private fun SingleOptionalVideoRow(
    videoPath: String,
    onPickVideo: () -> Unit,
    onRemoveVideo: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = onPickVideo,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, HeaderDeepGreen),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (videoPath.isNotBlank()) HeaderDeepGreen.copy(alpha = 0.08f) else Color.White,
                contentColor = HeaderDeepGreen
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .height(40.dp)
        ) {
            Icon(Icons.Filled.Videocam, contentDescription = null, modifier = Modifier.size(16.dp), tint = HeaderDeepGreen)
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (videoPath.isBlank()) "વિડિઓ ઉમેરો (વૈકલ્પિક)" else "વિડિઓ ઉમેરાયો ✓",
                fontFamily = GujaratiFontFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = HeaderDeepGreen,
                maxLines = 1
            )
        }
        if (videoPath.isNotBlank()) {
            IconButton(onClick = onRemoveVideo) {
                Icon(Icons.Filled.Close, contentDescription = "વિડિઓ કાઢો", tint = SosEmergencyRed)
            }
        }
    }
}

private fun parseCommaSelections(raw: String): Set<String> =
    raw.split(",", " અને ", "|")
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .toSet()

private fun toggleSetItem(current: Set<String>, item: String): Set<String> =
    if (item in current) current - item else current + item
