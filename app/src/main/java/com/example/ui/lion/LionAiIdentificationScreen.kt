package com.example.ui.lion

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.LionPendingAiEntity
import com.example.data.local.LionProfileEntity
import com.example.data.local.LionSightingEntity
import com.example.data.model.ForestCatalogs
import com.example.data.remote.LionAiDetectedSubject
import com.example.data.remote.LionAiIdentificationResult
import com.example.data.remote.LionAiMatchCandidate
import com.example.ui.components.GujaratiVoiceTextField
import com.example.ui.theme.*
import com.example.util.LionImageEditorHelper
import com.example.util.LocationHelper
import com.example.util.PhotoWatermarkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun LionAiIdentificationScreen(
    isOnline: Boolean,
    allProfiles: List<LionProfileEntity>,
    beatBoundaries: List<BeatBoundaryEntity>,
    initialQueueItem: LionPendingAiEntity? = null,
    initialBeat: String = "દુબડી બીટ",
    onAnalyzeLionPhoto: suspend (android.graphics.Bitmap, String) -> Result<LionAiIdentificationResult>,
    onConfirmSighting: (LionSightingEntity, String) -> Unit,
    onCreateNewLionProfile: (photoPath: String, health: String, notes: String) -> Unit,
    onEnqueueOfflineAi: (LionPendingAiEntity) -> Unit,
    onQueueItemCompleted: (LionPendingAiEntity) -> Unit,
    onQueueItemFailed: (LionPendingAiEntity, String) -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var photoPath by remember(initialQueueItem) { mutableStateOf(initialQueueItem?.photoPath.orEmpty()) }
    var brightnessUsed by remember(initialQueueItem) { mutableFloatStateOf(initialQueueItem?.brightness ?: 0f) }
    var contrastUsed by remember(initialQueueItem) { mutableFloatStateOf(initialQueueItem?.contrast ?: 1f) }
    var beat by remember(initialQueueItem) { mutableStateOf(initialQueueItem?.beat ?: initialBeat) }
    var lat by remember(initialQueueItem) { mutableDoubleStateOf(initialQueueItem?.latitude ?: 0.0) }
    var lng by remember(initialQueueItem) { mutableDoubleStateOf(initialQueueItem?.longitude ?: 0.0) }
    var fieldNotes by remember(initialQueueItem) { mutableStateOf(initialQueueItem?.notes.orEmpty()) }

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var showCropDialog by remember { mutableStateOf(false) }

    var isAnalyzing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var aiResult by remember { mutableStateOf<LionAiIdentificationResult?>(null) }
    var selectedLionTab by remember { mutableIntStateOf(0) }

    var verificationTarget by remember { mutableStateOf<Pair<LionAiDetectedSubject, LionAiMatchCandidate?>?>(null) }

    fun autoFetchGps() {
        scope.launch {
            val loc = LocationHelper.getCurrentLocation(context)
            if (loc != null) {
                lat = loc.latitude
                lng = loc.longitude
            }
        }
    }

    LaunchedEffect(Unit) {
        if (lat == 0.0 && lng == 0.0) autoFetchGps()
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    LionImageEditorHelper.compressAndSaveFromUri(context, uri)
                }
                if (saved != null) {
                    photoPath = saved
                    aiResult = null
                    errorMessage = null
                    showCropDialog = true
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    LionImageEditorHelper.compressAndSaveFromUri(context, uri)
                }
                if (saved != null) {
                    photoPath = saved
                    aiResult = null
                    errorMessage = null
                    showCropDialog = true
                }
            }
        }
    }

    fun runAiAnalysis() {
        if (photoPath.isBlank()) {
            onShowMessage("પહેલા સિંહનો ફોટો પસંદ કરો.")
            return
        }
        isAnalyzing = true
        errorMessage = null
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                LionImageEditorHelper.decodeScaledBitmapFromFile(photoPath, maxDim = 1280)
            }
            if (bmp == null) {
                isAnalyzing = false
                errorMessage = "ફોટો વાંચવામાં ભૂલ આવી."
                return@launch
            }
            val result = onAnalyzeLionPhoto(bmp, fieldNotes)
            bmp.recycle()
            isAnalyzing = false
            result.fold(
                onSuccess = { res ->
                    aiResult = res
                    selectedLionTab = 0
                    if (initialQueueItem != null) {
                        onQueueItemCompleted(initialQueueItem)
                    }
                },
                onFailure = { e ->
                    val msg = e.localizedMessage ?: "AI વિશ્લેષણમાં ભૂલ આવી."
                    errorMessage = msg
                    if (initialQueueItem != null) {
                        onQueueItemFailed(initialQueueItem, msg)
                    }
                }
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Header
        Surface(color = ForestDeepGreen) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "પાછા જાઓ", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "મલ્ટી-લાયન AI ઓળખ એન્જિન",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "કાનના કટ • મૂછના ટપકાં • આરોગ્ય ચેતવણી (gemini-3.5-flash-lite)",
                        style = MaterialTheme.typography.labelSmall,
                        color = GirnarLionGoldSoft
                    )
                }
                if (!isOnline) {
                    Surface(color = StatusWarningAmber, shape = RoundedCornerShape(50)) {
                        Text(
                            "ઓફલાઇન",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Photo Capture / Preview Box
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.08f))
                            .border(1.dp, ForestLeafGreen.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (photoPath.isNotBlank() && File(photoPath).exists()) {
                            AsyncImage(
                                model = File(photoPath),
                                contentDescription = "સિંહ ફોટો",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Pets, contentDescription = null, tint = ForestLeafGreen, modifier = Modifier.size(44.dp))
                                Spacer(Modifier.height(6.dp))
                                Text("સિંહનો ચહેરો/કાન દેખાય તેવો ફોટો પસંદ કરો", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val (_, uri) = PhotoWatermarkHelper.createCameraCaptureFile(context)
                                pendingCameraUri = uri
                                cameraLauncher.launch(uri)
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("કેમેરા")
                        }
                        FilledTonalButton(
                            onClick = {
                                galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ગેલેરી")
                        }
                        if (photoPath.isNotBlank()) {
                            OutlinedButton(
                                onClick = { showCropDialog = true },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Filled.AutoFixHigh, contentDescription = "ક્રોપ અને એન્હાન્સ")
                            }
                        }
                    }

                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ForestCatalogs.beats.take(3).forEach { b ->
                            FilterChip(selected = beat == b, onClick = { beat = b }, label = { Text(b) })
                        }
                    }

                    GujaratiVoiceTextField(
                        value = fieldNotes,
                        onValueChange = { fieldNotes = it },
                        label = "વધારાની ફિલ્ડ નોંધ (ઉદા. ડાબા કાનમાં V-કટ, લંગડાતું)",
                        onVoiceError = onShowMessage,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = photoPath.isNotBlank() && !isAnalyzing,
                            onClick = { runAiAnalysis() },
                            colors = ButtonDefaults.buttonColors(containerColor = ForestDeepGreen),
                            modifier = Modifier.weight(1.35f).height(48.dp).testTag("run_lion_ai_btn")
                        ) {
                            if (isAnalyzing) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("AI વિશ્લેષણ ચાલુ...")
                            } else {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = GirnarLionGoldSoft)
                                Spacer(Modifier.width(6.dp))
                                Text("AI ઓળખ કરો", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (!isOnline || errorMessage != null) {
                            OutlinedButton(
                                enabled = photoPath.isNotBlank(),
                                onClick = {
                                    onEnqueueOfflineAi(
                                        LionPendingAiEntity(
                                            id = "",
                                            photoPath = photoPath,
                                            latitude = lat,
                                            longitude = lng,
                                            beat = beat,
                                            notes = fieldNotes,
                                            brightness = brightnessUsed,
                                            contrast = contrastUsed
                                        )
                                    )
                                    onBack()
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("save_offline_lion_ai_btn")
                            ) {
                                Icon(Icons.Filled.CloudQueue, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ઓફલાઇન ક્યૂ", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Error Card
            if (errorMessage != null) {
                Surface(color = SosEmergencyContainer, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("AI વિશ્લેષણ નિષ્ફળ", color = SosEmergencyRed, fontWeight = FontWeight.Bold)
                        Text(errorMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Color(0xFF690005))
                        Text(
                            "નેટવર્ક ન હોય તો 'ઓફલાઇન ક્યૂ' બટનથી 'Pending AI Analysis' માં સેવ કરી શકો છો.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForestDeepGreen
                        )
                    }
                }
            }

            // Multi-Lion AI Result Section
            val res = aiResult
            if (res != null) {
                Surface(
                    color = ForestSageTint,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "ઓળખાયેલા સિંહ: ${res.detectedLionsCount}",
                            style = MaterialTheme.typography.titleSmall,
                            color = ForestDeepGreen,
                            fontWeight = FontWeight.Bold
                        )
                        Text(res.overallSummaryGujarati, style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (res.lions.isNotEmpty()) {
                    // Multi-Lion Tabs (સિંહ #1, સિંહ #2...)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        res.lions.forEachIndexed { idx, subj ->
                            FilterChip(
                                selected = selectedLionTab == idx,
                                onClick = { selectedLionTab = idx },
                                label = { Text(subj.lionLabel, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (subj.vetAlertRequired) SosEmergencyRed else ForestDeepGreen,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    val activeSubject = res.lions.getOrNull(selectedLionTab) ?: res.lions.first()

                    // Red AI Veterinary Alert Card
                    if (activeSubject.vetAlertRequired) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SosEmergencyContainer),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().testTag("lion_vet_alert_card")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.MedicalServices, contentDescription = null, tint = SosEmergencyRed, modifier = Modifier.size(30.dp))
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        "AI આરોગ્ય ચેતવણી (Veterinary Alert)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = SosEmergencyRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "સ્થિતિ: ${activeSubject.healthStatusAssessment}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SosEmergencyRed
                                    )
                                    if (activeSubject.vetAlertReason.isNotBlank()) {
                                        Text(
                                            activeSubject.vetAlertReason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF690005)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Detected Biometric Traits Card
                    Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${activeSubject.lionLabel} — બાયોમેટ્રિક તારણો", style = MaterialTheme.typography.titleSmall, color = ForestDeepGreen, fontWeight = FontWeight.Bold)
                            Text("• કાનના કટ: ${activeSubject.earNotchesDetected}", style = MaterialTheme.typography.bodySmall)
                            if (activeSubject.whiskerAndScarNotes.isNotBlank()) {
                                Text("• મૂછ/ડાઘ/કેશવાળી: ${activeSubject.whiskerAndScarNotes}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                "• તંદુરસ્તી: ${activeSubject.healthStatusAssessment}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (activeSubject.vetAlertRequired) SosEmergencyRed else ForestLeafGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Top Matches List
                    if (activeSubject.topMatches.isNotEmpty()) {
                        Text("શ્રેષ્ઠ મેચ (Side-by-Side ચકાસણી કરો):", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        activeSubject.topMatches.forEach { match ->
                            Card(
                                onClick = { verificationTarget = activeSubject to match },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${match.id} • ${match.name.ifBlank { "અનામી" }}", fontWeight = FontWeight.Bold, color = ForestDeepGreen)
                                        Surface(
                                            color = if (match.confidenceScore >= 70) ForestLeafGreen else GirnarLionAmber,
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                "${match.confidenceScore}%",
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text("મેળ ખાતી વિગતો: ${match.matchedFeatures}", style = MaterialTheme.typography.bodySmall)
                                    Text(match.gujaratiReasoning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (match.mismatchNotes.isNotBlank()) {
                                        Text("તફાવત/નોંધ: ${match.mismatchNotes}", style = MaterialTheme.typography.labelSmall, color = EarthBarkBrown)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        Text("Side-by-Side સરખાવો →", style = MaterialTheme.typography.labelMedium, color = ForestLeafGreen, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Direct Buttons even when no matches exist
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (allProfiles.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { verificationTarget = activeSubject to activeSubject.topMatches.firstOrNull() },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("સરખામણી ખોલો")
                            }
                        }
                        Button(
                            onClick = {
                                onCreateNewLionProfile(
                                    photoPath,
                                    activeSubject.healthStatusAssessment,
                                    listOf(activeSubject.earNotchesDetected, activeSubject.whiskerAndScarNotes, activeSubject.vetAlertReason)
                                        .filter { it.isNotBlank() }
                                        .joinToString("\n")
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = GirnarLionAmber),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("નવી ID બનાવો", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }

    if (showCropDialog && photoPath.isNotBlank()) {
        LionImageEnhanceCropDialog(
            sourcePath = photoPath,
            onDismiss = { showCropDialog = false },
            onApplied = { editedPath, b, c ->
                photoPath = editedPath
                brightnessUsed = b
                contrastUsed = c
                showCropDialog = false
            }
        )
    }

    verificationTarget?.let { (subject, match) ->
        LionSideBySideVerificationDialog(
            uploadedPhotoPath = photoPath,
            detectedSubject = subject,
            initialMatch = match,
            allProfiles = allProfiles,
            beatBoundaries = beatBoundaries,
            initialLat = lat,
            initialLng = lng,
            initialBeat = beat,
            onConfirmSighting = { sighting, lionName ->
                verificationTarget = null
                onConfirmSighting(sighting, lionName)
                onBack()
            },
            onCreateNewLionFromPhoto = {
                verificationTarget = null
                onCreateNewLionProfile(
                    photoPath,
                    subject.healthStatusAssessment,
                    listOf(subject.earNotchesDetected, subject.whiskerAndScarNotes)
                        .filter { it.isNotBlank() }
                        .joinToString("\n")
                )
            },
            onShowMessage = onShowMessage,
            onDismiss = { verificationTarget = null }
        )
    }
}
