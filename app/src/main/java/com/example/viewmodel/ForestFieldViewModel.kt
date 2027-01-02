package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.*
import com.example.data.model.BiodiversityCategory
import com.example.data.model.SyncState
import com.example.data.model.UserRole
import com.example.data.preferences.OfficerSession
import com.example.data.preferences.UserSessionPreferences
import com.example.data.remote.GeminiFloraResearchEngine
import com.example.data.remote.GeminiLionBiometricAnalyzer
import com.example.data.remote.GeminiWildlifeAnalyzer
import com.example.data.remote.LionAiIdentificationResult
import com.example.data.remote.NavinAiChatTurn
import com.example.data.remote.WildlifeAiObservation
import com.example.data.repository.FloraEncyclopediaRepository
import com.example.data.repository.ForestRepository
import com.example.data.repository.LionRepository
import com.example.data.repository.SyncProgress
import com.example.data.sync.NetworkMonitor
import com.example.ui.ai.NavinAiMessage
import com.example.util.ActivePatrolRecoveryState
import com.example.util.BoundaryAlertEvent
import com.example.util.BoundaryPoint
import com.example.util.DateTimeHelper
import com.example.util.GeoFenceAndBoundaryEngine
import com.example.util.GeoFenceMultiLayerExtensions
import com.example.util.GeoFenceZoneStatus
import com.example.util.GpsCoordinate
import com.example.util.KmlGridCell
import com.example.util.LocationHelper
import com.example.util.ParsedBoundaryLayer
import com.example.util.PatrolObservation
import com.example.util.PatrolSegment
import com.example.util.PatrolStayPoint
import com.example.util.PinSecurityHelper
import com.example.util.SmartPatrolEngine
import com.example.util.SmartPatrolRecord
import com.example.util.SmartTrackPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

sealed interface AiAnalysisUiState {
    data object Idle : AiAnalysisUiState
    data object Loading : AiAnalysisUiState
    data class Success(val observation: WildlifeAiObservation) : AiAnalysisUiState
    data class Error(val message: String) : AiAnalysisUiState
}

data class ActivePatrolUiState(
    val patrolId: String = "",
    val isTracking: Boolean = false,
    val isPaused: Boolean = false,
    val lowPowerMode: Boolean = false,
    val beat: String = "દુબડી બીટ",
    val dateIso: String = "",
    val startTime: String = "",
    val startedAtMillis: Long = 0L,
    val pausedTotalMillis: Long = 0L,
    val pauseStartedAtMillis: Long = 0L,
    val elapsedSeconds: Long = 0L,
    val distanceMeters: Double = 0.0,
    val avgSpeedKmh: Double = 0.0,
    val currentSpeedKmh: Float = 0f,
    val currentAltitudeMeters: Double = 0.0,
    val currentBearingDegrees: Float = 0f,
    val lastAccuracyMeters: Float = 0f,
    val currentKmlName: String = "",
    val currentZoneStatus: GeoFenceZoneStatus = GeoFenceZoneStatus.NO_BOUNDARY,
    val lastAlertBanner: String = "",
    val points: List<GpsCoordinate> = emptyList(),
    val smartPoints: List<SmartTrackPoint> = emptyList(),
    val lastCoordinate: GpsCoordinate? = null,
    val segments: List<PatrolSegment> = emptyList(),
    val stayPoints: List<PatrolStayPoint> = emptyList(),
    val observations: List<PatrolObservation> = emptyList(),
    val boundaryAlerts: List<BoundaryAlertEvent> = emptyList(),
    val coveredGridIds: List<String> = emptyList(),
    val unpatrolledGridIds: List<String> = emptyList(),
    val coveragePercent: Double = 0.0,
    val integrityFlag: Boolean = false,
    val integrityReason: String = "",
    val stayAnchorLat: Double = 0.0,
    val stayAnchorLng: Double = 0.0,
    val stayAnchorStartMs: Long = 0L
)

class ForestFieldViewModel(
    private val appContext: Context,
    private val repository: ForestRepository,
    private val prefs: UserSessionPreferences,
    private val networkMonitor: NetworkMonitor,
    private val wildlifeAnalyzer: GeminiWildlifeAnalyzer,
    val currentUserId: String,
    val isLocalMode: Boolean = false,
    private val lionRepository: LionRepository? = null,
    private val lionBiometricAnalyzer: GeminiLionBiometricAnalyzer? = null
) : ViewModel() {

    val session: StateFlow<OfficerSession> = prefs.sessionFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = OfficerSession()
    )

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnlineFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = networkMonitor.isCurrentlyOnline()
    )

    val employees: StateFlow<List<EmployeeEntity>> = repository.observeEmployees(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val attendance: StateFlow<List<AttendanceEntity>> = repository.observeAttendance(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val diaries: StateFlow<List<DailyDiaryEntity>> = repository.observeDiaries(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val digitalDiaries: StateFlow<List<DigitalDiaryEntity>> = repository.observeDigitalDiaries(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val patrols: StateFlow<List<PatrolSessionEntity>> = repository.observePatrols(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val wildlife: StateFlow<List<WildlifeSightingEntity>> = repository.observeWildlife(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val waterPoints: StateFlow<List<WaterPointEntity>> = repository.observeWaterPoints(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val waterInspections: StateFlow<List<WaterInspectionEntity>> = repository.observeWaterInspections(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val nakaRecords: StateFlow<List<NakaRecordEntity>> = repository.observeNakaRecords(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val incidents: StateFlow<List<IncidentEntity>> = repository.observeIncidents(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val sosAlerts: StateFlow<List<SosAlertEntity>> = repository.observeSosAlerts(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val tasks: StateFlow<List<ForestTaskEntity>> = repository.observeTasks(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val documents: StateFlow<List<ForestDocumentEntity>> = repository.observeDocuments(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val vaultFolders: StateFlow<List<VaultFolderEntity>> = repository.observeVaultFolders(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val mapFolders: StateFlow<List<MapFolderEntity>> = repository.observeMapFolders(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val mapLayers: StateFlow<List<MapLayerEntity>> = repository.observeMapLayers(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notifications: StateFlow<List<FieldNotificationEntity>> = repository.observeNotifications(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val auditLogs: StateFlow<List<AuditLogEntity>> = repository.observeAuditLogs(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val beatBoundaries: StateFlow<List<BeatBoundaryEntity>> = repository.observeBeatBoundaries(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val lionProfiles: StateFlow<List<LionProfileEntity>> =
        (lionRepository?.observeProfiles(currentUserId) ?: emptyFlow())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val lionSightings: StateFlow<List<LionSightingEntity>> =
        (lionRepository?.observeAllSightings(currentUserId) ?: emptyFlow())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val lionPendingAiQueue: StateFlow<List<LionPendingAiEntity>> =
        (lionRepository?.observePendingAi(currentUserId) ?: emptyFlow())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val floraEncyclopediaRepo: FloraEncyclopediaRepository by lazy {
        FloraEncyclopediaRepository(
            context = appContext,
            dao = KhodiyarDatabase.getInstance(appContext).floraEncyclopediaDao()
        )
    }

    val floraProfiles: StateFlow<List<FloraResearchProfileEntity>> =
        floraEncyclopediaRepo.observeProfiles(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val floraPhotos: StateFlow<List<FloraPhotoEntity>> =
        floraEncyclopediaRepo.observeAllPhotos(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val floraObservations: StateFlow<List<FloraFieldObservationEntity>> =
        floraEncyclopediaRepo.observeAllObservations(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _isFloraResearchLoading = MutableStateFlow(false)
    val isFloraResearchLoading: StateFlow<Boolean> = _isFloraResearchLoading.asStateFlow()

    private val _floraResearchError = MutableStateFlow<String?>(null)
    val floraResearchError: StateFlow<String?> = _floraResearchError.asStateFlow()

    val pendingSyncCount: StateFlow<Int> = repository.observePendingSyncCount(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val failedSyncCount: StateFlow<Int> = repository.observeFailedSyncCount(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    private val _syncProgress = MutableStateFlow<SyncProgress?>(null)
    val syncProgress: StateFlow<SyncProgress?> = _syncProgress.asStateFlow()

    private var activeSyncJob: Job? = null

    val syncState: StateFlow<SyncState> = combine(
        isOnline,
        pendingSyncCount,
        failedSyncCount,
        _isSyncing
    ) { online, pending, failed, syncing ->
        when {
            isLocalMode -> SyncState.LOCAL_MODE
            !online -> SyncState.OFFLINE
            failed > 0 -> SyncState.SYNC_FAILED
            pending > 0 || syncing -> SyncState.SYNC_PENDING
            else -> SyncState.SYNC_COMPLETED
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), if (isLocalMode) SyncState.LOCAL_MODE else SyncState.ONLINE)

    private val _aiState = MutableStateFlow<AiAnalysisUiState>(AiAnalysisUiState.Idle)
    val aiState: StateFlow<AiAnalysisUiState> = _aiState.asStateFlow()

    private val _navinAiMessages = MutableStateFlow<List<NavinAiMessage>>(emptyList())
    val navinAiMessages: StateFlow<List<NavinAiMessage>> = _navinAiMessages.asStateFlow()

    private val _isNavinAiSending = MutableStateFlow(false)
    val isNavinAiSending: StateFlow<Boolean> = _isNavinAiSending.asStateFlow()

    private val _activePatrol = MutableStateFlow(ActivePatrolUiState())
    val activePatrol: StateFlow<ActivePatrolUiState> = _activePatrol.asStateFlow()

    private val _pendingResumePatrol = MutableStateFlow<ActivePatrolRecoveryState?>(null)
    val pendingResumePatrol: StateFlow<ActivePatrolRecoveryState?> = _pendingResumePatrol.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private val realtimeSyncManager = repository.createRealtimeSyncManager()
    val realtimeSyncActive: StateFlow<Boolean> = realtimeSyncManager.isActive
    val cloudStaffCount: StateFlow<Int?> = realtimeSyncManager.cloudStaffCount
    val realtimeSyncError: StateFlow<String?> = realtimeSyncManager.lastListenerError

    private var patrolLocationJob: Job? = null
    private var patrolTimerJob: Job? = null
    private var lastAlertVibrationMs: Long = 0L

    init {
        // Crash recovery check: detect unfinished patrol session saved to local storage
        _pendingResumePatrol.value = SmartPatrolEngine.loadRecoveryState(appContext, currentUserId)
        if (!isLocalMode) {
            // Rescue any records previously created in offline PIN/Local mode (e.g. staff added before Google login)
            viewModelScope.launch {
                val adopted = runCatching { repository.adoptLocalOfflineRecords(currentUserId) }.getOrDefault(0)
                if (adopted > 0) {
                    showMessage("ઓફલાઇન મોડમાં ઉમેરેલા $adopted રેકોર્ડ્સ ક્લાઉડ સિંક ક્યૂમાં જોડાયા!")
                }
            }
            // Immediate write-through push: whenever ANY module saves/updates a record, push to Firestore right away
            startMutationWriteThrough()
            // Trigger background cloud sync, live onSnapshot listeners, and shared AI config when connectivity is available
            viewModelScope.launch {
                isOnline.collect { online ->
                    if (online) {
                        val currentSession = session.value
                        if (com.example.data.remote.FirebaseSafeAccess.authOrNull(appContext)?.currentUser != null) {
                            runCatching {
                                com.example.data.remote.SafeFirestoreWrite.ensureUserProfileDocument(
                                    context = appContext,
                                    fallbackDisplayName = currentSession.displayName,
                                    fallbackRole = currentSession.role,
                                    fallbackBeat = currentSession.assignedBeat
                                )
                            }
                        }
                        realtimeSyncManager.start(currentUserId, viewModelScope)
                        floraEncyclopediaRepo.startRealtimeListeners(currentUserId)
                        viewModelScope.launch { floraEncyclopediaRepo.flushPendingSync(currentUserId) }
                        if (pendingSyncCount.value > 0 || failedSyncCount.value > 0) {
                            triggerManualSync(silent = true, forceFullReconcile = false)
                        }
                        val remoteKey = repository.fetchRemoteGeminiApiKey()
                        val localDecrypted = prefs.getDecryptedGeminiApiKey()
                        if (remoteKey.isNotBlank() && remoteKey != localDecrypted) {
                            prefs.saveGeminiApiKey(remoteKey)
                        }
                    } else {
                        realtimeSyncManager.stop()
                        floraEncyclopediaRepo.stopRealtimeListeners()
                    }
                }
            }
            // Real-time listener on Firestore app_config/ai_settings so Beat Guards, Trackers & staff get Forester's key automatically
            viewModelScope.launch {
                repository.observeRemoteGeminiApiKey().collect { remoteKey ->
                    val localDecrypted = prefs.getDecryptedGeminiApiKey()
                    if (remoteKey != null && remoteKey != localDecrypted) {
                        prefs.saveGeminiApiKey(remoteKey)
                        if (remoteKey.isNotBlank() && _aiState.value is AiAnalysisUiState.Error) {
                            _aiState.value = AiAnalysisUiState.Idle
                        }
                    }
                }
            }
        }
    }

    @OptIn(FlowPreview::class)
    private fun startMutationWriteThrough() {
        viewModelScope.launch {
            repository.mutationSignal
                .debounce(350L)
                .collect {
                    if (isOnline.value) {
                        triggerManualSync(silent = true, forceFullReconcile = false)
                    }
                }
        }
    }

    private fun actorName(): String = session.value.displayName.ifBlank { "વન કર્મચારી" }
    private fun actorRole(): String = session.value.role.gujaratiTitle

    fun showMessage(msg: String) {
        _snackbarMessage.tryEmit(msg)
    }

    fun saveOfficerProfile(
        displayName: String,
        role: UserRole,
        assignedBeat: String,
        mobileNumber: String,
        foresterPhone: String,
        rfoPhone: String
    ) {
        viewModelScope.launch {
            val result = repository.saveUserProfile(
                uid = currentUserId,
                displayName = displayName,
                role = role,
                assignedBeat = assignedBeat,
                mobileNumber = mobileNumber,
                foresterPhone = foresterPhone,
                rfoPhone = rfoPhone
            )
            if (isLocalMode) {
                showMessage("લોકલ પ્રોફાઇલ અને ભૂમિકા આ ઉપકરણમાં સુરક્ષિત સાચવાઈ.")
            } else if (result.isSuccess) {
                showMessage("પ્રોફાઇલ અને ભૂમિકા સુરક્ષિત રીતે સાચવવામાં આવી.")
            } else {
                showMessage("પ્રોફાઇલ ઓફલાઇન સાચવાઈ છે; ઓનલાઇન થતા સિંક થશે.")
            }
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch { prefs.setDarkMode(enabled) }
    }

    fun setOfflineMapCaching(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setOfflineMapCaching(enabled)
            if (enabled) {
                GeoFenceAndBoundaryEngine.saveOfflineMapCache(
                    appContext,
                    beatBoundaries.value,
                    waterPoints.value.size + wildlife.value.size + sosAlerts.value.size + nakaRecords.value.size
                )
                showMessage("ઓફલાઇન મેપ કેશિંગ સક્રિય અને અપડેટ થયું.")
            } else {
                showMessage("ઓફલાઇન મેપ કેશિંગ બંધ કરવામાં આવ્યું.")
            }
        }
    }

    fun saveRolePin(isForester: Boolean, plainPin: String) {
        if (!PinSecurityHelper.isValidPinFormat(plainPin)) {
            showMessage("PIN બરાબર 4 અંકનો જ હોવો જોઈએ.")
            return
        }
        viewModelScope.launch {
            val hash = PinSecurityHelper.hashPin(plainPin)
            prefs.saveRolePinHash(isForester, hash)
            val label = if (isForester) "વનપાલ (Super Admin)" else "બીટ ગાર્ડ"
            showMessage("$label માટે 4-અંકનો PIN સુરક્ષિત રીતે સેટ થયો.")
        }
    }

    fun saveBeatBoundaryFromPoints(
        beatName: String,
        colorHex: String,
        sourceType: String,
        points: List<BoundaryPoint>
    ) {
        if (!session.value.role.canManageAllBeats && sourceType != "GPS_MARKED") {
            showMessage("માત્ર વનપાલ (Super Admin) KML/GeoJSON બોર્ડર ફાઇલ અપલોડ કરી શકે છે.")
            return
        }
        viewModelScope.launch {
            val existing = beatBoundaries.value.firstOrNull { it.beatName == beatName }
            val entity = BeatBoundaryEntity(
                id = existing?.id ?: "boundary_${beatName.hashCode().toUInt()}",
                ownerUid = currentUserId,
                beatName = beatName,
                colorHex = colorHex,
                sourceType = sourceType,
                pointsJson = GeoFenceAndBoundaryEngine.encodePointsJson(points),
                updatedBy = actorName()
            )
            repository.saveBeatBoundary(entity, actorName(), actorRole())
            if (session.value.offlineMapCachingEnabled) {
                val updatedList = beatBoundaries.value.filterNot { it.beatName == beatName } + entity
                GeoFenceAndBoundaryEngine.saveOfflineMapCache(
                    appContext,
                    updatedList,
                    waterPoints.value.size + wildlife.value.size + sosAlerts.value.size + nakaRecords.value.size
                )
            }
            showMessage("$beatName ની બોર્ડર (${points.size} પોઈન્ટ્સ) સુરક્ષિત સાચવાઈ.")
        }
    }

    fun saveParsedBoundaryLayer(
        beatName: String,
        colorHex: String,
        layer: ParsedBoundaryLayer
    ) {
        if (!session.value.role.canManageAllBeats) {
            showMessage("માત્ર વનપાલ (Super Admin) KML/GeoJSON બોર્ડર ફાઇલ અપલોડ કરી શકે છે.")
            return
        }
        viewModelScope.launch {
            val existing = beatBoundaries.value.firstOrNull { it.beatName == beatName }
            val entity = BeatBoundaryEntity(
                id = existing?.id ?: "boundary_${beatName.hashCode().toUInt()}",
                ownerUid = currentUserId,
                beatName = beatName,
                colorHex = colorHex,
                sourceType = layer.sourceType,
                pointsJson = GeoFenceAndBoundaryEngine.encodePointsJson(layer.primaryPoints),
                layerKind = layer.layerKind,
                gridCellsJson = GeoFenceMultiLayerExtensions.encodeGridCellsJson(layer.gridCells),
                multiPolygonsJson = GeoFenceMultiLayerExtensions.encodePointListsJson(layer.polygons),
                lineStringsJson = GeoFenceMultiLayerExtensions.encodePointListsJson(layer.lineStrings),
                updatedBy = actorName()
            )
            repository.saveBeatBoundary(entity, actorName(), actorRole())
            if (session.value.offlineMapCachingEnabled) {
                val updatedList = beatBoundaries.value.filterNot { it.beatName == beatName } + entity
                GeoFenceAndBoundaryEngine.saveOfflineMapCache(
                    appContext,
                    updatedList,
                    waterPoints.value.size + wildlife.value.size + sosAlerts.value.size + nakaRecords.value.size
                )
            }
            val gridNote = if (layer.gridCells.isNotEmpty()) " • 2x2km ગ્રીડ: ${layer.gridCells.size}" else ""
            val lineNote = if (layer.lineStrings.isNotEmpty()) " • LineString: ${layer.lineStrings.size}" else ""
            showMessage("$beatName (${layer.sourceType}): ${layer.polygons.size} Polygon$gridNote$lineNote ઓફલાઇન સેવ થયા.")
        }
    }

    fun generate2x2GridForBeat(beatName: String) {
        val existing = beatBoundaries.value.firstOrNull { it.beatName == beatName }
        if (existing == null) {
            showMessage("પહેલા $beatName ની બોર્ડર અપલોડ કરો અથવા GPS થી પોઈન્ટ નોંધો.")
            return
        }
        val pts = GeoFenceAndBoundaryEngine.decodePointsJson(existing.pointsJson)
        if (pts.size < 3) {
            showMessage("2x2 km ગ્રીડ માટે ઓછામાં ઓછા 3 બોર્ડર પોઈન્ટ્સ જરૂરી છે.")
            return
        }
        viewModelScope.launch {
            val prefix = when {
                beatName.contains("દુબડી") -> "DB"
                beatName.contains("સામુદ્રી") -> "SM"
                beatName.contains("વિછૂડા") -> "VC"
                else -> "G"
            }
            val cells = GeoFenceMultiLayerExtensions.generate2x2KmGridCells(pts, prefix = prefix)
            val updated = existing.copy(
                layerKind = "MIXED",
                gridCellsJson = GeoFenceMultiLayerExtensions.encodeGridCellsJson(cells),
                updatedBy = actorName()
            )
            repository.saveBeatBoundary(updated, actorName(), actorRole())
            showMessage("$beatName માટે ${cells.size} ચોરસ 2x2 km ગ્રીડ સેલ તૈયાર થયા!")
        }
    }

    fun appendGpsBoundaryPoint(beatName: String, colorHex: String, point: BoundaryPoint) {
        viewModelScope.launch {
            val existing = beatBoundaries.value.firstOrNull { it.beatName == beatName }
            val currentPts = existing?.let { GeoFenceAndBoundaryEngine.decodePointsJson(it.pointsJson) }.orEmpty()
            val updated = currentPts + point
            val entity = BeatBoundaryEntity(
                id = existing?.id ?: "boundary_${beatName.hashCode().toUInt()}",
                ownerUid = currentUserId,
                beatName = beatName,
                colorHex = colorHex,
                sourceType = "GPS_MARKED",
                pointsJson = GeoFenceAndBoundaryEngine.encodePointsJson(updated),
                updatedBy = actorName()
            )
            repository.saveBeatBoundary(entity, actorName(), actorRole())
            if (session.value.offlineMapCachingEnabled) {
                val updatedList = beatBoundaries.value.filterNot { it.beatName == beatName } + entity
                GeoFenceAndBoundaryEngine.saveOfflineMapCache(
                    appContext,
                    updatedList,
                    waterPoints.value.size + wildlife.value.size + sosAlerts.value.size + nakaRecords.value.size
                )
            }
            showMessage("$beatName માં બોર્ડર પોઈન્ટ #${updated.size} નોંધાયો.")
        }
    }

    fun removeLastGpsBoundaryPoint(beatName: String) {
        viewModelScope.launch {
            val existing = beatBoundaries.value.firstOrNull { it.beatName == beatName } ?: return@launch
            val currentPts = GeoFenceAndBoundaryEngine.decodePointsJson(existing.pointsJson)
            if (currentPts.size <= 1) {
                repository.deleteBeatBoundary(currentUserId, existing.id, beatName, actorName(), actorRole())
                showMessage("$beatName ના બોર્ડર પોઈન્ટ્સ ખાલી કરાયા.")
            } else {
                val updated = currentPts.dropLast(1)
                repository.saveBeatBoundary(
                    existing.copy(pointsJson = GeoFenceAndBoundaryEngine.encodePointsJson(updated)),
                    actorName(),
                    actorRole()
                )
                showMessage("$beatName માંથી છેલ્લો બોર્ડર પોઈન્ટ દૂર કરાયો.")
            }
        }
    }

    fun clearBeatBoundary(beatName: String) {
        if (!session.value.role.canManageAllBeats) {
            showMessage("માત્ર વનપાલ (Super Admin) બોર્ડર દૂર કરી શકે છે.")
            return
        }
        viewModelScope.launch {
            val existing = beatBoundaries.value.firstOrNull { it.beatName == beatName } ?: return@launch
            repository.deleteBeatBoundary(currentUserId, existing.id, beatName, actorName(), actorRole())
            showMessage("$beatName ની બોર્ડર દૂર કરવામાં આવી.")
        }
    }

    fun updateEmergencyContacts(
        foresterPhone: String,
        rfoPhone: String,
        controlRoomPhone: String? = null
    ) {
        viewModelScope.launch {
            prefs.updateEmergencyContacts(foresterPhone, rfoPhone, controlRoomPhone)
            showMessage("ઇમરજન્સી સંપર્ક નંબરો અપડેટ થયા.")
        }
    }

    fun saveEmployee(entity: EmployeeEntity) {
        if (!session.value.role.canManageStaff) {
            showMessage("માત્ર વનપાલ (Super Admin) સ્ટાફની માહિતી ઉમેરી અથવા બદલી શકે છે.")
            return
        }
        viewModelScope.launch {
            if (isLocalMode || !isOnline.value) {
                repository.saveEmployee(entity.copy(ownerUid = currentUserId), actorName(), actorRole())
                showMessage("કર્મચારીની માહિતી લોકલમાં સાચવાઈ; ઓનલાઇન થતા સિંક થશે.")
                return@launch
            }
            val res = repository.saveEmployeeAndPush(entity.copy(ownerUid = currentUserId), actorName(), actorRole())
            res.fold(
                onSuccess = {
                    realtimeSyncManager.clearErrorIfCollectionMatches(com.example.data.repository.ForestSharedCollections.STAFF)
                    showMessage("કર્મચારીની માહિતી ક્લાઉડ (/staff) માં લાઇવ સેવ થઈ.")
                },
                onFailure = { err ->
                    val detail = err.message ?: "સ્ટાફ ક્લાઉડ અપલોડમાં ભૂલ આવી."
                    _lastSyncError.value = detail
                    showMessage("લોકલ સેવ થયું, પણ ક્લાઉડ ભૂલ: $detail")
                }
            )
        }
    }

    fun toggleEmployeeActive(employee: EmployeeEntity) {
        if (!session.value.role.canManageStaff) {
            showMessage("માત્ર વનપાલ (Super Admin) કર્મચારીની સ્થિતિ બદલી શકે છે.")
            return
        }
        viewModelScope.launch {
            val newStatus = if (employee.status == "ACTIVE") "INACTIVE" else "ACTIVE"
            val actionLabel = if (newStatus == "ACTIVE") "પુનઃસક્રિય" else "નિષ્ક્રિય"
            val updatedHistory = buildString {
                if (employee.employmentHistory.isNotBlank()) {
                    appendLine(employee.employmentHistory)
                }
                append("${DateTimeHelper.nowDateTime()}: $actionLabel (${actorName()})")
            }
            val updated = employee.copy(ownerUid = currentUserId, status = newStatus, employmentHistory = updatedHistory)
            if (isLocalMode || !isOnline.value) {
                repository.saveEmployee(updated, actorName(), actorRole())
                showMessage("${employee.name} ને $actionLabel કરવામાં આવ્યા (ઓનલાઇન થતા સિંક થશે).")
                return@launch
            }
            val res = repository.saveEmployeeAndPush(updated, actorName(), actorRole())
            res.fold(
                onSuccess = {
                    showMessage("${employee.name} ને $actionLabel કરીને ક્લાઉડમાં અપડેટ કર્યું.")
                },
                onFailure = { err ->
                    val detail = err.message ?: "સ્ટાફ સ્થિતિ ક્લાઉડ અપડેટમાં ભૂલ."
                    _lastSyncError.value = detail
                    showMessage("લોકલ અપડેટ થયું, પણ ક્લાઉડ ભૂલ: $detail")
                }
            )
        }
    }

    fun deleteEmployee(employee: EmployeeEntity) {
        if (!session.value.role.canManageStaff) {
            showMessage("માત્ર વનપાલ (Super Admin) કર્મચારીનો રેકોર્ડ કાઢી શકે છે.")
            return
        }
        viewModelScope.launch {
            val res = repository.deleteEmployee(
                uid = currentUserId,
                id = employee.id,
                empName = employee.name,
                actorName = actorName(),
                actorRole = actorRole()
            )
            res.fold(
                onSuccess = {
                    showMessage("${employee.name} નો રેકોર્ડ સફળતાપૂર્વક કાઢી નાખવામાં આવ્યો.")
                },
                onFailure = { err ->
                    val detail = err.message ?: "ક્લાઉડમાંથી કાઢવામાં ભૂલ આવી."
                    _lastSyncError.value = detail
                    showMessage("લોકલથી કાઢી નાખ્યું, પણ ક્લાઉડ ભૂલ: $detail")
                }
            )
        }
    }

    fun markAttendance(
        employee: EmployeeEntity,
        date: String,
        status: String,
        dutyAllocation: String,
        notes: String
    ) {
        viewModelScope.launch {
            val attLabel = com.example.data.model.AttendanceStatus.displayHistoryLabel(status)
            if (isLocalMode || !isOnline.value) {
                repository.markAttendance(
                    uid = currentUserId,
                    employee = employee,
                    date = date,
                    status = status,
                    dutyAllocation = dutyAllocation,
                    notes = notes,
                    actorName = actorName(),
                    actorRole = actorRole()
                )
                showMessage("${employee.name} ની હાજરી ($attLabel) લોકલમાં નોંધાઈ.")
                return@launch
            }
            val res = repository.markAttendanceAndPush(
                uid = currentUserId,
                employee = employee,
                date = date,
                status = status,
                dutyAllocation = dutyAllocation,
                notes = notes,
                actorName = actorName(),
                actorRole = actorRole()
            )
            res.fold(
                onSuccess = {
                    realtimeSyncManager.clearErrorIfCollectionMatches(com.example.data.repository.ForestSharedCollections.ATTENDANCE)
                    showMessage("${employee.name} ની હાજરી ($attLabel) ક્લાઉડ (/attendance) માં લાઇવ સેવ થઈ.")
                },
                onFailure = { err ->
                    val detail = err.message ?: "હાજરી ક્લાઉડ અપલોડમાં ભૂલ."
                    _lastSyncError.value = detail
                    showMessage("લોકલ નોંધાઈ, પણ ક્લાઉડ ભૂલ: $detail")
                }
            )
        }
    }

    fun markAllPresent(employees: List<EmployeeEntity>, date: String) {
        viewModelScope.launch {
            val count = repository.markAllPresent(
                uid = currentUserId,
                employees = employees,
                date = date,
                actorName = actorName(),
                actorRole = actorRole()
            )
            if (count > 0) {
                showMessage("${DateTimeHelper.formatDisplayDate(date)} માટે તમામ $count સક્રિય સ્ટાફ હાજર (P) નોંધાયા.")
            } else {
                showMessage("હાજરી નોંધવા માટે કોઈ સક્રિય સ્ટાફ નથી.")
            }
        }
    }

    fun saveDiary(entity: DailyDiaryEntity) {
        if ((entity.workflowStatus == "APPROVED" || entity.workflowStatus == "REVIEWED") && !session.value.role.canApproveDiary) {
            showMessage("માત્ર વનપાલ ડાયરીને ચકાસી અથવા મંજૂર કરી શકે છે.")
            return
        }
        viewModelScope.launch {
            repository.saveDiary(entity.copy(ownerUid = currentUserId), actorName(), actorRole())
            showMessage("દૈનિક ડાયરી સાચવવામાં આવી (${entity.workflowStatus}).")
        }
    }

    fun deleteDiary(id: String) {
        viewModelScope.launch {
            repository.deleteDiary(currentUserId, id, actorName(), actorRole())
            showMessage("ડાયરી નોંધ કાઢી નાખવામાં આવી.")
        }
    }

    fun addManualNoteToDailyDiary(
        date: String = DateTimeHelper.todayIso(),
        beat: String = session.value.assignedBeat,
        dayWork: String = "",
        wildlifeObservation: String = "",
        waterPointStatus: String = "",
        fireLineWork: String = "",
        otherNotes: String = "",
        photoPath: String = ""
    ) {
        viewModelScope.launch {
            val entity = DailyDiaryEntity(
                id = "",
                ownerUid = currentUserId,
                date = date.ifBlank { DateTimeHelper.todayIso() },
                post = beat.ifBlank { session.value.assignedBeat },
                employeeName = actorName(),
                dutyTime = DateTimeHelper.currentTime(),
                dayWork = dayWork.trim().take(1950),
                wildlifeObservation = wildlifeObservation.trim().take(1950),
                waterPointStatus = waterPointStatus.trim().take(950),
                fireLineWork = fireLineWork.trim().take(950),
                otherNotes = otherNotes.trim().take(950),
                photoPath = photoPath.trim().take(500),
                workflowStatus = "DRAFT"
            )
            repository.saveDiary(entity, actorName(), actorRole())
            showMessage("દૈનિક ડાયરીમાં નોંધ ઉમેરાઈ ગઈ ✓")
        }
    }

    fun saveDigitalDiary(entity: DigitalDiaryEntity) {
        viewModelScope.launch {
            repository.saveDigitalDiary(
                entity.copy(
                    ownerUid = currentUserId,
                    authorName = entity.authorName.ifBlank { actorName() }
                ),
                actorName(),
                actorRole()
            )
            showMessage("ડિજિટલ ડાયરી નોંધ સાચવાઈ ✓")
        }
    }

    fun togglePinDigitalDiary(entity: DigitalDiaryEntity) {
        viewModelScope.launch {
            val toggled = entity.copy(ownerUid = currentUserId, isPinned = !entity.isPinned)
            repository.saveDigitalDiary(toggled, actorName(), actorRole())
            showMessage(if (toggled.isPinned) "નોંધ ઉપર પિન થઈ." else "નોંધ અનપિન થઈ.")
        }
    }

    fun deleteDigitalDiary(id: String) {
        viewModelScope.launch {
            repository.deleteDigitalDiary(currentUserId, id, actorName(), actorRole())
            showMessage("ડિજિટલ ડાયરી નોંધ કાઢી નાખવામાં આવી.")
        }
    }

    fun syncDigitalFootprintBackfill() {
        viewModelScope.launch {
            runCatching {
                repository.syncMissingDailyAndPatrolToDigitalDiary(currentUserId)
            }
        }
    }

    fun saveWildlife(entity: WildlifeSightingEntity) {
        viewModelScope.launch {
            repository.saveWildlife(entity.copy(ownerUid = currentUserId), actorName(), actorRole())
            val isFauna = BiodiversityCategory.isFaunaCode(entity.entryCategory)
            val eval = GeoFenceAndBoundaryEngine.evaluatePointAgainstBoundaries(
                entity.latitude,
                entity.longitude,
                beatBoundaries.value
            )
            if (isFauna && eval.isRevenueAlert) {
                repository.addNotification(
                    uid = currentUserId,
                    title = "🚨 ${eval.alertTitle}: ${entity.species}",
                    body = "${eval.alertMessage} (અવલોકનકાર: ${entity.observerName})",
                    category = "REVENUE_ALERT"
                )
                showMessage("⚠️ રેવન્યુ એરિયા એલર્ટ! વન્યજીવ નોંધ સાચવાઈ અને ચેતવણી નોંધાઈ.")
            } else {
                val msg = if (isFauna) "વન્યજીવ અવલોકન નોંધ સાચવવામાં આવી."
                else "જૈવવિવિધતા (વનસ્પતિ) નોંધ સાચવવામાં આવી."
                showMessage(msg)
            }
        }
    }

    fun toggleWildlifeVerification(entity: WildlifeSightingEntity, isVerified: Boolean) {
        viewModelScope.launch {
            val s = session.value
            val lvl = com.example.data.model.AccessLevel.fromWireKey(s.accessLevel)
            val allowed = s.role.canManageStaff ||
                lvl == com.example.data.model.AccessLevel.SUPER_ADMIN ||
                lvl == com.example.data.model.AccessLevel.OFFICER ||
                lvl == com.example.data.model.AccessLevel.ADMIN
            if (!allowed) {
                showMessage("ફક્ત સુપર એડમિન / વનપાલ શ્રી આ નોંધને વેરિફાઈ કરી શકે છે.")
                return@launch
            }
            val verifierName = if (lvl == com.example.data.model.AccessLevel.SUPER_ADMIN) {
                com.example.data.model.SUPER_ADMIN_DISPLAY_NAME
            } else {
                actorName()
            }
            val updated = entity.copy(
                verificationStatus = if (isVerified) "VERIFIED" else "PENDING",
                verifiedBy = if (isVerified) verifierName else "",
                updatedAtMillis = System.currentTimeMillis()
            )
            repository.saveWildlife(updated.copy(ownerUid = entity.ownerUid.ifBlank { currentUserId }), verifierName, actorRole())
            showMessage(
                if (isVerified) "✓ '${entity.species}' નોંધ વેરિફાઈડ કરવામાં આવી."
                else "'${entity.species}' નોંધ 'ચકાસણી બાકી' સ્થિતિમાં મૂકવામાં આવી."
            )
        }
    }

    fun deleteWildlife(id: String) {
        viewModelScope.launch {
            repository.deleteWildlife(currentUserId, id, actorName(), actorRole())
            showMessage("જૈવવિવિધતા નોંધ કાઢી નાખવામાં આવી.")
        }
    }

    fun analyzeWildlifePhoto(bitmap: Bitmap, contextNote: String = "", categoryHint: String = "") {
        viewModelScope.launch {
            _aiState.value = AiAnalysisUiState.Loading
            try {
                val res = wildlifeAnalyzer.analyzeWildlifeImage(bitmap, contextNote, categoryHint)
                _aiState.value = res.fold(
                    onSuccess = { AiAnalysisUiState.Success(it) },
                    onFailure = { AiAnalysisUiState.Error(it.message ?: "AI વિશ્લેષણ નિષ્ફળ ગયું.") }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiState.value = AiAnalysisUiState.Error(e.localizedMessage ?: "AI ભૂલ આવી.")
            }
        }
    }

    suspend fun identifyBiodiversitySpecies(
        bitmap: Bitmap,
        categoryHint: String = "",
        contextNote: String = ""
    ): Result<WildlifeAiObservation> {
        return wildlifeAnalyzer.analyzeWildlifeImage(bitmap, contextNote, categoryHint)
    }

    fun resetAiState() {
        _aiState.value = AiAnalysisUiState.Idle
    }

    suspend fun ensureFloraProfileForSighting(sighting: WildlifeSightingEntity): FloraResearchProfileEntity {
        return floraEncyclopediaRepo.ensureProfileForSighting(currentUserId, sighting)
    }

    fun clearFloraResearchError() {
        _floraResearchError.value = null
    }

    fun runFloraDeepResearch(profile: FloraResearchProfileEntity) {
        viewModelScope.launch {
            _isFloraResearchLoading.value = true
            _floraResearchError.value = null
            val res = GeminiFloraResearchEngine.runDeepResearch(wildlifeAnalyzer, profile)
            _isFloraResearchLoading.value = false
            res.fold(
                onSuccess = { out ->
                    floraEncyclopediaRepo.saveAiResearchResult(profile, out.research, out.mergedProfile)
                    showMessage("✓ '${profile.gujaratiName}' માટે AI Deep Research સેવ થયું!")
                },
                onFailure = { err ->
                    val msg = err.message ?: "AI Deep Research નિષ્ફળ ગયું."
                    _floraResearchError.value = msg
                    showMessage(msg)
                }
            )
        }
    }

    fun verifyFloraProfile(profile: FloraResearchProfileEntity, verified: Boolean) {
        viewModelScope.launch {
            if (!session.value.role.canManageStaff) {
                showMessage("ફક્ત વનપાલ / Admin પ્રમાણિત કરી શકે છે.")
                return@launch
            }
            floraEncyclopediaRepo.verifyProfile(profile, verified, actorName())
            showMessage(
                if (verified) "✓ '${profile.gujaratiName}' પ્રોફાઇલ પ્રમાણિત થઈ."
                else "પ્રમાણિત સ્થિતિ રદ કરવામાં આવી."
            )
        }
    }

    fun addFloraPhoto(photo: FloraPhotoEntity) {
        viewModelScope.launch {
            floraEncyclopediaRepo.addPhoto(photo.copy(ownerUid = currentUserId))
            showMessage("બોટનિકલ ફોટો ગેલેરીમાં ઉમેરાયો ✓")
        }
    }

    fun deleteFloraPhoto(photoId: String) {
        viewModelScope.launch {
            floraEncyclopediaRepo.deletePhoto(photoId)
            showMessage("ફોટો કાઢી નાખવામાં આવ્યો.")
        }
    }

    fun addFloraObservation(obs: FloraFieldObservationEntity) {
        viewModelScope.launch {
            floraEncyclopediaRepo.addObservation(obs.copy(ownerUid = currentUserId))
            showMessage("નવું ફિલ્ડ અવલોકન GPS સાથે સેવ થયું ✓")
        }
    }

    fun deleteFloraObservation(obsId: String) {
        viewModelScope.launch {
            floraEncyclopediaRepo.deleteObservation(obsId)
            showMessage("અવલોકન કાઢી નાખવામાં આવ્યું.")
        }
    }

    internal fun buildNavinAiFieldContext(): String = buildString {
        val today = DateTimeHelper.todayIso()
        val time = DateTimeHelper.currentTime()
        val s = session.value
        appendLine("તારીખ: $today ($time) | અધિકારી: ${s.displayName.ifBlank { "વન કર્મચારી" }} (${s.role.gujaratiTitle}) | બીટ: ${s.assignedBeat}")

        val todayAtt = attendance.value.filter { it.date == today }
        val activeEmpCount = employees.value.count { it.status == "ACTIVE" }
        val presentCount = todayAtt.count { it.status == "P" || it.status == "OD" }
        val absentCount = todayAtt.count { it.status == "A" }
        val leaveCount = todayAtt.count { it.status == "L" }
        appendLine("સ્ટાફ અને આજની હાજરી: કુલ સક્રિય સ્ટાફ=$activeEmpCount, નોંધાયેલ=${todayAtt.size}, હાજર/OD=$presentCount, ગેરહાજર=$absentCount, રજા=$leaveCount")

        val todayDiaries = diaries.value.filter { it.date == today }
        appendLine("આજની ડાયરી નોંધો (${todayDiaries.size}):")
        todayDiaries.take(6).forEach { d ->
            appendLine("- ${d.employeeName} (${d.post}): ${d.dayWork.take(120)}, અંતર=${String.format(Locale.US, "%.2f", d.patrolDistanceKm)} km, વન્યજીવ=${d.wildlifeObservation.take(80)}")
        }

        val todayWildlife = wildlife.value.filter { it.date == today }
        val recentWildlife = if (todayWildlife.isNotEmpty()) todayWildlife else wildlife.value.take(6)
        appendLine("વન્યજીવ / જૈવવિવિધતા નોંધો (આજની: ${todayWildlife.size}, કુલ: ${wildlife.value.size}):")
        recentWildlife.take(8).forEach { w ->
            appendLine("- ${w.date} | ${w.species} (${w.entryCategory}) | સંખ્યા=${w.totalCount} (નર:${w.maleCount}, માદા:${w.femaleCount}, બચ્ચાં:${w.cubsCount}) | બીટ=${w.beat} | સ્થળ=${w.location.take(60)} | અવલોકનકાર=${w.observerName}")
        }

        val water = waterPoints.value
        val criticalWater = water.filter { it.waterLevel == "DRY" || it.waterLevel == "LOW" }
        appendLine("પાણીના કુંડ (કુલ: ${water.size}, સૂકા/ઓછા પાણીવાળા: ${criticalWater.size}):")
        water.take(12).forEach { wp ->
            appendLine("- ${wp.name} (${wp.beat}): સ્થિતિ=${wp.waterLevel}, છેલ્લી તપાસ=${wp.inspectionDate}, નોંધ=${wp.notes.take(60)}")
        }

        val todayNaka = nakaRecords.value.filter { it.date == today }
        val suspiciousNaka = todayNaka.count { it.suspiciousActivity }
        appendLine("આજની નાકા નોંધો: કુલ વાહન=${todayNaka.size}, કુલ મુલાકાતી=${todayNaka.sumOf { it.visitorCount }}, શંકાસ્પદ=$suspiciousNaka")

        val activeSos = sosAlerts.value.filter { it.status != "RESOLVED" }
        if (activeSos.isNotEmpty()) {
            appendLine("સક્રિય SOS એલર્ટ (${activeSos.size}):")
            activeSos.take(5).forEach { sos ->
                appendLine("- ${sos.category} | ${sos.dateTime} | સ્થિતિ=${sos.status} | સ્ટાફ=${sos.reportingStaff}")
            }
        }
        val recentIncidents = incidents.value.take(4)
        if (recentIncidents.isNotEmpty()) {
            appendLine("તાજેતરના બનાવ/POR (${incidents.value.size} કુલ):")
            recentIncidents.forEach { inc ->
                appendLine("- ${inc.dateTime} | ${inc.incidentType} (${inc.recordCategory}) | સ્થળ=${inc.location}")
            }
        }
    }

    fun sendNavinAiMessage(
        text: String,
        photoPath: String = "",
        bitmap: Bitmap? = null,
        pdfBase64: String? = null,
        pdfDisplayName: String = ""
    ) {
        val trimmed = text.trim()
        val hasPdf = !pdfBase64.isNullOrBlank()
        if ((trimmed.isEmpty() && bitmap == null && !hasPdf) || _isNavinAiSending.value) return
        val basePrompt = trimmed.ifBlank {
            if (hasPdf) "આ PDF દસ્તાવેજનું ગુજરાતીમાં વિગતવાર કાયદાકીય અને ફિલ્ડ વિશ્લેષણ કરો."
            else "આ ફોટાનું ગુજરાતીમાં વિશ્લેષણ કરો."
        }
        val displayPrompt = if (hasPdf && pdfDisplayName.isNotBlank()) {
            "📄 $pdfDisplayName\n$basePrompt"
        } else {
            basePrompt
        }
        val priorHistory = _navinAiMessages.value
            .filter { !it.isError }
            .map { NavinAiChatTurn(isUser = it.isUser, text = it.text) }

        val userMsg = NavinAiMessage(
            isUser = true,
            text = displayPrompt,
            photoPath = photoPath
        )
        _navinAiMessages.update { it + userMsg }
        _isNavinAiSending.value = true

        viewModelScope.launch {
            try {
                val contextSummary = buildNavinAiFieldContext()
                val res = wildlifeAnalyzer.sendNavinAiChat(
                    history = priorHistory,
                    userMessage = basePrompt,
                    fieldContextSummary = contextSummary,
                    attachedBitmap = bitmap,
                    attachedPdfBase64 = pdfBase64
                )
                val replyMsg = res.fold(
                    onSuccess = { reply -> NavinAiMessage(isUser = false, text = reply) },
                    onFailure = { err ->
                        NavinAiMessage(
                            isUser = false,
                            text = err.message ?: "Navin AI જવાબ લાવવામાં ભૂલ આવી.",
                            isError = true
                        )
                    }
                )
                _navinAiMessages.update { it + replyMsg }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _navinAiMessages.update {
                    it + NavinAiMessage(
                        isUser = false,
                        text = e.localizedMessage ?: "Navin AI ભૂલ આવી.",
                        isError = true
                    )
                }
            } finally {
                _isNavinAiSending.value = false
            }
        }
    }

    fun restoreNavinAiChat(messages: List<NavinAiMessage>) {
        _navinAiMessages.value = messages
    }

    fun appendNavinAiAgentExchange(userCommand: String, confirmationReply: String) {
        _navinAiMessages.update {
            it + NavinAiMessage(isUser = true, text = userCommand) +
                NavinAiMessage(isUser = false, text = confirmationReply)
        }
    }

    fun addQuickTaskFromAgent(taskTitle: String) {
        val cleanTitle = taskTitle.trim().take(200)
        if (cleanTitle.isBlank()) return
        val entity = ForestTaskEntity(
            id = "",
            ownerUid = currentUserId,
            title = cleanTitle,
            description = "Navin AI દ્વારા ઉમેરાયેલ ટાસ્ક",
            category = "ફિલ્ડ કામગીરી",
            assignedTo = actorName(),
            beat = session.value.assignedBeat,
            dueDate = DateTimeHelper.todayIso(),
            priority = "MEDIUM",
            status = "PENDING"
        )
        saveTask(entity)
        showMessage("ટાસ્ક મેનેજરમાં ઉમેરાઈ ગયું ✓")
    }

    fun clearNavinAiChat() {
        _navinAiMessages.value = emptyList()
    }

    fun saveGeminiApiKey(apiKey: String) {
        if (!PinSecurityHelper.isForesterPinTier(session.value.role)) {
            showMessage("માત્ર અધિકારી / વનપાલ જ Gemini API Key સેટ કે બદલી શકે છે.")
            return
        }
        val trimmed = apiKey.trim()
        viewModelScope.launch {
            prefs.saveGeminiApiKey(trimmed)
            if (_aiState.value is AiAnalysisUiState.Error) {
                _aiState.value = AiAnalysisUiState.Idle
            }
            val syncedCloud = if (!isLocalMode) {
                repository.saveRemoteGeminiApiKey(
                    apiKey = trimmed,
                    actorName = actorName(),
                    assignedBeat = session.value.assignedBeat
                )
            } else false

            if (trimmed.isBlank()) {
                if (syncedCloud) {
                    showMessage("Gemini API Key ક્લાઉડ (app_config/ai_settings) અને ફોનમાંથી દૂર કરવામાં આવી.")
                } else {
                    showMessage("લોકલ Gemini API Key દૂર કરવામાં આવી.")
                }
                return@launch
            }

            when {
                syncedCloud -> showMessage("Gemini API Key AES-256-GCM એન્ક્રિપ્ટેડ સ્વરૂપે ક્લાઉડમાં સેવ થઈ ગઈ! તમામ સ્ટાફના ફોનમાં આપમેળે AI સક્રિય થશે.")
                isLocalMode -> showMessage("હાલ લોકલ મોડ છે: API Key એન્ક્રિપ્ટેડ સ્વરૂપે માત્ર આ ફોનમાં સેવ થઈ છે. અન્ય સ્ટાફ સાથે સિંક કરવા Google લોગિન વાપરો.")
                else -> showMessage("API Key ફોનમાં એન્ક્રિપ્ટેડ સેવ થઈ છે, પરંતુ ક્લાઉડ (app_config/ai_settings) માં સિંક થઈ શકી નથી. ઇન્ટરનેટ તપાસો.")
            }
        }
    }

    fun testGeminiApiKey(candidateKey: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val result = wildlifeAnalyzer.testGeminiApiKey(candidateKey)
            result.onSuccess { msg ->
                onResult(true, msg)
            }.onFailure { err ->
                val safeMsg = com.example.util.AiKeyCryptoHelper.sanitizeErrorMessage(err.localizedMessage)
                    .ifBlank { "API Key ચકાસવામાં ભૂલ આવી." }
                onResult(false, safeMsg)
            }
        }
    }

    // --- Enterprise Individual Lion ID & Biometric System ---
    fun saveLionProfile(profile: LionProfileEntity, onSaved: ((LionProfileEntity) -> Unit)? = null) {
        val repo = lionRepository ?: return
        viewModelScope.launch {
            val saved = repo.saveProfile(profile, currentUserId)
            showMessage("સિંહ પ્રોફાઇલ સેવ થઈ: ${saved.id} (${saved.localName.ifBlank { "અનામી" }})")
            onSaved?.invoke(saved)
        }
    }

    fun deleteLionProfile(lionId: String) {
        val repo = lionRepository ?: return
        viewModelScope.launch {
            repo.deleteProfile(lionId, currentUserId)
            showMessage("સિંહ પ્રોફાઇલ ($lionId) અને તેના અવલોકનો દૂર થયા.")
        }
    }

    fun logConfirmedLionSighting(
        sighting: LionSightingEntity,
        lionName: String,
        onLogged: ((LionSightingEntity) -> Unit)? = null
    ) {
        val repo = lionRepository ?: return
        viewModelScope.launch {
            val saved = repo.logSighting(
                sighting = sighting.copy(observerName = sighting.observerName.ifBlank { actorName() }),
                uid = currentUserId,
                beatBoundaries = beatBoundaries.value,
                lionName = lionName
            )
            val msg = when {
                saved.isRevenueAlert && saved.vetAlertFlag ->
                    "🚨 ૧૦૦m રેવન્યુ એલર્ટ અને 🩺 વેટ એલર્ટ સાથે અવલોકન સેવ થયું (${saved.lionId})!"
                saved.isRevenueAlert ->
                    "🚨 ૧૦૦ મીટર રેવન્યુ એરિયા એલર્ટ! અવલોકન સેવ થયું (${saved.lionId})."
                saved.vetAlertFlag ->
                    "🩺 AI આરોગ્ય ચેતવણી સાથે અવલોકન સેવ થયું (${saved.lionId})."
                else ->
                    "સિંહ અવલોકન સફળતાપૂર્વક નોંધાયું (${saved.lionId})."
            }
            showMessage(msg)
            onLogged?.invoke(saved)
        }
    }

    suspend fun analyzeLionPhotoWithAi(
        bitmap: Bitmap,
        fieldNotes: String
    ): Result<LionAiIdentificationResult> {
        val analyzer = lionBiometricAnalyzer
            ?: return Result.failure(IllegalStateException("સિંહ AI એન્જિન ઉપલબ્ધ નથી."))
        return analyzer.analyzeLionPhoto(
            bitmap = bitmap,
            registeredProfiles = lionProfiles.value,
            fieldNotes = fieldNotes
        )
    }

    fun enqueuePendingLionAi(item: LionPendingAiEntity) {
        val repo = lionRepository ?: return
        viewModelScope.launch {
            repo.enqueuePendingAi(item, currentUserId)
            showMessage("ઓફલાઇન ક્યૂ ('Pending AI Analysis') માં ફોટો અને GPS સેવ થયા.")
        }
    }

    fun markPendingLionAiDone(item: LionPendingAiEntity) {
        val repo = lionRepository ?: return
        viewModelScope.launch {
            repo.updatePendingAiStatus(item, status = "DONE", errorMessage = "")
        }
    }

    fun markPendingLionAiFailed(item: LionPendingAiEntity, reason: String) {
        val repo = lionRepository ?: return
        viewModelScope.launch {
            repo.updatePendingAiStatus(item, status = "FAILED", errorMessage = reason)
        }
    }

    fun removePendingLionAi(id: String) {
        val repo = lionRepository ?: return
        viewModelScope.launch {
            repo.removePendingAi(id, currentUserId)
            showMessage("ઓફલાઇન AI ક્યૂમાંથી એન્ટ્રી દૂર થઈ.")
        }
    }

    fun saveWaterPoint(entity: WaterPointEntity) {
        viewModelScope.launch {
            repository.saveWaterPointWithInspection(
                entity.copy(ownerUid = currentUserId),
                actorName(),
                actorRole()
            )
            showMessage("પાણીના કુંડની નોંધ અને તપાસ ઇતિહાસ સાચવવામાં આવ્યા.")
        }
    }

    fun saveNakaRecord(entity: NakaRecordEntity) {
        viewModelScope.launch {
            repository.saveNakaRecord(entity.copy(ownerUid = currentUserId), actorName(), actorRole())
            showMessage("નાકા રજીસ્ટર નોંધ સાચવવામાં આવી.")
        }
    }

    fun saveIncident(entity: IncidentEntity) {
        val levelKey = session.value.accessLevel.trim().lowercase()
        val isAdminOrSuper = if (levelKey.isNotBlank()) {
            levelKey == "super_admin" || levelKey == "admin"
        } else {
            session.value.role.canManagePorOfficial
        }
        if (entity.recordCategory == "OFFICIAL_POR" && !isAdminOrSuper) {
            showMessage("માત્ર સુપર એડમિન અથવા એડમિન મંડળી અધિકૃત FOR નોંધ બનાવી કે બદલી શકે છે.")
            return
        }
        viewModelScope.launch {
            repository.saveIncident(entity.copy(ownerUid = currentUserId), actorName(), actorRole())
            showMessage(
                if (entity.recordCategory == "OFFICIAL_POR") "મંડળી અધિકૃત FOR નોંધ સાચવવામાં આવી."
                else "પ્રાથમિક ઘટના નોંધ સાચવવામાં આવી."
            )
        }
    }

    fun createOrUpdateSos(entity: SosAlertEntity) {
        viewModelScope.launch {
            val saved = repository.saveSosAlert(entity.copy(ownerUid = currentUserId), actorName(), actorRole())
            val msg = if (isOnline.value) {
                "SOS એલર્ટ નોંધાયું (${saved.status}). ક્લાઉડ સિંક શરૂ છે."
            } else {
                "ઓફલાઇન SOS લોકલ સાચવાયું (બાકી ડિલિવરી). નેટવર્ક આવતા ઓટો સિંક થશે."
            }
            showMessage(msg)
        }
    }

    fun saveTask(entity: ForestTaskEntity) {
        viewModelScope.launch {
            repository.saveTask(entity.copy(ownerUid = currentUserId), actorName(), actorRole())
            showMessage("કામગીરી / ટાસ્ક સાચવવામાં આવ્યું.")
        }
    }

    fun deleteTask(entity: ForestTaskEntity) {
        viewModelScope.launch {
            repository.deleteTask(entity.copy(ownerUid = entity.ownerUid.ifBlank { currentUserId }), actorName(), actorRole())
            showMessage("✓ ટાસ્ક ડિલીટ કરવામાં આવ્યો.")
        }
    }

    fun saveDocument(entity: ForestDocumentEntity) {
        val isEdit = entity.id.isNotBlank()
        viewModelScope.launch {
            repository.saveDocument(entity.copy(ownerUid = currentUserId), actorName(), actorRole())
            showMessage(if (isEdit) "દસ્તાવેજ અપડેટ કરવામાં આવ્યો." else "દસ્તાવેજ સાચવવામાં આવ્યો.")
        }
    }

    fun deleteDocument(entity: ForestDocumentEntity) {
        viewModelScope.launch {
            val res = repository.deleteDocument(entity.copy(ownerUid = currentUserId), actorName(), actorRole())
            if (res.isSuccess) {
                showMessage("દસ્તાવેજ કાયમી કાઢી નાખવામાં આવ્યો.")
            } else {
                showMessage("દસ્તાવેજ ફોનમાંથી કાઢી નાખ્યો, પરંતુ ક્લાઉડમાંથી કાઢવામાં ભૂલ આવી.")
            }
        }
    }

    fun saveVaultFolder(name: String, parentId: String?) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            showMessage("કૃપા કરીને ફોલ્ડરનું નામ લખો.")
            return
        }
        viewModelScope.launch {
            repository.saveVaultFolder(
                VaultFolderEntity(
                    id = "",
                    ownerUid = currentUserId,
                    name = cleanName,
                    parentId = parentId?.takeIf { it.isNotBlank() }
                ),
                actorName(),
                actorRole()
            )
            showMessage("નવું ફોલ્ડર \"$cleanName\" બની ગયું.")
        }
    }

    fun renameVaultFolder(folder: VaultFolderEntity, newName: String) {
        val cleanName = newName.trim()
        if (cleanName.isBlank()) {
            showMessage("કૃપા કરીને ફોલ્ડરનું નવું નામ લખો.")
            return
        }
        viewModelScope.launch {
            repository.saveVaultFolder(
                folder.copy(ownerUid = currentUserId, name = cleanName),
                actorName(),
                actorRole()
            )
            showMessage("ફોલ્ડરનું નામ \"$cleanName\" અપડેટ થયું.")
        }
    }

    fun moveVaultFolder(folder: VaultFolderEntity, newParentId: String?) {
        val target = newParentId?.takeIf { it.isNotBlank() }
        if (target == folder.id) {
            showMessage("ફોલ્ડર પોતાની અંદર ખસેડી શકાય નહીં.")
            return
        }
        viewModelScope.launch {
            repository.saveVaultFolder(
                folder.copy(ownerUid = currentUserId, parentId = target),
                actorName(),
                actorRole()
            )
            showMessage("ફોલ્ડર સફળતાપૂર્વક ખસેડવામાં આવ્યું.")
        }
    }

    fun deleteVaultFolder(folder: VaultFolderEntity) {
        viewModelScope.launch {
            val res = repository.deleteVaultFolderRecursive(
                folder = folder.copy(ownerUid = currentUserId),
                allFolders = vaultFolders.value,
                allDocs = documents.value,
                actorName = actorName(),
                actorRole = actorRole()
            )
            if (res.isSuccess) {
                showMessage("ફોલ્ડર કાઢ્યું. અંદરના દસ્તાવેજો સુરક્ષિત રાખ્યા છે.")
            } else {
                showMessage("ફોલ્ડર ફોનમાંથી કાઢ્યું, ક્લાઉડ સિંકમાં ભૂલ આવી.")
            }
        }
    }

    // --- Infinite GIS Map Folder Tree & Multi-Format Layer Manager ---
    fun ensureDefaultMapFoldersSeeded() {
        viewModelScope.launch {
            repository.ensureDefaultMapFolders(currentUserId)
        }
    }

    fun saveMapFolder(name: String, parentId: String?, colorHex: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val nextOrder = (mapFolders.value.maxOfOrNull { it.sortOrder } ?: 0) + 1
            repository.saveMapFolder(
                MapFolderEntity(
                    id = "",
                    ownerUid = currentUserId,
                    name = clean,
                    parentId = parentId,
                    colorHex = colorHex.ifBlank { "#0B3624" },
                    isExpanded = true,
                    isVisible = true,
                    sortOrder = nextOrder
                ),
                actorName(),
                actorRole()
            )
            // Expand parent so newly added subfolder is immediately visible
            if (!parentId.isNullOrBlank()) {
                mapFolders.value.firstOrNull { it.id == parentId && !it.isExpanded }?.let { parent ->
                    repository.saveMapFolder(parent.copy(isExpanded = true), actorName(), actorRole(), audit = false)
                }
            }
            showMessage("નવું ફોલ્ડર \"$clean\" બનાવ્યું.")
        }
    }

    fun updateMapFolder(folder: MapFolderEntity, newName: String, newColorHex: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.saveMapFolder(
                folder.copy(ownerUid = currentUserId, name = clean, colorHex = newColorHex.ifBlank { folder.colorHex }),
                actorName(),
                actorRole()
            )
            showMessage("ફોલ્ડર અપડેટ થયું: $clean")
        }
    }

    fun toggleMapFolderExpanded(folder: MapFolderEntity) {
        viewModelScope.launch {
            repository.saveMapFolder(
                folder.copy(ownerUid = currentUserId, isExpanded = !folder.isExpanded),
                actorName(),
                actorRole(),
                audit = false
            )
        }
    }

    fun toggleMapFolderVisible(folder: MapFolderEntity) {
        viewModelScope.launch {
            repository.saveMapFolder(
                folder.copy(ownerUid = currentUserId, isVisible = !folder.isVisible),
                actorName(),
                actorRole(),
                audit = false
            )
        }
    }

    fun deleteMapFolder(folder: MapFolderEntity) {
        viewModelScope.launch {
            val res = repository.deleteMapFolderRecursive(
                folder = folder.copy(ownerUid = currentUserId),
                allFolders = mapFolders.value,
                allLayers = mapLayers.value,
                actorName = actorName(),
                actorRole = actorRole()
            )
            if (res.isSuccess) showMessage("ફોલ્ડર \"${folder.name}\" ડિલીટ થયું.")
            else showMessage("ફોલ્ડર ફોનમાંથી ડિલીટ થયું, ક્લાઉડ સિંકમાં ભૂલ આવી.")
        }
    }

    fun saveMapLayer(layer: MapLayerEntity) {
        viewModelScope.launch {
            repository.saveMapLayer(layer.copy(ownerUid = currentUserId), actorName(), actorRole())
        }
    }

    fun updateMapLayer(layer: MapLayerEntity, newName: String, newColorHex: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.saveMapLayer(
                layer.copy(ownerUid = currentUserId, name = clean, colorHex = newColorHex.ifBlank { layer.colorHex }),
                actorName(),
                actorRole()
            )
            showMessage("લેયર અપડેટ થયું: $clean")
        }
    }

    fun toggleMapLayerVisible(layer: MapLayerEntity) {
        viewModelScope.launch {
            repository.saveMapLayer(
                layer.copy(ownerUid = currentUserId, isVisible = !layer.isVisible),
                actorName(),
                actorRole(),
                audit = false
            )
        }
    }

    fun deleteMapLayer(layer: MapLayerEntity) {
        viewModelScope.launch {
            val res = repository.deleteMapLayer(layer.copy(ownerUid = currentUserId), actorName(), actorRole())
            if (res.isSuccess) showMessage("ફાઈલ \"${layer.name}\" ડિલીટ થઈ.")
            else showMessage("ફાઈલ ફોનમાંથી ડિલીટ થઈ, ક્લાઉડ સિંકમાં ભૂલ આવી.")
        }
    }

    suspend fun ensureDocumentAssetsLocal(
        doc: ForestDocumentEntity,
        vaultDir: java.io.File
    ): ForestDocumentEntity {
        val summary = com.example.util.DocumentVaultHelper.parseAssetSummary(doc.assetSummaryJson)
        var changed = false
        var updatedFilePath = doc.filePath
        val resolvedPdfUrl = com.example.util.DocumentVaultHelper.resolvePdfDownloadUrl(doc)
        if (resolvedPdfUrl.isNotBlank() || (summary.pdfAssetId.isNotBlank() && summary.pdfChunks > 0)) {
            val localOk = updatedFilePath.isNotBlank() &&
                !updatedFilePath.startsWith("http", ignoreCase = true) &&
                java.io.File(updatedFilePath).exists() &&
                java.io.File(updatedFilePath).length() > 0L
            if (!localOk) {
                val downloaded = repository.downloadDocumentAssetIfMissing(
                    doc = doc,
                    assetId = summary.pdfAssetId.ifBlank { "${doc.id}_pdf" },
                    expectedChunks = summary.pdfChunks,
                    fileName = summary.pdfName.ifBlank { doc.pdfName.ifBlank { "document.pdf" } },
                    targetDir = vaultDir,
                    downloadUrl = resolvedPdfUrl
                )
                if (!downloaded.isNullOrBlank()) {
                    updatedFilePath = downloaded
                    changed = true
                }
            }
        }
        val currentPhotos = com.example.util.DocumentVaultHelper.parsePhotoPaths(doc.photoPathsJson).toMutableList()
        if (summary.photoAssets.isNotEmpty()) {
            val existingLocalValid = currentPhotos.filter { java.io.File(it).exists() }
            if (existingLocalValid.size < summary.photoAssets.size) {
                val rebuilt = existingLocalValid.toMutableList()
                summary.photoAssets.forEach { pMeta ->
                    val alreadyHere = rebuilt.any {
                        (pMeta.assetId.isNotBlank() && it.contains(pMeta.assetId) ||
                            pMeta.fileName.isNotBlank() && it.endsWith(pMeta.fileName)) &&
                            java.io.File(it).exists()
                    }
                    if (!alreadyHere) {
                        val downloaded = repository.downloadDocumentAssetIfMissing(
                            doc = doc,
                            assetId = pMeta.assetId,
                            expectedChunks = pMeta.chunks,
                            fileName = pMeta.fileName.ifBlank { "${pMeta.assetId}.jpg" },
                            targetDir = vaultDir,
                            downloadUrl = pMeta.downloadUrl
                        )
                        if (!downloaded.isNullOrBlank()) {
                            rebuilt.add(downloaded)
                            changed = true
                        }
                    }
                }
                if (rebuilt != currentPhotos) {
                    currentPhotos.clear()
                    currentPhotos.addAll(rebuilt)
                    changed = true
                }
            }
        }
        val finalDoc = if (changed) {
            doc.copy(
                filePath = updatedFilePath,
                photoPathsJson = com.example.util.DocumentVaultHelper.encodePhotoPaths(currentPhotos)
            ).also { repository.cacheDownloadedDocumentPaths(it) }
        } else doc
        return finalDoc
    }

    fun markNotificationRead(entity: FieldNotificationEntity) {
        viewModelScope.launch {
            repository.markNotificationRead(entity)
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead(currentUserId)
            showMessage("બધી સૂચનાઓ વંચાયેલી માર્ક થઈ.")
        }
    }

    // --- Smart GPS Patrol Tracker Engine (Crash-Proof, Geofenced, Auto-Diary) ---
    fun startPatrol(beat: String) {
        patrolLocationJob?.cancel()
        patrolTimerJob?.cancel()
        val now = System.currentTimeMillis()
        val patrolId = "patrol_${java.util.UUID.randomUUID().toString().replace("-", "").take(14)}"
        val allGrids = GeoFenceMultiLayerExtensions.getAllGridCellsFromBoundaries(beatBoundaries.value)
        val newState = ActivePatrolUiState(
            patrolId = patrolId,
            isTracking = true,
            isPaused = false,
            lowPowerMode = _activePatrol.value.lowPowerMode,
            beat = beat,
            dateIso = DateTimeHelper.todayIso(),
            startTime = SmartPatrolEngine.formatTimeHHmm(now),
            startedAtMillis = now,
            elapsedSeconds = 0L,
            currentKmlName = beat,
            unpatrolledGridIds = allGrids.map { it.id }.distinct()
        )
        _activePatrol.value = newState
        persistActivePatrol(newState)
        startPatrolTimer()
        startLocationCollector(lowPowerMode = newState.lowPowerMode)
        showMessage("પેટ્રોલિંગ શરૂ થયું ($beat).")
    }

    fun resumeRecoveredPatrol() {
        val rec = _pendingResumePatrol.value ?: return
        _pendingResumePatrol.value = null
        val allGrids = GeoFenceMultiLayerExtensions.getAllGridCellsFromBoundaries(beatBoundaries.value)
        val (covPct, covIds, unpIds) = SmartPatrolEngine.computeGridCoverage(rec.coveredGridIds, allGrids)
        val now = System.currentTimeMillis()
        val pausedExtra = if (rec.isPaused && rec.pauseStartedAtMillis > 0L) (now - rec.pauseStartedAtMillis).coerceAtLeast(0L) else 0L
        val elapsedSec = ((now - rec.startedAtMillis - rec.pausedTotalMillis - pausedExtra) / 1000L).coerceAtLeast(0L)
        val restored = ActivePatrolUiState(
            patrolId = rec.patrolId,
            isTracking = true,
            isPaused = rec.isPaused,
            lowPowerMode = rec.lowPowerMode,
            beat = rec.beat,
            dateIso = rec.dateIso,
            startTime = rec.startTime,
            startedAtMillis = rec.startedAtMillis,
            pausedTotalMillis = rec.pausedTotalMillis,
            pauseStartedAtMillis = rec.pauseStartedAtMillis,
            elapsedSeconds = elapsedSec,
            distanceMeters = rec.distanceMeters,
            avgSpeedKmh = computeAvgSpeedKmh(rec.distanceMeters, elapsedSec),
            lastAccuracyMeters = rec.points.lastOrNull()?.accuracy ?: 0f,
            currentKmlName = rec.currentKmlName.ifBlank { rec.beat },
            currentZoneStatus = rec.currentZoneStatus,
            points = rec.points.map { GpsCoordinate(it.lat, it.lng, it.timestamp, it.accuracy, it.altitude, it.speedKmh, bearingDegrees = it.bearing) },
            smartPoints = rec.points,
            lastCoordinate = rec.points.lastOrNull()?.let { GpsCoordinate(it.lat, it.lng, it.timestamp, it.accuracy, it.altitude, it.speedKmh, bearingDegrees = it.bearing) },
            currentSpeedKmh = rec.points.lastOrNull()?.speedKmh ?: 0f,
            currentAltitudeMeters = rec.points.lastOrNull()?.altitude ?: 0.0,
            currentBearingDegrees = rec.points.lastOrNull()?.bearing ?: 0f,
            segments = rec.segments,
            stayPoints = rec.stayPoints,
            observations = rec.observations,
            boundaryAlerts = rec.boundaryAlerts,
            coveredGridIds = covIds,
            unpatrolledGridIds = unpIds,
            coveragePercent = covPct,
            integrityFlag = rec.integrityFlag,
            integrityReason = rec.integrityReason,
            stayAnchorLat = rec.stayAnchorLat,
            stayAnchorLng = rec.stayAnchorLng,
            stayAnchorStartMs = rec.stayAnchorStartMs
        )
        _activePatrol.value = restored
        startPatrolTimer()
        startLocationCollector(lowPowerMode = restored.lowPowerMode)
        showMessage("અધૂરું પેટ્રોલિંગ ફરી શરૂ થયું (${rec.beat} • ${String.format(Locale.US, "%.2f", rec.distanceMeters / 1000.0)} km).")
    }

    fun discardRecoveredPatrol() {
        _pendingResumePatrol.value = null
        SmartPatrolEngine.clearRecoveryState(appContext)
        showMessage("અધૂરું પેટ્રોલિંગ કાઢી નાખવામાં આવ્યું.")
    }

    fun toggleLowPowerPatrolMode(enabled: Boolean) {
        val current = _activePatrol.value
        _activePatrol.value = current.copy(lowPowerMode = enabled)
        if (current.isTracking) {
            persistActivePatrol(_activePatrol.value)
            startLocationCollector(lowPowerMode = enabled)
        }
        showMessage(
            if (enabled) "લો-પાવર બેટરી મોડ ચાલુ (ઓછી બેટરી વપરાશ)."
            else "હાઈ-એક્યુરસી GPS મોડ ચાલુ."
        )
    }

    private fun startPatrolTimer() {
        patrolTimerJob?.cancel()
        patrolTimerJob = viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(1000L)
                val cur = _activePatrol.value
                if (!cur.isTracking) break
                if (!cur.isPaused) {
                    val elapsed = ((System.currentTimeMillis() - cur.startedAtMillis - cur.pausedTotalMillis) / 1000L).coerceAtLeast(0L)
                    _activePatrol.value = cur.copy(
                        elapsedSeconds = elapsed,
                        avgSpeedKmh = computeAvgSpeedKmh(cur.distanceMeters, elapsed)
                    )
                }
            }
        }
    }

    private fun computeAvgSpeedKmh(distanceMeters: Double, elapsedSeconds: Long): Double {
        if (elapsedSeconds < 5L || distanceMeters <= 0.0) return 0.0
        return (distanceMeters / 1000.0) / (elapsedSeconds / 3600.0)
    }

    private fun startLocationCollector(lowPowerMode: Boolean) {
        patrolLocationJob?.cancel()
        val intervalMs = if (lowPowerMode) 22_000L else 1_000L
        val minDist = if (lowPowerMode) 25f else 3f
        patrolLocationJob = viewModelScope.launch {
            val initial = LocationHelper.getCurrentLocation(appContext)
            if (initial != null && _activePatrol.value.isTracking && !_activePatrol.value.isPaused) {
                appendPatrolPoint(initial)
            }
            LocationHelper.locationUpdatesFlow(
                context = appContext,
                intervalMs = intervalMs,
                minDistanceMeters = minDist,
                lowPowerMode = lowPowerMode
            ).collect { point ->
                if (!_activePatrol.value.isPaused && _activePatrol.value.isTracking) {
                    appendPatrolPoint(point)
                }
            }
        }
    }

    private fun appendPatrolPoint(coord: GpsCoordinate) {
        val current = _activePatrol.value
        val prevSmart = current.smartPoints.lastOrNull()
        val effectiveAlt = if (coord.altitudeMeters != 0.0 && !coord.altitudeMeters.isNaN()) {
            coord.altitudeMeters
        } else {
            prevSmart?.altitude ?: current.currentAltitudeMeters
        }
        val effectiveSpeedKmh = if (coord.speedKmh > 0.1f) {
            coord.speedKmh
        } else if (prevSmart != null) {
            val dtSec = ((coord.timestampMillis - prevSmart.timestamp) / 1000.0).coerceAtLeast(1.0)
            val distM = SmartPatrolEngine.haversineMeters(prevSmart.lat, prevSmart.lng, coord.latitude, coord.longitude)
            ((distM / dtSec) * 3.6).coerceIn(0.0, 120.0).toFloat()
        } else 0f

        val candidate = SmartTrackPoint(
            lat = coord.latitude,
            lng = coord.longitude,
            timestamp = coord.timestampMillis,
            accuracy = coord.accuracyMeters,
            altitude = effectiveAlt,
            speedKmh = effectiveSpeedKmh,
            bearing = coord.bearingDegrees
        )

        // GPS Drift Filter: exclude jumping points (>25m accuracy) from distance/charts
        if (prevSmart != null && (coord.accuracyMeters > 25f || !SmartPatrolEngine.shouldAcceptSample(prevSmart, candidate, current.lowPowerMode))) {
            _activePatrol.value = current.copy(
                lastAccuracyMeters = coord.accuracyMeters,
                currentSpeedKmh = effectiveSpeedKmh,
                currentAltitudeMeters = effectiveAlt,
                currentBearingDegrees = coord.bearingDegrees,
                lastCoordinate = coord
            )
            return
        }
        if (prevSmart == null && coord.accuracyMeters > SmartPatrolEngine.MAX_ACCEPTABLE_ACCURACY_METERS) {
            _activePatrol.value = current.copy(
                lastAccuracyMeters = coord.accuracyMeters,
                currentSpeedKmh = effectiveSpeedKmh,
                currentAltitudeMeters = effectiveAlt,
                currentBearingDegrees = coord.bearingDegrees,
                lastCoordinate = coord
            )
            return
        }

        // Integrity Check: Mock GPS or abnormal speed (>60 km/h)
        val anomaly = SmartPatrolEngine.checkIntegrityAnomaly(prevSmart, candidate, coord.isMock)
        val updatedIntegrityFlag = current.integrityFlag || anomaly != null
        val updatedIntegrityReason = if (anomaly != null && !current.integrityReason.contains(anomaly)) {
            listOf(current.integrityReason, anomaly).filter { it.isNotBlank() }.joinToString(" | ").take(240)
        } else current.integrityReason

        val deltaMeters = if (prevSmart != null) {
            SmartPatrolEngine.haversineMeters(prevSmart.lat, prevSmart.lng, candidate.lat, candidate.lng)
        } else 0.0
        val newTotalDistance = current.distanceMeters + deltaMeters
        val hhmm = SmartPatrolEngine.formatTimeHHmm(candidate.timestamp)

        // Ray-casting Geofence evaluation against all KML / Beat boundaries
        val boundaries = beatBoundaries.value
        val eval = GeoFenceAndBoundaryEngine.evaluatePointAgainstBoundaries(candidate.lat, candidate.lng, boundaries)
        val containingKml = SmartPatrolEngine.findContainingKmlName(candidate.lat, candidate.lng, boundaries)
        val activeKmlName = containingKml ?: eval.nearestBeatName.ifBlank { current.beat }

        // Trigger Boundary Alert (with throttled vibration) when within 100m buffer or outside
        var updatedAlerts = current.boundaryAlerts
        var alertBanner = ""
        if (eval.isRevenueAlert && boundaries.isNotEmpty()) {
            alertBanner = "${eval.alertTitle} • $hhmm (${eval.distanceMeters.toInt()}m)"
            val nowMs = System.currentTimeMillis()
            if (nowMs - lastAlertVibrationMs > 25_000L || current.currentZoneStatus != eval.status) {
                lastAlertVibrationMs = nowMs
                GeoFenceMultiLayerExtensions.triggerBoundaryAlertVibration(appContext)
                updatedAlerts = updatedAlerts + BoundaryAlertEvent(
                    timestamp = hhmm,
                    kmlName = activeKmlName,
                    status = eval.status.name,
                    distanceMeters = eval.distanceMeters,
                    message = eval.alertMessage
                )
            }
        }

        // 2x2 km Grid Coverage update
        val allGrids = GeoFenceMultiLayerExtensions.getAllGridCellsFromBoundaries(boundaries)
        val hitGrids = SmartPatrolEngine.findContainingGridIds(candidate.lat, candidate.lng, allGrids)
        val mergedCovered = (current.coveredGridIds + hitGrids).distinct()
        val (covPct, covIds, unpIds) = SmartPatrolEngine.computeGridCoverage(mergedCovered, allGrids)

        // Multi-Beat Handover / Segment tracking
        val segs = current.segments.toMutableList()
        val segLabel = containingKml ?: current.beat
        val lastSeg = segs.lastOrNull()
        if (lastSeg == null || (containingKml != null && lastSeg.kmlName != containingKml)) {
            if (lastSeg != null) {
                val dur = ((candidate.timestamp - lastSeg.entryTimestampMs) / 60_000L).toInt().coerceAtLeast(1)
                segs[segs.lastIndex] = lastSeg.copy(
                    exitTime = hhmm,
                    exitTimestampMs = candidate.timestamp,
                    durationMinutes = dur
                )
            }
            segs.add(
                PatrolSegment(
                    kmlName = segLabel,
                    entryTime = hhmm,
                    exitTime = hhmm,
                    entryTimestampMs = candidate.timestamp,
                    exitTimestampMs = candidate.timestamp,
                    durationMinutes = 0,
                    distanceKm = 0.0,
                    gridIdsCovered = hitGrids.distinct()
                )
            )
        } else {
            val dur = ((candidate.timestamp - lastSeg.entryTimestampMs) / 60_000L).toInt().coerceAtLeast(0)
            segs[segs.lastIndex] = lastSeg.copy(
                exitTime = hhmm,
                exitTimestampMs = candidate.timestamp,
                durationMinutes = dur,
                distanceKm = lastSeg.distanceKm + (deltaMeters / 1000.0),
                gridIdsCovered = (lastSeg.gridIdsCovered + hitGrids).distinct()
            )
        }

        // Stay Point Detection (within 30m radius for >= 5 minutes inside KML/active patrol)
        var anchorLat = current.stayAnchorLat
        var anchorLng = current.stayAnchorLng
        var anchorStartMs = current.stayAnchorStartMs
        val stays = current.stayPoints.toMutableList()
        if (anchorStartMs == 0L) {
            anchorLat = candidate.lat
            anchorLng = candidate.lng
            anchorStartMs = candidate.timestamp
        } else {
            val distFromAnchor = SmartPatrolEngine.haversineMeters(anchorLat, anchorLng, candidate.lat, candidate.lng)
            if (distFromAnchor <= SmartPatrolEngine.STAY_POINT_RADIUS_METERS) {
                val stayDurMs = candidate.timestamp - anchorStartMs
                if (stayDurMs >= SmartPatrolEngine.STAY_POINT_MIN_DURATION_MS) {
                    val stayMins = (stayDurMs / 60_000L).toInt().coerceAtLeast(5)
                    val existingIdx = stays.indexOfLast { it.startTimestampMs == anchorStartMs }
                    val note = if (containingKml != null) "$containingKml માં રોકાણ ($stayMins મિ.)" else "સ્થળ રોકાણ ($stayMins મિ.)"
                    val stayPin = PatrolStayPoint(
                        lat = anchorLat,
                        lng = anchorLng,
                        startTime = SmartPatrolEngine.formatTimeHHmm(anchorStartMs),
                        endTime = hhmm,
                        startTimestampMs = anchorStartMs,
                        durationMinutes = stayMins,
                        note = note
                    )
                    if (existingIdx >= 0) {
                        stays[existingIdx] = stayPin
                    } else {
                        stays.add(stayPin)
                        showMessage("📌 સ્ટે પોઈન્ટ નોંધાયો (${stayPin.startTime}, $stayMins મિનિટ).")
                    }
                }
            } else {
                anchorLat = candidate.lat
                anchorLng = candidate.lng
                anchorStartMs = candidate.timestamp
            }
        }

        val elapsedSec = ((System.currentTimeMillis() - current.startedAtMillis - current.pausedTotalMillis) / 1000L).coerceAtLeast(0L)
        val updated = current.copy(
            elapsedSeconds = elapsedSec,
            distanceMeters = newTotalDistance,
            avgSpeedKmh = computeAvgSpeedKmh(newTotalDistance, elapsedSec),
            currentSpeedKmh = coord.speedKmh,
            currentAltitudeMeters = coord.altitudeMeters,
            currentBearingDegrees = coord.bearingDegrees,
            lastAccuracyMeters = coord.accuracyMeters,
            currentKmlName = activeKmlName,
            currentZoneStatus = eval.status,
            lastAlertBanner = alertBanner,
            points = current.points + coord,
            smartPoints = current.smartPoints + candidate,
            lastCoordinate = coord,
            segments = segs,
            stayPoints = stays,
            boundaryAlerts = updatedAlerts,
            coveredGridIds = covIds,
            unpatrolledGridIds = unpIds,
            coveragePercent = covPct,
            integrityFlag = updatedIntegrityFlag,
            integrityReason = updatedIntegrityReason,
            stayAnchorLat = anchorLat,
            stayAnchorLng = anchorLng,
            stayAnchorStartMs = anchorStartMs
        )
        _activePatrol.value = updated
        persistActivePatrol(updated)
    }

    fun addQuickPatrolObservation(category: String, note: String, photoPath: String = "") {
        val current = _activePatrol.value
        if (!current.isTracking) {
            showMessage("અવલોકન ઉમેરવા પહેલા પેટ્રોલિંગ શરૂ કરો.")
            return
        }
        viewModelScope.launch {
            val fallbackLoc = current.lastCoordinate ?: LocationHelper.getCurrentLocation(appContext)
            val lat = fallbackLoc?.latitude ?: 0.0
            val lng = fallbackLoc?.longitude ?: 0.0
            val base64Thumb = SmartPatrolEngine.encodeThumbnailBase64(photoPath)
            val obs = PatrolObservation(
                lat = lat,
                lng = lng,
                timestamp = SmartPatrolEngine.formatTimeHHmm(System.currentTimeMillis()),
                category = category,
                note = note.trim().ifBlank { category },
                photoBase64 = base64Thumb,
                photoPath = photoPath
            )
            val updated = current.copy(observations = current.observations + obs)
            _activePatrol.value = updated
            persistActivePatrol(updated)
            showMessage("📷 પેટ્રોલિંગ અવલોકન GPS પર પિન થયું ($category).")
        }
    }

    fun pausePatrol() {
        val current = _activePatrol.value
        if (!current.isTracking || current.isPaused) return
        val updated = current.copy(isPaused = true, pauseStartedAtMillis = System.currentTimeMillis())
        _activePatrol.value = updated
        persistActivePatrol(updated)
        showMessage("પેટ્રોલિંગ વિરામ પર છે (Paused).")
    }

    fun resumePatrol() {
        val current = _activePatrol.value
        if (!current.isTracking || !current.isPaused) return
        val pausedDelta = if (current.pauseStartedAtMillis > 0L) {
            (System.currentTimeMillis() - current.pauseStartedAtMillis).coerceAtLeast(0L)
        } else 0L
        val updated = current.copy(
            isPaused = false,
            pausedTotalMillis = current.pausedTotalMillis + pausedDelta,
            pauseStartedAtMillis = 0L
        )
        _activePatrol.value = updated
        persistActivePatrol(updated)
        showMessage("પેટ્રોલિંગ ફરી શરૂ થયું.")
    }

    fun endAndSavePatrol(notes: String = "", addToDailyDiary: Boolean = false) {
        patrolLocationJob?.cancel()
        patrolTimerJob?.cancel()
        val state = _activePatrol.value
        if (!state.isTracking) return

        val now = System.currentTimeMillis()
        val endTime = SmartPatrolEngine.formatTimeHHmm(now)
        val totalDurationMinutes = ((state.elapsedSeconds) / 60L).toInt().coerceAtLeast(
            if (state.startedAtMillis > 0L) ((now - state.startedAtMillis - state.pausedTotalMillis) / 60_000L).toInt().coerceAtLeast(0) else 0
        )
        val distanceKm = String.format(Locale.US, "%.3f", state.distanceMeters / 1000.0).toDoubleOrNull() ?: (state.distanceMeters / 1000.0)
        val patrolId = state.patrolId.ifBlank { "patrol_${java.util.UUID.randomUUID().toString().replace("-", "").take(14)}" }

        val finalizedSegments = if (state.segments.isNotEmpty()) {
            state.segments.mapIndexed { idx, seg ->
                if (idx == state.segments.lastIndex) {
                    val dur = if (seg.entryTimestampMs > 0L) ((now - seg.entryTimestampMs) / 60_000L).toInt().coerceAtLeast(seg.durationMinutes) else totalDurationMinutes
                    seg.copy(exitTime = endTime, exitTimestampMs = now, durationMinutes = dur)
                } else seg
            }
        } else {
            listOf(
                PatrolSegment(
                    kmlName = state.beat,
                    entryTime = state.startTime,
                    exitTime = endTime,
                    entryTimestampMs = state.startedAtMillis,
                    exitTimestampMs = now,
                    durationMinutes = totalDurationMinutes,
                    distanceKm = distanceKm,
                    gridIdsCovered = state.coveredGridIds
                )
            )
        }

        val dateIso = state.dateIso.ifBlank { DateTimeHelper.todayIso() }
        val smartRecord = SmartPatrolRecord(
            patrolId = patrolId,
            date = DateTimeHelper.formatDisplayDate(dateIso),
            staffName = actorName(),
            role = actorRole(),
            beatName = state.beat,
            segments = finalizedSegments,
            stayPoints = state.stayPoints,
            observations = state.observations,
            trackPoints = state.smartPoints,
            totalDistanceKm = distanceKm,
            totalDurationMinutes = totalDurationMinutes,
            coveragePercent = state.coveragePercent,
            coveredGridIds = state.coveredGridIds,
            unpatrolledGridIds = state.unpatrolledGridIds,
            boundaryAlerts = state.boundaryAlerts,
            integrityFlag = state.integrityFlag,
            integrityReason = state.integrityReason,
            syncStatus = "pending"
        )
        val fullSmartJson = SmartPatrolEngine.encodeSmartPatrolJson(smartRecord)
        val cloudCompactJson = SmartPatrolEngine.encodeSmartPatrolJson(smartRecord, maxChars = 48_000)

        val sessionEntity = PatrolSessionEntity(
            id = patrolId,
            ownerUid = currentUserId,
            employeeName = actorName(),
            beat = state.beat,
            date = dateIso,
            startTime = state.startTime,
            endTime = endTime,
            distanceKm = distanceKm,
            routePoints = cloudCompactJson,
            status = "COMPLETED",
            notes = notes.trim(),
            role = actorRole(),
            totalDurationMinutes = totalDurationMinutes,
            coveragePercent = state.coveragePercent,
            integrityFlag = state.integrityFlag,
            integrityReason = state.integrityReason,
            smartDataJson = fullSmartJson
        )

        viewModelScope.launch {
            repository.savePatrol(sessionEntity, actorName(), actorRole())
            repository.mirrorPatrolTrackToCloud(sessionEntity)
            if (addToDailyDiary) {
                val manualDiary = SmartPatrolEngine.buildAutoDiaryEntity(
                    ownerUid = currentUserId,
                    dateIso = dateIso,
                    record = smartRecord,
                    userNotes = notes.trim()
                )
                repository.saveDiary(manualDiary, actorName(), actorRole())
            }
            SmartPatrolEngine.clearRecoveryState(appContext)
            _activePatrol.value = ActivePatrolUiState(lowPowerMode = state.lowPowerMode)
            val suffix = if (addToDailyDiary) " અને દૈનિક ડાયરીમાં ઉમેરાયું!" else " અને સેવ થયું!"
            showMessage("પેટ્રોલિંગ પૂર્ણ (${String.format(Locale.US, "%.2f", distanceKm)} km)$suffix")
        }
    }

    fun syncPatrolTrackMetadata(
        entity: PatrolSessionEntity,
        customTitle: String,
        customNote: String,
        isBinned: Boolean
    ) {
        viewModelScope.launch {
            repository.mirrorPatrolTrackToCloud(entity, customTitle, customNote, isBinned)
        }
    }

    private fun persistActivePatrol(state: ActivePatrolUiState) {
        if (!state.isTracking) return
        SmartPatrolEngine.saveRecoveryState(
            appContext,
            ActivePatrolRecoveryState(
                patrolId = state.patrolId,
                ownerUid = currentUserId,
                beat = state.beat,
                staffName = actorName(),
                role = actorRole(),
                dateIso = state.dateIso.ifBlank { DateTimeHelper.todayIso() },
                startTime = state.startTime,
                startedAtMillis = state.startedAtMillis,
                pausedTotalMillis = state.pausedTotalMillis,
                pauseStartedAtMillis = state.pauseStartedAtMillis,
                isPaused = state.isPaused,
                lowPowerMode = state.lowPowerMode,
                distanceMeters = state.distanceMeters,
                points = state.smartPoints,
                segments = state.segments,
                stayPoints = state.stayPoints,
                observations = state.observations,
                boundaryAlerts = state.boundaryAlerts,
                coveredGridIds = state.coveredGridIds,
                integrityFlag = state.integrityFlag,
                integrityReason = state.integrityReason,
                currentKmlName = state.currentKmlName,
                currentZoneStatus = state.currentZoneStatus,
                stayAnchorLat = state.stayAnchorLat,
                stayAnchorLng = state.stayAnchorLng,
                stayAnchorStartMs = state.stayAnchorStartMs
            )
        )
    }

    // --- Cloud Sync & Backup/Restore ---
    fun cancelActiveSync() {
        activeSyncJob?.cancel()
        activeSyncJob = null
        _isSyncing.value = false
        _syncProgress.value = null
        val msg = "સિંક રદ કરવામાં આવ્યું. તમે ફરી પ્રયાસ કરી શકો છો."
        _lastSyncError.value = msg
        showMessage(msg)
    }

    fun cancelAndRetrySync() {
        activeSyncJob?.cancel()
        activeSyncJob = null
        _isSyncing.value = false
        _syncProgress.value = null
        triggerManualSync(silent = false)
    }

    fun triggerManualSync(
        silent: Boolean = false,
        forceFullReconcile: Boolean = !silent
    ) {
        val hasFirebaseUser = com.example.data.remote.FirebaseSafeAccess.authOrNull(appContext)?.currentUser != null
        if (isLocalMode || !hasFirebaseUser) {
            if (!silent) showMessage(com.example.data.remote.SafeFirestoreWrite.MSG_LOGIN_REQUIRED_GU)
            return
        }
        if (!isOnline.value) {
            if (!silent) {
                val msg = "ઇન્ટરનેટ ઉપલબ્ધ નથી [UNAVAILABLE]. ડેટા ઓફલાઇન સુરક્ષિત છે."
                _lastSyncError.value = msg
                showMessage(msg)
            }
            return
        }
        if (_isSyncing.value && activeSyncJob?.isActive == true) {
            return
        }
        activeSyncJob?.cancel()
        val job = viewModelScope.launch {
            _isSyncing.value = true
            _syncProgress.value = null
            try {
                val pushRes = repository.syncPendingToCloud(
                    uid = currentUserId,
                    forceFullReconcile = forceFullReconcile
                ) { progress ->
                    _syncProgress.value = progress
                }
                val pushSummary = pushRes.getOrNull()
                var pullCount = 0
                var pullError: String? = null

                // Manual sync also pulls fresh records from shared global Firestore collections
                if (forceFullReconcile) {
                    _syncProgress.value = SyncProgress(1, 1, "ક્લાઉડમાંથી તાજો ડેટા ડાઉનલોડ થઈ રહ્યો છે...", if (pushSummary?.usedRestFallback == true) "REST HTTPS" else "SDK")
                    val pullRes = repository.restoreFromCloud(currentUserId) { remoteStaffSize ->
                        realtimeSyncManager.updateCloudStaffCount(remoteStaffSize)
                    }
                    pullRes.fold(
                        onSuccess = { count -> pullCount = count },
                        onFailure = { err -> pullError = err.message ?: "ક્લાઉડ ડાઉનલોડમાં ભૂલ આવી." }
                    )
                }

                pushRes.fold(
                    onSuccess = { summary ->
                        val transportTag = if (summary.usedRestFallback) " • REST HTTPS" else ""
                        val combinedError = when {
                            summary.failedCount > 0 -> summary.lastError ?: "કેટલાક રેકોર્ડ સિંક થયા નથી."
                            !pullError.isNullOrBlank() -> pullError
                            else -> null
                        }
                        if (combinedError == null) {
                            _lastSyncError.value = null
                            if (!silent) {
                                val cloudStaffLabel = cloudStaffCount.value?.let { " • Cloud Staff: $it" }.orEmpty()
                                val msg = if (forceFullReconcile) {
                                    "ક્લાઉડ સિંક પૂર્ણ: ${summary.uploadedCount} અપલોડ • $pullCount ડાઉનલોડ$cloudStaffLabel$transportTag."
                                } else {
                                    "ક્લાઉડ સિંક પૂર્ણ (${summary.uploadedCount} રેકોર્ડ$transportTag)."
                                }
                                showMessage(msg)
                            }
                        } else {
                            _lastSyncError.value = combinedError
                            if (!silent) {
                                showMessage("સિંક ભૂલ: $combinedError")
                            }
                        }
                    },
                    onFailure = { err ->
                        val detail = err.message?.takeIf { it.isNotBlank() }
                            ?: pullError
                            ?: "ક્લાઉડ સિંક નિષ્ફળ. લોકલ ડેટા સુરક્ષિત છે."
                        _lastSyncError.value = detail
                        if (!silent) showMessage(detail)
                    }
                )
            } catch (e: com.example.data.remote.FirestoreTimeoutException) {
                val detail = com.example.data.remote.FIRESTORE_TIMEOUT_MESSAGE_GU
                _lastSyncError.value = detail
                if (!silent) showMessage(detail)
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                val detail = com.example.data.remote.FIRESTORE_TIMEOUT_MESSAGE_GU
                _lastSyncError.value = detail
                if (!silent) showMessage(detail)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val detail = com.example.data.remote.formatFirestoreErrorGujarati(e, "ક્લાઉડ સિંક")
                _lastSyncError.value = detail
                if (!silent) showMessage(detail)
            } finally {
                _isSyncing.value = false
                _syncProgress.value = null
                activeSyncJob = null
            }
        }
        activeSyncJob = job
    }

    fun restoreFromCloud() {
        if (isLocalMode) {
            showMessage("લોકલ મોડમાં ક્લાઉડ રિસ્ટોર બંધ છે. નીચેથી JSON બેકઅપ ફાઇલ રિસ્ટોર કરો અથવા Google લોગિન કરો.")
            return
        }
        if (!isOnline.value) {
            val msg = "ક્લાઉડ રિસ્ટોર માટે ઇન્ટરનેટ જરૂરી છે [UNAVAILABLE]."
            _lastSyncError.value = msg
            showMessage(msg)
            return
        }
        if (_isSyncing.value && activeSyncJob?.isActive == true) {
            return
        }
        activeSyncJob?.cancel()
        val job = viewModelScope.launch {
            _isSyncing.value = true
            try {
                val res = repository.restoreFromCloud(currentUserId) { remoteStaffSize ->
                    realtimeSyncManager.updateCloudStaffCount(remoteStaffSize)
                }
                res.fold(
                    onSuccess = { count ->
                        _lastSyncError.value = null
                        val cloudStaffLabel = cloudStaffCount.value?.let { " • Cloud Staff: $it" }.orEmpty()
                        showMessage("ક્લાઉડમાંથી $count રેકોર્ડ સફળતાપૂર્વક ડાઉનલોડ થયા$cloudStaffLabel.")
                    },
                    onFailure = { err ->
                        val detail = err.message?.takeIf { it.isNotBlank() }
                            ?: "ક્લાઉડ રિસ્ટોર નિષ્ફળ ગયું."
                        _lastSyncError.value = detail
                        showMessage(detail)
                    }
                )
            } catch (e: com.example.data.remote.FirestoreTimeoutException) {
                val detail = com.example.data.remote.FIRESTORE_TIMEOUT_MESSAGE_GU
                _lastSyncError.value = detail
                showMessage(detail)
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                val detail = com.example.data.remote.FIRESTORE_TIMEOUT_MESSAGE_GU
                _lastSyncError.value = detail
                showMessage(detail)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val detail = com.example.data.remote.formatFirestoreErrorGujarati(e, "ક્લાઉડ રિસ્ટોર")
                _lastSyncError.value = detail
                showMessage(detail)
            } finally {
                _isSyncing.value = false
                _syncProgress.value = null
                activeSyncJob = null
            }
        }
        activeSyncJob = job
    }

    suspend fun buildBackupJson(): String = repository.exportBackupJson(currentUserId)

    fun restoreBackupJson(jsonText: String) {
        if (!session.value.role.canManageBackup) {
            showMessage("માત્ર વનપાલ (Super Admin) બેકઅપ રિસ્ટોર કરી શકે છે.")
            return
        }
        viewModelScope.launch {
            val res = repository.importBackupJson(currentUserId, jsonText)
            res.fold(
                onSuccess = { count -> showMessage("બેકઅપ ફાઇલમાંથી $count રેકોર્ડ રિસ્ટોર થયા.") },
                onFailure = { showMessage("અમાન્ય બેકઅપ ફાઇલ. રિસ્ટોર નિષ્ફળ ગયું.") }
            )
        }
    }

    suspend fun clearSessionBeforeSignOut() {
        prefs.clearSessionOnSignOut()
    }

    override fun onCleared() {
        super.onCleared()
        realtimeSyncManager.stop()
        activeSyncJob?.cancel()
        patrolLocationJob?.cancel()
    }
}
