package com.example.ui.earth

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.preferences.OfficerSession
import com.example.ui.theme.*
import com.example.util.CompassHelper
import com.example.util.GpsCoordinate
import com.example.util.LocationHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val GlassDarkBg = Color(0xD90B3624)
private val GlassLightBg = Color(0xEBFFFFFF)
private val SlateMapFallback = Color(0xFFE2E8F0)
private val TabularStyle = TextStyle(
    fontFamily = HeaderEnglishSansFamily,
    fontFeatureSettings = "tnum"
)

@Composable
fun EarthViewScreen(
    session: OfficerSession,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val mapController = rememberEarthViewMapController()

    // Persistent data (pins, saved tracks, KML/GeoJSON overlays)
    var storeSnapshot by remember { mutableStateOf(EarthViewStore.load(context)) }
    fun updateSnapshot(next: EarthViewStore.Snapshot) {
        storeSnapshot = next
        EarthViewStore.save(context, next)
    }

    // Core map controls
    var mapReady by remember { mutableStateOf(false) }
    var currentLayer by remember { mutableStateOf(EarthLayerType.SATELLITE) }
    var showLayerMenu by remember { mutableStateOf(false) }
    var isTilt3D by remember { mutableStateOf(false) }
    var rulerMode by remember { mutableStateOf(false) }
    var rulerState by remember { mutableStateOf(EarthRulerState()) }
    var dropPinPickMode by remember { mutableStateOf(false) }

    // Search state
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<EarthSearchResult>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    // Dialog / Sheet state
    var pendingPinCoord by remember { mutableStateOf<Triple<Double, Double, Double?>?>(null) }
    var selectedPin by remember { mutableStateOf<EarthPin?>(null) }
    var showLiveInfoSheet by remember { mutableStateOf(false) }
    var showTracksDialog by remember { mutableStateOf(false) }
    var activeOverlayTrackId by remember { mutableStateOf<String?>(null) }

    // Export state
    var pendingExportGpx by remember { mutableStateOf<EarthPatrolTrack?>(null) }
    var pendingExportKml by remember { mutableStateOf<EarthPatrolTrack?>(null) }

    // Live GPS & Compass
    var hasLocPerm by remember { mutableStateOf(LocationHelper.hasLocationPermission(context)) }
    var liveCoord by remember { mutableStateOf<GpsCoordinate?>(null) }
    val headingDeg by remember(context) {
        CompassHelper.azimuthDegreesFlow(context)
    }.collectAsStateWithLifecycle(initialValue = 0f)

    val locPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocPerm = granted
        if (granted) {
            scope.launch {
                LocationHelper.getCurrentLocation(context)?.let { coord ->
                    liveCoord = coord
                    mapController.updateLiveLocation(coord.latitude, coord.longitude, coord.accuracyMeters, headingDeg)
                    mapController.flyTo(coord.latitude, coord.longitude, 16)
                }
            }
        } else {
            onShowMessage("GPS location permission is required for live tracking.")
        }
    }

    // Export launchers (GPX 1.1 & KML)
    val gpxExporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/gpx+xml")
    ) { uri ->
        val trk = pendingExportGpx
        pendingExportGpx = null
        if (uri != null && trk != null) {
            val wps = storeSnapshot.pins.filter { it.patrolId == trk.id || it.id in trk.waypointIds }
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(EarthExportHelper.buildGpxXml(trk, wps).toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onShowMessage("GPX 1.1 file exported successfully.")
            }.onFailure {
                onShowMessage("Failed to export GPX file.")
            }
        }
    }

    val kmlExporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.google-earth.kml+xml")
    ) { uri ->
        val trk = pendingExportKml
        pendingExportKml = null
        if (uri != null && trk != null) {
            val wps = storeSnapshot.pins.filter { it.patrolId == trk.id || it.id in trk.waypointIds }
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(EarthExportHelper.buildKmlXml(trk, wps).toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onShowMessage("Google Earth KML exported successfully.")
            }.onFailure {
                onShowMessage("Failed to export KML file.")
            }
        }
    }

    // Zero-permission KML / GeoJSON importer
    val overlayImporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                var fileName = "Imported Boundary"
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) fileName = c.getString(idx) ?: fileName
                }
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                EarthGeoImportAndSearch.parseOverlayFile(fileName, text)
            }.getOrNull()?.let { layer ->
                val next = storeSnapshot.copy(overlays = listOf(layer) + storeSnapshot.overlays)
                updateSnapshot(next)
                mapController.pushGeoOverlays(next.overlays, fitBounds = true)
                onShowMessage("Imported overlay: ${layer.name}")
            } ?: onShowMessage("Could not parse KML / GeoJSON geometry.")
        }
    }

    // Stream native GPS updates while screen is visible
    LaunchedEffect(hasLocPerm) {
        if (hasLocPerm) {
            LocationHelper.getCurrentLocation(context)?.let { liveCoord = it }
            LocationHelper.locationUpdatesFlow(
                context = context,
                intervalMs = 2_000L,
                minDistanceMeters = 2f
            ).collect { coord ->
                liveCoord = coord
                if (mapReady) {
                    mapController.updateLiveLocation(coord.latitude, coord.longitude, coord.accuracyMeters, headingDeg)
                }
            }
        }
    }

    // Keep heading cone updated smoothly
    LaunchedEffect(headingDeg, liveCoord, mapReady) {
        val c = liveCoord
        if (mapReady && c != null) {
            mapController.updateLiveLocation(c.latitude, c.longitude, c.accuracyMeters, headingDeg)
        }
    }

    // Initial map sync & guaranteed invalidateSize() 300ms after open
    LaunchedEffect(mapReady) {
        if (mapReady) {
            delay(300L)
            mapController.invalidateSize()
        }
    }

    LaunchedEffect(mapReady, storeSnapshot.pins, storeSnapshot.overlays) {
        if (mapReady) {
            mapController.pushPins(storeSnapshot.pins)
            mapController.pushGeoOverlays(storeSnapshot.overlays, fitBounds = false)
        }
    }

    fun openGoogleMaps(lat: Double, lng: Double, label: String) {
        val encoded = Uri.encode(label)
        val uri = Uri.parse("geo:$lat,$lng?q=$lat,$lng($encoded)")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/?q=$lat,$lng")))
            }.onFailure {
                onShowMessage("No maps app available.")
            }
        }
    }

    fun triggerSearch() {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            searchResults = emptyList()
            return
        }
        focusManager.clearFocus()
        scope.launch {
            isSearching = true
            searchResults = EarthGeoImportAndSearch.search(q, storeSnapshot.pins)
            isSearching = false
            if (searchResults.isEmpty()) {
                onShowMessage("No matching location found.")
            }
        }
    }

    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateMapFallback)
    ) {
        // === FULL-SCREEN MAP CANVAS ===
        EarthViewLeafletMap(
            controller = mapController,
            modifier = Modifier
                .fillMaxSize()
                .heightIn(min = 360.dp),
            onMapReady = {
                mapReady = true
                mapController.setLayer(currentLayer)
                mapController.pushPins(storeSnapshot.pins)
                mapController.pushGeoOverlays(storeSnapshot.overlays, fitBounds = false)
                liveCoord?.let {
                    mapController.updateLiveLocation(it.latitude, it.longitude, it.accuracyMeters, headingDeg)
                }
            },
            onPinClick = { pinId ->
                selectedPin = storeSnapshot.pins.firstOrNull { it.id == pinId }
                showLiveInfoSheet = false
            },
            onLiveLocationClick = { _, _ ->
                selectedPin = null
                showLiveInfoSheet = true
            },
            onLongPressDropPin = { lat, lng ->
                pendingPinCoord = Triple(lat, lng, liveCoord?.altitudeMeters?.takeIf { it != 0.0 })
            },
            onDropPinPicked = { lat, lng ->
                dropPinPickMode = false
                pendingPinCoord = Triple(lat, lng, liveCoord?.altitudeMeters?.takeIf { it != 0.0 })
            },
            onRulerUpdated = { rulerState = it }
        )

        // === STRUCTURED OVERLAY (prevents Compass / Cancel overlap on every screen size) ===
        Column(modifier = Modifier.fillMaxSize()) {
            // --- TOP GLASSMORPHIC SEARCH BAR + CONTEXT HUD ---
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = GlassLightBg,
                    border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.55f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = "Search", tint = HeaderDeepGreen, modifier = Modifier.size(20.dp))
                        TextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                if (it.isBlank()) searchResults = emptyList()
                            },
                            placeholder = {
                                Text("Search place or Lat, Lng...", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { triggerSearch() }),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier.weight(1f).testTag("earth_search_input")
                        )
                        if (isSearching) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = HeaderDeepGreen)
                            Spacer(Modifier.width(8.dp))
                        } else if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = ""; searchResults = emptyList() }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear", tint = Color(0xFF64748B))
                            }
                        }
                        IconButton(
                            onClick = { triggerSearch() },
                            modifier = Modifier.testTag("earth_search_go_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Go", tint = HeaderDeepGreen)
                        }
                    }
                }

                // Search Results Dropdown
                if (searchResults.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = GlassLightBg,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        shadowElevation = 6.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            searchResults.forEachIndexed { idx, item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            searchResults = emptyList()
                                            searchQuery = item.label
                                            focusManager.clearFocus()
                                            mapController.flyTo(item.lat, item.lng, 16)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Filled.Place, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(18.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.label, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = HeaderDeepGreen, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (item.subtitle.isNotBlank()) {
                                            Text(item.subtitle, fontSize = 11.sp, color = Color(0xFF64748B), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                                if (idx < searchResults.lastIndex) HorizontalDivider(color = Color(0xFFE2E8F0))
                            }
                        }
                    }
                }

                // Drop Pin Mode Hint (cleanly separated above map controls so Compass never overlaps Cancel)
                AnimatedVisibility(visible = dropPinPickMode) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GlassDarkBg,
                        border = BorderStroke(1.dp, HeaderRoyalGold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Tap anywhere on map to drop pin",
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = {
                                    dropPinPickMode = false
                                    mapController.setDropPinMode(false)
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Cancel", color = HeroPillGoldBg, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Ruler Distance / Area HUD
                AnimatedVisibility(visible = rulerMode) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = GlassDarkBg,
                        border = BorderStroke(1.dp, HeaderRoyalGold),
                        modifier = Modifier.fillMaxWidth().testTag("earth_ruler_hud")
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text(
                                        "Distance: ${EarthFormatters.formatDistance(rulerState.distanceMeters)}",
                                        style = TabularStyle,
                                        color = HeroPillGoldBg,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    if (rulerState.isPolygon) {
                                        Text(
                                            "Area: ${formatAreaSummary(rulerState.areaSqMeters)}",
                                            style = TabularStyle,
                                            color = Color.White,
                                            fontSize = 11.5.sp
                                        )
                                    } else {
                                        Text("Tap points on map (${rulerState.pointCount} pts)", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                                    }
                                }
                                Row {
                                    IconButton(onClick = { mapController.undoRulerPoint() }) {
                                        Icon(Icons.Filled.Undo, contentDescription = "Undo", tint = Color.White)
                                    }
                                    IconButton(onClick = { mapController.clearRuler() }) {
                                        Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear", tint = Color(0xFFFCA5A5))
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = rulerState.isPolygon,
                                    onClick = { mapController.setRulerPolygon(!rulerState.isPolygon) },
                                    label = { Text(if (rulerState.isPolygon) "Polygon Closed" else "Close Polygon (Area)", fontSize = 11.sp) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                                TextButton(
                                    onClick = {
                                        rulerMode = false
                                        mapController.setRulerMode(false)
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Done", color = HeroPillGoldBg, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // --- MIDDLE AREA: Right-side Floating Glassmorphic Controls (always below top HUD) ---
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 10.dp, top = 8.dp, bottom = 8.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Compass Widget (tap resets bearing to North)
                    GlassCircleAction(
                        onClick = {
                            mapController.resetNorth()
                            isTilt3D = false
                            mapController.setTilt3D(false)
                            onShowMessage("Oriented to North")
                        },
                        contentDescription = "Compass Reset North",
                        testTag = "earth_compass_btn"
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Explore,
                            contentDescription = null,
                            tint = HeaderRoyalGold,
                            modifier = Modifier.size(22.dp).rotate(-headingDeg)
                        )
                    }

                    // 2D / 3D Tilt Toggle
                    GlassCircleAction(
                        onClick = {
                            isTilt3D = !isTilt3D
                            mapController.setTilt3D(isTilt3D)
                        },
                        active = isTilt3D,
                        contentDescription = "Toggle 3D Terrain Tilt",
                        testTag = "earth_tilt_3d_btn"
                    ) {
                        Text(
                            text = if (isTilt3D) "3D" else "2D",
                            style = TabularStyle,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isTilt3D) HeaderDeepGreen else Color.White
                        )
                    }

                    // Layer Switcher
                    Box {
                        GlassCircleAction(
                            onClick = { showLayerMenu = !showLayerMenu },
                            active = showLayerMenu,
                            contentDescription = "Switch Map Layer",
                            testTag = "earth_layers_btn"
                        ) {
                            Icon(Icons.Filled.Layers, contentDescription = null, tint = if (showLayerMenu) HeaderDeepGreen else Color.White, modifier = Modifier.size(20.dp))
                        }
                        DropdownMenu(
                            expanded = showLayerMenu,
                            onDismissRequest = { showLayerMenu = false }
                        ) {
                            EarthLayerType.entries.forEach { lyr ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(lyr.label, fontWeight = if (currentLayer == lyr) FontWeight.Bold else FontWeight.Medium)
                                            Text(lyr.subtitle, fontSize = 11.sp, color = Color(0xFF64748B))
                                        }
                                    },
                                    leadingIcon = {
                                        if (currentLayer == lyr) Icon(Icons.Filled.Check, contentDescription = null, tint = HeaderDeepGreen)
                                    },
                                    onClick = {
                                        currentLayer = lyr
                                        showLayerMenu = false
                                        mapController.setLayer(lyr)
                                    }
                                )
                            }
                        }
                    }

                    // Zoom +/-
                    GlassCircleAction(onClick = { mapController.zoomIn() }, contentDescription = "Zoom In", testTag = "earth_zoom_in") {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    GlassCircleAction(onClick = { mapController.zoomOut() }, contentDescription = "Zoom Out", testTag = "earth_zoom_out") {
                        Icon(Icons.Filled.Remove, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                    }

                    // My Location (Live GPS Center)
                    GlassCircleAction(
                        onClick = {
                            if (!hasLocPerm) {
                                locPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            } else {
                                scope.launch {
                                    val coord = LocationHelper.getCurrentLocation(context) ?: liveCoord
                                    if (coord != null) {
                                        liveCoord = coord
                                        mapController.updateLiveLocation(coord.latitude, coord.longitude, coord.accuracyMeters, headingDeg)
                                        mapController.flyTo(coord.latitude, coord.longitude, 17)
                                        showLiveInfoSheet = true
                                        selectedPin = null
                                    } else {
                                        onShowMessage("GPS signal unavailable.")
                                    }
                                }
                            }
                        },
                        contentDescription = "My Location",
                        testTag = "earth_my_location_btn"
                    ) {
                        Icon(Icons.Filled.MyLocation, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                    }

                    // Ruler Tool
                    GlassCircleAction(
                        onClick = {
                            rulerMode = !rulerMode
                            if (rulerMode) dropPinPickMode = false
                            mapController.setDropPinMode(false)
                            mapController.setRulerMode(rulerMode)
                        },
                        active = rulerMode,
                        contentDescription = "Distance and Area Ruler",
                        testTag = "earth_ruler_btn"
                    ) {
                        Icon(Icons.Filled.Straighten, contentDescription = null, tint = if (rulerMode) HeaderDeepGreen else Color.White, modifier = Modifier.size(20.dp))
                    }

                    // Drop Pin (tap map)
                    GlassCircleAction(
                        onClick = {
                            dropPinPickMode = !dropPinPickMode
                            if (dropPinPickMode) {
                                rulerMode = false
                                mapController.setRulerMode(false)
                            }
                            mapController.setDropPinMode(dropPinPickMode)
                            if (dropPinPickMode) onShowMessage("Tap on map or long-press anywhere to drop a pin.")
                        },
                        active = dropPinPickMode,
                        contentDescription = "Drop Waypoint Pin",
                        testTag = "earth_drop_pin_btn"
                    ) {
                        Icon(Icons.Filled.AddLocationAlt, contentDescription = null, tint = if (dropPinPickMode) HeaderDeepGreen else HeaderRoyalGold, modifier = Modifier.size(20.dp))
                    }

                    // Pin GPS (instant pin at current GPS position)
                    GlassCircleAction(
                        onClick = {
                            val lat = liveCoord?.latitude ?: GIRNAR_DEFAULT_LAT
                            val lng = liveCoord?.longitude ?: GIRNAR_DEFAULT_LNG
                            pendingPinCoord = Triple(lat, lng, liveCoord?.altitudeMeters?.takeIf { it != 0.0 })
                        },
                        contentDescription = "Pin GPS",
                        testTag = "earth_pin_gps_btn"
                    ) {
                        Icon(Icons.Filled.PushPin, contentDescription = null, tint = HeaderRoyalGold, modifier = Modifier.size(20.dp))
                    }

                    // Open in Google Maps
                    GlassCircleAction(
                        onClick = {
                            val pin = selectedPin
                            if (pin != null) {
                                openGoogleMaps(pin.lat, pin.lng, pin.title)
                            } else {
                                val lat = liveCoord?.latitude ?: GIRNAR_DEFAULT_LAT
                                val lng = liveCoord?.longitude ?: GIRNAR_DEFAULT_LNG
                                openGoogleMaps(lat, lng, "Guard Live Position")
                            }
                        },
                        contentDescription = "Open in Google Maps",
                        testTag = "earth_open_gmaps_btn"
                    ) {
                        Icon(Icons.Filled.Navigation, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(20.dp))
                    }

                    // Saved Tracks & KML/GeoJSON Overlays viewer
                    GlassCircleAction(
                        onClick = { showTracksDialog = true },
                        contentDescription = "Saved Tracks and Overlays",
                        testTag = "earth_tracks_btn"
                    ) {
                        Icon(Icons.Filled.Route, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // --- BOTTOM INFO SHEET / CLEAN PIN GPS & COORDINATES BAR ---
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp + navBottomPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Clear overlay track badge if viewing a saved track
                if (activeOverlayTrackId != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GlassDarkBg,
                        border = BorderStroke(1.dp, HeaderRoyalGold),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Viewing saved track", color = HeroPillGoldBg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            IconButton(onClick = {
                                activeOverlayTrackId = null
                                mapController.pushSavedTrackOverlay(null)
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = "Hide track", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                val pin = selectedPin
                if (pin != null) {
                    EarthBottomInfoCard(
                        title = pin.title,
                        subtitle = pin.category.label,
                        lat = pin.lat,
                        lng = pin.lng,
                        altitudeMeters = pin.altitudeMeters,
                        note = pin.note,
                        timestampMillis = pin.timestampMillis,
                        badgeEmoji = pin.category.emoji,
                        onClose = { selectedPin = null },
                        onOpenGoogleMaps = { openGoogleMaps(pin.lat, pin.lng, pin.title) },
                        onDeletePin = {
                            val next = storeSnapshot.copy(pins = storeSnapshot.pins.filterNot { it.id == pin.id })
                            updateSnapshot(next)
                            selectedPin = null
                            onShowMessage("Waypoint removed.")
                        }
                    )
                } else if (showLiveInfoSheet) {
                    val c = liveCoord
                    EarthBottomInfoCard(
                        title = "My Live Location",
                        subtitle = "${session.displayName.ifBlank { "Forest Guard" }} • ${session.assignedBeat}",
                        lat = c?.latitude,
                        lng = c?.longitude,
                        altitudeMeters = c?.altitudeMeters,
                        speedKmh = c?.speedKmh?.toDouble(),
                        accuracyMeters = c?.accuracyMeters,
                        badgeEmoji = "🧭",
                        onClose = { showLiveInfoSheet = false },
                        showOpenMapsButton = false,
                        onOpenGoogleMaps = {
                            val lat = c?.latitude ?: GIRNAR_DEFAULT_LAT
                            val lng = c?.longitude ?: GIRNAR_DEFAULT_LNG
                            openGoogleMaps(lat, lng, "Guard Live Position")
                        }
                    )
                } else {
                    // Clean slim Lat | Lng | Alt | Acc telemetry strip (no big buttons)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = GlassDarkBg,
                        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.60f)),
                        shadowElevation = 6.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Lat: ${EarthFormatters.formatCoord(liveCoord?.latitude)}", style = TabularStyle, fontSize = 10.5.sp, color = HeroPillGoldBg)
                            Text("|", fontSize = 10.sp, color = Color.White.copy(alpha = 0.35f))
                            Text("Lng: ${EarthFormatters.formatCoord(liveCoord?.longitude)}", style = TabularStyle, fontSize = 10.5.sp, color = HeroPillGoldBg)
                            Text("|", fontSize = 10.sp, color = Color.White.copy(alpha = 0.35f))
                            Text("Alt: ${EarthFormatters.formatAltitude(liveCoord?.altitudeMeters)}", style = TabularStyle, fontSize = 10.5.sp, color = Color.White)
                            Text("|", fontSize = 10.sp, color = Color.White.copy(alpha = 0.35f))
                            Text("Acc: ${EarthFormatters.formatAccuracy(liveCoord?.accuracyMeters)}", style = TabularStyle, fontSize = 10.5.sp, color = Color(0xFFCBD5E1))
                        }
                    }
                }
            }
        }
    }

    // === DIALOGS ===
    pendingPinCoord?.let { (lat, lng, alt) ->
        EarthPinFormDialog(
            lat = lat,
            lng = lng,
            altitudeMeters = alt,
            onDismiss = { pendingPinCoord = null },
            onSave = { category, title, note ->
                val pin = EarthPin(
                    lat = lat,
                    lng = lng,
                    altitudeMeters = alt,
                    category = category,
                    title = title,
                    note = note
                )
                val next = storeSnapshot.copy(pins = listOf(pin) + storeSnapshot.pins)
                updateSnapshot(next)
                pendingPinCoord = null
                onShowMessage("Saved pin: ${pin.title}")
            }
        )
    }

    if (showTracksDialog) {
        EarthTracksManagerDialog(
            tracks = storeSnapshot.tracks,
            overlays = storeSnapshot.overlays,
            onDismiss = { showTracksDialog = false },
            onViewTrack = { trk ->
                activeOverlayTrackId = trk.id
                mapController.pushSavedTrackOverlay(trk, fitBounds = true)
                showTracksDialog = false
            },
            onExportGpx = { trk ->
                pendingExportGpx = trk
                gpxExporter.launch("${trk.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.gpx")
            },
            onExportKml = { trk ->
                pendingExportKml = trk
                kmlExporter.launch("${trk.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.kml")
            },
            onDeleteTrack = { id ->
                updateSnapshot(storeSnapshot.copy(tracks = storeSnapshot.tracks.filterNot { it.id == id }))
                if (activeOverlayTrackId == id) {
                    activeOverlayTrackId = null
                    mapController.pushSavedTrackOverlay(null)
                }
            },
            onToggleOverlay = { id ->
                val updated = storeSnapshot.overlays.map { if (it.id == id) it.copy(visible = !it.visible) else it }
                updateSnapshot(storeSnapshot.copy(overlays = updated))
            },
            onDeleteOverlay = { id ->
                val updated = storeSnapshot.overlays.filterNot { it.id == id }
                updateSnapshot(storeSnapshot.copy(overlays = updated))
            },
            onImportOverlayClick = {
                overlayImporter.launch(arrayOf("*/*"))
            }
        )
    }
}

@Composable
private fun GlassCircleAction(
    onClick: () -> Unit,
    active: Boolean = false,
    contentDescription: String,
    testTag: String,
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) HeaderRoyalGold else HeaderDeepGreen,
        border = BorderStroke(1.dp, if (active) HeroPillGoldBg else HeaderRoyalGold.copy(alpha = 0.70f)),
        shadowElevation = 5.dp,
        modifier = Modifier.size(40.dp).testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, content = content)
    }
}
