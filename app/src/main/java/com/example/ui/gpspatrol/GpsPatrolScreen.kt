package com.example.ui.gpspatrol

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.PatrolSessionEntity
import com.example.service.SmartGpsPowerMode
import com.example.ui.earth.*
import com.example.ui.smartgps.ParsedPatrolPoint
import com.example.ui.smartgps.PatrolStopAutoDiaryDialog
import com.example.ui.smartgps.SmartGpsFormatAndExport
import com.example.ui.smartgps.SmartGpsTab
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import com.example.util.CompassHelper
import com.example.util.GeoFenceAndBoundaryEngine
import com.example.util.LocationHelper
import com.example.viewmodel.ActivePatrolUiState
import com.example.viewmodel.StaffGpsViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@SuppressLint("MissingPermission")
@Composable
fun GpsPatrolScreen(
    staffGpsViewModel: StaffGpsViewModel,
    beatName: String,
    officerName: String,
    activePatrol: ActivePatrolUiState,
    patrols: List<PatrolSessionEntity>,
    beatBoundaries: List<BeatBoundaryEntity>,
    initialTab: SmartGpsTab = SmartGpsTab.LIVE_3D_MAP,
    onBack: () -> Unit,
    onStartPatrol: (String) -> Unit,
    onPausePatrol: () -> Unit,
    onResumePatrol: () -> Unit,
    onEndPatrol: (notes: String, addToDailyDiary: Boolean) -> Unit,
    onAddQuickObservation: (category: String, note: String, photoPath: String) -> Unit,
    onAddRouteToDiary: (PatrolSessionEntity) -> Unit,
    onOpenGpsCamera: () -> Unit,
    onOpenSos: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val mapController = rememberEarthViewMapController()

    val isAdminOrForester = staffGpsViewModel.isAdminOrForester

    // Active top view mode: 0 = MAP, 1 = STATISTICS, 2 = 24×7 સ્ટાફ (admin/forester only)
    var activeTopTab by remember(initialTab) {
        mutableIntStateOf(if (initialTab == SmartGpsTab.HISTORY_REPLAY_STATS) 1 else 0)
    }
    var mapReady by remember { mutableStateOf(false) }
    var followLocation by remember { mutableStateOf(true) }
    var statusExpanded by remember { mutableStateOf(false) }
    var scaleLabel by remember { mutableStateOf("5 m") }

    // Persistent offline-first state
    var displaySettings by remember { mutableStateOf(GpsPatrolLocalStore.loadDisplaySettings(context)) }
    var advancedSettings by remember { mutableStateOf(GpsPatrolLocalStore.loadAdvancedSettings(context)) }
    var markers by remember { mutableStateOf(GpsPatrolLocalStore.loadMarkers(context)) }
    var tripMetaMap by remember { mutableStateOf(GpsPatrolLocalStore.loadTripMeta(context)) }

    // Direct live breadcrumb buffer (auto-saved every 5 points for crash/reopen recovery)
    var localRecordedPoints by remember { mutableStateOf<List<GpsRecordedPoint>>(emptyList()) }
    var sessionStartedAtMs by remember { mutableLongStateOf(0L) }
    var pendingRecoveryDraft by remember { mutableStateOf<GpsActiveTripDraft?>(null) }

    var overlayTrip by remember { mutableStateOf<PatrolSessionEntity?>(null) }
    var activeGuide by remember { mutableStateOf<GpsGuideState?>(null) }

    // Modals / Sheets
    var showLayersSheet by remember { mutableStateOf(false) }
    var showNewMarkerDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showSearchCoordsDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var settingsInitialTab by remember { mutableStateOf(GpsSettingsTab.RECORDING) }
    var showStopDialog by remember { mutableStateOf(false) }
    var pendingMarkerCoord by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    // Keep Screen On safeguard
    DisposableEffect(advancedSettings.keepScreenOn) {
        view.keepScreenOn = advancedSettings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    // Check for unfinished patrol recovery draft on open
    LaunchedEffect(Unit) {
        if (!activePatrol.isTracking) {
            val draft = GpsPatrolLocalStore.loadActiveTripDraft(context)
            if (draft != null && draft.points.isNotEmpty()) {
                pendingRecoveryDraft = draft
            }
        }
    }

    // Staff GPS VM
    val trackingEnabled by staffGpsViewModel.trackingEnabled.collectAsStateWithLifecycle()
    val powerMode by staffGpsViewModel.powerMode.collectAsStateWithLifecycle()
    val allStatuses by staffGpsViewModel.allStatuses.collectAsStateWithLifecycle()
    val statusMessage by staffGpsViewModel.statusMessage.collectAsStateWithLifecycle()

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            onShowMessage(it)
            staffGpsViewModel.clearMessage()
        }
    }

    // Back handler: close drawer/overlays first before exiting
    BackHandler {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            showSettingsDialog -> showSettingsDialog = false
            showLayersSheet -> showLayersSheet = false
            showNewMarkerDialog -> showNewMarkerDialog = false
            activeTopTab != 0 -> activeTopTab = 0
            else -> onBack()
        }
    }

    // Foreground tracking lifecycle
    var isAppForeground by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isAppForeground = event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_RESUME
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Location permission
    var hasLocPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        hasLocPerm = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (!hasLocPerm) onShowMessage("GPS લોકેશન પરવાનગી જરૂરી છે.")
    }
    LaunchedEffect(Unit) {
        if (!hasLocPerm) {
            val req = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) req.add(Manifest.permission.POST_NOTIFICATIONS)
            permLauncher.launch(req.toTypedArray())
        }
    }

    // Backup JSON Export/Import launchers
    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                    it.write(GpsPatrolLocalStore.exportFullBackupJson(context))
                }
            }.onSuccess { onShowMessage("GPS પેટ્રોલિંગ બેકઅપ એક્સપોર્ટ થયો.") }
                .onFailure { onShowMessage("બેકઅપ એક્સપોર્ટ થઈ શક્યો નથી.") }
        }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val ok = runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                GpsPatrolLocalStore.importFullBackupJson(context, text)
            }.getOrDefault(false)
            if (ok) {
                displaySettings = GpsPatrolLocalStore.loadDisplaySettings(context)
                advancedSettings = GpsPatrolLocalStore.loadAdvancedSettings(context)
                markers = GpsPatrolLocalStore.loadMarkers(context)
                tripMetaMap = GpsPatrolLocalStore.loadTripMeta(context)
                onShowMessage("ડેટાબેઝ સફળતાપૂર્વક રિસ્ટોર થયો.")
            } else {
                onShowMessage("બેકઅપ ફાઈલ વાંચવામાં ભૂલ આવી.")
            }
        }
    }

    // Live GPS + GNSS Satellites + Compass
    var liveLat by remember { mutableStateOf<Double?>(null) }
    var liveLng by remember { mutableStateOf<Double?>(null) }
    var liveAlt by remember { mutableStateOf<Double?>(null) }
    var liveAcc by remember { mutableStateOf<Float?>(null) }
    var liveSpeedKmh by remember { mutableDoubleStateOf(0.0) }
    var gnssInfo by remember { mutableStateOf(GnssLiveInfo()) }
    val headingDeg by remember(context) {
        CompassHelper.azimuthDegreesFlow(context)
    }.collectAsStateWithLifecycle(initialValue = 0f)

    DisposableEffect(hasLocPerm, isAppForeground) {
        if (!hasLocPerm || !isAppForeground) return@DisposableEffect onDispose {}
        val unregister = GpsPatrolHelpers.registerGnssSatelliteListener(context) { info ->
            gnssInfo = info
        }
        onDispose { unregister() }
    }

    LaunchedEffect(
        hasLocPerm,
        isAppForeground,
        advancedSettings.recordProfile,
        advancedSettings.gpsPowerMode,
        powerMode,
        activePatrol.isTracking,
        activePatrol.isPaused
    ) {
        if (!hasLocPerm || !isAppForeground) return@LaunchedEffect
        if (!activePatrol.isTracking && advancedSettings.gpsPowerMode == GpsPowerAutoMode.OFF_MANUAL) {
            return@LaunchedEffect
        }
        runCatching {
            val lm = context.getSystemService(LocationManager::class.java)
            val cached: Location? = lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm?.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
            if (cached != null) {
                liveLat = cached.latitude
                liveLng = cached.longitude
                liveAlt = if (cached.hasAltitude()) cached.altitude + advancedSettings.altitudeCorrectionM else null
                liveAcc = if (cached.hasAccuracy()) cached.accuracy else null
                liveSpeedKmh = if (cached.hasSpeed()) cached.speed * 3.6 else 0.0
            }
        }
        val effectiveIntervalMs = when {
            activePatrol.isTracking -> minOf(advancedSettings.recordProfile.intervalMs, 2_000L).coerceAtLeast(1_000L)
            advancedSettings.gpsPowerMode == GpsPowerAutoMode.ACTIVE_HIGH_ACCURACY -> 2_000L
            advancedSettings.gpsPowerMode == GpsPowerAutoMode.POWER_SAVER_PASSIVE -> 20_000L
            powerMode == SmartGpsPowerMode.ULTRA_ECO -> 15_000L
            else -> 5_000L
        }
        val effectiveMinDist = when {
            activePatrol.isTracking -> 0f
            advancedSettings.gpsPowerMode == GpsPowerAutoMode.ACTIVE_HIGH_ACCURACY -> 3f
            advancedSettings.gpsPowerMode == GpsPowerAutoMode.POWER_SAVER_PASSIVE -> 30f
            else -> 10f
        }
        LocationHelper.locationUpdatesFlow(
            context = context,
            intervalMs = effectiveIntervalMs,
            minDistanceMeters = effectiveMinDist,
            lowPowerMode = !activePatrol.isTracking && (
                advancedSettings.gpsPowerMode == GpsPowerAutoMode.POWER_SAVER_PASSIVE ||
                    powerMode == SmartGpsPowerMode.ULTRA_ECO
                )
        ).collect { coord ->
            val adjustedTs = coord.timestampMillis + (advancedSettings.gpsTimeCorrectionSec * 1_000L)
            val prev = localRecordedPoints.lastOrNull()
            val candidateAlt = coord.altitudeMeters.takeIf { it != 0.0 && !it.isNaN() }
                ?.plus(advancedSettings.altitudeCorrectionM)
                ?: prev?.alt
                ?: liveAlt
                ?: 0.0
            val calcSpeed = if (coord.speedKmh > 0.1f) {
                coord.speedKmh.toDouble()
            } else if (prev != null) {
                val dtSec = ((adjustedTs - prev.timestamp) / 1000.0).coerceAtLeast(1.0)
                val distM = SmartGpsFormatAndExport.haversineMeters(prev.lat, prev.lng, coord.latitude, coord.longitude)
                ((distM / dtSec) * 3.6).coerceIn(0.0, 120.0)
            } else 0.0

            liveLat = coord.latitude
            liveLng = coord.longitude
            liveAlt = candidateAlt.takeIf { it != 0.0 }
            liveAcc = coord.accuracyMeters.takeIf { it > 0f }
            liveSpeedKmh = calcSpeed.coerceAtLeast(0.0)

            // Relaxed forest accuracy filter: always save first valid point, accept up to accuracy <= 150 m (discard only wild impossible jumps)
            if (activePatrol.isTracking && !activePatrol.isPaused && coord.latitude != 0.0 && coord.longitude != 0.0) {
                val accOk = prev == null || coord.accuracyMeters <= 0f || coord.accuracyMeters <= 150f
                if (accOk) {
                    val distM = if (prev != null) {
                        SmartGpsFormatAndExport.haversineMeters(prev.lat, prev.lng, coord.latitude, coord.longitude)
                    } else 0.0
                    val dtMs = if (prev != null) (adjustedTs - prev.timestamp).coerceAtLeast(0L) else 0L
                    val isWildJump = prev != null && (
                        (distM > 500.0 && dtMs < 3_000L) ||
                            (dtMs >= 1_000L && (distM / (dtMs / 1000.0)) * 3.6 > 180.0 && distM > 120.0)
                        )
                    val shouldAdd = prev == null || (!isWildJump && (distM >= 2.5 || dtMs >= 2_500L))
                    if (shouldAdd) {
                        val newPt = GpsRecordedPoint(
                            lat = coord.latitude,
                            lng = coord.longitude,
                            alt = candidateAlt,
                            speed = calcSpeed,
                            heading = coord.bearingDegrees,
                            accuracy = coord.accuracyMeters,
                            timestamp = adjustedTs
                        )
                        val updatedList = localRecordedPoints + newPt
                        localRecordedPoints = updatedList
                        if (sessionStartedAtMs == 0L) sessionStartedAtMs = adjustedTs
                        // Persist every point to local draft so Points & route survive crash/reopen
                        GpsPatrolLocalStore.saveActiveTripDraft(
                            context,
                            GpsActiveTripDraft(
                                beat = activePatrol.beat.ifBlank { beatName.ifBlank { "દુબડી બીટ" } },
                                startedAtMs = sessionStartedAtMs,
                                points = updatedList,
                                updatedAtMs = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
        }
    }

    // Push map style, boundaries, tracks, markers & live location
    LaunchedEffect(mapReady, displaySettings.provider, displaySettings.style) {
        if (mapReady) {
            mapController.setProviderAndStyle(displaySettings.provider.name, displaySettings.style.name)
        }
    }

    LaunchedEffect(mapReady, displaySettings.navigationMode, advancedSettings.useCompass, headingDeg) {
        if (!mapReady) return@LaunchedEffect
        if (displaySettings.navigationMode && advancedSettings.useCompass) {
            mapController.setBearing(-headingDeg)
        } else {
            mapController.resetNorth()
        }
    }

    LaunchedEffect(mapReady, liveLat, liveLng, liveAcc, headingDeg) {
        if (mapReady && liveLat != null && liveLng != null) {
            mapController.updateLiveLocation(liveLat!!, liveLng!!, liveAcc ?: 0f, headingDeg)
        }
    }

    LaunchedEffect(mapReady, liveLat, liveLng, followLocation) {
        if (mapReady && liveLat != null && liveLng != null && followLocation && overlayTrip == null && activeGuide == null) {
            mapController.flyTo(liveLat!!, liveLng!!, 17)
        }
    }

    LaunchedEffect(mapReady, beatBoundaries) {
        if (!mapReady) return@LaunchedEffect
        val overlays = beatBoundaries.mapNotNull { b ->
            val pts = GeoFenceAndBoundaryEngine.decodePointsJson(b.pointsJson)
            if (pts.size < 3) null
            else EarthOverlayLayer(
                id = "beat_${b.id}",
                name = b.beatName,
                colorHex = b.colorHex.ifBlank { "#D4AF37" },
                visible = true,
                polygons = listOf(pts.map { it.lat to it.lng })
            )
        }
        mapController.pushGeoOverlays(overlays, fitBounds = false)
    }

    val activePointsParsed = remember(activePatrol.points, localRecordedPoints) {
        val vmPts = activePatrol.points.map {
            ParsedPatrolPoint(it.latitude, it.longitude, it.timestampMillis, it.altitudeMeters, it.speedKmh.toDouble())
        }
        val bufPts = localRecordedPoints.map {
            ParsedPatrolPoint(it.lat, it.lng, it.timestamp, it.alt.takeIf { a -> a != 0.0 }, it.speed)
        }
        if (bufPts.size >= vmPts.size) bufPts else vmPts
    }

    LaunchedEffect(mapReady, activePointsParsed, overlayTrip, activeGuide, displaySettings) {
        if (!mapReady) return@LaunchedEffect
        val guide = activeGuide
        val trip = overlayTrip
        when {
            guide != null -> {
                val ordered = if (guide.reversed) guide.points.reversed() else guide.points
                mapController.pushGpsTrackerOverlay(
                    GpsPatrolHelpers.buildTrackOverlayJson(ordered, displaySettings, fitBounds = true, isGuide = true)
                )
            }
            trip != null -> {
                val pts = SmartGpsFormatAndExport.parseRoutePoints(trip)
                mapController.pushGpsTrackerOverlay(
                    GpsPatrolHelpers.buildTrackOverlayJson(pts, displaySettings, fitBounds = true, isGuide = false)
                )
            }
            activePointsParsed.isNotEmpty() -> {
                mapController.pushGpsTrackerOverlay(
                    GpsPatrolHelpers.buildTrackOverlayJson(activePointsParsed, displaySettings, fitBounds = false, isGuide = false)
                )
            }
            else -> {
                mapController.pushGpsTrackerOverlay("""{"points":[]}""")
            }
        }
    }

    val effectiveOfficer = officerName.ifBlank { "N.K. Chaudhari" }

    LaunchedEffect(mapReady, markers, displaySettings.showMarkers, displaySettings.showConnections, allStatuses, liveLat, liveLng) {
        if (!mapReady) return@LaunchedEffect
        val combined = markers.toMutableList()
        allStatuses
            .filter { it.latitude != 0.0 && it.longitude != 0.0 }
            .filter { st ->
                val isSelfName = st.staffName.trim().equals(effectiveOfficer.trim(), ignoreCase = true)
                val nearLiveDot = if (liveLat != null && liveLng != null) {
                    SmartGpsFormatAndExport.haversineMeters(liveLat!!, liveLng!!, st.latitude, st.longitude) < 25.0
                } else false
                !isSelfName && !nearLiveDot
            }
            .forEach { st ->
                combined.add(
                    GpsPatrolMarker(
                        id = "team_${st.staffId}",
                        name = st.staffName,
                        lat = st.latitude,
                        lng = st.longitude,
                        emoji = "👮",
                        visited = true
                    )
                )
            }
        mapController.pushGpsMarkersAndConnections(
            GpsPatrolHelpers.buildMarkersOverlayJson(combined, displaySettings)
        )
    }

    val effectiveBeat = beatName.ifBlank { "દુબડી બીટ" }

    // Statistics target (selected overlay trip, else active patrol, else latest saved trip)
    val statsTrip = overlayTrip ?: if (activePointsParsed.isNotEmpty()) null else patrols.firstOrNull()
    val statsPoints = remember(statsTrip, activePointsParsed) {
        if (statsTrip != null) SmartGpsFormatAndExport.parseRoutePoints(statsTrip) else activePointsParsed
    }
    val statsMarkers = remember(statsTrip, markers) {
        if (statsTrip != null) markers.filter { it.tripId == statsTrip.id } else markers
    }
    val statsObj = remember(statsPoints, statsTrip, activePatrol.distanceMeters, activePatrol.elapsedSeconds, statsMarkers) {
        GpsPatrolHelpers.buildStatsFromTrip(
            points = statsPoints,
            fallbackDistanceKm = statsTrip?.distanceKm ?: (activePatrol.distanceMeters / 1000.0),
            fallbackDurationSec = statsTrip?.let { it.totalDurationMinutes * 60L } ?: activePatrol.elapsedSeconds,
            markers = statsMarkers
        )
    }
    val movementDurationOverrideSec = remember(statsPoints) {
        GpsPatrolHelpers.computeMovementDurationSeconds(statsPoints).takeIf { statsPoints.size >= 2 }
    }
    val statsTitle = statsTrip?.let { tripMetaMap[it.id]?.customName?.ifBlank { it.beat } ?: it.beat }
        ?: if (activePatrol.isTracking) "Active GPS Patrol • $effectiveBeat" else effectiveBeat
    val statsDateLabel = remember(statsTrip, statsPoints.firstOrNull()?.timestampMs, sessionStartedAtMs) {
        val ts = when {
            statsTrip != null -> statsPoints.firstOrNull()?.timestampMs?.takeIf { it > 0L }
            sessionStartedAtMs > 0L -> sessionStartedAtMs
            statsPoints.isNotEmpty() -> statsPoints.first().timestampMs.takeIf { it > 0L }
            else -> System.currentTimeMillis()
        }
        if (ts != null && ts > 0L) {
            SimpleDateFormat("EEE, dd MMM yyyy, h:mm:ss a", Locale.US).format(Date(ts))
        } else {
            "${statsTrip?.date.orEmpty()}, ${statsTrip?.startTime.orEmpty()}".trim().trim(',').ifBlank {
                SimpleDateFormat("EEE, dd MMM yyyy, h:mm:ss a", Locale.US).format(Date())
            }
        }
    }
    val liveDistanceKmFromPoints = remember(activePointsParsed) {
        if (activePointsParsed.size < 2) 0.0 else {
            var d = 0.0
            for (i in 1 until activePointsParsed.size) {
                d += SmartGpsFormatAndExport.haversineMeters(
                    activePointsParsed[i - 1].lat,
                    activePointsParsed[i - 1].lng,
                    activePointsParsed[i].lat,
                    activePointsParsed[i].lng
                )
            }
            d / 1000.0
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            GpsPatrolTripsDrawerContent(
                patrols = patrols,
                metaMap = tripMetaMap,
                markers = markers,
                onShowTripOnMap = { trip ->
                    overlayTrip = trip
                    followLocation = false
                    activeTopTab = 0
                },
                onGuideTrip = { trip, reversed ->
                    val pts = SmartGpsFormatAndExport.parseRoutePoints(trip)
                    if (pts.size < 2) {
                        onShowMessage("ગાઈડ કરવા માટે ટ્રીપમાં ઓછામાં ઓછા 2 GPS પોઈન્ટ જોઈએ.")
                    } else {
                        activeGuide = GpsGuideState(
                            tripId = trip.id,
                            tripName = tripMetaMap[trip.id]?.customName?.ifBlank { trip.beat } ?: trip.beat,
                            points = pts,
                            reversed = reversed
                        )
                        activeTopTab = 0
                        onShowMessage(if (reversed) "રિવર્સ રૂટ ગાઈડ શરૂ થયું." else "રૂટ ગાઈડ શરૂ થયું.")
                    }
                },
                onContinueRecording = { trip ->
                    activeTopTab = 0
                    if (!activePatrol.isTracking) {
                        onStartPatrol(trip.beat.ifBlank { effectiveBeat })
                    } else if (activePatrol.isPaused) {
                        onResumePatrol()
                    }
                    onShowMessage("રેકોર્ડિંગ ચાલુ કર્યું: ${trip.beat}")
                },
                onShareTripFormat = { trip, fmt ->
                    val ok = GpsPatrolHelpers.exportAndShareTrip(
                        context = context,
                        patrol = trip,
                        meta = tripMetaMap[trip.id],
                        markers = markers.filter { it.tripId == trip.id },
                        format = fmt,
                        includeExtendedData = advancedSettings.exportExtendedData
                    )
                    if (!ok) onShowMessage("${fmt.label} ફાઈલ શેર થઈ શકી નથી.")
                },
                onSyncTrip = { trip ->
                    scope.launch {
                        val res = GpsPatrolHelpers.syncTripToCloud(
                            context = context,
                            patrol = trip,
                            meta = tripMetaMap[trip.id],
                            markers = markers.filter { it.tripId == trip.id }
                        )
                        res.onSuccess {
                            val updated = tripMetaMap.toMutableMap()
                            val cur = updated[trip.id] ?: GpsTripMeta(tripId = trip.id)
                            updated[trip.id] = cur.copy(lastSyncedAtMs = System.currentTimeMillis())
                            tripMetaMap = updated
                            GpsPatrolLocalStore.saveTripMeta(context, updated)
                            onShowMessage("ટ્રીપ Firebase સાથે સિંક થઈ ગઈ.")
                        }.onFailure { err ->
                            onShowMessage(err.localizedMessage ?: "સિંક ભૂલ આવી.")
                        }
                    }
                },
                onEditTripMeta = { updatedMeta ->
                    val next = tripMetaMap.toMutableMap()
                    next[updatedMeta.tripId] = updatedMeta
                    tripMetaMap = next
                    GpsPatrolLocalStore.saveTripMeta(context, next)
                    onShowMessage("ટ્રીપની વિગત અપડેટ થઈ.")
                },
                onRemoveManeuvers = { tripId ->
                    markers = markers.map { m ->
                        if (m.tripId == tripId) m.copy(maneuver = "") else m
                    }
                    GpsPatrolLocalStore.saveMarkers(context, markers)
                    onShowMessage("જનરેટેડ મેન્યુવર્સ દૂર થયા.")
                },
                onSetBinned = { ids, binned ->
                    val next = tripMetaMap.toMutableMap()
                    ids.forEach { id ->
                        val cur = next[id] ?: GpsTripMeta(tripId = id)
                        next[id] = cur.copy(isBinned = binned, binnedAtMs = if (binned) System.currentTimeMillis() else 0L)
                    }
                    tripMetaMap = next
                    GpsPatrolLocalStore.saveTripMeta(context, next)
                    onShowMessage(if (binned) "ટ્રીપ Bin માં મોકલાઈ." else "ટ્રીપ રિસ્ટોર થઈ.")
                },
                onCreateNewTrip = {
                    overlayTrip = null
                    activeTopTab = 0
                    if (!activePatrol.isTracking) {
                        localRecordedPoints = emptyList()
                        sessionStartedAtMs = System.currentTimeMillis()
                        val nextSettings = advancedSettings.copy(gpsPowerMode = GpsPowerAutoMode.ACTIVE_HIGH_ACCURACY)
                        advancedSettings = nextSettings
                        GpsPatrolLocalStore.saveAdvancedSettings(context, nextSettings)
                        staffGpsViewModel.setPowerMode(SmartGpsPowerMode.HIGH_ACCURACY)
                        onStartPatrol(effectiveBeat)
                    }
                },
                onSyncAll = {
                    staffGpsViewModel.syncNow()
                    onShowMessage("બધા GPS ડેટાનું સિંક શરૂ થયું.")
                },
                onCloseDrawer = { scope.launch { drawerState.close() } }
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(GpsDarkSurface)
        ) {
            // Top Sticky Header (#2C4E49): ≡ | Outlined Single-Pill Switcher (STATISTICS ↔ MAP) | ⊕ ◇ ⋮
            Surface(color = PatrolHeaderSlate, shadowElevation = 6.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { scope.launch { drawerState.open() } },
                        modifier = Modifier.testTag("gps_drawer_open_btn")
                    ) {
                        Icon(Icons.Filled.Menu, contentDescription = "GPS પેટ્રોલિંગ Trips", tint = Color.White)
                    }

                    // Center-Left Outlined Single-Pill View Switcher
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        val isMapMode = activeTopTab == 0
                        Surface(
                            onClick = { activeTopTab = if (isMapMode) 1 else 0 },
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.70f)),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .testTag(if (isMapMode) "gps_switch_to_statistics_btn" else "gps_switch_to_map_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                            ) {
                                Icon(
                                    imageVector = if (isMapMode) Icons.Filled.BarChart else Icons.Filled.Map,
                                    contentDescription = if (isMapMode) "STATISTICS" else "MAP",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isMapMode) "STATISTICS" else "MAP",
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.6.sp,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // ⊕ New Marker
                    IconButton(
                        onClick = {
                            pendingMarkerCoord = if (liveLat != null && liveLng != null) {
                                liveLat!! to liveLng!!
                            } else {
                                21.5222 to 70.5280
                            }
                            showNewMarkerDialog = true
                        },
                        modifier = Modifier.testTag("gps_new_marker_btn")
                    ) {
                        Icon(Icons.Filled.AddCircleOutline, contentDescription = "New marker", tint = Color.White)
                    }

                    // Layers Bottom Sheet
                    IconButton(
                        onClick = { showLayersSheet = true },
                        modifier = Modifier.testTag("gps_layers_btn")
                    ) {
                        Icon(Icons.Filled.Layers, contentDescription = "Map Layers", tint = Color.White)
                    }

                    // ⋮ Overflow Menu
                    Box {
                        IconButton(
                            onClick = { showMoreMenu = true },
                            modifier = Modifier.testTag("gps_more_menu_btn")
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More", tint = Color.White)
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                            containerColor = GpsDropdownBg,
                            shape = GpsDropdownShape,
                            border = GpsDropdownBorder
                        ) {
                            DropdownMenuItem(
                                text = { Text("Search by coordinates", color = Color.White) },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = HeroPillGoldBg) },
                                onClick = { showMoreMenu = false; showSearchCoordsDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Settings", color = Color.White) },
                                leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null, tint = HeroPillGoldBg) },
                                onClick = {
                                    showMoreMenu = false
                                    settingsInitialTab = GpsSettingsTab.RECORDING
                                    showSettingsDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("About", color = Color.White) },
                                leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null, tint = HeroPillGoldBg) },
                                onClick = { showMoreMenu = false; showAboutDialog = true }
                            )
                            HorizontalDivider(color = HeaderRoyalGold.copy(alpha = 0.25f))
                            DropdownMenuItem(
                                text = { Text("← પાછા (Home)", fontFamily = GujaratiFontFamily, color = HeroPillGoldBg) },
                                onClick = { showMoreMenu = false; onBack() }
                            )
                        }
                    }
                }
            }

            // Main Body: 0 = MAP, 1 = STATISTICS — shared floating Stop/Pause/Resume FABs + GNSS telemetry bar on BOTH screens
            val handleRecordOrPause: () -> Unit = {
                when {
                    !activePatrol.isTracking -> {
                        if (!hasLocPerm) {
                            permLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        } else {
                            overlayTrip = null
                            localRecordedPoints = emptyList()
                            sessionStartedAtMs = System.currentTimeMillis()
                            val next = advancedSettings.copy(gpsPowerMode = GpsPowerAutoMode.ACTIVE_HIGH_ACCURACY)
                            advancedSettings = next
                            GpsPatrolLocalStore.saveAdvancedSettings(context, next)
                            staffGpsViewModel.setPowerMode(SmartGpsPowerMode.HIGH_ACCURACY)
                            onStartPatrol(effectiveBeat)
                        }
                    }
                    activePatrol.isPaused -> onResumePatrol()
                    else -> onPausePatrol()
                }
            }
            val handleStop: () -> Unit = {
                if (advancedSettings.askBeforeEnding) {
                    showStopDialog = true
                } else {
                    val next = advancedSettings.copy(gpsPowerMode = GpsPowerAutoMode.POWER_SAVER_PASSIVE)
                    advancedSettings = next
                    GpsPatrolLocalStore.saveAdvancedSettings(context, next)
                    staffGpsViewModel.setPowerMode(SmartGpsPowerMode.PASSIVE)
                    GpsPatrolLocalStore.clearActiveTripDraft(context)
                    onEndPatrol("", true)
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (activeTopTab) {
                    1 -> {
                        GpsPatrolStatisticsView(
                            tripTitle = statsTitle,
                            tripDateLabel = statsDateLabel,
                            stats = statsObj,
                            defaultAxis = advancedSettings.defaultChartAxis,
                            useFeet = advancedSettings.altitudeUnit == GpsAltitudeUnit.FT,
                            distanceUnit = advancedSettings.distanceUnit,
                            slopeUnit = advancedSettings.slopeUnit,
                            showForestPatrolStats = advancedSettings.showForestPatrolStats,
                            movementDurationOverrideSec = movementDurationOverrideSec,
                            onShare = {
                                statsTrip?.let {
                                    GpsPatrolHelpers.exportAndShareTrip(
                                        context, it, tripMetaMap[it.id], statsMarkers,
                                        GpsExportFormat.GPX, advancedSettings.exportExtendedData
                                    )
                                } ?: onShowMessage("શેર કરવા માટે પહેલા કોઈ ટ્રીપ સાચવો.")
                            },
                            onDownload = {
                                statsTrip?.let {
                                    GpsPatrolHelpers.exportAndShareTrip(
                                        context, it, tripMetaMap[it.id], statsMarkers,
                                        GpsExportFormat.KML, advancedSettings.exportExtendedData
                                    )
                                } ?: onShowMessage("ડાઉનલોડ કરવા માટે પહેલા કોઈ ટ્રીપ સાચવો.")
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        // Reset mapReady when leaving MAP so WebView re-pushes polyline + Start/End markers upon return
                        DisposableEffect(Unit) {
                            onDispose { mapReady = false }
                        }
                        EarthViewLeafletMap(
                            controller = mapController,
                            modifier = Modifier.fillMaxSize(),
                            onMapReady = { mapReady = true },
                            onPinClick = { id ->
                                markers.firstOrNull { it.id == id }?.let { mk ->
                                    onShowMessage("${mk.emoji} ${mk.name}: ${mk.description.ifBlank { SmartGpsFormatAndExport.formatCoord7(mk.lat) }}")
                                }
                            },
                            onLongPressDropPin = { lat, lng ->
                                pendingMarkerCoord = lat to lng
                                showNewMarkerDialog = true
                            },
                            onScaleChanged = { label -> scaleLabel = label }
                        )

                        // Active Guide / Overlay Trip Top Banner
                        if (activeGuide != null || overlayTrip != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = GpsDarkPanel.copy(alpha = 0.92f),
                                border = BorderStroke(1.dp, if (activeGuide != null) PatrolMintAccent else HeaderRoyalGold),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 10.dp, start = 12.dp, end = 12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (activeGuide != null) Icons.Filled.Navigation else Icons.Filled.Route,
                                        contentDescription = null,
                                        tint = if (activeGuide != null) PatrolMintAccent else HeroPillGoldBg,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = activeGuide?.let {
                                            "${if (it.reversed) "Reverse Guide" else "Guide"}: ${it.tripName}"
                                        } ?: "Trip: ${tripMetaMap[overlayTrip?.id]?.customName?.ifBlank { overlayTrip?.beat } ?: overlayTrip?.beat.orEmpty()}",
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    IconButton(
                                        onClick = { activeGuide = null; overlayTrip = null },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Clear", tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }

                        // Bottom-left accurate meter scale bar floating right above the telemetry bar
                        GpsScaleBarBadge(
                            label = scaleLabel,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .navigationBarsPadding()
                                .padding(start = 14.dp, bottom = if (advancedSettings.showStatusPanel) 64.dp else 14.dp)
                        )

                        // Map Controls Column (+, -, My Location) positioned cleanly above recording FABs
                        GpsRightControlsColumn(
                            isTracking = activePatrol.isTracking,
                            isPaused = activePatrol.isPaused,
                            onZoomIn = { mapController.zoomIn() },
                            onZoomOut = { mapController.zoomOut() },
                            onMyLocation = {
                                followLocation = true
                                if (liveLat != null && liveLng != null) {
                                    mapController.flyTo(liveLat!!, liveLng!!, 17)
                                } else {
                                    onShowMessage("GPS લોકેશન મેળવી રહ્યા છીએ...")
                                }
                            },
                            onRecordOrPause = handleRecordOrPause,
                            onStop = handleStop,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(
                                    end = 19.dp,
                                    bottom = (if (advancedSettings.showStatusPanel) 66.dp else 18.dp) +
                                        (if (activePatrol.isTracking) 132.dp else 72.dp)
                                )
                        )
                    }
                }

                // Shared Bottom-Right Floating Recording FABs (Stop ■ + larger red Pause/Resume ⏸/▶) on BOTH screens
                GpsRecordingActionFabs(
                    isTracking = activePatrol.isTracking,
                    isPaused = activePatrol.isPaused,
                    onRecordOrPause = handleRecordOrPause,
                    onStop = handleStop,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 14.dp, bottom = if (advancedSettings.showStatusPanel) 64.dp else 16.dp)
                )

                // Shared Sticky Bottom Telemetry Bar (#222728) on BOTH MAP and STATISTICS
                if (advancedSettings.showStatusPanel) {
                    GpsCompactStatusBar(
                        expanded = statusExpanded,
                        onToggleExpand = { statusExpanded = !statusExpanded },
                        speedKmh = liveSpeedKmh,
                        gnssInfo = gnssInfo,
                        accuracyMeters = liveAcc ?: activePatrol.lastAccuracyMeters.takeIf { it > 0f },
                        liveLat = liveLat,
                        liveLng = liveLng,
                        liveAlt = liveAlt,
                        headingDeg = headingDeg,
                        elapsedSeconds = activePatrol.elapsedSeconds,
                        distanceKm = liveDistanceKmFromPoints,
                        isTracking = activePatrol.isTracking,
                        tracking24x7Enabled = trackingEnabled,
                        showTrafficLight = advancedSettings.showTrafficLight,
                        activeGpsMode = advancedSettings.gpsPowerMode,
                        coordFormat = advancedSettings.coordFormat,
                        distanceUnit = advancedSettings.distanceUnit,
                        altitudeUnit = advancedSettings.altitudeUnit,
                        movementDurationSec = movementDurationOverrideSec ?: 0L,
                        onSelectGpsMode = { mode ->
                            val next = advancedSettings.copy(gpsPowerMode = mode)
                            advancedSettings = next
                            GpsPatrolLocalStore.saveAdvancedSettings(context, next)
                            val mapped = when (mode) {
                                GpsPowerAutoMode.ACTIVE_HIGH_ACCURACY -> SmartGpsPowerMode.HIGH_ACCURACY
                                GpsPowerAutoMode.BALANCED -> SmartGpsPowerMode.BALANCED
                                GpsPowerAutoMode.POWER_SAVER_PASSIVE -> SmartGpsPowerMode.PASSIVE
                                GpsPowerAutoMode.OFF_MANUAL -> SmartGpsPowerMode.ULTRA_ECO
                            }
                            staffGpsViewModel.setPowerMode(mapped)
                            onShowMessage("GPS મોડ બદલાયો: ${mode.shortLabel}")
                        },
                        onToggle24x7 = {
                            if (trackingEnabled) staffGpsViewModel.pauseTracking()
                            else staffGpsViewModel.enableTrackingWithConsent()
                        },
                        onOpenCamera = onOpenGpsCamera,
                        onOpenSos = onOpenSos,
                        onCopyCoords = {
                            val txt = GpsPatrolHelpers.formatCoordinatePair(liveLat, liveLng, advancedSettings.coordFormat)
                            SmartGpsFormatAndExport.copyText(context, "GPS Coordinates", txt)
                            onShowMessage("કોઓર્ડિનેટ્સ કોપી થયા.")
                        },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }

    // Bottom Sheets & Dialogs
    if (showLayersSheet) {
        MapLayersBottomSheet(
            settings = displaySettings,
            onChange = { next ->
                displaySettings = next
                GpsPatrolLocalStore.saveDisplaySettings(context, next)
            },
            onOpenAllDisplaySettings = {
                settingsInitialTab = GpsSettingsTab.DISPLAY
                showSettingsDialog = true
            },
            onDismiss = { showLayersSheet = false }
        )
    }

    if (showNewMarkerDialog) {
        val (mLat, mLng) = pendingMarkerCoord ?: (21.5222 to 70.5280)
        NewMarkerDialog(
            liveLat = mLat,
            liveLng = mLng,
            liveAlt = liveAlt,
            speedKmh = liveSpeedKmh,
            courseDeg = headingDeg,
            accuracyM = liveAcc,
            patrols = patrols,
            activeTripId = overlayTrip?.id ?: "",
            onSave = { mk ->
                markers = listOf(mk) + markers
                GpsPatrolLocalStore.saveMarkers(context, markers)
                onAddQuickObservation(mk.name, "${mk.emoji} ${mk.description} ${mk.comment}".trim(), "")
                onShowMessage("માર્કર સાચવાયો: ${mk.name}")
            },
            onDismiss = { showNewMarkerDialog = false }
        )
    }

    if (showSearchCoordsDialog) {
        SearchByCoordinatesDialog(
            onGo = { lat, lng ->
                followLocation = false
                overlayTrip = null
                activeTopTab = 0
                mapController.flyTo(lat, lng, 17)
                onShowMessage("લોકેશન પર ઝૂમ થયું.")
            },
            onDismiss = { showSearchCoordsDialog = false }
        )
    }

    if (showAboutDialog) {
        AboutGpsPatrolDialog(onDismiss = { showAboutDialog = false })
    }

    if (showSettingsDialog) {
        GpsPatrolSettingsDialog(
            initialTab = settingsInitialTab,
            settings = advancedSettings,
            totalTrips = patrols.count { tripMetaMap[it.id]?.isBinned != true },
            binnedTrips = patrols.count { tripMetaMap[it.id]?.isBinned == true },
            storageMb = GpsPatrolLocalStore.estimateStorageMb(context, patrols.size),
            onUpdateSettings = { next ->
                advancedSettings = next
                GpsPatrolLocalStore.saveAdvancedSettings(context, next)
            },
            onExportBackup = { exportBackupLauncher.launch("khodiyar_gps_patrol_backup.json") },
            onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
            onResetAgps = {
                GpsPatrolHelpers.resetAgpsData(context)
                onShowMessage("A-GPS ડેટા રીસેટ થયો")
            },
            onEraseAllContentVerified = {
                GpsPatrolLocalStore.eraseLocalAppContent(context)
                displaySettings = GpsMapDisplaySettings()
                advancedSettings = GpsPatrolAdvancedSettings()
                markers = emptyList()
                tripMetaMap = emptyMap()
                onShowMessage("લોકલ GPS પેટ્રોલિંગ ડેટા સાફ થયા (ક્લાઉડ સુરક્ષિત છે).")
            },
            onShowMessage = onShowMessage,
            onDismiss = { showSettingsDialog = false }
        )
    }

    pendingRecoveryDraft?.let { draft ->
        AlertDialog(
            onDismissRequest = { pendingRecoveryDraft = null },
            containerColor = GpsDropdownBg,
            titleContentColor = HeroPillGoldBg,
            textContentColor = Color.White,
            title = {
                Text(
                    text = "અધૂરું પેટ્રોલિંગ ચાલુ રાખવું છે?",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "બીટ: ${draft.beat.ifBlank { effectiveBeat }}\nસેવ થયેલા પોઈન્ટ્સ: ${draft.points.size}\nશું તમે આ અધૂરું GPS પેટ્રોલિંગ આગળ ચાલુ રાખવા માંગો છો?",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        localRecordedPoints = draft.points
                        sessionStartedAtMs = draft.startedAtMs
                        pendingRecoveryDraft = null
                        activeTopTab = 0
                        val next = advancedSettings.copy(gpsPowerMode = GpsPowerAutoMode.ACTIVE_HIGH_ACCURACY)
                        advancedSettings = next
                        GpsPatrolLocalStore.saveAdvancedSettings(context, next)
                        staffGpsViewModel.setPowerMode(SmartGpsPowerMode.HIGH_ACCURACY)
                        if (!activePatrol.isTracking) {
                            onStartPatrol(draft.beat.ifBlank { effectiveBeat })
                        }
                        onShowMessage("અધૂરું પેટ્રોલિંગ ફરી શરૂ થયું.")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HeaderRoyalGold),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ચાલુ રાખો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        GpsPatrolLocalStore.clearActiveTripDraft(context)
                        pendingRecoveryDraft = null
                        onShowMessage("અધૂરો ડ્રાફ્ટ કાઢી નાખ્યો.")
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("કાઢી નાખો", fontFamily = GujaratiFontFamily, color = Color(0xFFFCA5A5))
                }
            }
        )
    }

    if (showStopDialog) {
        PatrolStopAutoDiaryDialog(
            beatName = activePatrol.beat.ifBlank { effectiveBeat },
            elapsedSeconds = activePatrol.elapsedSeconds,
            distanceKm = activePatrol.distanceMeters / 1000.0,
            observationCount = activePatrol.observations.size,
            onConfirmEnd = { notes, addToDiary, shareWa ->
                val summary = buildString {
                    appendLine("🌲 ગુજરાત વન વિભાગ — GPS પેટ્રોલિંગ અહેવાલ")
                    appendLine("બીટ: ${activePatrol.beat.ifBlank { effectiveBeat }} (ખોડિયાર રાઉન્ડ)")
                    appendLine("અધિકારી: $effectiveOfficer")
                    appendLine("સમયગાળો: ${SmartGpsFormatAndExport.formatDuration(activePatrol.elapsedSeconds)}")
                    appendLine("કુલ અંતર: ${GpsPatrolHelpers.formatDistance(activePatrol.distanceMeters / 1000.0, advancedSettings.distanceUnit)}")
                    appendLine("માર્કર/અવલોકન: ${activePatrol.observations.size}")
                    if (notes.isNotBlank()) append("નોંધ: $notes")
                }
                // Auto Passive Mode on Stop/Save
                val next = advancedSettings.copy(gpsPowerMode = GpsPowerAutoMode.POWER_SAVER_PASSIVE)
                advancedSettings = next
                GpsPatrolLocalStore.saveAdvancedSettings(context, next)
                staffGpsViewModel.setPowerMode(SmartGpsPowerMode.PASSIVE)
                GpsPatrolLocalStore.clearActiveTripDraft(context)

                onEndPatrol(notes, addToDiary)
                showStopDialog = false
                if (shareWa) SmartGpsFormatAndExport.sharePatrolWhatsApp(context, summary)
            },
            onDismiss = { showStopDialog = false }
        )
    }
}
