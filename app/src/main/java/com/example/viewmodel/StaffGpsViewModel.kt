package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.EmployeeEntity
import com.example.data.local.GpsDailyReportEntity
import com.example.data.local.StaffGpsLocationEntity
import com.example.data.local.StaffGpsStatusEntity
import com.example.data.repository.GpsTrackingRemoteConfig
import com.example.data.repository.StaffGpsRepository
import com.example.service.StaffGpsTrackingPrefs
import com.example.service.StaffGpsTrackingService
import com.example.ui.map.GisPillarItem
import com.example.util.GpsOutOfBeatEvent
import com.example.util.GpsStoppageEvent
import com.example.util.KmlPillarStore
import com.example.util.StaffGpsAnalyticsEngine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class GpsTimeRangePreset(val labelGu: String, val durationMs: Long?) {
    H1("1 કલાક", 60 * 60_000L),
    H6("6 કલાક", 6 * 60 * 60_000L),
    H12("12 કલાક", 12 * 60 * 60_000L),
    H24("24 કલાક", 24 * 60 * 60_000L),
    H48("48 કલાક", 48 * 60 * 60_000L),
    D7("7 દિવસ", 7L * 24 * 60 * 60_000L),
    D30("30 દિવસ", 30L * 24 * 60 * 60_000L),
    CUSTOM("કસ્ટમ", null)
}

data class StaffGpsKpi(
    val totalStaff: Int = 0,
    val reportingNow: Int = 0,
    val staleOrOffline: Int = 0,
    val outOfBeatAlerts: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class StaffGpsViewModel(
    application: Application,
    val currentUserId: String,
    val staffName: String,
    val designation: String,
    val assignedBeat: String,
    val isAdminOrForester: Boolean
) : AndroidViewModel(application) {

    private val repo = StaffGpsRepository(application)
    private val staffIdKey = StaffGpsRepository.sanitizeDocId(currentUserId.ifBlank { "staff_local" })

    private val _selectedPreset = MutableStateFlow(GpsTimeRangePreset.H24)
    val selectedPreset: StateFlow<GpsTimeRangePreset> = _selectedPreset.asStateFlow()

    private val _customStartMillis = MutableStateFlow(System.currentTimeMillis() - 24 * 60 * 60_000L)
    val customStartMillis: StateFlow<Long> = _customStartMillis.asStateFlow()

    private val _customEndMillis = MutableStateFlow(System.currentTimeMillis())
    val customEndMillis: StateFlow<Long> = _customEndMillis.asStateFlow()

    private val _selectedStaffFilterId = MutableStateFlow<String?>(null)
    val selectedStaffFilterId: StateFlow<String?> = _selectedStaffFilterId.asStateFlow()

    private val _isRefreshingCloud = MutableStateFlow(false)
    val isRefreshingCloud: StateFlow<Boolean> = _isRefreshingCloud.asStateFlow()

    private val _lastGeneratedPair = MutableStateFlow<Pair<GpsDailyReportEntity, List<StaffGpsLocationEntity>>?>(null)
    val lastGeneratedPair: StateFlow<Pair<GpsDailyReportEntity, List<StaffGpsLocationEntity>>?> = _lastGeneratedPair.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _trackingEnabled = MutableStateFlow(StaffGpsTrackingPrefs.read(application).trackingEnabled)
    val trackingEnabled: StateFlow<Boolean> = _trackingEnabled.asStateFlow()

    private val _consentGiven = MutableStateFlow(StaffGpsTrackingPrefs.read(application).consentGiven)
    val consentGiven: StateFlow<Boolean> = _consentGiven.asStateFlow()

    private val _lastAlertReason = MutableStateFlow(StaffGpsTrackingPrefs.read(application).lastAlertReason)
    val lastAlertReason: StateFlow<String> = _lastAlertReason.asStateFlow()

    private val _isForcingGpsLock = MutableStateFlow(false)
    val isForcingGpsLock: StateFlow<Boolean> = _isForcingGpsLock.asStateFlow()

    private val _forceLockProgressText = MutableStateFlow("")
    val forceLockProgressText: StateFlow<String> = _forceLockProgressText.asStateFlow()

    private val _signalSource = MutableStateFlow(StaffGpsTrackingPrefs.read(application).lastSignalSource)
    val signalSource: StateFlow<String> = _signalSource.asStateFlow()

    private val _powerMode = MutableStateFlow(StaffGpsTrackingPrefs.read(application).powerMode)
    val powerMode: StateFlow<com.example.service.SmartGpsPowerMode> = _powerMode.asStateFlow()

    private val _autoLowBatteryEco = MutableStateFlow(StaffGpsTrackingPrefs.read(application).autoLowBatteryEco)
    val autoLowBatteryEco: StateFlow<Boolean> = _autoLowBatteryEco.asStateFlow()

    private val _passiveSmartFallback = MutableStateFlow(StaffGpsTrackingPrefs.read(application).passiveSmartFallback)
    val passiveSmartFallback: StateFlow<Boolean> = _passiveSmartFallback.asStateFlow()

    private var cancelActiveForceLock: (() -> Unit)? = null

    // Playback state
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1) // 1, 2, 5
    val playbackSpeed: StateFlow<Int> = _playbackSpeed.asStateFlow()

    private val _playbackIndex = MutableStateFlow(0)
    val playbackIndex: StateFlow<Int> = _playbackIndex.asStateFlow()

    val remoteConfig: StateFlow<GpsTrackingRemoteConfig> = repo.remoteConfig

    val employees: StateFlow<List<EmployeeEntity>> = repo.observeEmployees(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val boundaries: StateFlow<List<BeatBoundaryEntity>> = repo.observeBeatBoundaries(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pillars: StateFlow<List<GisPillarItem>> = MutableStateFlow(
        KmlPillarStore.loadAllPillars(application).map { p ->
            GisPillarItem(id = p.id, name = p.name, lat = p.lat, lng = p.lng)
        }
    ).asStateFlow()

    val allStatuses: StateFlow<List<StaffGpsStatusEntity>> = repo.allStatuses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myStatus: StateFlow<StaffGpsStatusEntity?> = repo.observeStatusForStaff(staffIdKey)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val reports: StateFlow<List<GpsDailyReportEntity>> = (
        if (isAdminOrForester) repo.allReports else repo.observeReportsForUser(currentUserId)
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myPendingCount: StateFlow<Int> = repo.observePendingCount(staffIdKey)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val mySyncedCount: StateFlow<Int> = repo.observeSyncedCount(staffIdKey)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val myFailedCount: StateFlow<Int> = repo.observeFailedCount(staffIdKey)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val totalPendingCount: StateFlow<Int> = repo.observeTotalPendingCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val totalSyncedCount: StateFlow<Int> = repo.observeTotalSyncedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val totalFailedCount: StateFlow<Int> = repo.observeTotalFailedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val timeWindow: StateFlow<Pair<Long, Long>> = combine(
        _selectedPreset, _customStartMillis, _customEndMillis
    ) { preset, customStart, customEnd ->
        val now = System.currentTimeMillis()
        if (preset == GpsTimeRangePreset.CUSTOM || preset.durationMs == null) {
            customStart.coerceAtMost(customEnd) to customEnd.coerceAtLeast(customStart)
        } else {
            (now - preset.durationMs) to now
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), (System.currentTimeMillis() - 86_400_000L) to System.currentTimeMillis())

    val rangeLocations: StateFlow<List<StaffGpsLocationEntity>> = timeWindow.flatMapLatest { (start, end) ->
        repo.observeLocationsInRange(isAdminOrForester, currentUserId, start, end)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filteredLocations: StateFlow<List<StaffGpsLocationEntity>> = combine(
        rangeLocations, _selectedStaffFilterId
    ) { locs, filterId ->
        if (filterId.isNullOrBlank()) locs else locs.filter { it.staffId == filterId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val stoppages: StateFlow<List<GpsStoppageEvent>> = filteredLocations.combine(MutableStateFlow(Unit)) { locs, _ ->
        locs.groupBy { it.staffId }.values.flatMap { StaffGpsAnalyticsEngine.detectStoppages(it) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val outOfBeatAlerts: StateFlow<List<GpsOutOfBeatEvent>> = combine(
        filteredLocations, boundaries
    ) { locs, bnds ->
        StaffGpsAnalyticsEngine.detectOutOfBeatAlerts(locs, bnds)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val kpi: StateFlow<StaffGpsKpi> = combine(
        employees, allStatuses, outOfBeatAlerts
    ) { emps, statuses, oob ->
        val now = System.currentTimeMillis()
        val total = maxOf(emps.count { it.status == "ACTIVE" }, statuses.size)
        val reporting = statuses.count {
            it.isTrackingActive && it.lastLocationAt > 0L &&
                (now - it.lastLocationAt) <= StaffGpsAnalyticsEngine.ACTIVE_ONLINE_THRESHOLD_MS
        }
        val stale = (total - reporting).coerceAtLeast(0)
        StaffGpsKpi(
            totalStaff = total,
            reportingNow = reporting,
            staleOrOffline = stale,
            outOfBeatAlerts = oob.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StaffGpsKpi())

    init {
        StaffGpsTrackingPrefs.updateIdentity(
            context = application,
            ownerUid = currentUserId,
            staffId = staffIdKey,
            staffName = staffName.ifBlank { "વન સ્ટાફ" },
            designation = designation.ifBlank { if (isAdminOrForester) "વનપાલ (Forester)" else "વન રક્ષક" },
            beatId = assignedBeat.ifBlank { "ખોડિયાર રાઉન્ડ" },
            routeColorHex = StaffGpsAnalyticsEngine.pickRouteColorHex(staffIdKey)
        )
        repo.startListeners(isAdminOrForester)
        refreshCloudHistory()

        // Playback ticker loop
        viewModelScope.launch {
            while (true) {
                if (_isPlaying.value) {
                    val maxIdx = (filteredLocations.value.size - 1).coerceAtLeast(0)
                    if (_playbackIndex.value >= maxIdx) {
                        _isPlaying.value = false
                    } else {
                        _playbackIndex.value = (_playbackIndex.value + _playbackSpeed.value).coerceAtMost(maxIdx)
                    }
                    delay(450L)
                } else {
                    delay(250L)
                }
            }
        }
    }

    override fun onCleared() {
        cancelActiveForceLock?.invoke()
        cancelActiveForceLock = null
        repo.stopListeners()
        super.onCleared()
    }

    fun selectPreset(preset: GpsTimeRangePreset) {
        _selectedPreset.value = preset
        _playbackIndex.value = 0
        _isPlaying.value = false
        if (preset != GpsTimeRangePreset.CUSTOM) {
            refreshCloudHistory()
        }
    }

    fun applyCustomRange(startMillis: Long, endMillis: Long) {
        _customStartMillis.value = startMillis.coerceAtMost(endMillis)
        _customEndMillis.value = endMillis.coerceAtLeast(startMillis)
        _selectedPreset.value = GpsTimeRangePreset.CUSTOM
        _playbackIndex.value = 0
        _isPlaying.value = false
        refreshCloudHistory()
    }

    fun selectStaffFilter(staffId: String?) {
        _selectedStaffFilterId.value = staffId
        _playbackIndex.value = 0
        _isPlaying.value = false
    }

    fun refreshCloudHistory() {
        viewModelScope.launch {
            _isRefreshingCloud.value = true
            val (start, end) = timeWindow.value
            val pulled = repo.pullLocationsFromCloud(isAdminOrForester, start, end, _selectedStaffFilterId.value)
            _isRefreshingCloud.value = false
            if (pulled > 0) {
                _statusMessage.value = "ક્લાઉડમાંથી $pulled GPS પોઈન્ટ્સ લોડ થયા."
            }
        }
    }

    fun togglePlayPause() {
        val total = filteredLocations.value.size
        if (total < 2) {
            _statusMessage.value = "પ્લેબેક માટે ઓછામાં ઓછા 2 GPS પોઈન્ટ્સ જરૂરી છે."
            return
        }
        if (_playbackIndex.value >= total - 1) _playbackIndex.value = 0
        _isPlaying.value = !_isPlaying.value
    }

    fun cyclePlaybackSpeed() {
        _playbackSpeed.value = when (_playbackSpeed.value) {
            1 -> 2
            2 -> 5
            else -> 1
        }
    }

    fun setPlaybackIndex(idx: Int) {
        _playbackIndex.value = idx.coerceIn(0, (filteredLocations.value.size - 1).coerceAtLeast(0))
    }

    fun enableTrackingWithConsent() {
        val ctx = getApplication<Application>()
        StaffGpsTrackingPrefs.updateIdentity(
            context = ctx,
            ownerUid = currentUserId,
            staffId = staffIdKey,
            staffName = staffName.ifBlank { "વન સ્ટાફ" },
            designation = designation.ifBlank { if (isAdminOrForester) "વનપાલ (Forester)" else "વન રક્ષક" },
            beatId = assignedBeat.ifBlank { "ખોડિયાર રાઉન્ડ" },
            routeColorHex = StaffGpsAnalyticsEngine.pickRouteColorHex(staffIdKey)
        )
        StaffGpsTrackingPrefs.setConsentAndTracking(ctx, consentGiven = true, trackingEnabled = true)
        _consentGiven.value = true
        _trackingEnabled.value = true
        StaffGpsTrackingService.start(ctx)
        viewModelScope.launch {
            repo.recordConsentAuditLog(
                ownerUid = currentUserId,
                actorName = staffName,
                actorRole = designation,
                enabled = true,
                note = "સ્ટાફે સંમતિ સાથે 24x7 GPS ટ્રેકિંગ શરૂ કર્યું."
            )
        }
        _statusMessage.value = "24x7 GPS ટ્રેકિંગ સક્રિય થયું."
    }

    fun pauseTracking() {
        val ctx = getApplication<Application>()
        StaffGpsTrackingPrefs.setTrackingEnabled(ctx, false)
        _trackingEnabled.value = false
        StaffGpsTrackingService.stop(ctx)
        viewModelScope.launch {
            repo.recordConsentAuditLog(
                ownerUid = currentUserId,
                actorName = staffName,
                actorRole = designation,
                enabled = false,
                note = "સ્ટાફે GPS ટ્રેકિંગ થોભાવ્યું."
            )
        }
        _statusMessage.value = "GPS ટ્રેકિંગ થોભાવવામાં આવ્યું છે."
    }

    fun syncNow() {
        repo.triggerImmediateSync()
        refreshCloudHistory()
        _statusMessage.value = "સિંક કતારમાં મૂકવામાં આવી છે."
    }

    fun forceGpsLock() {
        if (_isForcingGpsLock.value) return
        val ctx = getApplication<Application>()
        if (!StaffGpsTrackingService.hasForegroundLocationPermission(ctx)) {
            _statusMessage.value = "ચોક્કસ લોકેશન માટે પહેલા લોકેશન પરવાનગી મંજૂર કરો."
            return
        }
        if (!StaffGpsTrackingService.isLocationProviderEnabled(ctx)) {
            _statusMessage.value = "GPS બંધ છે — કૃપા કરીને મોબાઇલ લોકેશન ચાલુ કરો."
            return
        }
        _isForcingGpsLock.value = true
        _forceLockProgressText.value = "સેટેલાઇટ લોક શોધી રહ્યું છે..."
        cancelActiveForceLock = StaffGpsTrackingService.acquireHighAccuracyFix(
            context = ctx,
            onProgress = { count, bestAcc ->
                val accTxt = if (bestAcc != null && bestAcc < 900f) "±${bestAcc.toInt()}m" else "..."
                _forceLockProgressText.value = "રીડિંગ $count/5 • શ્રેષ્ઠ $accTxt"
            },
            onResult = { bestLoc, src ->
                cancelActiveForceLock = null
                _isForcingGpsLock.value = false
                _forceLockProgressText.value = ""
                if (bestLoc == null) {
                    _statusMessage.value = "સેટેલાઇટ સિગ્નલ મળ્યું નથી — ખુલ્લા આકાશમાં ફરી પ્રયાસ કરો."
                    return@acquireHighAccuracyFix
                }
                _signalSource.value = src
                viewModelScope.launch {
                    val saved = StaffGpsTrackingService.persistFixToLocalStore(
                        context = ctx,
                        loc = bestLoc,
                        isTrackingActive = _trackingEnabled.value
                    )
                    com.example.service.StaffGpsSyncWorker.enqueueOneTime(ctx)
                    val tierTxt = StaffGpsAnalyticsEngine.accuracyTierBadgeText(saved.accuracy)
                    _statusMessage.value = "ચોક્કસ લોકેશન અપડેટ: $tierTxt ($src)"
                }
            }
        )
    }

    fun setPowerMode(mode: com.example.service.SmartGpsPowerMode) {
        val ctx = getApplication<Application>()
        StaffGpsTrackingPrefs.setPowerMode(ctx, mode)
        _powerMode.value = mode
        if (_trackingEnabled.value) {
            StaffGpsTrackingService.refreshConfig(ctx)
        }
        _statusMessage.value = "પાવર મોડ બદલાયો: ${mode.shortLabelGu}"
    }

    fun setAutoLowBatteryEco(enabled: Boolean) {
        val ctx = getApplication<Application>()
        StaffGpsTrackingPrefs.setAutoLowBatteryEco(ctx, enabled)
        _autoLowBatteryEco.value = enabled
    }

    fun setPassiveSmartFallback(enabled: Boolean) {
        val ctx = getApplication<Application>()
        StaffGpsTrackingPrefs.setPassiveSmartFallback(ctx, enabled)
        _passiveSmartFallback.value = enabled
    }

    fun refreshLocalPrefs() {
        val p = StaffGpsTrackingPrefs.read(getApplication())
        _trackingEnabled.value = p.trackingEnabled
        _consentGiven.value = p.consentGiven
        _lastAlertReason.value = p.lastAlertReason
        _powerMode.value = p.powerMode
        _autoLowBatteryEco.value = p.autoLowBatteryEco
        _passiveSmartFallback.value = p.passiveSmartFallback
        if (p.lastSignalSource.isNotBlank()) {
            _signalSource.value = p.lastSignalSource
        }
    }

    fun saveAdminConfig(intervalSec: Int, minDistMeters: Float, hourIst: Int, minuteIst: Int) {
        viewModelScope.launch {
            val res = repo.saveTrackingConfig(intervalSec, minDistMeters, hourIst, minuteIst, staffName)
            _statusMessage.value = if (res.isSuccess) "ટ્રેકિંગ સેટિંગ્સ સાચવાયા."
            else "સેટિંગ્સ લોકલ સાચવાયા (ક્લાઉડ ઓફલાઇન)."
        }
    }

    fun generateManualReport(
        scope: String,
        staffId: String,
        targetName: String,
        targetDesignation: String,
        beatId: String,
        startMillis: Long,
        endMillis: Long,
        onReady: (GpsDailyReportEntity, List<StaffGpsLocationEntity>) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            repo.pullLocationsFromCloud(isAdminOrForester, startMillis, endMillis, if (scope == "TEAM") null else staffId)
            val pair = repo.generateAndSaveReport(
                ownerUid = currentUserId,
                scope = scope,
                staffId = staffId,
                staffName = targetName,
                designation = targetDesignation,
                beatId = beatId,
                startMillis = startMillis,
                endMillis = endMillis,
                boundaries = boundaries.value,
                generatedBy = staffName
            )
            _lastGeneratedPair.value = pair
            _statusMessage.value = "રિપોર્ટ તૈયાર થયો (${pair.first.totalRecords} રેકોર્ડ્સ)."
            onReady(pair.first, pair.second)
        }
    }

    fun clearMessage() { _statusMessage.value = null }

    class Factory(
        private val app: Application,
        private val currentUserId: String,
        private val staffName: String,
        private val designation: String,
        private val assignedBeat: String,
        private val isAdminOrForester: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StaffGpsViewModel(app, currentUserId, staffName, designation, assignedBeat, isAdminOrForester) as T
        }
    }
}
