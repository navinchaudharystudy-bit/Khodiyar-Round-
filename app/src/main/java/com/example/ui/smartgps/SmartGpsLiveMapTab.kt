package com.example.ui.smartgps

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.PatrolSessionEntity
import com.example.data.local.StaffGpsStatusEntity
import com.example.ui.earth.*
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import com.example.util.GeoFenceAndBoundaryEngine
import com.example.util.GeoFenceZoneStatus
import com.example.viewmodel.ActivePatrolUiState
import com.example.viewmodel.GpsTimeRangePreset
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
internal fun SmartGpsLiveMapTab(
    beatName: String,
    officerName: String,
    activePatrol: ActivePatrolUiState,
    beatBoundaries: List<BeatBoundaryEntity>,
    teamStatuses: List<StaffGpsStatusEntity>,
    liveLat: Double?,
    liveLng: Double?,
    liveAlt: Double?,
    liveAcc: Float?,
    headingDeg: Float,
    stoppageCount: Int,
    selectedPreset: GpsTimeRangePreset,
    selectedStaffFilterId: String?,
    overlayPatrol: PatrolSessionEntity?,
    onSelectPreset: (GpsTimeRangePreset) -> Unit,
    onSelectStaffFilter: (String?) -> Unit,
    onClearOverlayPatrol: () -> Unit,
    onStartOrPausePatrol: () -> Unit,
    onStopPatrolClick: () -> Unit,
    onOpenObservationClick: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val mapController = rememberEarthViewMapController()

    var mapReady by remember { mutableStateOf(false) }
    var storeSnapshot by remember { mutableStateOf(EarthViewStore.load(context)) }
    var currentLayer by remember { mutableStateOf(EarthLayerType.SATELLITE) }
    var isTilt3D by remember { mutableStateOf(false) }
    var showBeatBorders by remember { mutableStateOf(true) }
    var showRoutes by remember { mutableStateOf(true) }
    var showAllTeam by remember { mutableStateOf(true) }
    var showLayerMenu by remember { mutableStateOf(false) }
    var rulerMode by remember { mutableStateOf(false) }
    var rulerState by remember { mutableStateOf(EarthRulerState()) }
    var dropPinMode by remember { mutableStateOf(false) }
    var pendingPinCoord by remember { mutableStateOf<Triple<Double, Double, Double?>?>(null) }

    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<EarthSearchResult>>(emptyList()) }

    val kmlImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                var fileName = "KML Layer"
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) fileName = c.getString(idx) ?: fileName
                }
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                EarthGeoImportAndSearch.parseOverlayFile(fileName, text)
            }.getOrNull()?.let { layer ->
                val next = storeSnapshot.copy(overlays = listOf(layer) + storeSnapshot.overlays)
                storeSnapshot = next
                EarthViewStore.save(context, next)
                mapController.pushGeoOverlays(next.overlays, fitBounds = true)
                onShowMessage("KML/GeoJSON ઉમેરાયું: ${layer.name}")
            } ?: onShowMessage("KML / GeoJSON વાંચવામાં ભૂલ આવી.")
        }
    }

    // Geofence check against Beat Boundaries
    val isOutOfBeat = remember(activePatrol.currentZoneStatus, liveLat, liveLng, beatBoundaries) {
        if (activePatrol.currentZoneStatus == GeoFenceZoneStatus.REVENUE_OUTSIDE) true
        else if (liveLat != null && liveLng != null && beatBoundaries.isNotEmpty()) {
            GeoFenceAndBoundaryEngine.evaluatePointAgainstBoundaries(liveLat, liveLng, beatBoundaries).isRevenueAlert
        } else false
    }

    // Sync overlays, boundaries, pins, team beacons, active route
    LaunchedEffect(mapReady, beatBoundaries, storeSnapshot.overlays, showBeatBorders) {
        if (!mapReady) return@LaunchedEffect
        val list = mutableListOf<EarthOverlayLayer>()
        if (showBeatBorders) {
            beatBoundaries.forEach { b ->
                val pts = GeoFenceAndBoundaryEngine.decodePointsJson(b.pointsJson)
                if (pts.size >= 3) {
                    list.add(
                        EarthOverlayLayer(
                            id = "beat_${b.id}",
                            name = b.beatName,
                            colorHex = b.colorHex.ifBlank { "#D4AF37" },
                            visible = true,
                            polygons = listOf(pts.map { it.lat to it.lng })
                        )
                    )
                }
            }
            list.addAll(storeSnapshot.overlays.filter { it.visible })
        }
        mapController.pushGeoOverlays(list, fitBounds = false)
    }

    LaunchedEffect(mapReady, storeSnapshot.pins, teamStatuses, showAllTeam) {
        if (!mapReady) return@LaunchedEffect
        val pins = storeSnapshot.pins.toMutableList()
        if (showAllTeam) {
            teamStatuses.filter { it.latitude != 0.0 && it.longitude != 0.0 }.forEach { st ->
                pins.add(
                    EarthPin(
                        id = "team_${st.staffId}",
                        lat = st.latitude,
                        lng = st.longitude,
                        altitudeMeters = st.altitude.takeIf { it != 0.0 },
                        category = EarthPinCategory.CAMP_NAKA,
                        title = "${st.staffName} (${SmartGpsFormatAndExport.formatAcc(st.accuracy)})"
                    )
                )
            }
        }
        mapController.pushPins(pins)
    }

    LaunchedEffect(mapReady, activePatrol.points, showRoutes) {
        if (!mapReady) return@LaunchedEffect
        if (showRoutes && activePatrol.points.isNotEmpty()) {
            mapController.pushActiveTrack(activePatrol.points.map { EarthTrackPoint(it.latitude, it.longitude, it.altitudeMeters) })
        } else {
            mapController.pushActiveTrack(emptyList())
        }
    }

    LaunchedEffect(mapReady, overlayPatrol, showRoutes) {
        if (!mapReady) return@LaunchedEffect
        if (showRoutes && overlayPatrol != null) {
            val pts = SmartGpsFormatAndExport.parseRoutePoints(overlayPatrol)
            val trk = EarthPatrolTrack(
                id = overlayPatrol.id,
                name = overlayPatrol.beat,
                beatName = overlayPatrol.beat,
                startTimeMillis = overlayPatrol.createdAtMillis,
                endTimeMillis = overlayPatrol.updatedAtMillis,
                elapsedSeconds = overlayPatrol.totalDurationMinutes * 60L,
                distanceMeters = overlayPatrol.distanceKm * 1000.0,
                points = pts.map { EarthTrackPoint(it.lat, it.lng, it.altitudeM, it.speedKmh, 0f, it.timestampMs) }
            )
            mapController.pushSavedTrackOverlay(trk, fitBounds = true)
        } else {
            mapController.pushSavedTrackOverlay(null, fitBounds = false)
        }
    }

    LaunchedEffect(mapReady, liveLat, liveLng, liveAcc, headingDeg) {
        if (mapReady && liveLat != null && liveLng != null) {
            mapController.updateLiveLocation(liveLat, liveLng, liveAcc ?: 0f, headingDeg)
        }
    }

    // Return to Start distance & bearing
    val startPt = activePatrol.points.firstOrNull()
    val returnDistM = remember(startPt, liveLat, liveLng) {
        if (startPt != null && liveLat != null && liveLng != null) {
            SmartGpsFormatAndExport.haversineMeters(liveLat, liveLng, startPt.latitude, startPt.longitude)
        } else null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC))
    ) {
        // Top Search & Single-Line Filter Chips
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("સ્થળ અથવા Lat, Lng શોધો...", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "શોધો", tint = HeaderDeepGreen, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = ""; searchResults = emptyList() }) {
                            Icon(Icons.Filled.Close, contentDescription = "સાફ કરો", modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    focusManager.clearFocus()
                    scope.launch {
                        searchResults = EarthGeoImportAndSearch.search(searchQuery, storeSnapshot.pins)
                        if (searchResults.size == 1) {
                            val r = searchResults.first()
                            mapController.flyTo(r.lat, r.lng, 16)
                            searchResults = emptyList()
                        }
                    }
                }),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            )

            // Single-line horizontally scrollable filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MapChip("બીટ બોર્ડર", showBeatBorders) { showBeatBorders = !showBeatBorders }
                MapChip("રૂટ", showRoutes) { showRoutes = !showRoutes }
                MapChip("તમામ ટીમ", showAllTeam) { showAllTeam = !showAllTeam; onSelectStaffFilter(null) }
                MapChip(officerName.ifBlank { "N.K. Chaudhari" }, selectedStaffFilterId != null) {
                    onSelectStaffFilter(if (selectedStaffFilterId == null) "self" else null)
                }
                listOf(GpsTimeRangePreset.H1, GpsTimeRangePreset.H6, GpsTimeRangePreset.H24, GpsTimeRangePreset.D7).forEach { p ->
                    MapChip(p.labelGu, selectedPreset == p) { onSelectPreset(p) }
                }
            }
        }

        // Interactive 3D Earth Map Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            EarthViewLeafletMap(
                controller = mapController,
                modifier = Modifier.fillMaxSize(),
                onMapReady = {
                    mapReady = true
                    if (liveLat != null && liveLng != null) {
                        mapController.flyTo(liveLat, liveLng, 16)
                    } else {
                        mapController.flyTo(GIRNAR_DEFAULT_LAT, GIRNAR_DEFAULT_LNG, GIRNAR_DEFAULT_ZOOM)
                    }
                },
                onDropPinPicked = { lat, lng ->
                    dropPinMode = false
                    mapController.setDropPinMode(false)
                    pendingPinCoord = Triple(lat, lng, liveAlt)
                },
                onLongPressDropPin = { lat, lng ->
                    pendingPinCoord = Triple(lat, lng, liveAlt)
                },
                onRulerUpdated = { rulerState = it }
            )

            // Search results dropdown
            if (searchResults.isNotEmpty()) {
                Surface(
                    color = Color.White,
                    shadowElevation = 6.dp,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Column {
                        searchResults.forEach { res ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        mapController.flyTo(res.lat, res.lng, 16)
                                        searchResults = emptyList()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Place, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(res.label, fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // Geofence Alert Badge + Overlay Clear Badge
            Column(
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (isOutOfBeat) {
                    Surface(
                        color = Color(0xFFB91C1C),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, Color.White)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Text("બીટ બહાર", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.White)
                        }
                    }
                }
                if (returnDistM != null && activePatrol.isTracking) {
                    Surface(
                        color = HeaderDeepGreen.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, HeroPillGoldBg)
                    ) {
                        Text(
                            text = "↺ શરૂઆત તરફ: ${String.format(Locale.US, "%.0f m", returnDistM)}",
                            style = TextStyle(fontFamily = GujaratiFontFamily, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = HeroPillGoldBg, fontFeatureSettings = "tnum"),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
                if (overlayPatrol != null) {
                    Surface(
                        color = HeaderDeepGreen.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable(onClick = onClearOverlayPatrol)
                    ) {
                        Text(
                            text = "✕ ${overlayPatrol.beat} (${overlayPatrol.date})",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 10.5.sp,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Ruler Result Banner
            if (rulerMode) {
                Surface(
                    color = HeaderDeepGreen.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (rulerState.isPolygon) {
                                "ક્ષેત્રફળ: ${SmartGpsFormatAndExport.formatAreaGujarati(rulerState.areaSqMeters)}"
                            } else {
                                "અંતર: ${String.format(Locale.US, "%.1f m (%.2f km)", rulerState.distanceMeters, rulerState.distanceMeters / 1000.0)}"
                            },
                            style = TextStyle(fontFamily = GujaratiFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = HeroPillGoldBg, fontFeatureSettings = "tnum")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                val next = !rulerState.isPolygon
                                mapController.setRulerPolygon(next)
                            }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                                Text(if (rulerState.isPolygon) "લાઈન અંતર" else "બહુકોણ ક્ષેત્રફળ", fontFamily = GujaratiFontFamily, fontSize = 10.5.sp, color = Color.White)
                            }
                            TextButton(onClick = { mapController.undoRulerPoint() }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                                Text("Undo", fontFamily = HeaderEnglishSansFamily, fontSize = 10.5.sp, color = Color.White)
                            }
                            TextButton(onClick = { mapController.clearRuler() }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                                Text("સાફ", fontFamily = GujaratiFontFamily, fontSize = 10.5.sp, color = Color(0xFFFCA5A5))
                            }
                        }
                    }
                }
            }

            // Right Vertical Toolbar (6 clean icons)
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MapToolButton(
                    icon = Icons.Filled.Public,
                    contentDesc = "2D / 3D ટોગલ",
                    active = isTilt3D,
                    label = if (isTilt3D) "3D" else "2D"
                ) {
                    isTilt3D = !isTilt3D
                    mapController.setTilt3D(isTilt3D)
                }
                Box {
                    MapToolButton(Icons.Filled.Layers, "લેયર & KML", showLayerMenu) { showLayerMenu = !showLayerMenu }
                    DropdownMenu(expanded = showLayerMenu, onDismissRequest = { showLayerMenu = false }) {
                        EarthLayerType.entries.forEach { layer ->
                            DropdownMenuItem(
                                text = { Text(layer.label, fontFamily = HeaderEnglishSansFamily, fontSize = 12.5.sp) },
                                onClick = {
                                    currentLayer = layer
                                    mapController.setLayer(layer)
                                    showLayerMenu = false
                                }
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("KML / GeoJSON ઇમ્પોર્ટ કરો", fontFamily = GujaratiFontFamily) },
                            onClick = {
                                showLayerMenu = false
                                kmlImporter.launch(arrayOf("*/*"))
                            }
                        )
                    }
                }
                MapToolButton(Icons.Filled.Add, "ઝૂમ ઇન", false) { mapController.zoomIn() }
                MapToolButton(Icons.Filled.Remove, "ઝૂમ આઉટ", false) { mapController.zoomOut() }
                MapToolButton(Icons.Filled.MyLocation, "મારું લોકેશન", false) {
                    if (liveLat != null && liveLng != null) mapController.flyTo(liveLat, liveLng, 16)
                    else onShowMessage("GPS સિગ્નલ ઉપલબ્ધ નથી.")
                }
                MapToolButton(Icons.Filled.Straighten, "માપન (Ruler)", rulerMode) {
                    rulerMode = !rulerMode
                    if (rulerMode) { dropPinMode = false; mapController.setDropPinMode(false) }
                    mapController.setRulerMode(rulerMode)
                }
                MapToolButton(Icons.Filled.AddLocationAlt, "પિન ઉમેરો", dropPinMode) {
                    dropPinMode = !dropPinMode
                    if (dropPinMode) { rulerMode = false; mapController.setRulerMode(false) }
                    mapController.setDropPinMode(dropPinMode)
                    if (dropPinMode) onShowMessage("નકશા પર પિન મૂકવા માટે કોઈ પણ જગ્યાએ ટૅપ કરો")
                }
            }

            // Floating 7-decimal Coordinate Strip with one-tap Copy
            Surface(
                color = HeaderDeepGreen.copy(alpha = 0.90f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.65f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                val stripText = "Lat: ${SmartGpsFormatAndExport.formatCoord7(liveLat)} | Lng: ${SmartGpsFormatAndExport.formatCoord7(liveLng)} | Alt: ${SmartGpsFormatAndExport.formatAlt(liveAlt)} | Acc: ${SmartGpsFormatAndExport.formatAcc(liveAcc)}"
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stripText,
                        style = TextStyle(fontFamily = HeaderEnglishSansFamily, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = HeroPillGoldBg, fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            SmartGpsFormatAndExport.copyText(context, "Coordinates", stripText)
                            onShowMessage("કોઓર્ડિનેટ્સ કોપી થયા ✓")
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "કોપી કરો", tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }

        // Live Patrol Control Dock (right below map, safe-area padded above system nav bar)
        Surface(
            color = Color.White,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // 3 Mini KPI Cards
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    DockMetricCard("ટાઈમર", SmartGpsFormatAndExport.formatDuration(activePatrol.elapsedSeconds), Modifier.weight(1f))
                    DockMetricCard("અંતર", String.format(Locale.US, "%.2f km", activePatrol.distanceMeters / 1000.0), Modifier.weight(1f))
                    DockMetricCard("સરેરાશ ઝડપ", String.format(Locale.US, "%.1f km/h", activePatrol.avgSpeedKmh), Modifier.weight(1f))
                }

                // Small status badges
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmallStatusBadge("GPS ${SmartGpsFormatAndExport.formatAcc(liveAcc ?: activePatrol.lastAccuracyMeters.takeIf { it > 0f })}")
                    SmallStatusBadge("પોઈન્ટ્સ: ${activePatrol.points.size}")
                    SmallStatusBadge("સ્ટોપેજ: ${maxOf(stoppageCount, activePatrol.stayPoints.size)}")
                    SmallStatusBadge("અવલોકન: ${activePatrol.observations.size}")
                }

                // 3 Big Action Buttons
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onStartOrPausePatrol,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (activePatrol.isTracking && !activePatrol.isPaused) Color(0xFFD97706) else Color(0xFF16A34A)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier.weight(1.1f).heightIn(min = 48.dp).testTag("smart_patrol_start_pause_btn")
                    ) {
                        Text(
                            text = when {
                                !activePatrol.isTracking -> "▶ ચાલુ કરો"
                                activePatrol.isPaused -> "▶ ફરી ચાલુ"
                                else -> "⏸ વિરામ"
                            },
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                    Button(
                        onClick = onStopPatrolClick,
                        enabled = activePatrol.isTracking,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("smart_patrol_stop_btn")
                    ) {
                        Text("■ બંધ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White, maxLines = 1)
                    }
                    Button(
                        onClick = onOpenObservationClick,
                        colors = ButtonDefaults.buttonColors(containerColor = HeroPillGoldBg, contentColor = HeaderDeepGreen),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier.weight(1.05f).heightIn(min = 48.dp).testTag("smart_patrol_obs_btn")
                    ) {
                        Text("📷 અવલોકન", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
    }

    pendingPinCoord?.let { (lat, lng, alt) ->
        QuickMapPinDialog(
            lat = lat,
            lng = lng,
            altitude = alt,
            onSave = { cat, title, note ->
                val pin = EarthPin(
                    lat = lat,
                    lng = lng,
                    altitudeMeters = alt,
                    category = cat,
                    title = title,
                    note = note
                )
                val next = storeSnapshot.copy(pins = listOf(pin) + storeSnapshot.pins)
                storeSnapshot = next
                EarthViewStore.save(context, next)
                onShowMessage("પિન સેવ થઈ: $title ✓")
            },
            onDismiss = { pendingPinCoord = null }
        )
    }
}

@Composable
private fun MapChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) HeaderDeepGreen else Color(0xFFF1F5F9),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, if (selected) HeaderRoyalGold else Color(0xFFCBD5E1)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontFamily = GujaratiFontFamily,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) HeroPillGoldBg else Color(0xFF334155),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun MapToolButton(
    icon: ImageVector,
    contentDesc: String,
    active: Boolean,
    label: String? = null,
    onClick: () -> Unit
) {
    Surface(
        color = if (active) HeroPillGoldBg else Color.White.copy(alpha = 0.94f),
        shape = CircleShape,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, if (active) HeaderDeepGreen else Color(0xFFCBD5E1)),
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (label != null) {
                Text(
                    text = label,
                    style = TextStyle(fontFamily = HeaderEnglishSansFamily, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                )
            } else {
                Icon(icon, contentDescription = contentDesc, tint = HeaderDeepGreen, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun DockMetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = Color(0xFFF8FAFC),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontFamily = GujaratiFontFamily, fontSize = 9.5.sp, color = Color(0xFF64748B), maxLines = 1)
            Text(
                text = value,
                style = TextStyle(fontFamily = HeaderEnglishSansFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = HeaderDeepGreen, fontFeatureSettings = "tnum"),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SmallStatusBadge(text: String) {
    Surface(color = HeaderDeepGreen.copy(alpha = 0.08f), shape = RoundedCornerShape(50)) {
        Text(
            text = text,
            style = TextStyle(fontFamily = GujaratiFontFamily, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = HeaderDeepGreen, fontFeatureSettings = "tnum"),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
