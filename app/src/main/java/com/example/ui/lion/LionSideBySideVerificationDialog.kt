package com.example.ui.lion

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.LionCatalogs
import com.example.data.local.LionProfileEntity
import com.example.data.local.LionSightingEntity
import com.example.data.model.ForestCatalogs
import com.example.data.remote.LionAiDetectedSubject
import com.example.data.remote.LionAiMatchCandidate
import com.example.ui.components.GujaratiVoiceTextField
import com.example.ui.components.safeModalBackdropPadding
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.GeoFenceAndBoundaryEngine
import com.example.util.LocationHelper
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun LionSideBySideVerificationDialog(
    uploadedPhotoPath: String,
    detectedSubject: LionAiDetectedSubject,
    initialMatch: LionAiMatchCandidate?,
    allProfiles: List<LionProfileEntity>,
    beatBoundaries: List<BeatBoundaryEntity>,
    initialLat: Double,
    initialLng: Double,
    initialBeat: String,
    onConfirmSighting: (sighting: LionSightingEntity, lionName: String) -> Unit,
    onCreateNewLionFromPhoto: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedCandidateId by remember(initialMatch) {
        mutableStateOf(
            initialMatch?.id?.takeIf { id -> allProfiles.any { it.id.equals(id, ignoreCase = true) } }
                ?: allProfiles.firstOrNull()?.id.orEmpty()
        )
    }
    val referenceProfile = remember(selectedCandidateId, allProfiles) {
        allProfiles.firstOrNull { it.id.equals(selectedCandidateId, ignoreCase = true) }
    }

    var showGridOverlay by remember { mutableStateOf(true) }
    var useComparisonSlider by remember { mutableStateOf(false) }
    var sliderFraction by remember { mutableFloatStateOf(0.5f) }
    var showAlternativePicker by remember { mutableStateOf(false) }
    var showConfirmSheet by remember { mutableStateOf(false) }

    // Reference photo slot switcher
    var refPhotoIndex by remember(referenceProfile) { mutableIntStateOf(0) }
    val refPhotoList = remember(referenceProfile) {
        referenceProfile?.allPhotoPaths()?.filter { it.second.isNotBlank() }.orEmpty()
    }
    val activeRefPath = refPhotoList.getOrNull(refPhotoIndex)?.second.orEmpty()

    // Independent zoom/pan states
    var leftScale by remember { mutableFloatStateOf(1f) }
    var leftOffset by remember { mutableStateOf(Offset.Zero) }
    var rightScale by remember { mutableFloatStateOf(1f) }
    var rightOffset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = com.example.ui.components.SafeModalDialogProperties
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
                color = MaterialTheme.colorScheme.surface
            ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(color = ForestDeepGreen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "ફોરેન્સિક સરખામણી (${detectedSubject.lionLabel})",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "બંને ફોટા પર અલગથી Pinch-Zoom અને Pan કરી શકાય",
                                style = MaterialTheme.typography.labelSmall,
                                color = GirnarLionGoldSoft
                            )
                        }
                        IconButton(onClick = { showGridOverlay = !showGridOverlay }) {
                            Icon(
                                if (showGridOverlay) Icons.Filled.GridOn else Icons.Filled.GridOff,
                                contentDescription = "ગ્રીડ ઓવરલે",
                                tint = if (showGridOverlay) GirnarLionGoldSoft else Color.White
                            )
                        }
                        IconButton(onClick = {
                            leftScale = 1f; leftOffset = Offset.Zero
                            rightScale = 1f; rightOffset = Offset.Zero
                        }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "ઝૂમ રીસેટ", tint = Color.White)
                        }
                    }
                }

                // Mode Toggle: Side-by-Side vs Interactive Split Comparison Slider
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !useComparisonSlider,
                        onClick = { useComparisonSlider = false },
                        leadingIcon = { Icon(Icons.Filled.ViewColumn, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("બાજુ-બાજુ (Zoom)") },
                        modifier = Modifier.weight(1f).testTag("lion_compare_mode_side_by_side")
                    )
                    FilterChip(
                        selected = useComparisonSlider,
                        onClick = { useComparisonSlider = true },
                        leadingIcon = { Icon(Icons.Filled.Compare, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("સ્લાઇડર સરખામણી") },
                        modifier = Modifier.weight(1f).testTag("lion_compare_mode_slider")
                    )
                }

                if (useComparisonSlider) {
                    LionComparisonSliderPane(
                        newPhotoPath = uploadedPhotoPath,
                        refPhotoPath = activeRefPath,
                        refLabel = referenceProfile?.let { "${it.id} • ${it.localName}" } ?: "રેફરન્સ ફોટો નથી",
                        newLabel = "નવો ફોટો (${detectedSubject.lionLabel})",
                        fraction = sliderFraction,
                        showGrid = showGridOverlay,
                        onFractionChange = { sliderFraction = it.coerceIn(0.05f, 0.95f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                } else {
                    // Split-Screen Forensic View
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // LEFT: Newly uploaded photo
                        ZoomableForensicPane(
                            label = "નવો ફોટો (${detectedSubject.lionLabel})",
                            photoPath = uploadedPhotoPath,
                            scale = leftScale,
                            offset = leftOffset,
                            showGrid = showGridOverlay,
                            accentColor = GirnarLionAmber,
                            onTransform = { zoom, pan ->
                                leftScale = (leftScale * zoom).coerceIn(1f, 5f)
                                leftOffset = if (leftScale <= 1.01f) Offset.Zero else leftOffset + pan
                            },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )

                        // RIGHT: Database reference photo
                        ZoomableForensicPane(
                            label = referenceProfile?.let { "${it.id} • ${it.localName}" } ?: "રેફરન્સ ફોટો નથી",
                            photoPath = activeRefPath,
                            scale = rightScale,
                            offset = rightOffset,
                            showGrid = showGridOverlay,
                            accentColor = ForestLeafGreen,
                            onTransform = { zoom, pan ->
                                rightScale = (rightScale * zoom).coerceIn(1f, 5f)
                                rightOffset = if (rightScale <= 1.01f) Offset.Zero else rightOffset + pan
                            },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }

                // Switch Reference Photo Angle chips
                if (refPhotoList.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        refPhotoList.forEachIndexed { idx, (slotLabel, _) ->
                            FilterChip(
                                selected = refPhotoIndex == idx,
                                onClick = { refPhotoIndex = idx },
                                label = { Text(slotLabel, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                // Match Details Strip
                val activeMatch = detectedSubject.topMatches.firstOrNull {
                    it.id.equals(referenceProfile?.id, ignoreCase = true)
                }
                Surface(
                    color = ForestSageTint.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (activeMatch != null) {
                            Text(
                                "AI મેચ સ્કોર: ${activeMatch.confidenceScore}% • ${activeMatch.matchedFeatures}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ForestDeepGreen
                            )
                            if (activeMatch.mismatchNotes.isNotBlank()) {
                                Text(
                                    "નોંધ: ${activeMatch.mismatchNotes}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EarthBarkBrown
                                )
                            }
                        } else if (referenceProfile != null) {
                            Text(
                                "સરખામણી: ${referenceProfile.id} (${referenceProfile.localName}) • ડાબો કાન: ${LionCatalogs.formatEarNotchesGujarati(referenceProfile.leftEarNotchMap)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ForestDeepGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (detectedSubject.vetAlertRequired) {
                            Text(
                                "🩺 AI આરોગ્ય ચેતવણી: ${detectedSubject.vetAlertReason.ifBlank { detectedSubject.healthStatusAssessment }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SosEmergencyRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 3 Mandatory Forensic Verification Buttons
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        enabled = referenceProfile != null,
                        onClick = { showConfirmSheet = true },
                        colors = ButtonDefaults.buttonColors(containerColor = ForestDeepGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("lion_confirm_match_btn")
                    ) {
                        Icon(Icons.Filled.Verified, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("આ જ સિંહ છે — કન્ફર્મ કરો", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = allProfiles.isNotEmpty(),
                            onClick = { showAlternativePicker = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("lion_other_matches_btn")
                        ) {
                            Text("અન્ય મેચ વિકલ્પો જુઓ", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                        FilledTonalButton(
                            onClick = onCreateNewLionFromPhoto,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = GirnarLionGoldSoft,
                                contentColor = ForestDeepGreen
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("lion_new_id_btn")
                        ) {
                            Text("નવો/અજ્ઞાત સિંહ — નવી ID", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
        }
    }

    if (showAlternativePicker) {
        AlertDialog(
            onDismissRequest = { showAlternativePicker = false },
            title = { Text("અન્ય મેચ વિકલ્પો પસંદ કરો") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (detectedSubject.topMatches.isNotEmpty()) {
                        Text("AI ભલામણ કરેલ મેચ:", style = MaterialTheme.typography.labelMedium, color = ForestDeepGreen)
                        detectedSubject.topMatches.forEach { m ->
                            Card(
                                onClick = {
                                    selectedCandidateId = m.id
                                    refPhotoIndex = 0
                                    showAlternativePicker = false
                                },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (selectedCandidateId == m.id) ForestSageTint else MaterialTheme.colorScheme.surfaceVariant
                                )
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text("${m.id} • ${m.name} (${m.confidenceScore}%)", fontWeight = FontWeight.Bold)
                                    Text(m.gujaratiReasoning, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    }
                    Text("બધા રજીસ્ટર સિંહ:", style = MaterialTheme.typography.labelMedium, color = ForestDeepGreen)
                    allProfiles.forEach { p ->
                        TextButton(
                            onClick = {
                                selectedCandidateId = p.id
                                refPhotoIndex = 0
                                showAlternativePicker = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${p.id} • ${p.localName.ifBlank { "અનામી" }}", color = MaterialTheme.colorScheme.onSurface)
                                Text(p.coreTerritory, style = MaterialTheme.typography.labelSmall, color = ForestLeafGreen)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAlternativePicker = false }) { Text("બંધ કરો") } }
        )
    }

    if (showConfirmSheet && referenceProfile != null) {
        var beat by remember { mutableStateOf(initialBeat.ifBlank { referenceProfile.coreTerritory }) }
        var lat by remember { mutableDoubleStateOf(initialLat) }
        var lng by remember { mutableDoubleStateOf(initialLng) }
        var behaviour by remember { mutableStateOf("વિચરણ") }
        var predationType by remember { mutableStateOf("કોઈ નહીં") }
        var predationNotes by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf(detectedSubject.whiskerAndScarNotes) }
        var coSightedIds by remember { mutableStateOf(setOf<String>()) }
        var fetchingGps by remember { mutableStateOf(false) }

        val geoEval = remember(lat, lng, beatBoundaries) {
            GeoFenceAndBoundaryEngine.evaluatePointAgainstBoundaries(lat, lng, beatBoundaries)
        }
        val activeMatch = detectedSubject.topMatches.firstOrNull {
            it.id.equals(referenceProfile.id, ignoreCase = true)
        }

        AlertDialog(
            onDismissRequest = { showConfirmSheet = false },
            title = { Text("અવલોકન કન્ફર્મ કરો — ${referenceProfile.id}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (geoEval.isRevenueAlert) {
                        Surface(
                            color = SosEmergencyContainer,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = SosEmergencyRed)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "🚨 ${geoEval.alertTitle}\n${geoEval.alertMessage}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SosEmergencyRed,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // GPS Capture
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (lat != 0.0 || lng != 0.0) String.format("GPS: %.5f, %.5f", lat, lng) else "GPS મેળવેલ નથી",
                            style = MaterialTheme.typography.labelMedium,
                            color = ForestDeepGreen
                        )
                        TextButton(
                            enabled = !fetchingGps,
                            onClick = {
                                fetchingGps = true
                                scope.launch {
                                    val loc = LocationHelper.getCurrentLocation(context)
                                    fetchingGps = false
                                    if (loc != null) {
                                        lat = loc.latitude
                                        lng = loc.longitude
                                    } else {
                                        onShowMessage("GPS સિગ્નલ મળ્યું નથી.")
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (fetchingGps) "શોધ..." else "હાઈ-એક્યુરસી GPS")
                        }
                    }

                    // Beat selector
                    Text("બીટ પસંદ કરો:", style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ForestCatalogs.beats.take(3).forEach { b ->
                            FilterChip(
                                selected = beat == b,
                                onClick = { beat = b },
                                label = { Text(b) }
                            )
                        }
                    }

                    // Behaviour
                    Text("વર્તણૂક (Behaviour):", style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LionCatalogs.behaviourOptions.forEach { beh ->
                            FilterChip(
                                selected = behaviour == beh,
                                onClick = { behaviour = beh },
                                label = { Text(beh) }
                            )
                        }
                    }

                    // Predation Log
                    Text("શિકારની નોંધ (Predation Log):", style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LionCatalogs.predationOptions.forEach { pr ->
                            FilterChip(
                                selected = predationType == pr,
                                onClick = { predationType = pr },
                                label = { Text(pr) }
                            )
                        }
                    }
                    if (predationType != "કોઈ નહીં") {
                        GujaratiVoiceTextField(
                            value = predationNotes,
                            onValueChange = { predationNotes = it },
                            label = "શિકાર અંગે વધારાની નોંધ",
                            onVoiceError = onShowMessage,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Co-sighted lions
                    val others = allProfiles.filter { it.id != referenceProfile.id }
                    if (others.isNotEmpty()) {
                        Text("સાથે જોવા મળેલા અન્ય સિંહ:", style = MaterialTheme.typography.labelMedium)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            others.forEach { other ->
                                val picked = other.id in coSightedIds
                                FilterChip(
                                    selected = picked,
                                    onClick = {
                                        coSightedIds = if (picked) coSightedIds - other.id else coSightedIds + other.id
                                    },
                                    label = { Text("${other.id} ${other.localName}") }
                                )
                            }
                        }
                    }

                    GujaratiVoiceTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = "ફિલ્ડ નોંધ",
                        onVoiceError = onShowMessage,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val sighting = LionSightingEntity(
                            id = "",
                            lionId = referenceProfile.id,
                            date = DateTimeHelper.todayIso(),
                            time = DateTimeHelper.currentTime(),
                            beat = beat,
                            latitude = lat,
                            longitude = lng,
                            photoPath = uploadedPhotoPath,
                            behaviour = behaviour,
                            predationType = predationType,
                            predationNotes = predationNotes,
                            coSightedLionIdsCsv = LionCatalogs.formatCsvIds(coSightedIds),
                            healthAtSighting = detectedSubject.healthStatusAssessment,
                            vetAlertFlag = detectedSubject.vetAlertRequired,
                            aiMatchScore = activeMatch?.confidenceScore ?: 0,
                            aiMatchReasons = activeMatch?.gujaratiReasoning ?: detectedSubject.vetAlertReason,
                            notes = notes
                        )
                        showConfirmSheet = false
                        onConfirmSighting(sighting, referenceProfile.localName)
                    }
                ) {
                    Text("લોગ સેવ કરો")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmSheet = false }) { Text("રદ કરો") }
            }
        )
    }
}

@Composable
private fun ZoomableForensicPane(
    label: String,
    photoPath: String,
    scale: Float,
    offset: Offset,
    showGrid: Boolean,
    accentColor: Color,
    onTransform: (zoom: Float, pan: Offset) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .border(1.5.dp, accentColor, RoundedCornerShape(14.dp))
            .background(Color.Black)
    ) {
        Surface(color = accentColor.copy(alpha = 0.92f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    String.format("%.1fx", scale),
                    style = MaterialTheme.typography.labelSmall,
                    color = GirnarLionGoldSoft
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
                .pointerInput(photoPath) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        onTransform(zoom, pan)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (photoPath.isNotBlank() && File(photoPath).exists()) {
                AsyncImage(
                    model = File(photoPath),
                    contentDescription = label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                )
            } else {
                Text(
                    "ફોટો ઉપલબ્ધ નથી",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
            if (showGrid) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridColor = Color.White.copy(alpha = 0.42f)
                    for (i in 1..3) {
                        val x = size.width * (i / 4f)
                        val y = size.height * (i / 4f)
                        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    }
                }
            }
        }
    }
}

@Composable
private fun LionComparisonSliderPane(
    newPhotoPath: String,
    refPhotoPath: String,
    newLabel: String,
    refLabel: String,
    fraction: Float,
    showGrid: Boolean,
    onFractionChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var boxWidthPx by remember { mutableIntStateOf(1) }
    val density = LocalDensity.current

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, ForestDeepGreen, RoundedCornerShape(16.dp))
            .background(Color.Black)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onSizeChanged { size -> boxWidthPx = size.width.coerceAtLeast(1) }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val delta = dragAmount / boxWidthPx.toFloat()
                        onFractionChange(fraction + delta)
                    }
                }
        ) {
            // Base layer: Saved Reference Photo (Right side)
            if (refPhotoPath.isNotBlank() && File(refPhotoPath).exists()) {
                AsyncImage(
                    model = File(refPhotoPath),
                    contentDescription = refLabel,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    "રેફરન્સ ફોટો ઉપલબ્ધ નથી",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Clipped overlay layer: Newly uploaded Photo (Left side)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        clipRect(right = size.width * fraction) {
                            this@drawWithContent.drawContent()
                        }
                    }
            ) {
                if (newPhotoPath.isNotBlank() && File(newPhotoPath).exists()) {
                    AsyncImage(
                        model = File(newPhotoPath),
                        contentDescription = newLabel,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Optional forensic grid
            if (showGrid) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridColor = Color.White.copy(alpha = 0.28f)
                    for (i in 1..3) {
                        val x = size.width * (i / 4f)
                        val y = size.height * (i / 4f)
                        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    }
                }
            }

            // Vertical split divider line & grab handle
            val dividerX = (boxWidthPx * fraction).roundToInt()
            val handleSizePx = with(density) { 48.dp.roundToPx() }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(3.dp)
                    .offset { IntOffset(dividerX - 1, 0) }
                    .background(GirnarLionGoldSoft)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset(dividerX - handleSizePx / 2, 0) }
                    .size(48.dp)
                    .testTag("lion_comparison_slider_handle"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = ForestDeepGreen,
                    border = androidx.compose.foundation.BorderStroke(2.dp, GirnarLionGoldSoft),
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.CompareArrows,
                            contentDescription = "સરખામણી સ્લાઇડર ખસેડો",
                            tint = GirnarLionGoldSoft,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Corner labels
            Surface(
                color = GirnarLionAmber.copy(alpha = 0.9f),
                shape = RoundedCornerShape(50),
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
            ) {
                Text(
                    newLabel,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Surface(
                color = ForestLeafGreen.copy(alpha = 0.9f),
                shape = RoundedCornerShape(50),
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
            ) {
                Text(
                    refLabel,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        // Slider accessibility strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ForestDeepGreen)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("નવો", color = GirnarLionGoldSoft, style = MaterialTheme.typography.labelSmall)
            Slider(
                value = fraction,
                onValueChange = onFractionChange,
                valueRange = 0.05f..0.95f,
                colors = SliderDefaults.colors(
                    thumbColor = GirnarLionGoldSoft,
                    activeTrackColor = GirnarLionAmber,
                    inactiveTrackColor = ForestLeafGreen
                ),
                modifier = Modifier.weight(1f).testTag("lion_comparison_slider_bar")
            )
            Text("રેફરન્સ", color = ForestMintSoft, style = MaterialTheme.typography.labelSmall)
        }
    }
}
