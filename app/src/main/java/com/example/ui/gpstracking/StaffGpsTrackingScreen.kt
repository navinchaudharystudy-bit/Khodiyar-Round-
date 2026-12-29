package com.example.ui.gpstracking

import com.example.ui.components.CollapsibleScrollHeaderLayout

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.DisposableEffect
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.heightIn
import com.example.service.StaffGpsTrackingService
import com.example.ui.map.GisMapLayer
import com.example.ui.theme.HrmsExecBg
import com.example.ui.theme.HrmsExecBorder
import com.example.ui.theme.HrmsExecGold
import com.example.ui.theme.HrmsExecGoldSoft
import com.example.ui.theme.HrmsExecPrimary
import com.example.ui.theme.HrmsExecRoseBg
import com.example.ui.theme.HrmsExecRoseText
import com.example.ui.theme.HrmsExecSlate
import com.example.ui.theme.HrmsExecSlateDark
import com.example.ui.theme.HrmsExecSurface
import com.example.util.StaffGpsAnalyticsEngine
import com.example.util.StaffGpsExportEngine
import com.example.viewmodel.GpsTimeRangePreset
import com.example.viewmodel.StaffGpsViewModel

@Composable
fun StaffGpsTrackingScreen(
    viewModel: StaffGpsViewModel,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val isAdmin = viewModel.isAdminOrForester

    val tabs = remember(isAdmin) {
        if (isAdmin) listOf("લાઇવ GPS", "નકશો અને પ્લેબેક", "રિપોર્ટ/એક્સપોર્ટ", "મારું GPS")
        else listOf("GPS ટ્રેકિંગ સ્થિતિ", "મારો રૂટ નકશો")
    }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showConsentDialog by remember { mutableStateOf(false) }
    var showConfigDialog by remember { mutableStateOf(false) }
    var showManualReportDialog by remember { mutableStateOf(false) }

    val kpi by viewModel.kpi.collectAsStateWithLifecycle()
    val statuses by viewModel.allStatuses.collectAsStateWithLifecycle()
    val myStatus by viewModel.myStatus.collectAsStateWithLifecycle()
    val employees by viewModel.employees.collectAsStateWithLifecycle()
    val boundaries by viewModel.boundaries.collectAsStateWithLifecycle()
    val pillars by viewModel.pillars.collectAsStateWithLifecycle()
    val locations by viewModel.filteredLocations.collectAsStateWithLifecycle()
    val allRangeLocations by viewModel.rangeLocations.collectAsStateWithLifecycle()
    val stoppages by viewModel.stoppages.collectAsStateWithLifecycle()
    val outOfBeatAlerts by viewModel.outOfBeatAlerts.collectAsStateWithLifecycle()
    val reports by viewModel.reports.collectAsStateWithLifecycle()
    val selectedPreset by viewModel.selectedPreset.collectAsStateWithLifecycle()
    val selectedStaffId by viewModel.selectedStaffFilterId.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val playbackSpeed by viewModel.playbackSpeed.collectAsStateWithLifecycle()
    val playbackIndex by viewModel.playbackIndex.collectAsStateWithLifecycle()
    val remoteConfig by viewModel.remoteConfig.collectAsStateWithLifecycle()
    val trackingEnabled by viewModel.trackingEnabled.collectAsStateWithLifecycle()
    val lastAlertReason by viewModel.lastAlertReason.collectAsStateWithLifecycle()
    val myPending by viewModel.myPendingCount.collectAsStateWithLifecycle()
    val mySynced by viewModel.mySyncedCount.collectAsStateWithLifecycle()
    val myFailed by viewModel.myFailedCount.collectAsStateWithLifecycle()
    val isForcingGpsLock by viewModel.isForcingGpsLock.collectAsStateWithLifecycle()
    val forceLockProgress by viewModel.forceLockProgressText.collectAsStateWithLifecycle()
    val signalSource by viewModel.signalSource.collectAsStateWithLifecycle()
    val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()

    LaunchedEffect(statusMsg) {
        statusMsg?.let {
            onShowMessage(it)
            viewModel.clearMessage()
        }
    }

    val fgPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            showConsentDialog = true
        } else {
            onShowMessage("ટ્રેકિંગ શરૂ કરવા માટે લોકેશન પરવાનગી જરૂરી છે.")
        }
    }

    val bgPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onShowMessage(
            if (granted) "24x7 બેકગ્રાઉન્ડ લોકેશન પરવાનગી મળી ગઈ."
            else "બેકગ્રાઉન્ડ લોકેશન માટે સેટિંગ્સમાંથી 'હંમેશા મંજૂર કરો' પસંદ કરો."
        )
    }

    val phoneMap = remember(employees) {
        employees.associate { it.id to it.mobileNumber }
    }

    CollapsibleScrollHeaderLayout(
        resetKey = selectedTab,
        modifier = Modifier
            .fillMaxSize()
            .background(HrmsExecBg),
        header = {
        // Executive Header Bar
        Surface(color = HrmsExecPrimary, shadowElevation = 4.dp) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("gps_tracking_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "પાછા જાઓ",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SMART STAFF GPS TRACKING",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "ખોડિયાર રાઉન્ડ • 24x7 લાઇવ ટ્રેકિંગ અને રિપોર્ટ",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFDCEBE3)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.syncNow() },
                        modifier = Modifier.testTag("gps_refresh_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "રિફ્રેશ અને સિંક", tint = Color.White)
                    }
                    if (isAdmin) {
                        IconButton(
                            onClick = { showConfigDialog = true },
                            modifier = Modifier.testTag("gps_admin_config_button")
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = "ટ્રેકિંગ સેટિંગ્સ", tint = HrmsExecGold)
                        }
                    }
                }
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = HrmsExecPrimary,
                    contentColor = Color.White,
                    edgePadding = 8.dp
                ) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = {
                                Text(
                                    text = title,
                                    fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selectedTab == idx) HrmsExecGold else Color(0xFFE2EDE7),
                                    fontSize = 13.sp
                                )
                            }
                        )
                    }
                }
            }
        }
        },
        content = {
        // Body Content
        when {
            isAdmin && selectedTab == 0 -> AdminLiveDashboardTab(
                kpi = kpi,
                statuses = statuses,
                allRangeLocations = allRangeLocations,
                phoneMap = phoneMap,
                onSelectStaffOnMap = { staffId ->
                    viewModel.selectStaffFilter(staffId)
                    selectedTab = 1
                },
                onOpenMapTab = { selectedTab = 1 },
                onOpenReportsTab = { selectedTab = 2 }
            )

            (isAdmin && selectedTab == 1) || (!isAdmin && selectedTab == 1) -> MapAndPlaybackTab(
                statuses = statuses,
                locations = locations,
                boundaries = boundaries,
                pillars = pillars,
                stoppages = stoppages,
                outOfBeatAlerts = outOfBeatAlerts,
                selectedPreset = selectedPreset,
                selectedStaffId = selectedStaffId,
                isPlaying = isPlaying,
                playbackSpeed = playbackSpeed,
                playbackIndex = playbackIndex,
                onSelectPreset = viewModel::selectPreset,
                onSelectStaff = viewModel::selectStaffFilter,
                onTogglePlay = viewModel::togglePlayPause,
                onCycleSpeed = viewModel::cyclePlaybackSpeed,
                onSeek = viewModel::setPlaybackIndex
            )

            isAdmin && selectedTab == 2 -> ReportsAndExportTab(
                reports = reports,
                locations = allRangeLocations,
                officerName = viewModel.staffName,
                onOpenManualDialog = { showManualReportDialog = true },
                onShowMessage = onShowMessage
            )

            else -> StaffStatusConsentTab(
                staffName = viewModel.staffName,
                designation = viewModel.designation,
                beatId = viewModel.assignedBeat,
                trackingEnabled = trackingEnabled,
                lastAlertReason = lastAlertReason,
                myStatus = myStatus,
                pendingCount = myPending,
                syncedCount = mySynced,
                failedCount = myFailed,
                intervalSeconds = (remoteConfig.intervalMs / 1000L).toInt(),
                onStartClick = {
                    if (!StaffGpsTrackingService.hasForegroundLocationPermission(context)) {
                        val perms = mutableListOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            perms.add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        fgPermLauncher.launch(perms.toTypedArray())
                    } else {
                        showConsentDialog = true
                    }
                },
                onPauseClick = { viewModel.pauseTracking() },
                onRequestBackgroundPerm = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        bgPermLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    } else {
                        onShowMessage("આ Android વર્ઝન માટે અલગ બેકગ્રાઉન્ડ પરવાનગી જરૂરી નથી.")
                    }
                },
                onRequestBatteryOptimization = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        runCatching {
                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        }.onFailure {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        }
                    }
                },
                onSyncNow = { viewModel.syncNow() },
                signalSource = signalSource,
                isForcingGpsLock = isForcingGpsLock,
                forceLockProgress = forceLockProgress,
                onForceGpsLock = {
                    if (!StaffGpsTrackingService.hasForegroundLocationPermission(context)) {
                        val perms = mutableListOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            perms.add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        fgPermLauncher.launch(perms.toTypedArray())
                    } else {
                        viewModel.forceGpsLock()
                    }
                },
                onShowMessage = onShowMessage,
                onRefreshPrefs = { viewModel.refreshLocalPrefs() }
            )
        }
        }
    )

    if (showConsentDialog) {
        GpsConsentDialog(
            onAccept = {
                showConsentDialog = false
                viewModel.enableTrackingWithConsent()
            },
            onDismiss = { showConsentDialog = false }
        )
    }

    if (showConfigDialog) {
        GpsAdminConfigDialog(
            current = remoteConfig,
            onSave = viewModel::saveAdminConfig,
            onDismiss = { showConfigDialog = false }
        )
    }

    if (showManualReportDialog) {
        ManualGpsReportDialog(
            employees = employees,
            statuses = statuses,
            onGenerate = { scope, sid, name, desig, beat, hoursBack ->
                val end = System.currentTimeMillis()
                val start = end - hoursBack * 3_600_000L
                viewModel.generateManualReport(
                    scope = scope,
                    staffId = sid,
                    targetName = name,
                    targetDesignation = desig,
                    beatId = beat,
                    startMillis = start,
                    endMillis = end
                )
            },
            onDismiss = { showManualReportDialog = false }
        )
    }
}

@Composable
private fun AdminLiveDashboardTab(
    kpi: com.example.viewmodel.StaffGpsKpi,
    statuses: List<com.example.data.local.StaffGpsStatusEntity>,
    allRangeLocations: List<com.example.data.local.StaffGpsLocationEntity>,
    phoneMap: Map<String, String>,
    onSelectStaffOnMap: (String) -> Unit,
    onOpenMapTab: () -> Unit,
    onOpenReportsTab: () -> Unit
) {
    val context = LocalContext.current
    val grouped = remember(allRangeLocations) { allRangeLocations.groupBy { it.staffId } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { StaffGpsKpiStrip(kpi) }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onOpenMapTab,
                    colors = ButtonDefaults.buttonColors(containerColor = HrmsExecPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("gps_open_full_map_button")
                ) {
                    Icon(Icons.Filled.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("લાઇવ નકશો", fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = onOpenReportsTab,
                    border = BorderStroke(1.dp, HrmsExecGold),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("gps_open_reports_button")
                ) {
                    Text("24 ક. રિપોર્ટ", color = HrmsExecPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (statuses.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = HrmsExecSurface),
                    border = BorderStroke(1.dp, HrmsExecBorder)
                ) {
                    Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("હજી કોઈ લાઇવ GPS સિગ્નલ નોંધાયું નથી.", fontWeight = FontWeight.Bold, color = HrmsExecPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "સ્ટાફ તેમના મોબાઇલમાં 'મારું GPS' ટેબમાંથી સંમતિ આપીને ટ્રેકિંગ શરૂ કરશે ત્યારે અહીં વાસ્તવિક લોકેશન દેખાશે.",
                            style = MaterialTheme.typography.bodySmall,
                            color = HrmsExecSlate
                        )
                    }
                }
            }
        } else {
            items(statuses, key = { it.staffId }) { status ->
                val pts = grouped[status.staffId].orEmpty()
                val distKm = remember(pts) { StaffGpsAnalyticsEngine.calculateDistanceKm(pts) }
                val durMin = remember(pts) { StaffGpsAnalyticsEngine.calculateDurationBreakdown(pts).trackedSpanMinutes }
                StaffLiveBeaconCard(
                    status = status,
                    phoneNumber = phoneMap[status.staffId].orEmpty(),
                    distanceKm = distKm,
                    trackedMinutes = durMin,
                    context = context,
                    onViewOnMap = { onSelectStaffOnMap(status.staffId) }
                )
            }
        }
    }
}

@Composable
private fun MapAndPlaybackTab(
    statuses: List<com.example.data.local.StaffGpsStatusEntity>,
    locations: List<com.example.data.local.StaffGpsLocationEntity>,
    boundaries: List<com.example.data.local.BeatBoundaryEntity>,
    pillars: List<com.example.ui.map.GisPillarItem>,
    stoppages: List<com.example.util.GpsStoppageEvent>,
    outOfBeatAlerts: List<com.example.util.GpsOutOfBeatEvent>,
    selectedPreset: GpsTimeRangePreset,
    selectedStaffId: String?,
    isPlaying: Boolean,
    playbackSpeed: Int,
    playbackIndex: Int,
    onSelectPreset: (GpsTimeRangePreset) -> Unit,
    onSelectStaff: (String?) -> Unit,
    onTogglePlay: () -> Unit,
    onCycleSpeed: () -> Unit,
    onSeek: (Int) -> Unit
) {
    val mapController = rememberStaffGpsMapController()
    var activeLayer by remember { mutableStateOf(GisMapLayer.HYBRID) }
    var showBoundaries by remember { mutableStateOf(true) }
    var showRoutes by remember { mutableStateOf(true) }
    var showHeatmap by remember { mutableStateOf(false) }

    val playbackPt = remember(locations, playbackIndex) {
        locations.getOrNull(playbackIndex)?.let { pt ->
            val color = statuses.firstOrNull { it.staffId == pt.staffId }?.routeColorHex ?: "#B48A2D"
            StaffGpsPlaybackMarker(
                lat = pt.latitude,
                lng = pt.longitude,
                label = "${pt.staffName.substringBefore(" ")} • ${StaffGpsAnalyticsEngine.formatIstTime(pt.timestamp)}",
                colorHex = color
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Time Range Selector Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(HrmsExecSurface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GpsTimeRangePreset.entries.filter { it != GpsTimeRangePreset.CUSTOM }.forEach { preset ->
                FilterChip(
                    selected = selectedPreset == preset,
                    onClick = { onSelectPreset(preset) },
                    label = { Text(preset.labelGu, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = HrmsExecPrimary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        // Staff Filter Bar
        if (statuses.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HrmsExecBg)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedStaffId == null,
                    onClick = { onSelectStaff(null) },
                    label = { Text("તમામ ટીમ", fontSize = 11.sp) }
                )
                statuses.forEach { st ->
                    FilterChip(
                        selected = selectedStaffId == st.staffId,
                        onClick = { onSelectStaff(st.staffId) },
                        label = { Text(st.staffName.substringBefore(" "), fontSize = 11.sp) }
                    )
                }
            }
        }

        // Map View with Overlay Controls
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            StaffGpsLeafletMapView(
                controller = mapController,
                layer = activeLayer,
                statuses = if (selectedStaffId == null) statuses else statuses.filter { it.staffId == selectedStaffId },
                locations = locations,
                boundaries = boundaries,
                pillars = pillars,
                stoppages = stoppages,
                outOfBeatAlerts = outOfBeatAlerts,
                showBoundaries = showBoundaries,
                showRoutes = showRoutes,
                showHeatmap = showHeatmap,
                playbackMarker = playbackPt,
                modifier = Modifier.fillMaxSize()
            )

            // Right Map Utility Buttons (10.dp gap, zero overlap)
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 12.dp, bottom = 12.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MapToolBtn(Icons.Filled.Layers, "નકશા લેયર") {
                    activeLayer = when (activeLayer) {
                        GisMapLayer.HYBRID -> GisMapLayer.TERRAIN
                        GisMapLayer.TERRAIN -> GisMapLayer.OSM
                        GisMapLayer.OSM -> GisMapLayer.HYBRID
                    }
                }
                MapToolBtn(Icons.Filled.MyLocation, "બધા ફિટ કરો") { mapController.fitAll() }
                MapToolBtn(Icons.Filled.ZoomIn, "ઝૂમ ઇન") { mapController.zoomIn() }
                MapToolBtn(Icons.Filled.ZoomOut, "ઝૂમ આઉટ") { mapController.zoomOut() }
            }

            // Top-Left Layer Toggle Chips (safe right margin so chips never touch right controls)
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 10.dp, end = 68.dp, top = 10.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = showBoundaries,
                    onClick = { showBoundaries = !showBoundaries },
                    label = { Text("બોર્ડર", fontSize = 10.sp, maxLines = 1) }
                )
                FilterChip(
                    selected = showRoutes,
                    onClick = { showRoutes = !showRoutes },
                    label = { Text("રૂટ", fontSize = 10.sp, maxLines = 1) }
                )
                FilterChip(
                    selected = showHeatmap,
                    onClick = { showHeatmap = !showHeatmap },
                    label = { Text("હીટમેપ", fontSize = 10.sp, maxLines = 1) }
                )
            }
        }

        // Playback Controls Card
        Surface(color = HrmsExecSurface, shadowElevation = 6.dp) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier.testTag("gps_playback_toggle_button")
                    ) {
                        Icon(
                            if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = "પ્લેબેક",
                            tint = HrmsExecPrimary
                        )
                    }
                    Slider(
                        value = playbackIndex.toFloat(),
                        onValueChange = { onSeek(it.toInt()) },
                        valueRange = 0f..(locations.size - 1).coerceAtLeast(1).toFloat(),
                        colors = SliderDefaults.colors(thumbColor = HrmsExecGold, activeTrackColor = HrmsExecPrimary),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onCycleSpeed,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("gps_playback_speed_button")
                    ) {
                        Text("${playbackSpeed}x", color = HrmsExecPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
                Text(
                    text = if (locations.isEmpty()) "પસંદ કરેલ સમયગાળામાં કોઈ GPS પોઈન્ટ નથી."
                    else "પોઈન્ટ ${playbackIndex + 1}/${locations.size} • ${StaffGpsAnalyticsEngine.formatIstDateTime(locations.getOrNull(playbackIndex)?.timestamp ?: 0L)} • સ્ટોપેજ: ${stoppages.size} • બીટ બહાર: ${outOfBeatAlerts.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = HrmsExecSlate
                )
            }
        }
    }
}

@Composable
private fun MapToolBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    cd: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = HrmsExecSurface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, HrmsExecBorder),
        shadowElevation = 2.dp
    ) {
        IconButton(onClick = onClick) {
            Icon(icon, contentDescription = cd, tint = HrmsExecPrimary)
        }
    }
}

@Composable
private fun ReportsAndExportTab(
    reports: List<com.example.data.local.GpsDailyReportEntity>,
    locations: List<com.example.data.local.StaffGpsLocationEntity>,
    officerName: String,
    onOpenManualDialog: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Button(
                onClick = onOpenManualDialog,
                colors = ButtonDefaults.buttonColors(containerColor = HrmsExecPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("gps_generate_manual_report_button")
            ) {
                Text("મેન્યુઅલ રિપોર્ટ બનાવો (સ્ટાફ / બીટ / સમય)")
            }
        }
        item {
            Surface(
                color = HrmsExecGoldSoft,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HrmsExecGold.copy(alpha = 0.4f))
            ) {
                Text(
                    text = "માહિતી: 'ટ્રેક કરેલ ગાળો' એ GPS સિગ્નલ મળ્યાનો સમય છે, ફરજની કુલ અવધિ નહીં. ખૂટતા GPS અંતરાલ નેટવર્ક/બેટરીને કારણે હોઈ શકે છે અને તે ગેરહાજરીનો પુરાવો નથી.",
                    style = MaterialTheme.typography.labelSmall,
                    color = HrmsExecSlateDark,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
        if (reports.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = HrmsExecSurface),
                    border = BorderStroke(1.dp, HrmsExecBorder)
                ) {
                    Text(
                        text = "હજી કોઈ 24 કલાક GPS રિપોર્ટ જનરેટ થયો નથી. ઉપરના બટનથી તરત જ બનાવો.",
                        style = MaterialTheme.typography.bodySmall,
                        color = HrmsExecSlate,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(reports, key = { it.id }) { report ->
                val matchingPoints = remember(locations, report.id) {
                    locations.filter {
                        it.timestamp in report.startTimeMillis..report.endTimeMillis &&
                            (report.scope == "TEAM" || it.staffId == report.staffId)
                    }
                }
                GpsReportSummaryCard(
                    report = report,
                    onExportPdf = {
                        StaffGpsExportEngine.exportAndSharePdf(context, report, matchingPoints, officerName)
                            .onFailure { onShowMessage("PDF બનાવી શકાયું નહીં.") }
                    },
                    onExportXlsx = {
                        StaffGpsExportEngine.exportAndShareXlsx(context, report, matchingPoints)
                            .onFailure { onShowMessage("Excel બનાવી શકાયું નહીં.") }
                    },
                    onExportCsv = {
                        StaffGpsExportEngine.exportAndShareCsv(context, report, matchingPoints)
                            .onFailure { onShowMessage("CSV બનાવી શકાયું નહીં.") }
                    },
                    onExportKml = {
                        StaffGpsExportEngine.exportAndShareKml(context, report, matchingPoints)
                            .onFailure { onShowMessage("KML બનાવી શકાયું નહીં.") }
                    },
                    onExportGeoJson = {
                        StaffGpsExportEngine.exportAndShareGeoJson(context, report, matchingPoints)
                            .onFailure { onShowMessage("GeoJSON બનાવી શકાયું નહીં.") }
                    },
                    onShareWhatsApp = { StaffGpsExportEngine.shareWhatsAppSummary(context, report) }
                )
            }
        }
    }
}

@Composable
private fun StaffStatusConsentTab(
    staffName: String,
    designation: String,
    beatId: String,
    trackingEnabled: Boolean,
    lastAlertReason: String,
    myStatus: com.example.data.local.StaffGpsStatusEntity?,
    pendingCount: Int,
    syncedCount: Int,
    failedCount: Int,
    intervalSeconds: Int,
    onStartClick: () -> Unit,
    onPauseClick: () -> Unit,
    onRequestBackgroundPerm: () -> Unit,
    onRequestBatteryOptimization: () -> Unit,
    onSyncNow: () -> Unit,
    signalSource: String = "",
    isForcingGpsLock: Boolean = false,
    forceLockProgress: String = "",
    onForceGpsLock: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onRefreshPrefs: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
                onRefreshPrefs()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val fgGranted = remember(resumeTick) { StaffGpsTrackingService.hasForegroundLocationPermission(context) }
    val bgGranted = remember(resumeTick) { StaffGpsTrackingService.hasBackgroundLocationPermission(context) }
    val gpsOn = remember(resumeTick) { StaffGpsTrackingService.isLocationProviderEnabled(context) }
    val batteryPct = remember(resumeTick) { StaffGpsTrackingService.readBatteryLevel(context) }
    val netStatus = remember(resumeTick) { StaffGpsTrackingService.readNetworkStatus(context) }
    val isBatteryIgnored = remember(resumeTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                context.getSystemService(PowerManager::class.java)
                    ?.isIgnoringBatteryOptimizations(context.packageName) ?: false
            }.getOrDefault(false)
        } else true
    }

    val hasFix = (myStatus?.lastLocationAt ?: 0L) > 0L
    val coordsText = StaffGpsAnalyticsEngine.formatDecimal(myStatus?.latitude ?: 0.0, myStatus?.longitude ?: 0.0)
    val resolvedSource = if (signalSource.isNotBlank()) {
        signalSource
    } else if (hasFix) {
        StaffGpsAnalyticsEngine.resolveSignalSource(null, myStatus?.accuracy ?: 999f)
    } else {
        "—"
    }
    val altitudeText = if (hasFix && myStatus != null && myStatus.altitude != 0.0) {
        "${myStatus.altitude.toInt()} m"
    } else {
        "—"
    }
    val isSatelliteSource = resolvedSource.contains("સેટેલાઇટ")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = if (trackingEnabled) HrmsExecPrimary else HrmsExecSurface),
                border = BorderStroke(1.dp, HrmsExecBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (trackingEnabled) "24x7 GPS ટ્રેકિંગ સક્રિય છે" else "GPS ટ્રેકિંગ બંધ છે",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (trackingEnabled) Color.White else HrmsExecPrimary
                    )
                    Text(
                        text = "$staffName • $designation • $beatId",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (trackingEnabled) Color(0xFFDCEBE3) else HrmsExecSlate
                    )
                    Text(
                        text = "અંતરાલ: દર $intervalSeconds સેકંડ • Drift Filter: ચોકસાઈ ≤ 35m",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (trackingEnabled) HrmsExecGoldSoft else HrmsExecSlate
                    )
                    Button(
                        onClick = if (trackingEnabled) onPauseClick else onStartClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (trackingEnabled) HrmsExecGold else HrmsExecPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("gps_toggle_tracking_button")
                    ) {
                        Text(
                            text = if (trackingEnabled) "ટ્રેકિંગ થોભાવો" else "સંમતિ સાથે 24x7 GPS શરૂ કરો",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        if (lastAlertReason.isNotBlank()) {
            item {
                Surface(color = HrmsExecRoseBg, shape = RoundedCornerShape(12.dp)) {
                    Text(
                        text = lastAlertReason,
                        color = HrmsExecRoseText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    )
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = HrmsExecSurface),
                border = BorderStroke(1.dp, HrmsExecBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ડિવાઇસ અને સિંક સ્થિતિ", fontWeight = FontWeight.Bold, color = HrmsExecPrimary)

                    // Color-coded GPS Accuracy Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(HrmsExecBg, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "GPS ચોકસાઈ",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = HrmsExecSlateDark
                        )
                        Spacer(Modifier.width(8.dp))
                        GpsAccuracyBadge(
                            accuracyMeters = myStatus?.accuracy ?: 0f,
                            hasFix = hasFix
                        )
                    }

                    // Signal Source
                    HealthStatusRow(
                        label = "સિગ્નલ સ્ત્રોત",
                        value = resolvedSource,
                        isGood = isSatelliteSource,
                        valueColor = when {
                            !hasFix -> HrmsExecSlate
                            isSatelliteSource -> HrmsExecPrimary
                            else -> HrmsExecRoseText
                        }
                    )

                    // Coordinates with Copy Button
                    HealthStatusRow(
                        label = "કોઓર્ડિનેટ્સ",
                        value = coordsText,
                        isGood = hasFix,
                        valueColor = if (hasFix) HrmsExecSlateDark else HrmsExecSlate,
                        trailingAction = if (hasFix && coordsText != "—") {
                            {
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                                        cm?.setPrimaryClip(ClipData.newPlainText("GPS Coordinates", coordsText))
                                        onShowMessage("કોઓર્ડિનેટ્સ કોપી થઈ ગયા!")
                                    },
                                    modifier = Modifier.testTag("gps_copy_coords_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = "કોઓર્ડિનેટ્સ કોપી કરો",
                                        tint = HrmsExecPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        } else null
                    )

                    // Altitude in meters
                    HealthStatusRow(
                        label = "ઊંચાઈ (Altitude)",
                        value = altitudeText,
                        isGood = altitudeText != "—",
                        valueColor = HrmsExecSlateDark
                    )

                    // Uniform aligned status lines
                    HealthStatusRow(
                        label = "છેલ્લો સિંક",
                        value = StaffGpsAnalyticsEngine.formatIstDateTime(myStatus?.lastSyncAt ?: 0L),
                        isGood = (myStatus?.lastSyncAt ?: 0L) > 0L
                    )
                    HealthStatusRow(
                        label = "GPS / લોકેશન",
                        value = if (gpsOn) "ચાલુ" else "બંધ",
                        isGood = gpsOn
                    )
                    HealthStatusRow(
                        label = "નેટવર્ક",
                        value = netStatus,
                        isGood = netStatus != "OFFLINE"
                    )
                    HealthStatusRow(
                        label = "બેટરી",
                        value = if (batteryPct >= 0) "$batteryPct%" else "—",
                        isGood = batteryPct >= 20
                    )
                    HealthStatusRow(
                        label = "લોકેશન પરવાનગી",
                        value = if (fgGranted) "મંજૂર" else "બાકી",
                        isGood = fgGranted
                    )
                    HealthStatusRow(
                        label = "બેકગ્રાઉન્ડ પરવાનગી",
                        value = if (bgGranted) "મંજૂર" else "બાકી",
                        isGood = bgGranted
                    )
                    HealthStatusRow(
                        label = "બેટરી ઓપ્ટિમાઇઝેશન મુક્તિ",
                        value = if (isBatteryIgnored) "મંજૂર" else "બાકી",
                        isGood = isBatteryIgnored
                    )
                }
            }
        }

        // Offline Queue Card with Primary Dark Green Sync + Force GPS Lock button
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = HrmsExecSurface),
                border = BorderStroke(1.dp, HrmsExecBorder)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("ઓફલાઇન કતાર (કોઈ ડેટા ડિલીટ થતો નથી)", fontWeight = FontWeight.Bold, color = HrmsExecPrimary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(HrmsExecBg, RoundedCornerShape(12.dp))
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$pendingCount", fontWeight = FontWeight.Bold, color = HrmsExecGold, fontSize = 18.sp)
                            Text("Pending", style = MaterialTheme.typography.labelSmall, color = HrmsExecSlate)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$syncedCount", fontWeight = FontWeight.Bold, color = HrmsExecPrimary, fontSize = 18.sp)
                            Text("Synced", style = MaterialTheme.typography.labelSmall, color = HrmsExecSlate)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$failedCount", fontWeight = FontWeight.Bold, color = HrmsExecRoseText, fontSize = 18.sp)
                            Text("Failed", style = MaterialTheme.typography.labelSmall, color = HrmsExecSlate)
                        }
                    }

                    // Primary Dark Green Sync Now Button
                    Button(
                        onClick = onSyncNow,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HrmsExecPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("gps_manual_sync_button")
                    ) {
                        Icon(Icons.Filled.Sync, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("હમણાં સિંક કરો", color = Color.White, fontWeight = FontWeight.Bold)
                    }

                    // Force GPS Lock Button (5s smart satellite refresh)
                    OutlinedButton(
                        onClick = onForceGpsLock,
                        enabled = !isForcingGpsLock,
                        border = BorderStroke(1.2.dp, HrmsExecGold),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = HrmsExecSurface,
                            contentColor = HrmsExecPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("gps_force_lock_button")
                    ) {
                        if (isForcingGpsLock) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = HrmsExecPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = forceLockProgress.ifBlank { "સેટેલાઇટ લોક..." },
                                color = HrmsExecPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Icon(Icons.Filled.GpsFixed, contentDescription = null, tint = HrmsExecGold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "ચોક્કસ લોકેશન લો (Force GPS Lock)",
                                color = HrmsExecPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Only show permission/battery action buttons when NOT already granted
        if (!bgGranted || !isBatteryIgnored) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!bgGranted) {
                        OutlinedButton(
                            onClick = onRequestBackgroundPerm,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HrmsExecBorder),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("gps_bg_perm_button")
                        ) {
                            Text("બેકગ્રાઉન્ડ મંજૂરી", fontSize = 12.sp, color = HrmsExecPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (!isBatteryIgnored) {
                        OutlinedButton(
                            onClick = onRequestBatteryOptimization,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HrmsExecBorder),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("gps_battery_opt_button")
                        ) {
                            Icon(Icons.Filled.BatteryChargingFull, contentDescription = null, tint = HrmsExecGold, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("બેટરી મુક્તિ", fontSize = 12.sp, color = HrmsExecPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
