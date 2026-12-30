package com.example.ui.map

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.*
import com.example.data.model.BiodiversityCategory
import com.example.data.model.WaterLevel
import com.example.data.preferences.OfficerSession
import com.example.ui.theme.*
import com.example.util.BoundaryPoint
import com.example.util.CompassHelper
import com.example.util.DateTimeHelper
import com.example.data.sync.NetworkMonitor
import com.example.util.EditableNakaStore
import com.example.util.GeoFenceAndBoundaryEngine
import com.example.util.GeoFenceMultiLayerExtensions
import com.example.util.GeoFenceZoneStatus
import com.example.util.GisLayerParserAndExporter
import com.example.util.GisTileCache
import com.example.util.KmlExporter
import com.example.util.KmlPillarStore
import com.example.util.LocationHelper
import com.example.util.NakaConfig
import com.example.util.ParsedBoundaryLayer
import com.example.util.ParsedGisLayerContent
import com.example.util.PillarConditionStatus
import com.example.util.SmartPatrolEngine
import com.example.util.SmartPatrolRecord
import com.example.util.StoredKmlPillar
import com.example.util.StyledGisPlacemark
import androidx.compose.ui.layout.onSizeChanged
import com.example.viewmodel.ActivePatrolUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

@Composable
fun DigitalForestMapScreen(
    session: OfficerSession,
    waterPoints: List<WaterPointEntity>,
    wildlife: List<WildlifeSightingEntity>,
    nakaRecords: List<NakaRecordEntity>,
    sosAlerts: List<SosAlertEntity>,
    patrols: List<PatrolSessionEntity>,
    beatBoundaries: List<BeatBoundaryEntity>,
    onUploadBeatBoundary: (beatName: String, colorHex: String, sourceType: String, points: List<BoundaryPoint>) -> Unit,
    onMarkBoundaryPoint: (beatName: String, colorHex: String, point: BoundaryPoint) -> Unit,
    onUndoLastBoundaryPoint: (beatName: String) -> Unit,
    onClearBeatBoundary: (beatName: String) -> Unit,
    onToggleOfflineMapCaching: (Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    activePatrol: ActivePatrolUiState = ActivePatrolUiState(),
    onStartPatrol: (String) -> Unit = {},
    onPausePatrol: () -> Unit = {},
    onResumePatrol: () -> Unit = {},
    onEndPatrol: (notes: String, addToDailyDiary: Boolean) -> Unit = { _, _ -> },
    onToggleLowPowerMode: (Boolean) -> Unit = {},
    onAddQuickObservation: (category: String, note: String, photoPath: String) -> Unit = { _, _, _ -> },
    onUploadParsedLayer: (beatName: String, colorHex: String, layer: ParsedBoundaryLayer) -> Unit = { _, _, _ -> },
    onGenerate2x2Grid: (beatName: String) -> Unit = {},
    onSaveWaterPoint: ((WaterPointEntity) -> Unit)? = null,
    onSaveNakaRecord: ((NakaRecordEntity) -> Unit)? = null,
    documents: List<ForestDocumentEntity> = emptyList(),
    onSaveDocument: ((ForestDocumentEntity) -> Unit)? = null,
    mapFolders: List<MapFolderEntity> = emptyList(),
    mapLayers: List<MapLayerEntity> = emptyList(),
    onEnsureDefaultMapFolders: () -> Unit = {},
    onCreateMapFolder: (name: String, parentId: String?, colorHex: String) -> Unit = { _, _, _ -> },
    onUpdateMapFolder: (MapFolderEntity, newName: String, newColorHex: String) -> Unit = { _, _, _ -> },
    onToggleMapFolderExpanded: (MapFolderEntity) -> Unit = {},
    onToggleMapFolderVisible: (MapFolderEntity) -> Unit = {},
    onDeleteMapFolder: (MapFolderEntity) -> Unit = {},
    onSaveMapLayer: (MapLayerEntity) -> Unit = {},
    onUpdateMapLayer: (MapLayerEntity, newName: String, newColorHex: String) -> Unit = { _, _, _ -> },
    onToggleMapLayerVisible: (MapLayerEntity) -> Unit = {},
    onDeleteMapLayer: (MapLayerEntity) -> Unit = {},
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mapController = rememberGisMapController()
    val fullscreenController = rememberGisMapController()

    var selectedBeat by remember { mutableStateOf(GirnarBeatStyles.first()) }
    var selectedFolderId by remember { mutableStateOf<String?>(null) }
    var uploadTargetFolderId by remember { mutableStateOf<String?>(null) }
    var pendingDownloadKml by remember { mutableStateOf<Pair<String, String>?>(null) }
    var activeFilter by remember { mutableStateOf<MapPinKind?>(null) }
    var currentLayer by remember { mutableStateOf(GisMapLayer.HYBRID) }
    var showLayerMenu by remember { mutableStateOf(false) }
    var showFullscreenLayerMenu by remember { mutableStateOf(false) }
    var isFullScreen by remember { mutableStateOf(false) }
    var showLegendSheet by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    var showQuickPinDialog by remember { mutableStateOf(false) }
    var quickPinPresetCoords by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var showEditNakaDialog by remember { mutableStateOf(false) }
    var nakaConfig by remember(context) { mutableStateOf(EditableNakaStore.loadLocal(context)) }
    val networkMonitor = remember(context) { NetworkMonitor(context.applicationContext) }
    val isOnline by remember(networkMonitor) { networkMonitor.isOnlineFlow }
        .collectAsStateWithLifecycle(initialValue = networkMonitor.isCurrentlyOnline())
    var selectedPin by remember { mutableStateOf<ForestMapPin?>(null) }
    var selectedPillar by remember { mutableStateOf<StoredKmlPillar?>(null) }
    var inspectedLocation by remember { mutableStateOf<InspectedLocationPoint?>(null) }
    var elevationUnit by remember { mutableStateOf(ElevationUnit.AUTO) }
    var showSaveToProjectDialog by remember { mutableStateOf(false) }
    var is3DMode by remember { mutableStateOf(false) }
    var isGisSheetExpanded by remember { mutableStateOf(false) }
    var isCapturingGps by remember { mutableStateOf(false) }
    var officerLocation by remember { mutableStateOf<GisLiveLocation?>(null) }
    var hasAutoFocusedOnGps by remember { mutableStateOf(false) }
    var hiddenBeatNames by remember { mutableStateOf(setOf<String>()) }

    // Keep editable Naka config synced offline-first + Firestore real-time
    LaunchedEffect(context) {
        EditableNakaStore.observe(context).collect { cfg ->
            nakaConfig = cfg
        }
    }
    LaunchedEffect(isOnline) {
        if (isOnline) {
            EditableNakaStore.syncPendingIfNeeded(
                context,
                session.displayName.ifBlank { session.role.badgeTitle }
            )
        }
    }

    fun scrollToMapTop() {
        scope.launch {
            scrollState.animateScrollTo(0)
        }
    }

    // High-accuracy weighted GPS averaging ring buffer (last 5 accurate readings)
    val gpsSamples = remember { mutableStateListOf<GisLiveLocation>() }
    fun pushAndSmoothGpsSample(
        lat: Double,
        lng: Double,
        accuracyMeters: Float,
        altitudeMeters: Double
    ): GisLiveLocation {
        val sample = GisLiveLocation(lat, lng, accuracyMeters, altitudeMeters)
        val isAccurate = accuracyMeters > 0f && accuracyMeters <= 35f
        if (isAccurate) {
            gpsSamples.add(sample)
            while (gpsSamples.size > 5) {
                gpsSamples.removeAt(0)
            }
        }
        val pool = if (gpsSamples.isNotEmpty()) gpsSamples else listOf(sample)
        var weightSum = 0.0
        var latSum = 0.0
        var lngSum = 0.0
        var altSum = 0.0
        var altWeightSum = 0.0
        var bestAcc = Float.MAX_VALUE
        for (p in pool) {
            val acc = if (p.accuracyMeters > 0f) p.accuracyMeters.toDouble() else 15.0
            val w = 1.0 / (acc * acc).coerceAtLeast(1.0)
            weightSum += w
            latSum += p.lat * w
            lngSum += p.lng * w
            if (p.altitudeMeters > 0.0) {
                altSum += p.altitudeMeters * w
                altWeightSum += w
            }
            if (p.accuracyMeters > 0f && p.accuracyMeters < bestAcc) {
                bestAcc = p.accuracyMeters
            }
        }
        val smoothed = if (weightSum > 0.0) {
            GisLiveLocation(
                lat = latSum / weightSum,
                lng = lngSum / weightSum,
                accuracyMeters = if (bestAcc < Float.MAX_VALUE) bestAcc else accuracyMeters,
                altitudeMeters = if (altWeightSum > 0.0) altSum / altWeightSum else altitudeMeters
            )
        } else sample
        officerLocation = smoothed
        if (inspectedLocation?.isOfficerGps == true) {
            inspectedLocation = inspectedLocation?.copy(
                lat = smoothed.lat,
                lng = smoothed.lng,
                altitudeMeters = smoothed.altitudeMeters,
                accuracyMeters = smoothed.accuracyMeters
            )
        }
        return smoothed
    }

    // Ensure 8 official Gujarat Forest folders exist in offline Room DB
    LaunchedEffect(Unit) {
        onEnsureDefaultMapFolders()
    }

    val folderMap = remember(mapFolders) { mapFolders.associateBy { it.id } }
    val selectedFolder = remember(mapFolders, selectedFolderId) {
        mapFolders.firstOrNull { it.id == selectedFolderId }
            ?: mapFolders.firstOrNull { it.id == "mf_khodiyar_round" }
            ?: mapFolders.firstOrNull()
    }

    // Keep legacy selectedBeat synced when an official beat folder is picked
    LaunchedEffect(selectedFolder?.name) {
        val fname = selectedFolder?.name ?: return@LaunchedEffect
        GirnarBeatStyles.firstOrNull { it.beatName == fname }?.let { selectedBeat = it }
    }

    // Search, Measure & Return-to-Base states
    var searchQuery by remember { mutableStateOf("") }
    var measureMode by remember { mutableStateOf(false) }
    var measureDistanceMeters by remember { mutableDoubleStateOf(0.0) }
    var measureAreaSqMeters by remember { mutableDoubleStateOf(0.0) }
    var measurePointCount by remember { mutableIntStateOf(0) }
    var showReturnToStart by remember { mutableStateOf(false) }

    // Loaded KML Pillars (offline persistent JSON store)
    var kmlPillars by remember { mutableStateOf(KmlPillarStore.loadAllPillars(context)) }
    val pillarStatusMap = remember(documents) { KmlPillarStore.parsePillarStatuses(documents) }

    // Live Compass Azimuth for Heading Cone
    val headingDegrees by remember(context) {
        CompassHelper.azimuthDegreesFlow(context)
    }.collectAsStateWithLifecycle(initialValue = 0f)

    // Auto-focus live GPS on open and stream high-accuracy smoothed readings
    var hasLocPerm by remember { mutableStateOf(LocationHelper.hasLocationPermission(context)) }
    LaunchedEffect(hasLocPerm) {
        if (hasLocPerm) {
            LocationHelper.getCurrentLocation(context)?.let { coord ->
                val smoothed = pushAndSmoothGpsSample(
                    coord.latitude, coord.longitude, coord.accuracyMeters, coord.altitudeMeters
                )
                if (!hasAutoFocusedOnGps) {
                    hasAutoFocusedOnGps = true
                    mapController.centerOn(smoothed.lat, smoothed.lng, 16)
                }
            }
            LocationHelper.locationUpdatesFlow(
                context = context,
                intervalMs = 2_000L,
                minDistanceMeters = 0f,
                lowPowerMode = activePatrol.lowPowerMode
            ).collect { coord ->
                val smoothed = pushAndSmoothGpsSample(
                    coord.latitude, coord.longitude, coord.accuracyMeters, coord.altitudeMeters
                )
                if (!hasAutoFocusedOnGps) {
                    hasAutoFocusedOnGps = true
                    mapController.centerOn(smoothed.lat, smoothed.lng, 16)
                }
            }
        }
    }

    // Keep live location synced from active patrol engine
    LaunchedEffect(activePatrol.lastCoordinate, activePatrol.lastAccuracyMeters) {
        activePatrol.lastCoordinate?.let { lc ->
            val smoothed = pushAndSmoothGpsSample(
                lc.latitude, lc.longitude, activePatrol.lastAccuracyMeters, lc.altitudeMeters
            )
            if (!hasAutoFocusedOnGps) {
                hasAutoFocusedOnGps = true
                mapController.centerOn(smoothed.lat, smoothed.lng, 16)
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

    val effectiveHiddenBeatNames = remember(hiddenBeatNames, mapFolders, folderMap) {
        val hiddenByFolder = mapFolders
            .filter { !isFolderEffectivelyVisible(it, folderMap) }
            .map { it.name }
            .toSet()
        hiddenBeatNames + hiddenByFolder
    }

    val beatOverlays = remember(beatBoundaries, effectiveHiddenBeatNames) {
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
                colorHex = entity.colorHex.ifBlank { "#FACC15" },
                visible = entity.beatName !in effectiveHiddenBeatNames,
                polygons = polygons,
                lineStrings = lineStrings,
                buffer = buffer
            )
        }
    }

    val customGisOverlays = remember(mapLayers, folderMap) {
        mapLayers.mapNotNull { layer ->
            val folder = folderMap[layer.folderId]
            val folderVis = if (folder != null) isFolderEffectivelyVisible(folder, folderMap) else true
            if (!folderVis || !layer.isVisible) return@mapNotNull null
            val content = GisLayerParserAndExporter.decodeLayerFeatures(layer)
            GisCustomLayerOverlay(
                id = layer.id,
                name = layer.name,
                colorHex = layer.colorHex,
                visible = true,
                placemarks = content.placemarks,
                lines = content.lines,
                polygons = content.polygons
            )
        }
    }

    val visibleGisPillars = remember(kmlPillars, pillarStatusMap, effectiveHiddenBeatNames, activeFilter) {
        val showPillars = activeFilter == null || activeFilter == MapPinKind.PILLARS
        if (!showPillars) emptyList()
        else kmlPillars
            .filter { it.beatName !in effectiveHiddenBeatNames }
            .map { pl ->
                val st = pillarStatusMap["${pl.beatName}|${pl.name}"]?.status
                GisPillarItem(
                    id = pl.id,
                    name = pl.name,
                    lat = pl.lat,
                    lng = pl.lng,
                    colorHex = st?.colorHex ?: "#FACC15"
                )
            }
    }

    val allPins = remember(waterPoints, wildlife, nakaRecords, sosAlerts, beatBoundaries, session.role, nakaConfig) {
        buildList {
            waterPoints.filter { it.latitude != 0.0 || it.longitude != 0.0 }.forEach { wp ->
                val lvl = WaterLevel.safeValueOf(wp.waterLevel)
                val (color, hex) = when (lvl) {
                    WaterLevel.FULL -> StatusWaterBlue to "#0284C7"
                    WaterLevel.HALF -> ForestLeafGreen to "#16A34A"
                    WaterLevel.LOW -> StatusWarningAmber to "#F59E0B"
                    WaterLevel.EMPTY -> SosEmergencyRed to "#DC2626"
                }
                add(
                    ForestMapPin(
                        id = "wp_${wp.id}",
                        label = wp.name,
                        subtitle = "${wp.beat} • પાણી: ${lvl.gujaratiLabel}",
                        timeLabel = DateTimeHelper.formatDisplayDate(wp.inspectionDate),
                        photoPath = wp.photoPath,
                        lat = wp.latitude,
                        lng = wp.longitude,
                        color = color,
                        colorHex = hex,
                        kind = MapPinKind.WATER,
                        markerCode = "WATER"
                    )
                )
            }

            val todayIso = DateTimeHelper.todayIso()
            val todayNakaCount = nakaRecords.count { it.date == todayIso }
            val suspiciousCount = nakaRecords.count { it.suspiciousActivity }
            val nakaSub = buildString {
                if (nakaConfig.description.isNotBlank()) append("${nakaConfig.description} • ")
                append("આજના વાહનો: $todayNakaCount • કુલ નોંધ: ${nakaRecords.size}")
                if (suspiciousCount > 0) append(" • શંકાસ્પદ: $suspiciousCount")
            }
            add(
                ForestMapPin(
                    id = "naka_khodiyar_main",
                    label = nakaConfig.name,
                    subtitle = nakaSub,
                    timeLabel = DateTimeHelper.formatDisplayDate(todayIso),
                    lat = nakaConfig.lat,
                    lng = nakaConfig.lng,
                    color = EarthBarkBrown,
                    colorHex = "#795548",
                    kind = MapPinKind.NAKA,
                    markerCode = "NAKA"
                )
            )

            wildlife.filter {
                (it.latitude != 0.0 || it.longitude != 0.0) &&
                    (!it.restrictedLocation || session.role.canViewRestrictedWildlifeGps)
            }.forEach { w ->
                val cat = BiodiversityCategory.safeFromCode(w.entryCategory)
                val eval = if (cat.isFauna) {
                    GeoFenceAndBoundaryEngine.evaluatePointAgainstBoundaries(w.latitude, w.longitude, beatBoundaries)
                } else {
                    com.example.util.GeoFenceEvaluation(GeoFenceZoneStatus.NO_BOUNDARY)
                }
                val (color, hex) = when {
                    eval.isRevenueAlert -> SosEmergencyRed to "#DC2626"
                    cat.isFlora -> ForestLeafGreen to "#16A34A"
                    else -> GirnarLionAmber to "#D97706"
                }
                add(
                    ForestMapPin(
                        id = "ws_${w.id}",
                        label = if (cat.isFlora) "${w.species} (${cat.shortLabel})" else "${w.species} (કુલ: ${w.totalCount})",
                        subtitle = if (eval.isRevenueAlert) {
                            "⚠️ ${eval.alertTitle} (${GeoFenceAndBoundaryEngine.formatMetersGujarati(eval.distanceMeters)})"
                        } else {
                            "${cat.gujaratiTitle} • ${w.beat}"
                        },
                        timeLabel = "${DateTimeHelper.formatDisplayDate(w.date)} ${w.time}".trim(),
                        photoPath = w.photoPath,
                        lat = w.latitude,
                        lng = w.longitude,
                        color = color,
                        colorHex = hex,
                        kind = MapPinKind.WILDLIFE,
                        markerCode = if (cat.isFlora) "FLORA" else "WILDLIFE",
                        isRevenueAlert = eval.isRevenueAlert
                    )
                )
            }

            sosAlerts.filter { it.latitude != 0.0 || it.longitude != 0.0 }.forEach { s ->
                add(
                    ForestMapPin(
                        id = "sos_${s.id}",
                        label = "SOS: ${s.category}",
                        subtitle = "${s.reportingStaff} • ${s.status}",
                        timeLabel = s.dateTime,
                        lat = s.latitude,
                        lng = s.longitude,
                        color = SosEmergencyRed,
                        colorHex = "#DC2626",
                        kind = MapPinKind.SOS,
                        markerCode = "SOS",
                        isRevenueAlert = true
                    )
                )
            }
        }
    }

    val visiblePins = remember(allPins, activeFilter) {
        when (activeFilter) {
            null -> allPins
            MapPinKind.PILLARS -> emptyList()
            else -> allPins.filter { it.kind == activeFilter }
        }
    }
    val gisMarkers = remember(visiblePins) {
        visiblePins.map {
            GisMarkerItem(
                id = it.id,
                kind = it.markerCode,
                label = it.label,
                lat = it.lat,
                lng = it.lng,
                colorHex = it.colorHex,
                isAlert = it.isRevenueAlert
            )
        }
    }
    val revenueAlertPins = remember(allPins) { allPins.filter { it.isRevenueAlert } }
    val savedTrackPolylines = remember { emptyList<List<com.example.util.SmartTrackPoint>>() }
    val activeTrackOverlay: GisActiveTrackOverlay? = null

    // Return-to-Base line (Editable Naka / Home)
    val returnLine = remember(showReturnToStart, officerLocation, nakaConfig) {
        val loc = officerLocation ?: return@remember null
        if (!showReturnToStart) return@remember null
        GisReturnLine(loc.lat, loc.lng, nakaConfig.lat, nakaConfig.lng, nakaConfig.name)
    }

    // Search matches (pillars + map pins)
    val searchResults = remember(searchQuery, kmlPillars, allPins) {
        val q = searchQuery.trim()
        if (q.isEmpty()) emptyList()
        else {
            val pillarHits = kmlPillars.filter {
                it.name.contains(q, ignoreCase = true) || it.beatName.contains(q, ignoreCase = true)
            }.take(6).map { pl ->
                Triple("p_${pl.id}", "થાંભલો નં. ${pl.name} (${pl.beatName})", Pair(pl.lat, pl.lng))
            }
            val pinHits = allPins.filter {
                it.label.contains(q, ignoreCase = true) || it.subtitle.contains(q, ignoreCase = true)
            }.take(4).map { pin ->
                Triple("m_${pin.id}", pin.label, Pair(pin.lat, pin.lng))
            }
            pillarHits + pinHits
        }
    }

    fun selectSearchHit(id: String, lat: Double, lng: Double, ctrl: GisMapController) {
        ctrl.centerOn(lat, lng, 18)
        if (id.startsWith("p_")) {
            val pid = id.removePrefix("p_")
            selectedPillar = kmlPillars.firstOrNull { it.id == pid }
        } else if (id.startsWith("m_")) {
            val mid = id.removePrefix("m_")
            selectedPin = allPins.firstOrNull { it.id == mid }
        }
        searchQuery = ""
    }

    LaunchedEffect(beatBoundaries.size, allPins.size, session.offlineMapCachingEnabled) {
        if (session.offlineMapCachingEnabled) {
            GeoFenceAndBoundaryEngine.saveOfflineMapCache(context, beatBoundaries, allPins.size)
        }
    }

    val kmlDownloadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.google-earth.kml+xml")
    ) { destUri ->
        val pending = pendingDownloadKml
        pendingDownloadKml = null
        if (destUri != null && pending != null) {
            scope.launch(Dispatchers.IO) {
                val res = runCatching {
                    context.contentResolver.openOutputStream(destUri)?.use { os ->
                        os.write(pending.second.toByteArray(Charsets.UTF_8))
                    } ?: error("OutputStream unavailable")
                }
                withContext(Dispatchers.Main) {
                    if (res.isSuccess) onShowMessage("KML ફાઈલ ડાઉનલોડ થઈ: ${pending.first}")
                    else onShowMessage("KML ડાઉનલોડમાં ભૂલ આવી.")
                }
            }
        }
    }

    val multiGisFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val targetId = uploadTargetFolderId ?: selectedFolder?.id ?: mapFolders.firstOrNull()?.id
        if (uris.isEmpty() || targetId == null) return@rememberLauncherForActivityResult
        val targetFolder = folderMap[targetId]
        val fallbackColor = targetFolder?.colorHex ?: "#D4AF37"

        scope.launch(Dispatchers.IO) {
            var loadedCount = 0
            var totalPins = 0
            var totalLines = 0
            var totalPolys = 0
            val zoomPoints = mutableListOf<BoundaryPoint>()
            var lastError: String? = null

            for (uri in uris) {
                val layerId = "mlyr_${UUID.randomUUID().toString().take(12)}"
                val parsedRes = GisLayerParserAndExporter.parseUri(context, uri, layerId, fallbackColor)
                parsedRes.fold(
                    onSuccess = { (parsed, savedPath) ->
                        val compactJson = parsed.toCompactJson()
                        val entity = MapLayerEntity(
                            id = layerId,
                            ownerUid = "",
                            folderId = targetId,
                            name = parsed.displayName,
                            fileName = parsed.fileName,
                            sourceType = parsed.sourceType,
                            colorHex = parsed.primaryColorHex,
                            isVisible = true,
                            placemarkCount = parsed.placemarks.size,
                            lineCount = parsed.lines.size,
                            polygonCount = parsed.polygons.size,
                            featuresJson = compactJson,
                            localRawPath = savedPath
                        )
                        onSaveMapLayer(entity)
                        loadedCount++
                        totalPins += parsed.placemarks.size
                        totalLines += parsed.lines.size
                        totalPolys += parsed.polygons.size
                        zoomPoints.addAll(parsed.allPoints())
                    },
                    onFailure = { err ->
                        lastError = err.message ?: "ફાઈલ વાંચવામાં ભૂલ આવી."
                    }
                )
            }

            withContext(Dispatchers.Main) {
                if (loadedCount > 0) {
                    val folderLabel = targetFolder?.name ?: "ફોલ્ડર"
                    onShowMessage("$folderLabel: $loadedCount ફાઈલ લોડ થઈ (📍$totalPins, ━$totalLines, ⬟$totalPolys)!")
                    if (zoomPoints.isNotEmpty()) mapController.fitBounds(zoomPoints)
                } else {
                    onShowMessage(lastError ?: "KML/KMZ/GeoJSON/GPX/CSV ફાઈલ વાંચી શકાઈ નથી.")
                }
            }
        }
    }

    fun captureAndMarkBoundaryPoint() {
        val targetName = selectedFolder?.name ?: selectedBeat.beatName
        val targetColor = selectedFolder?.colorHex ?: selectedBeat.colorHex
        isCapturingGps = true
        scope.launch {
            val coord = LocationHelper.getCurrentLocation(context)
            isCapturingGps = false
            if (coord != null) {
                officerLocation = GisLiveLocation(coord.latitude, coord.longitude, coord.accuracyMeters, coord.altitudeMeters)
                onMarkBoundaryPoint(
                    targetName,
                    targetColor,
                    BoundaryPoint(coord.latitude, coord.longitude)
                )
            } else {
                onShowMessage("High-Accuracy GPS લોકેશન મળ્યું નથી. GPS ચાલુ રાખી ફરી પ્રયાસ કરો.")
            }
        }
    }

    fun centerOnMyLocationAndOpenSheet(ctrl: GisMapController) {
        isGisSheetExpanded = false
        scope.launch {
            if (!LocationHelper.hasLocationPermission(context)) {
                ctrl.centerOn(21.5222, 70.5176, 16)
                inspectedLocation = InspectedLocationPoint(21.5222, 70.5176, 0.0, false, "ગિરનાર અભ્યારણ")
                onShowMessage("લાઇવ GPS માટે લોકેશન મંજૂરી આપો.")
                return@launch
            }
            // Instant ultra-close flyTo (20-21 = ~2-5m clarity) & open non-blocking sheet
            val existing = officerLocation
            if (existing != null) {
                val targetZoom = if (existing.accuracyMeters in 0.1f..6f) 21 else 20
                ctrl.centerOn(existing.lat, existing.lng, targetZoom)
                inspectedLocation = InspectedLocationPoint(
                    lat = existing.lat,
                    lng = existing.lng,
                    altitudeMeters = existing.altitudeMeters,
                    isOfficerGps = true,
                    title = "મારું લાઇવ લોકેશન",
                    accuracyMeters = existing.accuracyMeters
                )
            }
            // Silently refresh with fresh high-accuracy smoothed GPS fix
            val coord = LocationHelper.getCurrentLocation(context)
            if (coord != null) {
                val loc = pushAndSmoothGpsSample(
                    coord.latitude, coord.longitude, coord.accuracyMeters, coord.altitudeMeters
                )
                val targetZoom = if (loc.accuracyMeters in 0.1f..6f) 21 else 20
                ctrl.centerOn(loc.lat, loc.lng, targetZoom)
                inspectedLocation = InspectedLocationPoint(
                    lat = loc.lat,
                    lng = loc.lng,
                    altitudeMeters = loc.altitudeMeters,
                    isOfficerGps = true,
                    title = "મારું લાઇવ લોકેશન",
                    accuracyMeters = loc.accuracyMeters
                )
            } else if (existing == null) {
                onShowMessage("GPS સિગ્નલ શોધી રહ્યું છે — ખુલ્લા આકાશમાં ફરી પ્રયાસ કરો.")
            }
        }
    }

    val gpsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            hasLocPerm = true
            captureAndMarkBoundaryPoint()
        } else {
            onShowMessage("બોર્ડર પોઈન્ટ નોંધવા માટે GPS લોકેશન મંજૂરી જરૂરી છે.")
        }
    }

    fun handleQuickPinSave(
        category: String,
        title: String,
        note: String,
        lat: Double,
        lng: Double,
        photoPath: String
    ) {
        showQuickPinDialog = false
        quickPinPresetCoords = null
        val offlineSuffix = if (!isOnline) " (ઓફલાઈન સેવ — નેટ આવતા ઓટો-સિંક થશે)" else ""
        val today = DateTimeHelper.todayIso()
        val nowTime = SmartPatrolEngine.formatTimeHHmm(System.currentTimeMillis())
        val staff = session.displayName.ifBlank { session.role.badgeTitle }
        when {
            category == "વોટર પોઈન્ટ" && onSaveWaterPoint != null -> {
                onSaveWaterPoint(
                    WaterPointEntity(
                        id = "wp_${UUID.randomUUID()}",
                        ownerUid = "",
                        name = title,
                        beat = selectedBeat.beatName,
                        latitude = lat,
                        longitude = lng,
                        waterLevel = WaterLevel.FULL.name,
                        inspectionDate = today,
                        inspectorName = staff,
                        photoPath = photoPath,
                        notes = note
                    )
                )
                onShowMessage("નવો વોટર પોઈન્ટ GPS પર પિન થયો.$offlineSuffix")
            }
            category == "નાકા નોંધ" && onSaveNakaRecord != null -> {
                onSaveNakaRecord(
                    NakaRecordEntity(
                        id = "naka_${UUID.randomUUID()}",
                        ownerUid = "",
                        date = today,
                        time = nowTime,
                        vehicleNumber = title,
                        vehicleType = "અન્ય",
                        notes = "$note (GPS: ${String.format(Locale.US, "%.5f, %.5f", lat, lng)})",
                        photoPath = photoPath
                    )
                )
                onShowMessage("નાકા નોંધ સેવ થઈ.$offlineSuffix")
            }
            else -> {
                onAddQuickObservation(category, "$title — $note", photoPath)
                onShowMessage("ઝડપી GPS પિન સાચવાઈ ગઈ.$offlineSuffix")
            }
        }
        mapController.centerOn(lat, lng, 17)
    }

    fun buildExtraLegacyBeatPoints(): Map<String, Pair<String, List<BoundaryPoint>>> {
        val out = mutableMapOf<String, Pair<String, List<BoundaryPoint>>>()
        mapFolders.forEach { fld ->
            beatBoundaries.firstOrNull { it.beatName == fld.name }?.let { entity ->
                val pts = GeoFenceMultiLayerExtensions.getAllPolygonsForBoundary(entity).flatten()
                if (pts.isNotEmpty()) out[fld.id] = entity.colorHex to pts
            }
        }
        return out
    }

    val liveAccuracyBadge = remember(officerLocation?.accuracyMeters) {
        gpsAccuracyBadgeStyle(officerLocation?.accuracyMeters ?: 0f)
    }
    val showOfficerBoundaryAlert = activePatrol.currentZoneStatus == GeoFenceZoneStatus.BORDER_BUFFER_100M ||
        activePatrol.currentZoneStatus == GeoFenceZoneStatus.REVENUE_OUTSIDE
    var showLiveTrackDialog by remember { mutableStateOf(false) }

    // Mandatory 150ms auto-resize fix whenever fullscreen toggles so Leaflet never stays cropped/gray
    LaunchedEffect(isFullScreen) {
        delay(150)
        if (isFullScreen) {
            fullscreenController.invalidateSize()
        } else {
            mapController.invalidateSize()
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // Official Gujarat Forest Department Digital Map Layout (Ivory Cream Canvas)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF7F4E8))
    ) {
        val targetMapHeight = (maxHeight * 0.65f).coerceIn(450.dp, 620.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(bottom = maxOf(navBottom + 88.dp, 96.dp))
        ) {
            // 1. SINGLE Curved Official Top Header (#0B3624 + 3.dp #D4AF37 border)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
                    .background(HeaderDeepGreen)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("digital_map_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "પાછા જાઓ",
                                    tint = Color.White
                                )
                            }
                            Text(
                                text = "ડિજિટલ મેપ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            if (!isOnline) {
                                Surface(
                                    color = Color(0xFFFEF3C7),
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.7f))
                                ) {
                                    Text(
                                        text = "ઓફલાઈન",
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF92400E),
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Surface(
                                color = liveAccuracyBadge.containerColor,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.7f))
                            ) {
                                Text(
                                    text = liveAccuracyBadge.label,
                                    style = TextStyle(
                                        fontFamily = HeaderEnglishSansFamily,
                                        fontFeatureSettings = "tnum",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = liveAccuracyBadge.contentColor,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(HeaderRoyalGold)
                    )
                }
            }

            // 2. Search Bar & Filter Chips (OUTSIDE the map — zero map obstruction!)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = Color(0xFFF5F1E1),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.60f)),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "શોધો",
                            tint = HeaderDeepGreen,
                            modifier = Modifier.size(19.dp)
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "થાંભલો નં., બીટ અથવા સ્થળ શોધો...",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.5.sp,
                                    color = HeaderDeepGreen.copy(alpha = 0.58f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 13.sp,
                                    color = HeaderDeepGreen,
                                    fontWeight = FontWeight.Medium
                                ),
                                cursorBrush = SolidColor(HeaderDeepGreen),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("map_pillar_search_input")
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "સાફ કરો",
                                    tint = HeaderDeepGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (searchResults.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        shadowElevation = 5.dp,
                        color = Color.White,
                        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState())) {
                            searchResults.forEach { (id, label, coords) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable { selectSearchHit(id, coords.first, coords.second, mapController) }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (id.startsWith("p_")) Icons.Filled.PushPin else Icons.Filled.Place,
                                        contentDescription = null,
                                        tint = HeaderDeepGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = label,
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = HeaderDeepGreen,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(Icons.Filled.ZoomIn, contentDescription = "ઝૂમ કરો", tint = StatusWaterBlue, modifier = Modifier.size(16.dp))
                                }
                                HorizontalDivider(color = HeaderRoyalGold.copy(alpha = 0.2f))
                            }
                        }
                    }
                }

                // Filter Chips: બધા | પિન્સ | વોટર પોઈન્ટ | નાકા | સિંહ | SOS
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    CompactMapFilterPill(
                        label = "બધા (${allPins.size + kmlPillars.size})",
                        selected = activeFilter == null,
                        onClick = { activeFilter = null },
                        modifier = Modifier.testTag("map_filter_all")
                    )
                    MapPinKind.entries.forEach { kind ->
                        val count = if (kind == MapPinKind.PILLARS) kmlPillars.size else allPins.count { it.kind == kind }
                        val shortLabel = if (kind == MapPinKind.WILDLIFE) "સિંહ" else kind.filterLabel
                        CompactMapFilterPill(
                            label = "$shortLabel ($count)",
                            selected = activeFilter == kind,
                            onClick = { activeFilter = if (activeFilter == kind) null else kind },
                            modifier = Modifier.testTag("map_filter_${kind.name.lowercase()}")
                        )
                    }
                }

                if (showOfficerBoundaryAlert || revenueAlertPins.isNotEmpty()) {
                    Surface(
                        color = SosEmergencyRed.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(10.dp),
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("map_revenue_alert_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Vibration, contentDescription = "બોર્ડર ચેતવણી", tint = Color.White, modifier = Modifier.size(16.dp))
                            Text(
                                text = if (showOfficerBoundaryAlert) {
                                    "⚠ તમે રેવન્યુ બફર ઝોનમાં / બોર્ડર બહાર છો"
                                } else {
                                    "રેવન્યુ એલર્ટ: ${revenueAlertPins.size} અવલોકન બોર્ડર/100m બફરમાં"
                                },
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 3. 1.5x Larger Official Map Card (65vh, min 450.dp, max 620.dp)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = HeaderDeepGreen,
                border = BorderStroke(2.dp, HeaderRoyalGold.copy(alpha = 0.70f)),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(top = 10.dp)
                    .height(targetMapHeight)
                    .onSizeChanged {
                        if (!isFullScreen) {
                            scope.launch {
                                delay(150)
                                mapController.invalidateSize()
                            }
                        }
                    }
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (!isFullScreen) {
                        GirnarLeafletMapView(
                            controller = mapController,
                            layer = currentLayer,
                            beats = beatOverlays,
                            markers = gisMarkers,
                            pillars = visibleGisPillars,
                            customGisLayers = customGisOverlays,
                            savedTracks = savedTrackPolylines,
                            activeTrack = activeTrackOverlay,
                            liveLocation = officerLocation,
                            headingDegrees = headingDegrees,
                            returnLine = returnLine,
                            offlineCachingEnabled = session.offlineMapCachingEnabled,
                            isOnline = isOnline,
                            onMarkerClick = { markerId ->
                                selectedPin = allPins.firstOrNull { it.id == markerId }
                            },
                            onPillarClick = { pillarId ->
                                selectedPillar = kmlPillars.firstOrNull { it.id == pillarId }
                            },
                            onMapTap = { lat, lng ->
                                inspectedLocation = InspectedLocationPoint(
                                    lat = lat,
                                    lng = lng,
                                    altitudeMeters = 0.0,
                                    isOfficerGps = false,
                                    title = "પસંદ કરેલ સ્થળ"
                                )
                            },
                            onMapLongPress = { lat, lng ->
                                triggerBoundaryVibration(context)
                                quickPinPresetCoords = lat to lng
                                showQuickPinDialog = true
                            },
                            onMeasureAreaUpdated = { meters, count, areaSqm ->
                                measureDistanceMeters = meters
                                measurePointCount = count
                                measureAreaSqMeters = areaSqm
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("girnar_leaflet_map_container")
                        )
                    }

                    // Active Measure Mode Banner (top-left inside map card)
                    if (measureMode) {
                        Surface(
                            color = HeaderDeepGreen.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HeaderRoyalGold),
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(top = 8.dp, start = 8.dp, end = 60.dp)
                                .testTag("measure_mode_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.Straighten, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(16.dp))
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    Text(
                                        text = if (measurePointCount >= 2) {
                                            "અંતર: ${formatDistanceFromOfficer(measureDistanceMeters)}"
                                        } else {
                                            "નકશા પર 2+ પોઈન્ટ ટેપ કરો"
                                        },
                                        style = TextStyle(
                                            fontFamily = HeaderEnglishSansFamily,
                                            fontFeatureSettings = "tnum",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = HeroPillGoldBg
                                    )
                                    if (measurePointCount >= 3 && measureAreaSqMeters > 0.0) {
                                        Text(
                                            text = "વિસ્તાર: ${formatAreaSummary(measureAreaSqMeters)}",
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 10.sp,
                                            color = Color.White
                                        )
                                    }
                                }
                                IconButton(onClick = { mapController.undoMeasurePoint() }) {
                                    Icon(Icons.Filled.Undo, contentDescription = "છેલ્લો કાઢો", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = {
                                    measureMode = false
                                    measureAreaSqMeters = 0.0
                                    mapController.setMeasureMode(false)
                                }) {
                                    Icon(Icons.Filled.Close, contentDescription = "માપ બંધ કરો", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    // Right-side Compact Circular Map Controls (+, -, Layers, Measure, 3D, MyLocation, Fullscreen, Legend)
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 8.dp, end = 6.dp, bottom = 8.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        MapFloatingIconButton(
                            icon = Icons.Filled.Add,
                            contentDescription = "ઝૂમ ઇન",
                            tint = HeroPillGoldBg,
                            onClick = { mapController.zoomIn() },
                            modifier = Modifier.testTag("map_zoom_in_button")
                        )
                        MapFloatingIconButton(
                            icon = Icons.Filled.Remove,
                            contentDescription = "ઝૂમ આઉટ",
                            tint = HeroPillGoldBg,
                            onClick = { mapController.zoomOut() },
                            modifier = Modifier.testTag("map_zoom_out_button")
                        )
                        Box {
                            MapFloatingIconButton(
                                icon = Icons.Filled.Layers,
                                contentDescription = "નકશા લેયર બદલો",
                                tint = HeroPillGoldBg,
                                onClick = { showLayerMenu = true },
                                modifier = Modifier.testTag("map_layer_switcher_button")
                            )
                            DropdownMenu(
                                expanded = showLayerMenu,
                                onDismissRequest = { showLayerMenu = false },
                                containerColor = Color(0xFF0F241B)
                            ) {
                                GisMapLayer.entries.forEach { lyr ->
                                    val isSel = lyr == currentLayer
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = lyr.labelGu,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSel) HeroPillGoldBg else Color.White
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isSel) Icons.Filled.CheckCircle else Icons.Filled.Map,
                                                contentDescription = null,
                                                tint = if (isSel) HeroPillGoldBg else Color.White.copy(alpha = 0.7f)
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
                        MapFloatingIconButton(
                            icon = Icons.Filled.Straighten,
                            contentDescription = "અંતર/એરિયા માપો",
                            tint = if (measureMode) HeaderDeepGreen else HeroPillGoldBg,
                            bgColor = if (measureMode) HeaderRoyalGold else HeaderDeepGreen.copy(alpha = 0.90f),
                            onClick = {
                                measureMode = !measureMode
                                if (!measureMode) measureAreaSqMeters = 0.0
                                mapController.setMeasureMode(measureMode)
                                if (measureMode) onShowMessage("2+ પોઈન્ટથી અંતર, 3+ પોઈન્ટથી એરિયા માપો.")
                            },
                            modifier = Modifier.testTag("map_measure_tool_button")
                        )
                        Surface(
                            onClick = {
                                is3DMode = !is3DMode
                                mapController.set3DMode(is3DMode)
                                onShowMessage(if (is3DMode) "3D વ્યૂ ચાલુ થયો." else "2D ફ્લેટ વ્યૂ ચાલુ થયો.")
                            },
                            color = if (is3DMode) HeaderRoyalGold else HeaderDeepGreen.copy(alpha = 0.90f),
                            shape = CircleShape,
                            shadowElevation = 4.dp,
                            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.70f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(36.dp)
                                .testTag("map_3d_toggle_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (is3DMode) "2D" else "3D",
                                    style = TextStyle(
                                        fontFamily = HeaderEnglishSansFamily,
                                        fontFeatureSettings = "tnum",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black
                                    ),
                                    color = if (is3DMode) HeaderDeepGreen else HeroPillGoldBg
                                )
                            }
                        }
                        MapFloatingIconButton(
                            icon = Icons.Filled.MyLocation,
                            contentDescription = "મારું લાઇવ GPS લોકેશન",
                            tint = HeroPillGoldBg,
                            onClick = { centerOnMyLocationAndOpenSheet(mapController) },
                            modifier = Modifier.testTag("map_my_location_button")
                        )
                        MapFloatingIconButton(
                            icon = Icons.Filled.OpenInFull,
                            contentDescription = "ફુલસ્ક્રીન નકશો",
                            tint = HeroPillGoldBg,
                            onClick = { isFullScreen = true },
                            modifier = Modifier.testTag("map_fullscreen_button")
                        )
                        // Icon-only Editable Home / Naka Button (Tap: Zoom + Line, Long-press: Edit)
                        MapHomeNakaIconButton(
                            active = showReturnToStart,
                            onClick = {
                                mapController.centerOn(nakaConfig.lat, nakaConfig.lng, 17)
                                showReturnToStart = !showReturnToStart
                                onShowMessage(
                                    if (showReturnToStart) "${nakaConfig.name} પર ઝૂમ કર્યું (લાંબું દબાવી એડિટ કરો)."
                                    else "${nakaConfig.name} પર ઝૂમ કર્યું."
                                )
                            },
                            onLongClick = {
                                triggerBoundaryVibration(context)
                                showEditNakaDialog = true
                            },
                            modifier = Modifier.testTag("map_return_to_start_button")
                        )
                    }

                    // Non-blocking tapped location card inside map bottom
                    androidx.compose.animation.AnimatedVisibility(
                        visible = inspectedLocation != null && !isFullScreen,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut(),
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        inspectedLocation?.let { pt ->
                            MyLocationGoogleEarthSheet(
                                point = pt,
                                beatBoundaries = beatBoundaries,
                                pillars = kmlPillars,
                                elevationUnit = elevationUnit,
                                onElevationUnitChange = { elevationUnit = it },
                                onSaveToProjectClick = { showSaveToProjectDialog = true },
                                onStartMeasure = { lat, lng ->
                                    measureMode = true
                                    mapController.startMeasureFrom(lat, lng)
                                    onShowMessage("માપ શરૂ થયું — હવે બીજા પોઈન્ટ પર ટેપ કરો.")
                                },
                                onDismiss = { inspectedLocation = null },
                                onShowMessage = onShowMessage,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // 4. Three New Quick Action Pills (નવો પિન ઉમેરો | લાઈવ ટ્રેક | ઓફલાઈન મેપ)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = {
                        quickPinPresetCoords = null
                        showQuickPinDialog = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = HeaderDeepGreen,
                    border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.7f)),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("map_quick_pin_fab")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddLocationAlt,
                            contentDescription = "નવો પિન ઉમેરો",
                            tint = HeroPillGoldBg,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "નવો પિન ઉમેરો",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    onClick = { showLiveTrackDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    color = if (activePatrol.isTracking) Color(0xFF15803D) else Color(0xFFF5F1E1),
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("map_live_track_pill")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (activePatrol.isTracking) Icons.Filled.RadioButtonChecked else Icons.Filled.Route,
                            contentDescription = "લાઈવ ટ્રેક",
                            tint = if (activePatrol.isTracking) HeroPillGoldBg else HeaderDeepGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (activePatrol.isTracking) "ટ્રેક ચાલુ ●" else "લાઈવ ટ્રેક",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (activePatrol.isTracking) Color.White else HeaderDeepGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    onClick = { showLegendSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    color = if (session.offlineMapCachingEnabled) Color(0xFFF5F1E1) else Color.White,
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("map_legend_info_button")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (session.offlineMapCachingEnabled) Icons.Filled.OfflinePin else Icons.Filled.CloudDownload,
                            contentDescription = "ઓફલાઈન મેપ",
                            tint = HeaderDeepGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "ઓફલાઈન મેપ",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 5. Fixed, Non-Floating GIS Layer & Folder Manager Card (directly below Quick Action Pills)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(top = 12.dp)
            ) {
                GisLayerFolderManagerCard(
                    folders = mapFolders,
                    layers = mapLayers,
                    selectedFolder = selectedFolder,
                    beatBoundaries = beatBoundaries,
                    kmlPillars = kmlPillars,
                    isCapturingGps = isCapturingGps,
                    canUploadAndDelete = session.role.canManageAllBeats || true,
                    onSelectFolder = { fld -> selectedFolderId = fld.id },
                    onToggleFolderExpanded = onToggleMapFolderExpanded,
                    onToggleFolderVisible = onToggleMapFolderVisible,
                    onToggleAllVisible = { showAll ->
                        mapFolders.forEach { fld ->
                            if (fld.isVisible != showAll) onToggleMapFolderVisible(fld)
                        }
                    },
                    onCreateFolder = onCreateMapFolder,
                    onUpdateFolder = onUpdateMapFolder,
                    onDeleteFolder = onDeleteMapFolder,
                    onUploadFilesToFolder = { fid ->
                        uploadTargetFolderId = fid
                        selectedFolderId = fid
                        multiGisFilePicker.launch(arrayOf("*/*"))
                    },
                    onToggleLayerVisible = onToggleMapLayerVisible,
                    onUpdateLayer = onUpdateMapLayer,
                    onDeleteLayer = onDeleteMapLayer,
                    onZoomToFolder = { fld ->
                        val descIds = collectDescendantFolderIds(fld.id, mapFolders)
                        val pts = mutableListOf<BoundaryPoint>()
                        mapLayers.filter { it.folderId in descIds }.forEach { lyr ->
                            pts.addAll(GisLayerParserAndExporter.decodeLayerFeatures(lyr).allPoints())
                        }
                        mapFolders.filter { it.id in descIds }.forEach { df ->
                            beatBoundaries.firstOrNull { it.beatName == df.name }?.let { b ->
                                pts.addAll(GeoFenceMultiLayerExtensions.getAllPolygonsForBoundary(b).flatten())
                            }
                            kmlPillars.filter { it.beatName == df.name }.forEach { pl ->
                                pts.add(BoundaryPoint(pl.lat, pl.lng))
                            }
                        }
                        if (pts.isNotEmpty()) {
                            mapController.fitBounds(pts)
                            scrollToMapTop()
                            onShowMessage("${fld.name} પર ઝૂમ કર્યું.")
                        } else {
                            onShowMessage("${fld.name} માં કોઈ GPS પોઈન્ટ કે બોર્ડર નથી.")
                        }
                    },
                    onZoomToLayer = { lyr ->
                        val pts = GisLayerParserAndExporter.decodeLayerFeatures(lyr).allPoints()
                        if (pts.isNotEmpty()) {
                            mapController.fitBounds(pts)
                            scrollToMapTop()
                            onShowMessage("${lyr.name} પર ઝૂમ કર્યું.")
                        } else {
                            onShowMessage("${lyr.name} માં કોઈ GPS બાઉન્ડ મળ્યું નથી.")
                        }
                    },
                    onOpenLayerOnMap = { lyr ->
                        var toggledVisibility = false
                        // Ensure ancestor folders are visible so the layer appears immediately
                        var curFolder = folderMap[lyr.folderId]
                        val seenFolders = mutableSetOf<String>()
                        while (curFolder != null && seenFolders.add(curFolder.id)) {
                            if (!curFolder.isVisible) {
                                onToggleMapFolderVisible(curFolder)
                                toggledVisibility = true
                            }
                            curFolder = curFolder.parentId?.let { folderMap[it] }
                        }
                        // Turn the layer ON if currently hidden
                        if (!lyr.isVisible) {
                            onToggleMapLayerVisible(lyr)
                            toggledVisibility = true
                        }
                        val pts = GisLayerParserAndExporter.decodeLayerFeatures(lyr).allPoints()
                        scrollToMapTop()
                        if (pts.isNotEmpty()) {
                            scope.launch {
                                if (toggledVisibility) delay(160)
                                mapController.fitBounds(pts)
                            }
                            onShowMessage("${lyr.name} મેપ પર ખોલ્યું અને ઝૂમ કર્યું.")
                        } else {
                            onShowMessage("${lyr.name} માં કોઈ GPS બાઉન્ડ મળ્યું નથી.")
                        }
                    },
                    onOpenFolderInGoogleEarth = { fld ->
                        val kml = GisLayerParserAndExporter.buildFolderKml(fld, mapFolders, mapLayers, buildExtraLegacyBeatPoints())
                        val safe = fld.name.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "folder" }
                        KmlExporter.openKmlInGoogleEarth(context, "${safe}_${fld.id.take(8)}.kml", kml)
                            .onFailure { onShowMessage("Google Earth / KML ખોલી શકાયું નથી.") }
                    },
                    onDownloadFolderKml = { fld ->
                        val kml = GisLayerParserAndExporter.buildFolderKml(fld, mapFolders, mapLayers, buildExtraLegacyBeatPoints())
                        val safe = fld.name.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "folder" }
                        val fileName = "${safe}.kml"
                        pendingDownloadKml = fileName to kml
                        kmlDownloadLauncher.launch(fileName)
                    },
                    onOpenLayerInGoogleEarth = { lyr ->
                        val kml = GisLayerParserAndExporter.buildLayerKml(lyr)
                        val safe = lyr.name.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "layer" }
                        KmlExporter.openKmlInGoogleEarth(context, "${safe}.kml", kml)
                            .onFailure { onShowMessage("Google Earth / KML ખોલી શકાયું નથી.") }
                    },
                    onDownloadLayerKml = { lyr ->
                        val kml = GisLayerParserAndExporter.buildLayerKml(lyr)
                        val safe = lyr.name.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "layer" }
                        val fileName = "${safe}.kml"
                        pendingDownloadKml = fileName to kml
                        kmlDownloadLauncher.launch(fileName)
                    },
                    onMarkBoundaryPoint = {
                        if (LocationHelper.hasLocationPermission(context)) captureAndMarkBoundaryPoint()
                        else gpsPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    },
                    onManualBoundaryPoint = { ptName, lat, lng, elev ->
                        val targetName = selectedFolder?.name ?: selectedBeat.beatName
                        val targetColor = selectedFolder?.colorHex ?: selectedBeat.colorHex
                        onMarkBoundaryPoint(targetName, targetColor, BoundaryPoint(lat, lng))
                        val label = ptName.ifBlank { "BP-${kmlPillars.count { it.beatName == targetName } + 1}" }
                        val desc = buildString {
                            append("મેન્યુઅલ બોર્ડર પોઈન્ટ")
                            if (elev != null && elev > 0.0) append(" • ઊંચાઈ: ${String.format(Locale.US, "%.2f", elev)} m")
                        }
                        kmlPillars = KmlPillarStore.addSinglePillar(
                            context = context,
                            beatName = targetName,
                            name = label,
                            description = desc,
                            lat = lat,
                            lng = lng
                        )
                        mapController.centerOn(lat, lng, 18)
                        scrollToMapTop()
                        val offlineSuffix = if (!isOnline) " (ઓફલાઈન સેવ)" else ""
                        onShowMessage("મેન્યુઅલ પોઈન્ટ \"$label\" ($targetName) સેવ થયો.$offlineSuffix")
                    },
                    onUndoLastBoundaryPoint = {
                        val targetName = selectedFolder?.name ?: selectedBeat.beatName
                        onUndoLastBoundaryPoint(targetName)
                    }
                )
            }
        }
    }

    // Live Track Control & GPX/KML Export Dialog
    if (showLiveTrackDialog) {
        val elapsedMin = activePatrol.elapsedSeconds / 60
        val elapsedSec = activePatrol.elapsedSeconds % 60
        val distKm = activePatrol.distanceMeters / 1000.0
        AlertDialog(
            onDismissRequest = { showLiveTrackDialog = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = Color.White,
            title = {
                Text(
                    text = "લાઈવ પેટ્રોલિંગ ટ્રેક",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF5F1E1),
                        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "સ્થિતિ: ${when {
                                    activePatrol.isTracking && activePatrol.isPaused -> "વિરામ (Paused)"
                                    activePatrol.isTracking -> "લાઈવ રેકોર્ડિંગ ચાલુ ●"
                                    else -> "બંધ"
                                }}",
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = HeaderDeepGreen,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "અંતર: ${String.format(Locale.US, "%.2f", distKm)} km  •  સમય: ${elapsedMin}m ${elapsedSec}s  •  પોઈન્ટ્સ: ${activePatrol.points.size}",
                                style = TextStyle(
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontFeatureSettings = "tnum",
                                    fontSize = 12.sp
                                ),
                                color = Color(0xFF334155)
                            )
                        }
                    }
                    if (!activePatrol.isTracking) {
                        Button(
                            onClick = {
                                val targetBeat = selectedFolder?.name ?: session.assignedBeat.ifBlank { selectedBeat.beatName }
                                onStartPatrol(targetBeat)
                                showLiveTrackDialog = false
                                onShowMessage("$targetBeat માં લાઈવ ટ્રેક શરૂ થયો.")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = HeroPillGoldBg)
                            Spacer(Modifier.width(6.dp))
                            Text("ટ્રેક શરૂ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    if (activePatrol.isPaused) onResumePatrol() else onPausePatrol()
                                    showLiveTrackDialog = false
                                },
                                border = BorderStroke(1.dp, HeaderRoyalGold),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = if (activePatrol.isPaused) "ફરી ચાલુ" else "વિરામ",
                                    fontFamily = GujaratiFontFamily,
                                    color = HeaderDeepGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Button(
                                onClick = {
                                    onEndPatrol("ડિજિટલ મેપ લાઈવ ટ્રેક પૂર્ણ", true)
                                    showLiveTrackDialog = false
                                    onShowMessage("લાઈવ ટ્રેક સેવ થઈ ગયો.")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SosEmergencyRed),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("પૂર્ણ & સેવ", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (activePatrol.points.size >= 2) {
                        OutlinedButton(
                            onClick = {
                                val coords = activePatrol.points.joinToString(" ") { "${it.longitude},${it.latitude},0" }
                                val kml = """
                                    <?xml version="1.0" encoding="UTF-8"?>
                                    <kml xmlns="http://www.opengis.net/kml/2.2">
                                      <Document>
                                        <name>Khodiyar Round Live Track</name>
                                        <Placemark>
                                          <name>${activePatrol.beat} - ${DateTimeHelper.todayIso()}</name>
                                          <LineString><tessellate>1</tessellate><coordinates>$coords</coordinates></LineString>
                                        </Placemark>
                                      </Document>
                                    </kml>
                                """.trimIndent()
                                val fileName = "KhodiyarRound_Track_${System.currentTimeMillis()}.kml"
                                pendingDownloadKml = fileName to kml
                                showLiveTrackDialog = false
                                kmlDownloadLauncher.launch(fileName)
                            },
                            border = BorderStroke(1.dp, HeaderRoyalGold),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFFF5F1E1)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, tint = HeaderDeepGreen)
                            Spacer(Modifier.width(6.dp))
                            Text("KML ટ્રેક એક્સપોર્ટ કરો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLiveTrackDialog = false }) {
                    Text("બંધ કરો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen)
                }
            }
        )
    }

    // Full-screen interactive satellite map dialog
    if (isFullScreen) {
        Dialog(
            onDismissRequest = { isFullScreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Box(modifier = Modifier.fillMaxSize().background(GirnarDeepGreen).safeDrawingPadding()) {
                GirnarLeafletMapView(
                    controller = fullscreenController,
                    layer = currentLayer,
                    beats = beatOverlays,
                    markers = gisMarkers,
                    pillars = visibleGisPillars,
                    customGisLayers = customGisOverlays,
                    savedTracks = savedTrackPolylines,
                    activeTrack = activeTrackOverlay,
                    liveLocation = officerLocation,
                    headingDegrees = headingDegrees,
                    returnLine = returnLine,
                    offlineCachingEnabled = session.offlineMapCachingEnabled,
                    isOnline = isOnline,
                    onMarkerClick = { markerId -> selectedPin = allPins.firstOrNull { it.id == markerId } },
                    onPillarClick = { pillarId -> selectedPillar = kmlPillars.firstOrNull { it.id == pillarId } },
                    onMapTap = { lat, lng ->
                        inspectedLocation = InspectedLocationPoint(lat, lng, 0.0, false, "પસંદ કરેલ સ્થળ")
                    },
                    onMapLongPress = { lat, lng ->
                        triggerBoundaryVibration(context)
                        quickPinPresetCoords = lat to lng
                        showQuickPinDialog = true
                    },
                    onMeasureAreaUpdated = { meters, count, areaSqm ->
                        measureDistanceMeters = meters
                        measurePointCount = count
                        measureAreaSqMeters = areaSqm
                    },
                    modifier = Modifier.fillMaxSize()
                )
                LaunchedEffect(Unit) {
                    delay(150)
                    fullscreenController.invalidateSize()
                    fullscreenController.set3DMode(is3DMode)
                    officerLocation?.let { loc ->
                        fullscreenController.centerOn(loc.lat, loc.lng, if (loc.accuracyMeters in 0.1f..6f) 21 else 20)
                    }
                }

                // Active Measure Mode Banner inside fullscreen map
                if (measureMode) {
                    Surface(
                        color = HeaderDeepGreen.copy(alpha = 0.95f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HeaderRoyalGold),
                        shadowElevation = 5.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(top = 42.dp, start = 12.dp, end = 74.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Straighten, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = if (measurePointCount >= 2) {
                                        "અંતર: ${formatDistanceFromOfficer(measureDistanceMeters)}"
                                    } else {
                                        "નકશા પર 2+ પોઈન્ટ ટેપ કરો"
                                    },
                                    style = TextStyle(
                                        fontFamily = HeaderEnglishSansFamily,
                                        fontFeatureSettings = "tnum",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = HeroPillGoldBg
                                )
                                if (measurePointCount >= 3 && measureAreaSqMeters > 0.0) {
                                    Text(
                                        text = "વિસ્તાર: ${formatAreaSummary(measureAreaSqMeters)}",
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 10.5.sp,
                                        color = Color.White
                                    )
                                } else {
                                    Text(
                                        text = "પોઈન્ટ્સ: $measurePointCount (3+ માટે એરિયા)",
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 10.sp,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                            }
                            IconButton(onClick = { fullscreenController.undoMeasurePoint() }) {
                                Icon(Icons.Filled.Undo, contentDescription = "છેલ્લો કાઢો", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = {
                                measureMode = false
                                measureAreaSqMeters = 0.0
                                fullscreenController.setMeasureMode(false)
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = "માપ બંધ કરો", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 42.dp, end = 10.dp, bottom = 16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    MapFloatingIconButton(Icons.Filled.Add, "ઝૂમ ઇન", { fullscreenController.zoomIn() })
                    MapFloatingIconButton(Icons.Filled.Remove, "ઝૂમ આઉટ", { fullscreenController.zoomOut() })
                    Box {
                        MapFloatingIconButton(
                            icon = Icons.Filled.Layers,
                            contentDescription = "નકશા લેયર બદલો",
                            tint = if (showFullscreenLayerMenu) HeroPillGoldBg else Color.White,
                            onClick = { showFullscreenLayerMenu = true }
                        )
                        DropdownMenu(
                            expanded = showFullscreenLayerMenu,
                            onDismissRequest = { showFullscreenLayerMenu = false },
                            containerColor = Color(0xFF0F241B)
                        ) {
                            GisMapLayer.entries.forEach { lyr ->
                                val isSel = lyr == currentLayer
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = lyr.labelGu,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSel) HeroPillGoldBg else Color.White
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isSel) Icons.Filled.CheckCircle else Icons.Filled.Map,
                                            contentDescription = null,
                                            tint = if (isSel) HeroPillGoldBg else Color.White.copy(alpha = 0.7f)
                                        )
                                    },
                                    onClick = {
                                        currentLayer = lyr
                                        fullscreenController.setLayer(lyr)
                                        showFullscreenLayerMenu = false
                                    }
                                )
                            }
                        }
                    }
                    MapFloatingIconButton(
                        icon = Icons.Filled.Straighten,
                        contentDescription = "અંતર/એરિયા માપો",
                        tint = if (measureMode) HeaderDeepGreen else Color.White,
                        bgColor = if (measureMode) HeaderRoyalGold else HeaderDeepGreen,
                        onClick = {
                            measureMode = !measureMode
                            if (!measureMode) measureAreaSqMeters = 0.0
                            fullscreenController.setMeasureMode(measureMode)
                        }
                    )
                    Surface(
                        onClick = {
                            is3DMode = !is3DMode
                            fullscreenController.set3DMode(is3DMode)
                        },
                        color = if (is3DMode) HeaderRoyalGold else HeaderDeepGreen,
                        shape = CircleShape,
                        shadowElevation = 4.dp,
                        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.75f)),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (is3DMode) "2D" else "3D",
                                style = TextStyle(
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontFeatureSettings = "tnum",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black
                                ),
                                color = if (is3DMode) HeaderDeepGreen else HeroPillGoldBg
                            )
                        }
                    }
                    MapFloatingIconButton(
                        icon = Icons.Filled.MyLocation,
                        contentDescription = "મારું GPS લોકેશન",
                        tint = HeroPillGoldBg,
                        onClick = { centerOnMyLocationAndOpenSheet(fullscreenController) }
                    )
                    MapFloatingIconButton(Icons.Filled.CloseFullscreen, "ફુલ સ્ક્રીન બંધ કરો", { isFullScreen = false })
                    MapFloatingIconButton(Icons.Filled.Info, "નકશાની વિગત", { showLegendSheet = true })
                    MapFloatingIconButton(
                        icon = Icons.Filled.AddLocationAlt,
                        contentDescription = "નવો પિન ઉમેરો",
                        tint = HeroPillGoldBg,
                        onClick = {
                            quickPinPresetCoords = null
                            showQuickPinDialog = true
                        }
                    )
                    MapHomeNakaIconButton(
                        active = showReturnToStart,
                        onClick = {
                            fullscreenController.centerOn(nakaConfig.lat, nakaConfig.lng, 17)
                            showReturnToStart = !showReturnToStart
                        },
                        onLongClick = {
                            triggerBoundaryVibration(context)
                            showEditNakaDialog = true
                        }
                    )
                }

                // Non-blocking Live Location card inside fullscreen dialog
                inspectedLocation?.let { pt ->
                    MyLocationGoogleEarthSheet(
                        point = pt,
                        beatBoundaries = beatBoundaries,
                        pillars = kmlPillars,
                        elevationUnit = elevationUnit,
                        onElevationUnitChange = { elevationUnit = it },
                        onSaveToProjectClick = { showSaveToProjectDialog = true },
                        onStartMeasure = { lat, lng ->
                            measureMode = true
                            fullscreenController.startMeasureFrom(lat, lng)
                            onShowMessage("માપ શરૂ થયું — હવે બીજા પોઈન્ટ પર ટેપ કરો.")
                        },
                        onDismiss = { inspectedLocation = null },
                        onShowMessage = onShowMessage,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }

    // Save to Project (Folder Picker) Dialog — saves permanently into GIS Folder as a pin
    if (showSaveToProjectDialog && inspectedLocation != null) {
        val pt = inspectedLocation!!
        SavePointToProjectDialog(
            point = pt,
            elevationUnit = elevationUnit,
            folders = mapFolders,
            initialFolderId = selectedFolder?.id,
            session = session,
            onDismiss = { showSaveToProjectDialog = false },
            onConfirmSave = { folderId, name, note, photoPath ->
                showSaveToProjectDialog = false
                val dmsText = KmlPillarStore.formatDms(pt.lat, pt.lng)
                val nowStamp = "${DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso())} ${SmartPatrolEngine.formatTimeHHmm(System.currentTimeMillis())}"
                val desc = buildString {
                    if (note.isNotBlank()) appendLine(note)
                    appendLine("DMS: $dmsText")
                    if (pt.altitudeMeters > 0.0) {
                        appendLine("ઊંચાઈ: ${elevationUnit.format(pt.altitudeMeters)}")
                    }
                    append("સમય: $nowStamp")
                    if (photoPath.isNotBlank()) append(" • 📷 ફોટો જોડાયેલ")
                }
                val folderObj = folderMap[folderId]
                val colorHex = folderObj?.colorHex?.ifBlank { "#D4AF37" } ?: "#D4AF37"
                val layerId = "mpin_${UUID.randomUUID().toString().take(12)}"
                val content = ParsedGisLayerContent(
                    sourceType = "PIN",
                    displayName = name,
                    fileName = "${name.take(24)}.kml",
                    primaryColorHex = colorHex,
                    placemarks = listOf(
                        StyledGisPlacemark(
                            id = "pm_${layerId}",
                            name = name,
                            description = desc,
                            lat = pt.lat,
                            lng = pt.lng,
                            colorHex = colorHex,
                            iconHint = "pin"
                        )
                    )
                )
                onSaveMapLayer(
                    MapLayerEntity(
                        id = layerId,
                        ownerUid = "",
                        folderId = folderId,
                        name = name,
                        fileName = content.fileName,
                        sourceType = "PIN",
                        colorHex = colorHex,
                        isVisible = true,
                        placemarkCount = 1,
                        lineCount = 0,
                        polygonCount = 0,
                        featuresJson = content.toCompactJson(),
                        localRawPath = photoPath
                    )
                )
                val folderName = folderObj?.name ?: "પ્રોજેક્ટ"
                onShowMessage("\"$name\" → \"$folderName\" ફોલ્ડરમાં સેવ થયું!")
                val targetCtrl = if (isFullScreen) fullscreenController else mapController
                targetCtrl.centerOn(pt.lat, pt.lng, 20)
            },
            onShowMessage = onShowMessage
        )
    }

    // Pillar Condition Status Sheet (saves offline + syncs to Firestore /documents)
    selectedPillar?.let { pillar ->
        val existing = pillarStatusMap["${pillar.beatName}|${pillar.name}"]
        PillarConditionBottomSheet(
            pillar = pillar,
            existingStatus = existing,
            officerLocation = officerLocation,
            session = session,
            onSaveStatus = { status: PillarConditionStatus, note: String, photoPath: String ->
                val doc = KmlPillarStore.buildStatusDocumentEntity(
                    pillar = pillar,
                    status = status,
                    note = note,
                    photoPath = photoPath,
                    dateIso = DateTimeHelper.todayIso(),
                    updatedBy = session.displayName.ifBlank { session.role.badgeTitle }
                )
                if (onSaveDocument != null) {
                    onSaveDocument(doc)
                    onShowMessage("થાંભલો નં. ${pillar.name} ની સ્થિતિ (${status.labelGu}) સેવ & Firestore સિંક થઈ!")
                } else {
                    onAddQuickObservation("થાંભલો નં. ${pillar.name}", "${status.labelGu} — $note", photoPath)
                    onShowMessage("થાંભલાની નોંધ સાચવાઈ ગઈ.")
                }
                selectedPillar = null
            },
            onStartMeasureFromPillar = { lat, lng ->
                measureMode = true
                mapController.startMeasureFrom(lat, lng)
                onShowMessage("થાંભલો નં. ${pillar.name} થી માપ શરૂ થયું.")
            },
            onDismiss = { selectedPillar = null },
            onShowMessage = onShowMessage
        )
    }

    selectedPin?.let { pin ->
        MarkerDetailBottomSheet(
            pin = pin,
            officerLocation = officerLocation,
            onStartMeasure = { lat, lng ->
                measureMode = true
                mapController.startMeasureFrom(lat, lng)
                if (isFullScreen) fullscreenController.startMeasureFrom(lat, lng)
                onShowMessage("માપ શરૂ થયું — હવે બીજા પોઈન્ટ પર ટેપ કરો.")
            },
            onEditNaka = if (pin.kind == MapPinKind.NAKA) { { showEditNakaDialog = true } } else null,
            onDismiss = { selectedPin = null },
            onShowMessage = onShowMessage
        )
    }

    if (showLegendSheet) {
        val centerLat = officerLocation?.lat ?: nakaConfig.lat
        val centerLng = officerLocation?.lng ?: nakaConfig.lng
        MapLegendInfoSheet(
            offlineCachingEnabled = session.offlineMapCachingEnabled,
            boundaryCount = beatBoundaries.size,
            pillarCount = kmlPillars.size,
            markerCount = allPins.size,
            isOnline = isOnline,
            prefetchLat = centerLat,
            prefetchLng = centerLng,
            currentLayerKey = currentLayer.key,
            onToggleOfflineCaching = onToggleOfflineMapCaching,
            onClearTileCache = {
                GisTileCache.clearTileCache(context)
                onShowMessage("ઓફલાઇન મેપ ટાઇલ કેશ સાફ થયો.")
            },
            onShowMessage = onShowMessage,
            onDismiss = { showLegendSheet = false }
        )
    }

    if (showQuickPinDialog) {
        QuickPinDialog(
            session = session,
            defaultBeat = selectedBeat.beatName,
            initialLocation = officerLocation,
            presetCoords = quickPinPresetCoords,
            onDismiss = {
                showQuickPinDialog = false
                quickPinPresetCoords = null
            },
            onSaveQuickPin = ::handleQuickPinSave,
            onShowMessage = onShowMessage
        )
    }

    if (showEditNakaDialog) {
        EditableNakaDialog(
            current = nakaConfig,
            liveLocation = officerLocation,
            onDismiss = { showEditNakaDialog = false },
            onSave = { updated ->
                showEditNakaDialog = false
                nakaConfig = updated
                scope.launch {
                    val synced = EditableNakaStore.saveAndSync(
                        context = context,
                        config = updated,
                        updatedBy = session.displayName.ifBlank { session.role.badgeTitle }
                    )
                    mapController.centerOn(updated.lat, updated.lng, 17)
                    if (isFullScreen) fullscreenController.centerOn(updated.lat, updated.lng, 17)
                    onShowMessage(
                        if (synced) "${updated.name} અપડેટ અને ક્લાઉડ સિંક થયું!"
                        else "${updated.name} ઓફલાઈન સેવ થયું — નેટ આવતા ઓટો-સિંક થશે."
                    )
                }
            },
            onShowMessage = onShowMessage
        )
    }

}

@Composable
private fun CompactMapFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) HeaderDeepGreen else Color.White,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) HeaderRoyalGold else HeaderRoyalGold.copy(alpha = 0.40f)
        ),
        shadowElevation = if (selected) 3.dp else 1.dp,
        modifier = modifier.heightIn(min = 38.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontFamily = GujaratiFontFamily,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) Color.White else HeaderDeepGreen,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun MapFloatingIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = HeroPillGoldBg,
    bgColor: Color = HeaderDeepGreen.copy(alpha = 0.90f)
) {
    Surface(
        onClick = onClick,
        color = bgColor,
        shape = CircleShape,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.70f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MapHomeNakaIconButton(
    active: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (active) HeaderRoyalGold else HeaderDeepGreen.copy(alpha = 0.90f)
    val iconTint = if (active) HeaderDeepGreen else Color(0xFFEBD17E)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(36.dp)
            .shadow(4.dp, CircleShape)
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, HeaderRoyalGold.copy(alpha = 0.70f), CircleShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Home,
            contentDescription = "નાકા પર જાઓ (લાંબું દબાવી એડિટ કરો)",
            tint = iconTint,
            modifier = Modifier.size(18.dp)
        )
    }
}
