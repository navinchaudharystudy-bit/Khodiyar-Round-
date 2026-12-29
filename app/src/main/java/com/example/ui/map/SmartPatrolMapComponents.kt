package com.example.ui.map

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.PatrolSessionEntity
import com.example.data.model.ForestCatalogs
import com.example.data.preferences.OfficerSession
import com.example.ui.components.AddToDailyDiaryToggle
import com.example.ui.components.GeoTaggedPhotoPickerRow
import com.example.ui.components.GujaratiDropdown
import com.example.ui.theme.*
import com.example.util.ActivePatrolRecoveryState
import com.example.util.GeoFenceZoneStatus
import com.example.util.LocationHelper
import com.example.util.ReportAndExportEngine
import com.example.util.SmartPatrolEngine
import com.example.util.SmartPatrolExportEngine
import com.example.util.SmartPatrolRecord
import com.example.viewmodel.ActivePatrolUiState
import java.util.Locale

private val ObservationCategories = listOf(
    "વોટર પોઈન્ટ",
    "વન્યજીવ",
    "સિંહ લોકેશન",
    "બનાવ / શંકાસ્પદ",
    "અન્ય"
)

@Composable
fun PatrolFloatingControlBar(
    session: OfficerSession,
    activePatrol: ActivePatrolUiState,
    defaultBeat: String,
    onStartPatrol: (String) -> Unit,
    onPausePatrol: () -> Unit,
    onResumePatrol: () -> Unit,
    onEndPatrol: (notes: String, addToDailyDiary: Boolean) -> Unit,
    onAddQuickObservation: (category: String, note: String, photoPath: String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedBeat by remember(defaultBeat) { mutableStateOf(defaultBeat.ifBlank { ForestCatalogs.beats.first() }) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showStopDialog by remember { mutableStateOf(false) }
    var showObsDialog by remember { mutableStateOf(false) }
    var stopNotes by remember { mutableStateOf("") }
    var addToDailyDiary by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            onStartPatrol(selectedBeat)
        } else {
            onShowMessage("પેટ્રોલિંગ માટે લોકેશન મંજૂરી જરૂરી છે.")
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (activePatrol.isTracking) ForestDeepGreen else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!activePatrol.isTracking) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.GpsFixed,
                        contentDescription = null,
                        tint = ForestLeafGreen,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "પેટ્રોલિંગ",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                GujaratiDropdown(
                    label = "પેટ્રોલિંગ બીટ પસંદ કરો",
                    selectedValue = selectedBeat,
                    options = ForestCatalogs.beats,
                    onSelected = { selectedBeat = it }
                )
                Button(
                    onClick = {
                        if (LocationHelper.hasLocationPermission(context)) {
                            onStartPatrol(selectedBeat)
                        } else {
                            showPrivacyDialog = true
                        }
                    },
                    enabled = session.role.canRunPatrolTracker,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("smart_patrol_start_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ForestLeafGreen)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Start Patrol (શરૂ કરો)", fontWeight = FontWeight.Bold)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (activePatrol.isPaused) Icons.Filled.PauseCircle else Icons.Filled.RadioButtonChecked,
                            contentDescription = null,
                            tint = if (activePatrol.isPaused) StatusWarningAmber else GirnarLionGoldSoft,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = if (activePatrol.isPaused) "વિરામ (Paused)" else "લાઇવ પેટ્રોલિંગ ચાલુ",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "${activePatrol.currentKmlName.ifBlank { activePatrol.beat }} • ${SmartPatrolEngine.formatTimerHHmmss(activePatrol.elapsedSeconds)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = { showObsDialog = true },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = GirnarLionAmber,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("smart_patrol_quick_obs_button")
                    ) {
                        Icon(Icons.Filled.AddAPhoto, contentDescription = "ઝડપી અવલોકન", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("અવલોકન", maxLines = 1)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activePatrol.isPaused) {
                        Button(
                            onClick = onResumePatrol,
                            colors = ButtonDefaults.buttonColors(containerColor = ForestLeafGreen),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("smart_patrol_resume_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ચાલુ કરો", maxLines = 1)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onPausePatrol,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("smart_patrol_pause_button")
                        ) {
                            Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("વિરામ", maxLines = 1)
                        }
                    }
                    Button(
                        onClick = { showStopDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = SosEmergencyRed),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("smart_patrol_stop_button")
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("બંધ કરો", maxLines = 1)
                    }
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("GPS લોકેશન મંજૂરી") },
            text = { Text("સ્માર્ટ પેટ્રોલિંગ, જીઓફેન્સિંગ એલર્ટ અને ઓટો-ડાયરી માટે GPS લોકેશન મંજૂરી જરૂરી છે. ટ્રેકિંગ ફક્ત તમે શરૂ કરો ત્યારે જ ચાલે છે.") },
            confirmButton = {
                Button(
                    onClick = {
                        showPrivacyDialog = false
                        permLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                    }
                ) { Text("મંજૂરી આપો") }
            },
            dismissButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("રદ કરો") }
            }
        )
    }

    if (showStopDialog) {
        AlertDialog(
            onDismissRequest = { showStopDialog = false },
            title = { Text("પેટ્રોલિંગ પૂર્ણ કરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "અંતર: ${String.format(Locale.US, "%.2f", activePatrol.distanceMeters / 1000.0)} km • સમય: ${SmartPatrolEngine.formatTimerHHmmss(activePatrol.elapsedSeconds)} • અવલોકનો: ${activePatrol.observations.size}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = stopNotes,
                        onValueChange = { stopNotes = it },
                        label = { Text("અંતિમ નોંધ (વૈકલ્પિક)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    AddToDailyDiaryToggle(
                        checked = addToDailyDiary,
                        onCheckedChange = { addToDailyDiary = it },
                        testTag = "map_patrol_add_to_diary_checkbox"
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showStopDialog = false
                        onEndPatrol(stopNotes, addToDailyDiary)
                        stopNotes = ""
                        addToDailyDiary = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SosEmergencyRed),
                    modifier = Modifier.testTag("confirm_stop_patrol_button")
                ) {
                    Text("પૂર્ણ & સેવ કરો")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStopDialog = false }) { Text("ચાલુ રાખો") }
            }
        )
    }

    if (showObsDialog) {
        QuickPatrolObservationDialog(
            session = session,
            beatName = activePatrol.currentKmlName.ifBlank { activePatrol.beat },
            latitude = activePatrol.lastCoordinate?.latitude ?: 0.0,
            longitude = activePatrol.lastCoordinate?.longitude ?: 0.0,
            onDismiss = { showObsDialog = false },
            onSave = { category, note, photoPath ->
                showObsDialog = false
                onAddQuickObservation(category, note, photoPath)
            },
            onShowMessage = onShowMessage
        )
    }
}

@Composable
fun PatrolLiveStatusCard(
    activePatrol: ActivePatrolUiState,
    onToggleLowPowerMode: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val (zoneText, zoneColor) = when (activePatrol.currentZoneStatus) {
        GeoFenceZoneStatus.INSIDE_SAFE -> "બીટની અંદર ✓" to StatusPresentGreen
        GeoFenceZoneStatus.BORDER_BUFFER_100M -> "100m બફર ઝોન!" to StatusWarningAmber
        GeoFenceZoneStatus.REVENUE_OUTSIDE -> "બીટ બહાર (રેવન્યુ)!" to SosEmergencyRed
        GeoFenceZoneStatus.NO_BOUNDARY -> "બોર્ડર લોડ નથી" to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ForestSageTint.copy(alpha = 0.65f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (activePatrol.lastAlertBanner.isNotBlank()) {
                Surface(
                    color = SosEmergencyRed,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().testTag("live_boundary_alert_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Vibration, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(
                            text = activePatrol.lastAlertBanner,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (activePatrol.integrityFlag) {
                Surface(
                    color = SosEmergencyContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().testTag("patrol_integrity_flag_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Flag, contentDescription = null, tint = SosEmergencyRed, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Integrity Flag: ${activePatrol.integrityReason.ifBlank { "શંકાસ્પદ GPS ગતિ/Mock" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SosEmergencyRed,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Primary KPIs Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiveMetricBox("ટાઇમર", SmartPatrolEngine.formatTimerHHmmss(activePatrol.elapsedSeconds), Modifier.weight(1f))
                LiveMetricBox("અંતર", "${String.format(Locale.US, "%.2f", activePatrol.distanceMeters / 1000.0)} km", Modifier.weight(1f))
                LiveMetricBox("સરેરાશ ઝડપ", "${String.format(Locale.US, "%.1f", activePatrol.avgSpeedKmh)} km/h", Modifier.weight(1f))
            }

            // Secondary Status Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(zoneText, zoneColor)
                StatusPill(
                    text = if (activePatrol.lastAccuracyMeters > 0f) "GPS ±${activePatrol.lastAccuracyMeters.toInt()}m" else "GPS શોધી રહ્યું...",
                    color = if (activePatrol.lastAccuracyMeters in 0.1f..25f) StatusPresentGreen else StatusWarningAmber
                )
                StatusPill("પોઈન્ટ્સ: ${activePatrol.smartPoints.size}", StatusWaterBlue)
                StatusPill("સ્ટે: ${activePatrol.stayPoints.size}", GirnarLionAmber)
                StatusPill("અવલોકન: ${activePatrol.observations.size}", ForestDeepGreen)
            }

            // Low-power battery mode toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.BatterySaver,
                        contentDescription = null,
                        tint = ForestDeepGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "લો-પાવર બેટરી મોડ (30m / 25s)",
                        style = MaterialTheme.typography.labelMedium,
                        color = ForestDeepGreen
                    )
                }
                Switch(
                    checked = activePatrol.lowPowerMode,
                    onCheckedChange = onToggleLowPowerMode,
                    modifier = Modifier.testTag("patrol_low_power_switch")
                )
            }
        }
    }
}

@Composable
private fun LiveMetricBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = ForestDeepGreen, maxLines = 1)
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            maxLines = 1
        )
    }
}

@Composable
fun QuickPatrolObservationDialog(
    session: OfficerSession,
    beatName: String,
    latitude: Double,
    longitude: Double,
    onDismiss: () -> Unit,
    onSave: (category: String, note: String, photoPath: String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    var category by remember { mutableStateOf(ObservationCategories.first()) }
    var note by remember { mutableStateOf("") }
    var photoPath by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ઝડપી પેટ્રોલિંગ અવલોકન") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (latitude != 0.0 || longitude != 0.0) {
                        String.format(Locale.US, "ચાલુ GPS: %.5f, %.5f", latitude, longitude)
                    } else {
                        "GPS લોકેશન આપમેળે જોડાશે"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusWaterBlue
                )
                GujaratiDropdown(
                    label = "અવલોકન પ્રકાર",
                    selectedValue = category,
                    options = ObservationCategories,
                    onSelected = { category = it }
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("નોંધ / વિગત") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                GeoTaggedPhotoPickerRow(
                    photoPath = photoPath,
                    latitude = latitude,
                    longitude = longitude,
                    beatName = beatName,
                    staffName = session.displayName.ifBlank { session.role.badgeTitle },
                    onPhotoReady = { photoPath = it },
                    onMessage = onShowMessage
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(category, note.trim().ifBlank { "$category નોંધ" }, photoPath) },
                modifier = Modifier.testTag("save_quick_observation_button")
            ) {
                Text("GPS પર પિન કરો")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો") }
        }
    )
}

@Composable
fun PatrolAutoResumeDialog(
    recovery: ActivePatrolRecoveryState,
    onResume: () -> Unit,
    onDiscard: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onResume,
        icon = { Icon(Icons.Filled.Restore, contentDescription = null, tint = ForestLeafGreen) },
        title = { Text("અધૂરું પેટ્રોલિંગ ફરી શરૂ કરો?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("અગાઉનું પેટ્રોલિંગ અચાનક બંધ થયું હતું. સુરક્ષિત બેકઅપમાંથી તે મળી આવ્યું છે:")
                Surface(
                    color = ForestSageTint.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("બીટ: ${recovery.beat}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "અંતર: ${String.format(Locale.US, "%.2f", recovery.distanceMeters / 1000.0)} km • પોઈન્ટ્સ: ${recovery.points.size}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "શરૂ સમય: ${recovery.startTime} • અવલોકનો: ${recovery.observations.size} • સ્ટે: ${recovery.stayPoints.size}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onResume,
                colors = ButtonDefaults.buttonColors(containerColor = ForestLeafGreen),
                modifier = Modifier.testTag("auto_resume_confirm_button")
            ) {
                Text("ફરી શરૂ કરો")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDiscard,
                modifier = Modifier.testTag("auto_resume_discard_button")
            ) {
                Text("કાઢી નાખો", color = SosEmergencyRed)
            }
        }
    )
}

@Composable
fun PatrolAuditDashboardSection(
    session: OfficerSession,
    patrols: List<PatrolSessionEntity>,
    beatBoundaries: List<BeatBoundaryEntity>,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var dateFilter by remember { mutableStateOf("") }
    var staffFilter by remember { mutableStateOf("") }
    var beatFilter by remember { mutableStateOf("બધા") }
    var replayRecord by remember { mutableStateOf<SmartPatrolRecord?>(null) }
    var pendingPdfRecord by remember { mutableStateOf<SmartPatrolRecord?>(null) }

    val decodedRecords = remember(patrols) {
        patrols.map { entity -> entity to SmartPatrolEngine.decodePatrolEntity(entity) }
    }

    val filtered = remember(decodedRecords, dateFilter, staffFilter, beatFilter) {
        decodedRecords.filter { (entity, rec) ->
            val matchDate = dateFilter.isBlank() || entity.date.contains(dateFilter.trim(), true) || rec.date.contains(dateFilter.trim(), true)
            val matchStaff = staffFilter.isBlank() || rec.staffName.contains(staffFilter.trim(), true)
            val matchBeat = beatFilter == "બધા" || rec.beatName.contains(beatFilter, true) || entity.beat.contains(beatFilter, true)
            matchDate && matchStaff && matchBeat
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val rec = pendingPdfRecord
        if (uri != null && rec != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    SmartPatrolExportEngine.writePatrolPdfReport(context, out, rec)
                }
                onShowMessage("સત્તાવાર પેટ્રોલિંગ PDF રિપોર્ટ સેવ થયો.")
            }.onFailure {
                onShowMessage("PDF સેવ કરવામાં ભૂલ આવી.")
            }
        }
        pendingPdfRecord = null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header & Filters
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = ForestDeepGreen)
                    Column {
                        Text(
                            text = if (session.role.canManageAllBeats) "ઓડિટ ડેશબોર્ડ (Super Admin)" else "મારા પેટ્રોલિંગ રેકોર્ડ્સ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "તારીખ, સ્ટાફ અને બીટ પ્રમાણે ફિલ્ટર • PDF, WhatsApp, GPX, KML એક્સપોર્ટ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = dateFilter,
                        onValueChange = { dateFilter = it },
                        label = { Text("તારીખ") },
                        placeholder = { Text("DD/MM/YYYY") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = staffFilter,
                        onValueChange = { staffFilter = it },
                        label = { Text("કર્મચારી") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (listOf("બધા") + ForestCatalogs.beats).forEach { b ->
                        FilterChip(
                            selected = beatFilter == b,
                            onClick = { beatFilter = b },
                            label = { Text(b) }
                        )
                    }
                }
            }
        }

        // Summary KPIs
        val totalKm = filtered.sumOf { it.second.totalDistanceKm }
        val flaggedCount = filtered.count { it.second.integrityFlag }
        val pendingCount = filtered.count { it.second.syncStatus != "synced" }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiveMetricBox("કુલ રાઉન્ડ", "${filtered.size}", Modifier.weight(1f))
            LiveMetricBox("કુલ km", String.format(Locale.US, "%.1f", totalKm), Modifier.weight(1f))
            LiveMetricBox("Flag / સિંક", "$flaggedCount / $pendingCount", Modifier.weight(1f))
        }

        if (filtered.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Text(
                    text = "ફિલ્ટર મુજબ કોઈ પેટ્રોલિંગ રેકોર્ડ મળ્યો નથી.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            filtered.forEach { (_, rec) ->
                PatrolAuditCard(
                    context = context,
                    record = rec,
                    onViewMap = { replayRecord = rec },
                    onExportPdf = {
                        pendingPdfRecord = rec
                        pdfLauncher.launch("Patrol_${rec.patrolId.take(10)}.pdf")
                    },
                    onShowMessage = onShowMessage
                )
            }
        }
    }

    replayRecord?.let { rec ->
        PatrolTrackReplayDialog(
            record = rec,
            beatBoundaries = beatBoundaries,
            onDismiss = { replayRecord = null },
            onShowMessage = onShowMessage
        )
    }
}

@Composable
private fun PatrolAuditCard(
    context: Context,
    record: SmartPatrolRecord,
    onViewMap: () -> Unit,
    onExportPdf: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val firstEntry = record.segments.firstOrNull()?.entryTime.orEmpty().ifBlank { "-" }
    val lastExit = record.segments.lastOrNull()?.exitTime.orEmpty().ifBlank { "-" }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${record.date} • ${record.beatName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${record.staffName} (${record.role.ifBlank { "વન સ્ટાફ" }})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    text = if (record.syncStatus == "synced") "Synced" else "Pending",
                    color = if (record.syncStatus == "synced") StatusPresentGreen else StatusWarningAmber
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill("$firstEntry–$lastExit", ForestDeepGreen)
                StatusPill("${String.format(Locale.US, "%.2f", record.totalDistanceKm)} km", StatusWaterBlue)
                StatusPill("${record.totalDurationMinutes} મિ.", ForestLeafGreen)
                StatusPill("ગ્રીડ: ${String.format(Locale.US, "%.0f", record.coveragePercent)}%", ForestLeafGreen)
                StatusPill("સ્ટે: ${record.stayPoints.size}", GirnarLionAmber)
                StatusPill("ફોટા: ${record.observations.size}", EarthBarkBrown)
                if (record.integrityFlag) {
                    StatusPill("🚩 Integrity Flag", SosEmergencyRed)
                }
            }

            // Primary actions: View Map + Exports
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onViewMap,
                    colors = ButtonDefaults.buttonColors(containerColor = ForestLeafGreen),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("audit_view_map_${record.patrolId}")
                ) {
                    Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("નકશો જુઓ", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onExportPdf,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        val summary = SmartPatrolExportEngine.buildPatrolWhatsAppSummary(record)
                        ReportAndExportEngine.openWhatsAppShare(context, summary)
                        onShowMessage("WhatsApp ગુજરાતી સારાંશ તૈયાર થયો.")
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("WhatsApp", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        val gpx = SmartPatrolExportEngine.buildGpxXml(record)
                        SmartPatrolExportEngine.shareExportFile(
                            context,
                            "patrol_${record.patrolId.take(10)}.gpx",
                            gpx,
                            "application/gpx+xml",
                            "GPX ટ્રેક શેર કરો"
                        ).onFailure { onShowMessage("GPX એક્સપોર્ટમાં ભૂલ આવી.") }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("GPX", maxLines = 1) }
                OutlinedButton(
                    onClick = {
                        val kml = SmartPatrolExportEngine.buildKmlXml(record)
                        SmartPatrolExportEngine.shareExportFile(
                            context,
                            "patrol_${record.patrolId.take(10)}.kml",
                            kml,
                            "application/vnd.google-earth.kml+xml",
                            "KML ટ્રેક શેર કરો"
                        ).onFailure { onShowMessage("KML એક્સપોર્ટમાં ભૂલ આવી.") }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("KML", maxLines = 1) }
            }
        }
    }
}
