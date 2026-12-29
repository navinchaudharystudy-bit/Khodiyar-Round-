package com.example.ui.map

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.PatrolSessionEntity
import com.example.data.model.ForestCatalogs
import com.example.data.preferences.OfficerSession
import com.example.ui.components.AddToDailyDiaryToggle
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import com.example.ui.theme.HrmsExecBg
import com.example.ui.theme.HrmsExecBorder
import com.example.ui.theme.HrmsExecSlate
import com.example.ui.theme.SosEmergencyRed
import com.example.ui.theme.StatusPresentGreen
import com.example.ui.theme.StatusWaterBlue
import com.example.ui.theme.StatusWarningAmber
import com.example.util.BoundaryPoint
import com.example.util.CompassHelper
import com.example.util.DateTimeHelper
import com.example.util.GeoFenceAndBoundaryEngine
import com.example.util.GeoFenceMultiLayerExtensions
import com.example.util.GeoFenceZoneStatus
import com.example.util.KmlExporter
import com.example.util.LocationHelper
import com.example.util.PatrolHistoryMetaStore
import com.example.util.PatrolStatisticsEngine
import com.example.util.SmartPatrolEngine
import com.example.util.SmartPatrolRecord
import com.example.viewmodel.ActivePatrolUiState
import kotlinx.coroutines.launch
import java.util.Locale

private val PatrolTabularStyle = TextStyle(
    fontFamily = HeaderEnglishSansFamily,
    fontFeatureSettings = "tnum"
)

@Composable
fun PatrolControlScreen(
    session: OfficerSession,
    activePatrol: ActivePatrolUiState,
    patrols: List<PatrolSessionEntity>,
    beatBoundaries: List<BeatBoundaryEntity>,
    onStartPatrol: (String) -> Unit,
    onPausePatrol: () -> Unit,
    onResumePatrol: () -> Unit,
    onEndPatrol: (notes: String, addToDailyDiary: Boolean) -> Unit,
    onToggleLowPowerMode: (Boolean) -> Unit,
    onAddQuickObservation: (category: String, note: String, photoPath: String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mapController = rememberGisMapController()

    var patrolViewTab by remember { mutableStateOf(PatrolViewTab.MAP) }
    var currentLayer by remember { mutableStateOf(GisMapLayer.HYBRID) }
    var showLayerMenu by remember { mutableStateOf(false) }
    var showReturnToStart by remember { mutableStateOf(false) }
    var showPatrolHistoryDrawer by remember { mutableStateOf(false) }
    var patrolMetaMap by remember { mutableStateOf(PatrolHistoryMetaStore.loadAll(context)) }
    var focusedStatsPatrolId by remember { mutableStateOf<String?>(null) }
    var mapFilteredPatrolIds by remember { mutableStateOf<Set<String>?>(null) }
    var replayRecord by remember { mutableStateOf<SmartPatrolRecord?>(null) }
    var selectedBeatName by remember(session.assignedBeat) {
        mutableStateOf(session.assignedBeat.ifBlank { ForestCatalogs.beats.first() })
    }

    var officerLocation by remember { mutableStateOf<GisLiveLocation?>(null) }
    var hasAutoFocusedOnGps by remember { mutableStateOf(false) }
    var hasLocPerm by remember { mutableStateOf(LocationHelper.hasLocationPermission(context)) }

    val headingDegrees by remember(context) {
        CompassHelper.azimuthDegreesFlow(context)
    }.collectAsStateWithLifecycle(initialValue = 0f)

    // Keep live GPS blue dot active while Patrol screen is open
    LaunchedEffect(hasLocPerm, activePatrol.lowPowerMode) {
        if (hasLocPerm) {
            LocationHelper.getCurrentLocation(context)?.let { coord ->
                officerLocation = GisLiveLocation(
                    lat = coord.latitude,
                    lng = coord.longitude,
                    accuracyMeters = coord.accuracyMeters,
                    altitudeMeters = coord.altitudeMeters
                )
                if (!hasAutoFocusedOnGps) {
                    hasAutoFocusedOnGps = true
                    mapController.centerOn(coord.latitude, coord.longitude, 16)
                }
            }
            LocationHelper.locationUpdatesFlow(
                context = context,
                intervalMs = if (activePatrol.isTracking) 3_000L else 5_000L,
                minDistanceMeters = if (activePatrol.isTracking) 3f else 5f,
                lowPowerMode = activePatrol.lowPowerMode
            ).collect { coord ->
                officerLocation = GisLiveLocation(
                    lat = coord.latitude,
                    lng = coord.longitude,
                    accuracyMeters = coord.accuracyMeters,
                    altitudeMeters = coord.altitudeMeters
                )
                if (!hasAutoFocusedOnGps) {
                    hasAutoFocusedOnGps = true
                    mapController.centerOn(coord.latitude, coord.longitude, 16)
                }
            }
        }
    }

    LaunchedEffect(activePatrol.lastCoordinate, activePatrol.lastAccuracyMeters) {
        activePatrol.lastCoordinate?.let { lc ->
            officerLocation = GisLiveLocation(
                lat = lc.latitude,
                lng = lc.longitude,
                accuracyMeters = activePatrol.lastAccuracyMeters,
                altitudeMeters = lc.altitudeMeters
            )
            if (!hasAutoFocusedOnGps) {
                hasAutoFocusedOnGps = true
                mapController.centerOn(lc.latitude, lc.longitude, 16)
            }
        }
    }

    // Vibrate once on transition into 100m buffer or outside beat boundary
    var previousZoneStatus by remember { mutableStateOf(GeoFenceZoneStatus.NO_BOUNDARY) }
    LaunchedEffect(activePatrol.currentZoneStatus) {
        val status = activePatrol.currentZoneStatus
        val enteringAlert = status == GeoFenceZoneStatus.BORDER_BUFFER_100M || status == GeoFenceZoneStatus.REVENUE_OUTSIDE
        if (enteringAlert && status != previousZoneStatus) {
            triggerBoundaryVibration(context)
        }
        previousZoneStatus = status
    }

    val gpsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            hasLocPerm = true
            onStartPatrol(selectedBeatName)
        } else {
            onShowMessage("પેટ્રોલિંગ માટે લોકેશન મંજૂરી જરૂરી છે.")
        }
    }

    val decodedPatrols = remember(patrols) {
        patrols.map { SmartPatrolEngine.decodePatrolEntity(it) }
    }

    val beatOverlays = remember(beatBoundaries) {
        beatBoundaries.map { entity ->
            val polygons = GeoFenceMultiLayerExtensions.getAllPolygonsForBoundary(entity)
            val lineStrings = GeoFenceMultiLayerExtensions.decodePointListsJson(entity.lineStringsJson)
            val primary = polygons.firstOrNull().orEmpty()
            val buffer = if (primary.size >= 3) {
                GeoFenceAndBoundaryEngine.buildOutwardBufferPolygon(primary, GeoFenceAndBoundaryEngine.REVENUE_BUFFER_METERS)
            } else emptyList()
            GisBeatOverlay(
                id = entity.id,
                name = entity.beatName,
                colorHex = "#FACC15",
                visible = true,
                polygons = polygons,
                lineStrings = lineStrings,
                buffer = buffer
            )
        }
    }

    val savedTrackPolylines = remember(decodedPatrols, patrolMetaMap, mapFilteredPatrolIds) {
        val selectedFilter = mapFilteredPatrolIds
        decodedPatrols
            .filter { rec ->
                if (selectedFilter != null) rec.patrolId in selectedFilter
                else patrolMetaMap[rec.patrolId]?.isBinned != true
            }
            .map { it.trackPoints }
    }

    val activeTrackOverlay = remember(activePatrol.smartPoints, activePatrol.stayPoints, activePatrol.observations, activePatrol.isTracking) {
        if (activePatrol.isTracking) {
            GisActiveTrackOverlay(
                points = activePatrol.smartPoints,
                stayPoints = activePatrol.stayPoints,
                observations = activePatrol.observations
            )
        } else null
    }

    val returnLine = remember(showReturnToStart, officerLocation, activePatrol.smartPoints) {
        val loc = officerLocation ?: return@remember null
        if (!showReturnToStart) return@remember null
        val startPt = activePatrol.smartPoints.firstOrNull()
        if (startPt != null) {
            GisReturnLine(loc.lat, loc.lng, startPt.lat, startPt.lng, "શરૂઆત (Start)")
        } else {
            GisReturnLine(loc.lat, loc.lng, 21.5290, 70.5190, "ખોડિયાર નાકા")
        }
    }

    val liveSpeedKmh = activePatrol.currentSpeedKmh
    val liveAccuracy = if (activePatrol.lastAccuracyMeters > 0f) {
        activePatrol.lastAccuracyMeters
    } else {
        officerLocation?.accuracyMeters ?: 0f
    }
    val liveAltitude = if (activePatrol.isTracking) {
        activePatrol.currentAltitudeMeters
    } else {
        officerLocation?.altitudeMeters ?: 0.0
    }
    val liveBearing = if (activePatrol.isTracking && activePatrol.currentBearingDegrees > 0f) {
        activePatrol.currentBearingDegrees
    } else {
        headingDegrees
    }
    val liveLat = activePatrol.lastCoordinate?.latitude ?: officerLocation?.lat ?: 0.0
    val liveLng = activePatrol.lastCoordinate?.longitude ?: officerLocation?.lng ?: 0.0

    // Root Column guarantees zero overlap between scrollable content, GNSS HUD strip, patrol controls, and bottom nav bar
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HrmsExecBg)
    ) {
        // 1. Pinned Top Toggle: MAP | STATISTICS + History Drawer Menu
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            PatrolModeToggleBar(
                selectedTab = patrolViewTab,
                onSelectTab = { patrolViewTab = it },
                onOpenHistoryDrawer = { showPatrolHistoryDrawer = true },
                historyCount = decodedPatrols.count { patrolMetaMap[it.patrolId]?.isBinned != true }
            )
        }

        // 2. Scrollable Middle Content (MAP or STATISTICS)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val mapHeight = (maxHeight * 0.72f).coerceIn(280.dp, 480.dp)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (patrolViewTab == PatrolViewTab.STATISTICS) {
                    item {
                        val liveRecord = remember(activePatrol, session.displayName, session.role) {
                            if (activePatrol.isTracking) {
                                SmartPatrolRecord(
                                    patrolId = activePatrol.patrolId.ifBlank { "live" },
                                    date = DateTimeHelper.formatDisplayDate(
                                        activePatrol.dateIso.ifBlank { DateTimeHelper.todayIso() }
                                    ),
                                    staffName = session.displayName.ifBlank { "વન સ્ટાફ" },
                                    role = session.role.badgeTitle,
                                    beatName = activePatrol.beat,
                                    segments = activePatrol.segments,
                                    stayPoints = activePatrol.stayPoints,
                                    observations = activePatrol.observations,
                                    trackPoints = activePatrol.smartPoints,
                                    totalDistanceKm = activePatrol.distanceMeters / 1000.0,
                                    totalDurationMinutes = (activePatrol.elapsedSeconds / 60L).toInt(),
                                    coveragePercent = activePatrol.coveragePercent,
                                    coveredGridIds = activePatrol.coveredGridIds,
                                    unpatrolledGridIds = activePatrol.unpatrolledGridIds,
                                    boundaryAlerts = activePatrol.boundaryAlerts,
                                    integrityFlag = activePatrol.integrityFlag,
                                    integrityReason = activePatrol.integrityReason
                                )
                            } else null
                        }
                        val chosenHistory = focusedStatsPatrolId?.let { id ->
                            decodedPatrols.firstOrNull { it.patrolId == id }
                        } ?: decodedPatrols.firstOrNull { patrolMetaMap[it.patrolId]?.isBinned != true }

                        val displayRecord = if (focusedStatsPatrolId != null && chosenHistory != null) {
                            chosenHistory
                        } else {
                            liveRecord ?: chosenHistory
                        }

                        if (displayRecord != null) {
                            val isShowingLive = displayRecord.patrolId == liveRecord?.patrolId && activePatrol.isTracking
                            val stats = remember(displayRecord, if (isShowingLive) activePatrol.elapsedSeconds else 0L) {
                                PatrolStatisticsEngine.computeFromRecord(
                                    record = displayRecord,
                                    overrideDurationSeconds = if (isShowingLive) activePatrol.elapsedSeconds else null
                                )
                            }
                            val meta = patrolMetaMap[displayRecord.patrolId]
                            PatrolStatisticsDashboard(
                                record = displayRecord,
                                stats = stats,
                                customTitle = meta?.customTitle.orEmpty(),
                                isLiveActive = isShowingLive,
                                onShowMessage = onShowMessage
                            )
                        } else {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, HrmsExecBorder)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ShowChart,
                                        contentDescription = null,
                                        tint = HeaderDeepGreen,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = "હજુ કોઈ પેટ્રોલિંગ આંકડા ઉપલબ્ધ નથી.",
                                        fontFamily = GujaratiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = HeaderDeepGreen
                                    )
                                    Text(
                                        text = "નવું પેટ્રોલિંગ શરૂ કરવા નીચેનું 'લાઈવ પેટ્રોલિંગ ચાલુ' બટન દબાવો.",
                                        fontFamily = GujaratiFontFamily,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = HrmsExecSlate
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Boundary Alert Banner when active patrol nears/exits beat boundary
                    val showOfficerBoundaryAlert = activePatrol.currentZoneStatus == GeoFenceZoneStatus.BORDER_BUFFER_100M ||
                        activePatrol.currentZoneStatus == GeoFenceZoneStatus.REVENUE_OUTSIDE
                    if (showOfficerBoundaryAlert) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SosEmergencyRed),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Filled.Vibration, contentDescription = "બોર્ડર ચેતવણી", tint = Color.White)
                                    Text(
                                        text = "ચેતવણી: તમે રેવન્યુ બફર ઝોનમાં / બોર્ડર બહાર છો",
                                        fontFamily = GujaratiFontFamily,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Active Filter Chip when viewing specific routes from History Drawer
                    if (mapFilteredPatrolIds != null) {
                        item {
                            Surface(
                                color = HeaderDeepGreen.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, HrmsExecBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "પસંદ કરેલ ${mapFilteredPatrolIds?.size ?: 0} પેટ્રોલિંગ રૂટ નકશા પર બતાવ્યા છે.",
                                        fontFamily = GujaratiFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = HeaderDeepGreen,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = { mapFilteredPatrolIds = null },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("બધા બતાવો", fontSize = 11.5.sp, color = HeaderDeepGreen, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    // Live Patrol Track Map
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(mapHeight)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.2.dp, HeaderRoyalGold.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                                .shadow(3.dp, RoundedCornerShape(16.dp))
                                .testTag("patrol_leaflet_map_container")
                        ) {
                            GirnarLeafletMapView(
                                controller = mapController,
                                layer = currentLayer,
                                beats = beatOverlays,
                                markers = emptyList(),
                                pillars = emptyList(),
                                savedTracks = savedTrackPolylines,
                                activeTrack = activeTrackOverlay,
                                liveLocation = officerLocation,
                                headingDegrees = headingDegrees,
                                returnLine = returnLine,
                                offlineCachingEnabled = session.offlineMapCachingEnabled,
                                onMarkerClick = {},
                                onPillarClick = {},
                                onMapTap = { _, _ -> },
                                onMeasureUpdated = { _, _ -> },
                                modifier = Modifier.fillMaxSize()
                            )

                            // Compact right-side controls for Patrol map
                            Column(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 10.dp, end = 10.dp, bottom = 10.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                PatrolMapIconBtn(Icons.Filled.Add, "ઝૂમ ઇન", { mapController.zoomIn() })
                                PatrolMapIconBtn(Icons.Filled.Remove, "ઝૂમ આઉટ", { mapController.zoomOut() })
                                Box {
                                    PatrolMapIconBtn(Icons.Filled.Layers, "નકશા લેયર બદલો", { showLayerMenu = true })
                                    DropdownMenu(expanded = showLayerMenu, onDismissRequest = { showLayerMenu = false }) {
                                        GisMapLayer.entries.forEach { lyr ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = lyr.labelGu,
                                                        fontWeight = if (lyr == currentLayer) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (lyr == currentLayer) HeaderDeepGreen else MaterialTheme.colorScheme.onSurface
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = if (lyr == currentLayer) Icons.Filled.CheckCircle else Icons.Filled.Map,
                                                        contentDescription = null,
                                                        tint = if (lyr == currentLayer) HeaderDeepGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                },
                                                onClick = {
                                                    currentLayer = lyr
                                                    mapController.setLayer(lyr)
                                                    showLayerMenu = false
                                                }
                                            )
                                        }
                                    }
                                }
                                PatrolMapIconBtn(
                                    icon = Icons.Filled.MyLocation,
                                    contentDescription = "મારું લાઈવ GPS લોકેશન",
                                    onClick = {
                                        scope.launch {
                                            if (!LocationHelper.hasLocationPermission(context)) {
                                                gpsPermLauncher.launch(
                                                    arrayOf(
                                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                                    )
                                                )
                                                return@launch
                                            }
                                            officerLocation?.let { mapController.centerOn(it.lat, it.lng, 16) }
                                            LocationHelper.getCurrentLocation(context)?.let { coord ->
                                                officerLocation = GisLiveLocation(
                                                    coord.latitude,
                                                    coord.longitude,
                                                    coord.accuracyMeters,
                                                    coord.altitudeMeters
                                                )
                                                mapController.centerOn(coord.latitude, coord.longitude, 16)
                                            }
                                        }
                                    }
                                )

                                // Circular Red Record / Pause button on patrol map
                                Surface(
                                    onClick = {
                                        if (!activePatrol.isTracking) {
                                            if (LocationHelper.hasLocationPermission(context)) {
                                                onStartPatrol(selectedBeatName)
                                            } else {
                                                gpsPermLauncher.launch(
                                                    arrayOf(
                                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                                    )
                                                )
                                            }
                                        } else if (activePatrol.isPaused) {
                                            onResumePatrol()
                                        } else {
                                            onPausePatrol()
                                        }
                                    },
                                    color = if (activePatrol.isTracking && activePatrol.isPaused) StatusWarningAmber else Color(0xFFDC2626),
                                    contentColor = Color.White,
                                    shape = CircleShape,
                                    shadowElevation = 5.dp,
                                    border = BorderStroke(2.dp, Color.White),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("map_patrol_record_fab")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = when {
                                                !activePatrol.isTracking -> Icons.Filled.FiberManualRecord
                                                activePatrol.isPaused -> Icons.Filled.PlayArrow
                                                else -> Icons.Filled.Pause
                                            },
                                            contentDescription = when {
                                                !activePatrol.isTracking -> "પેટ્રોલિંગ શરૂ કરો"
                                                activePatrol.isPaused -> "પેટ્રોલિંગ ફરી શરૂ કરો"
                                                else -> "પેટ્રોલિંગ વિરામ"
                                            },
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }

                            // Bottom-left Return to Start / Base pill
                            if (officerLocation != null) {
                                val targetLabel = if (activePatrol.smartPoints.isNotEmpty()) "શરૂઆત" else "નાકા"
                                Surface(
                                    onClick = {
                                        showReturnToStart = !showReturnToStart
                                        if (showReturnToStart) {
                                            onShowMessage("$targetLabel તરફનો સીધો રસ્તો બતાવ્યો છે.")
                                        }
                                    },
                                    color = if (showReturnToStart) StatusWaterBlue else Color.White.copy(alpha = 0.96f),
                                    shape = RoundedCornerShape(50),
                                    shadowElevation = 4.dp,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(start = 10.dp, bottom = 12.dp)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Home,
                                            contentDescription = "પાછા ફરો",
                                            tint = if (showReturnToStart) Color.White else HeaderDeepGreen,
                                            modifier = Modifier.requiredSize(18.dp)
                                        )
                                        Text(
                                            text = if (showReturnToStart) "$targetLabel લાઇન બંધ" else "$targetLabel તરફ",
                                            fontFamily = GujaratiFontFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (showReturnToStart) Color.White else HeaderDeepGreen,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Live KPIs Card when tracking
                    if (activePatrol.isTracking) {
                        item {
                            PatrolLiveStatusCard(
                                activePatrol = activePatrol,
                                onToggleLowPowerMode = onToggleLowPowerMode
                            )
                        }
                    }

                    // Transparency note (kept concise)
                    item {
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HrmsExecBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Filled.PrivacyTip,
                                    contentDescription = null,
                                    tint = HeaderDeepGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "GPS ટ્રેકિંગ ફક્ત તમે 'લાઈવ પેટ્રોલિંગ ચાલુ' દબાવો ત્યારે જ ચાલે છે. Anti-Noise ફિલ્ટર અને ઓટો-ડાયરી સક્રિય છે.",
                                    fontFamily = GujaratiFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HrmsExecSlate
                                )
                            }
                        }
                    }

                    // Completed Patrol History List
                    item {
                        Text(
                            text = "પેટ્રોલિંગ રૂટ ઇતિહાસ (${decodedPatrols.size})",
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen
                        )
                    }

                    if (decodedPatrols.isEmpty()) {
                        item {
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, HrmsExecBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "હજુ કોઈ પૂર્ણ પેટ્રોલિંગ રેકોર્ડ નથી.",
                                    fontFamily = GujaratiFontFamily,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = HrmsExecSlate,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(decodedPatrols, key = { "patrol_hist_${it.patrolId}" }) { rec ->
                            val firstEntry = rec.segments.firstOrNull()?.entryTime.orEmpty().ifBlank { "-" }
                            val lastExit = rec.segments.lastOrNull()?.exitTime.orEmpty().ifBlank { "-" }
                            val customTitle = patrolMetaMap[rec.patrolId]?.customTitle.orEmpty()
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, HrmsExecBorder)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = customTitle.ifBlank { "${rec.date} • ${rec.beatName}" },
                                                fontFamily = GujaratiFontFamily,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = HeaderDeepGreen,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${rec.staffName} • ${String.format(Locale.US, "%.2f", rec.totalDistanceKm)} km • ${rec.totalDurationMinutes} મિ. ($firstEntry–$lastExit)",
                                                style = PatrolTabularStyle.copy(fontSize = 11.5.sp, color = HrmsExecSlate),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (rec.integrityFlag) {
                                            Icon(Icons.Filled.Flag, contentDescription = "Integrity Flag", tint = SosEmergencyRed)
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FilledTonalButton(
                                            onClick = { replayRecord = rec },
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = HeaderDeepGreen.copy(alpha = 0.08f),
                                                contentColor = HeaderDeepGreen
                                            ),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("નકશો જુઓ", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                focusedStatsPatrolId = rec.patrolId
                                                patrolViewTab = PatrolViewTab.STATISTICS
                                            },
                                            border = BorderStroke(1.dp, HeaderRoyalGold),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Filled.ShowChart, contentDescription = null, modifier = Modifier.size(16.dp), tint = HeaderDeepGreen)
                                            Spacer(Modifier.width(4.dp))
                                            Text("આંકડા", color = HeaderDeepGreen, maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                KmlExporter.openPatrolInGoogleEarth(context, rec)
                                                    .onFailure { onShowMessage("Google Earth / KML ખોલી શકાયું નથી.") }
                                            },
                                            border = BorderStroke(1.dp, HrmsExecBorder),
                                            contentPadding = PaddingValues(horizontal = 10.dp),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Filled.Public, contentDescription = "KML ખોલો", modifier = Modifier.size(18.dp), tint = HeaderDeepGreen)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Pinned Safe-Area Bottom Dock: GNSS Strip stacked cleanly ABOVE Patrol Controls (ZERO overlap with bottom nav bar!)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = Color.White,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PatrolLiveGnssBottomStrip(
                    speedKmh = liveSpeedKmh,
                    accuracyMeters = liveAccuracy,
                    altitudeMeters = liveAltitude,
                    bearingDegrees = liveBearing,
                    latitude = liveLat,
                    longitude = liveLng,
                    isRecording = activePatrol.isTracking && !activePatrol.isPaused,
                    onCopyMessage = onShowMessage
                )

                PatrolDockedControlBar(
                    session = session,
                    activePatrol = activePatrol,
                    selectedBeat = selectedBeatName,
                    onSelectBeat = { selectedBeatName = it },
                    onStartPatrol = onStartPatrol,
                    onPausePatrol = onPausePatrol,
                    onResumePatrol = onResumePatrol,
                    onEndPatrol = onEndPatrol,
                    onAddQuickObservation = onAddQuickObservation,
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

    if (showPatrolHistoryDrawer) {
        PatrolHistoryDrawerSheet(
            records = decodedPatrols,
            metaMap = patrolMetaMap,
            onDismiss = { showPatrolHistoryDrawer = false },
            onShowOnMap = { chosen ->
                mapFilteredPatrolIds = chosen.map { it.patrolId }.toSet()
                patrolViewTab = PatrolViewTab.MAP
                val pts = chosen.flatMap { rec -> rec.trackPoints.map { BoundaryPoint(it.lat, it.lng) } }
                if (pts.isNotEmpty()) mapController.fitBounds(pts)
                onShowMessage("${chosen.size} પેટ્રોલિંગ રૂટ નકશા પર ખુલ્યા.")
            },
            onOpenStats = { rec ->
                focusedStatsPatrolId = rec.patrolId
                patrolViewTab = PatrolViewTab.STATISTICS
            },
            onReplayRoute = { rec ->
                replayRecord = rec
            },
            onUpdateTitleNote = { patrolId, title, note ->
                patrolMetaMap = PatrolHistoryMetaStore.updateTitleAndNote(
                    context = context,
                    patrolId = patrolId,
                    title = title,
                    note = note
                )
            },
            onSetBinned = { patrolIds, binned ->
                patrolMetaMap = PatrolHistoryMetaStore.setBinned(
                    context = context,
                    patrolIds = patrolIds,
                    binned = binned
                )
            },
            onShowMessage = onShowMessage
        )
    }
}

@Composable
private fun PatrolDockedControlBar(
    session: OfficerSession,
    activePatrol: ActivePatrolUiState,
    selectedBeat: String,
    onSelectBeat: (String) -> Unit,
    onStartPatrol: (String) -> Unit,
    onPausePatrol: () -> Unit,
    onResumePatrol: () -> Unit,
    onEndPatrol: (notes: String, addToDailyDiary: Boolean) -> Unit,
    onAddQuickObservation: (category: String, note: String, photoPath: String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var showBeatMenu by remember { mutableStateOf(false) }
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

    if (!activePatrol.isTracking) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(0.9f)) {
                Surface(
                    onClick = { showBeatMenu = true },
                    shape = RoundedCornerShape(12.dp),
                    color = HrmsExecBg,
                    border = BorderStroke(1.dp, HrmsExecBorder),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = selectedBeat,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HeaderDeepGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Filled.Layers, contentDescription = "બીટ પસંદ કરો", tint = HeaderDeepGreen, modifier = Modifier.size(16.dp))
                    }
                }
                DropdownMenu(expanded = showBeatMenu, onDismissRequest = { showBeatMenu = false }) {
                    ForestCatalogs.beats.forEach { beat ->
                        DropdownMenuItem(
                            text = { Text(beat, fontFamily = GujaratiFontFamily) },
                            onClick = {
                                onSelectBeat(beat)
                                showBeatMenu = false
                            }
                        )
                    }
                }
            }

            Button(
                onClick = {
                    if (LocationHelper.hasLocationPermission(context)) {
                        onStartPatrol(selectedBeat)
                    } else {
                        showPrivacyDialog = true
                    }
                },
                enabled = session.role.canRunPatrolTracker,
                colors = ButtonDefaults.buttonColors(
                    containerColor = HeaderDeepGreen,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1.3f)
                    .heightIn(min = 48.dp)
                    .testTag("smart_patrol_start_button")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "લાઈવ પેટ્રોલિંગ ચાલુ",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (activePatrol.isPaused) {
                        "વિરામ • ${SmartPatrolEngine.formatTimerHHmmss(activePatrol.elapsedSeconds)}"
                    } else {
                        "લાઈવ • ${SmartPatrolEngine.formatTimerHHmmss(activePatrol.elapsedSeconds)} • ${String.format(Locale.US, "%.2f", activePatrol.distanceMeters / 1000.0)} km"
                    },
                    style = PatrolTabularStyle.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (activePatrol.isPaused) StatusWarningAmber else HeaderDeepGreen
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = activePatrol.beat,
                    fontFamily = GujaratiFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HrmsExecSlate,
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (activePatrol.isPaused) {
                    Button(
                        onClick = onResumePatrol,
                        colors = ButtonDefaults.buttonColors(containerColor = StatusPresentGreen),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("smart_patrol_resume_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("ચાલુ", maxLines = 1, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedButton(
                        onClick = onPausePatrol,
                        border = BorderStroke(1.dp, HeaderDeepGreen),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("smart_patrol_pause_button")
                    ) {
                        Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp), tint = HeaderDeepGreen)
                        Spacer(Modifier.width(3.dp))
                        Text("વિરામ", maxLines = 1, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                    }
                }

                Button(
                    onClick = { showStopDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = SosEmergencyRed),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("smart_patrol_stop_button")
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("બંધ કરો", maxLines = 1, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { showObsDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HeroPillGoldBg,
                        contentColor = HeaderDeepGreen
                    ),
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("smart_patrol_quick_obs_button")
                ) {
                    Icon(Icons.Filled.AddAPhoto, contentDescription = "ઝડપી અવલોકન", modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("અવલોકન", maxLines = 1, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("GPS લોકેશન મંજૂરી") },
            text = { Text("પેટ્રોલિંગ અને જીઓફેન્સિંગ એલર્ટ માટે GPS લોકેશન મંજૂરી જરૂરી છે. ટ્રેકિંગ ફક્ત તમે શરૂ કરો ત્યારે જ ચાલે છે.") },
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
                        testTag = "patrol_add_to_diary_checkbox"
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
private fun PatrolMapIconBtn(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = HeaderDeepGreen,
    bgColor: Color = Color.White.copy(alpha = 0.96f)
) {
    Surface(
        onClick = onClick,
        color = bgColor,
        shape = RoundedCornerShape(12.dp),
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, HeaderDeepGreen.copy(alpha = 0.12f)),
        modifier = Modifier.size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(22.dp))
        }
    }
}
