package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.KhodiyarDatabase
import com.example.data.local.StaffGpsLocationEntity
import com.example.data.local.StaffGpsStatusEntity
import com.example.util.StaffGpsAnalyticsEngine
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import android.os.Handler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 24x7 Foreground Location Service for Khodiyar Round staff GPS tracking.
 * Persists every fix to Room first (offline-safe), applies drift filtering, updates
 * local staff beacon status, and enqueues batched WorkManager Firestore uploads.
 */
class StaffGpsTrackingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var fusedClient: FusedLocationProviderClient
    private var locationCallback: LocationCallback? = null
    private var isReceiverRegistered = false
    private var lastSavedTimestamp = 0L
    private val warmupSamples = mutableListOf<Location>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var warmupFlushRunnable: Runnable? = null

    private val providerChangedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == LocationManager.PROVIDERS_CHANGED_ACTION) {
                val enabled = isLocationProviderEnabled(this@StaffGpsTrackingService)
                if (!enabled) {
                    StaffGpsTrackingPrefs.setLastAlertReason(
                        this@StaffGpsTrackingService,
                        "GPS બંધ છે — કૃપા કરીને લોકેશન ચાલુ કરો"
                    )
                    updateNotification("GPS બંધ છે • લોકેશન ચાલુ કરો")
                    updateHealthBeacon(isActive = false, permissionState = "GPS_OFF")
                } else {
                    StaffGpsTrackingPrefs.setLastAlertReason(this@StaffGpsTrackingService, "")
                    updateNotification("Khodiyar Round GPS Tracking Active")
                    updateHealthBeacon(isActive = true, permissionState = currentPermissionState(this@StaffGpsTrackingService))
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        ensureNotificationChannel()
        runCatching {
            val filter = IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(providerChangedReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(providerChangedReceiver, filter)
            }
            isReceiverRegistered = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTrackingUpdates()
                StaffGpsTrackingPrefs.setTrackingEnabled(this, false)
                updateHealthBeacon(isActive = false, permissionState = currentPermissionState(this))
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REFRESH_CONFIG -> {
                startForegroundSafe("Khodiyar Round GPS Tracking Active")
                restartLocationUpdates()
                return START_STICKY
            }
            else -> {
                val prefs = StaffGpsTrackingPrefs.read(this)
                if (!prefs.consentGiven || !prefs.trackingEnabled) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!hasForegroundLocationPermission(this)) {
                    StaffGpsTrackingPrefs.setLastAlertReason(
                        this,
                        "લોકેશન પરવાનગી રદ કરવામાં આવી છે"
                    )
                    updateHealthBeacon(isActive = false, permissionState = "DENIED")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundSafe("Khodiyar Round GPS Tracking Active")
                restartLocationUpdates()
                StaffGpsSyncWorker.enqueuePeriodic(this)
                StaffGpsDailyReportWorker.enqueuePeriodic(this)
                return START_STICKY
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopTrackingUpdates()
        if (isReceiverRegistered) {
            runCatching { unregisterReceiver(providerChangedReceiver) }
            isReceiverRegistered = false
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundSafe(statusText: String) {
        val notification = buildNotification(statusText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private var passiveListener: android.location.LocationListener? = null
    private var stationarySinceMs = 0L
    private var isCurrentlyInStationarySleep = false
    private var syncBackoffFailures = 0
    private var nextAllowedSyncAttemptMs = 0L

    private fun restartLocationUpdates() {
        stopTrackingUpdates()
        if (!hasForegroundLocationPermission(this)) return

        val prefs = StaffGpsTrackingPrefs.read(this)
        // Auto Low-Battery Protection (<= 15%)
        val batt = readBatteryLevel(applicationContext)
        val effectiveMode = if (prefs.autoLowBatteryEco && batt in 1..15 && prefs.powerMode != SmartGpsPowerMode.PASSIVE) {
            if (prefs.powerMode != SmartGpsPowerMode.ULTRA_ECO) {
                StaffGpsTrackingPrefs.setPowerMode(applicationContext, SmartGpsPowerMode.ULTRA_ECO)
                StaffGpsTrackingPrefs.setLastAlertReason(applicationContext, "બેટરી ≤15%: ઓટો અલ્ટ્રા બેટરી સેવર સક્રિય થયો")
            }
            SmartGpsPowerMode.ULTRA_ECO
        } else {
            prefs.powerMode
        }

        if (effectiveMode == SmartGpsPowerMode.PASSIVE) {
            // Zero-battery shared GPS via LocationManager.PASSIVE_PROVIDER + PRIORITY_PASSIVE
            val lm = getSystemService(LocationManager::class.java)
            val listener = android.location.LocationListener { loc ->
                handleNewLocation(loc, sourceOverride = "પેસિવ (Google/સિસ્ટમ કેશ)")
            }
            passiveListener = listener
            runCatching {
                lm?.requestLocationUpdates(
                    LocationManager.PASSIVE_PROVIDER,
                    60_000L,
                    0f,
                    listener,
                    Looper.getMainLooper()
                )
            }
            val passiveReq = LocationRequest.Builder(Priority.PRIORITY_PASSIVE, 120_000L)
                .setMinUpdateIntervalMillis(60_000L)
                .setMaxUpdateAgeMillis(120_000L)
                .build()
            val cb = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    result.lastLocation?.let {
                        handleNewLocation(it, sourceOverride = "પેસિવ (Google/સિસ્ટમ કેશ)")
                    }
                }
            }
            locationCallback = cb
            try {
                fusedClient.requestLocationUpdates(passiveReq, cb, Looper.getMainLooper())
            } catch (_: SecurityException) {
                stopSelf()
            }
            updateNotification("પેસિવ મોડ સક્રિય (Zero Battery)")
            return
        }

        val intervalMs = when {
            effectiveMode == SmartGpsPowerMode.ULTRA_ECO && isCurrentlyInStationarySleep -> 210_000L // 3.5 min
            effectiveMode == SmartGpsPowerMode.ULTRA_ECO -> 60_000L
            effectiveMode == SmartGpsPowerMode.BALANCED -> 35_000L
            else -> prefs.intervalMs.coerceAtLeast(10_000L)
        }
        val priority = when (effectiveMode) {
            SmartGpsPowerMode.HIGH_ACCURACY -> Priority.PRIORITY_HIGH_ACCURACY
            SmartGpsPowerMode.BALANCED -> Priority.PRIORITY_BALANCED_POWER_ACCURACY
            SmartGpsPowerMode.ULTRA_ECO -> if (isCurrentlyInStationarySleep) Priority.PRIORITY_LOW_POWER else Priority.PRIORITY_BALANCED_POWER_ACCURACY
            SmartGpsPowerMode.PASSIVE -> Priority.PRIORITY_PASSIVE
        }

        val request = LocationRequest.Builder(priority, intervalMs)
            .setMinUpdateIntervalMillis(minOf(15_000L, intervalMs / 2L).coerceAtLeast(5_000L))
            .setMinUpdateDistanceMeters(0f) // Keep heartbeat even when stationary
            .setMaxUpdateAgeMillis(if (effectiveMode == SmartGpsPowerMode.HIGH_ACCURACY) 0L else 15_000L)
            .setWaitForAccurateLocation(effectiveMode == SmartGpsPowerMode.HIGH_ACCURACY)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val freshBatch = result.locations.filter { isFreshFix(it) }
                if (freshBatch.isEmpty()) return
                enqueueWarmupSamples(freshBatch)
            }
        }
        locationCallback = callback
        try {
            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
            if (!isLocationProviderEnabled(this)) {
                StaffGpsTrackingPrefs.setLastAlertReason(this, "GPS બંધ છે — કૃપા કરીને લોકેશન ચાલુ કરો")
                updateNotification("GPS બંધ છે • લોકેશન ચાલુ કરો")
            }
        } catch (se: SecurityException) {
            StaffGpsTrackingPrefs.setLastAlertReason(this, "લોકેશન પરવાનગી ખૂટે છે")
            updateHealthBeacon(isActive = false, permissionState = "DENIED")
            stopSelf()
        }
    }

    private fun enqueueWarmupSamples(samples: List<Location>) {
        // Smart Warm-up: gather 3-5 readings over up to 5s and save only the lowest-accuracy (best) point
        synchronized(warmupSamples) {
            warmupSamples.addAll(samples)
            if (warmupSamples.size >= BEST_POINT_MAX_SAMPLES) {
                flushBestWarmupSampleLocked()
                return
            }
            if (warmupFlushRunnable == null) {
                val r = Runnable {
                    synchronized(warmupSamples) {
                        flushBestWarmupSampleLocked()
                    }
                }
                warmupFlushRunnable = r
                mainHandler.postDelayed(r, WARMUP_WINDOW_MS)
            }
        }
    }

    private fun flushBestWarmupSampleLocked() {
        warmupFlushRunnable?.let { mainHandler.removeCallbacks(it) }
        warmupFlushRunnable = null
        if (warmupSamples.isEmpty()) return
        val best = warmupSamples.minByOrNull { if (it.hasAccuracy()) it.accuracy else 999f }
        warmupSamples.clear()
        if (best != null) {
            handleNewLocation(best)
        }
    }

    private fun stopTrackingUpdates() {
        warmupFlushRunnable?.let { mainHandler.removeCallbacks(it) }
        warmupFlushRunnable = null
        synchronized(warmupSamples) { warmupSamples.clear() }
        locationCallback?.let { cb ->
            runCatching { fusedClient.removeLocationUpdates(cb) }
        }
        locationCallback = null
        passiveListener?.let { pl ->
            runCatching { getSystemService(LocationManager::class.java)?.removeUpdates(pl) }
        }
        passiveListener = null
    }

    private fun handleNewLocation(loc: Location, sourceOverride: String? = null) {
        val prefs = StaffGpsTrackingPrefs.read(this)
        if (!prefs.consentGiven || !prefs.trackingEnabled) return

        val now = if (loc.time > 0L) loc.time else System.currentTimeMillis()
        if (now - lastSavedTimestamp < 10_000L) return
        lastSavedTimestamp = now

        val speedKmh = if (loc.hasSpeed()) loc.speed * 3.6f else 0f
        if (prefs.powerMode == SmartGpsPowerMode.ULTRA_ECO) {
            if (speedKmh < 0.5f) {
                if (stationarySinceMs == 0L) stationarySinceMs = now
                if (!isCurrentlyInStationarySleep && (now - stationarySinceMs) > 120_000L) {
                    isCurrentlyInStationarySleep = true
                    mainHandler.post { restartLocationUpdates() }
                }
            } else {
                stationarySinceMs = 0L
                if (isCurrentlyInStationarySleep) {
                    isCurrentlyInStationarySleep = false
                    mainHandler.post { restartLocationUpdates() }
                }
            }
        }

        val accuracy = if (loc.hasAccuracy()) loc.accuracy else 999f
        val signalSource = sourceOverride ?: StaffGpsAnalyticsEngine.resolveSignalSource(loc.provider, accuracy)
        StaffGpsTrackingPrefs.setLastSignalSource(applicationContext, signalSource)

        serviceScope.launch {
            val saved = persistFixToLocalStore(applicationContext, loc, isTrackingActive = true)
            StaffGpsTrackingPrefs.setLastAlertReason(applicationContext, "")

            // Auto low-battery check during runtime
            if (prefs.autoLowBatteryEco && saved.batteryLevel in 1..15 && prefs.powerMode != SmartGpsPowerMode.ULTRA_ECO && prefs.powerMode != SmartGpsPowerMode.PASSIVE) {
                StaffGpsTrackingPrefs.setPowerMode(applicationContext, SmartGpsPowerMode.ULTRA_ECO)
                StaffGpsTrackingPrefs.setLastAlertReason(applicationContext, "બેટરી ≤15%: ઓટો અલ્ટ્રા બેટરી સેવર સક્રિય")
                mainHandler.post { restartLocationUpdates() }
            }

            val statusLabel = when {
                saved.isDriftFiltered -> "નબળું સિગ્નલ"
                prefs.powerMode == SmartGpsPowerMode.PASSIVE -> "પેસિવ"
                isCurrentlyInStationarySleep -> "સ્ટેશનરી સ્લીપ"
                else -> "સક્રિય"
            }
            val statusSub = "$statusLabel • ±${saved.accuracy.toInt()}m • બેટરી ${if (saved.batteryLevel >= 0) "${saved.batteryLevel}%" else "—"}"
            updateNotification(statusSub)

            // Batch network sync + exponential backoff on offline
            val nowWall = System.currentTimeMillis()
            val net = readNetworkStatus(applicationContext)
            if (net == "OFFLINE") {
                syncBackoffFailures = (syncBackoffFailures + 1).coerceAtMost(6)
                val backoffMs = (30_000L shl syncBackoffFailures).coerceAtMost(15 * 60_000L)
                nextAllowedSyncAttemptMs = nowWall + backoffMs
                return@launch
            } else if (nowWall < nextAllowedSyncAttemptMs) {
                return@launch
            } else {
                syncBackoffFailures = 0
            }

            val dao = KhodiyarDatabase.getInstance(applicationContext).staffGpsDao()
            val shouldFlushBatch = if (prefs.powerMode == SmartGpsPowerMode.ULTRA_ECO) {
                val pendingCount = dao.getUnsyncedLocations(saved.ownerUid, 25).size
                val elapsed = nowWall - prefs.lastBatchSyncMs
                elapsed >= 10 * 60_000L || pendingCount >= 20
            } else {
                true
            }
            if (shouldFlushBatch) {
                StaffGpsTrackingPrefs.setLastBatchSyncMs(applicationContext, nowWall)
                StaffGpsSyncWorker.enqueueOneTime(applicationContext)
            }
        }
    }

    private fun updateHealthBeacon(isActive: Boolean, permissionState: String) {
        val prefs = StaffGpsTrackingPrefs.read(this)
        val staffId = prefs.staffId.ifBlank { prefs.ownerUid.ifBlank { return } }
        serviceScope.launch {
            val dao = KhodiyarDatabase.getInstance(applicationContext).staffGpsDao()
            val prev = dao.getStatusByStaff(staffId)
            dao.upsertStatus(
                (prev ?: StaffGpsStatusEntity(
                    staffId = staffId,
                    ownerUid = prefs.ownerUid.ifBlank { staffId },
                    staffName = prefs.staffName.ifBlank { "વન સ્ટાફ" },
                    designation = prefs.designation.ifBlank { "વન રક્ષક" },
                    beatId = prefs.beatId.ifBlank { "ખોડિયાર રાઉન્ડ" },
                    deviceId = prefs.deviceId,
                    routeColorHex = prefs.routeColorHex
                )).copy(
                    isTrackingActive = isActive,
                    consentGiven = prefs.consentGiven,
                    batteryLevel = readBatteryLevel(applicationContext),
                    networkStatus = readNetworkStatus(applicationContext),
                    permissionState = permissionState,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            StaffGpsSyncWorker.enqueueOneTime(applicationContext)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Khodiyar Round GPS Tracking",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "સતત 24x7 સ્ટાફ GPS ટ્રેકિંગ અને સુરક્ષા નોટિફિકેશન"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(subText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            this,
            1001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Khodiyar Round GPS Tracking Active")
            .setContentText(subText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPi)
            .build()
    }

    private fun updateNotification(subText: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID, buildNotification(subText))
    }

    companion object {
        const val CHANNEL_ID = "khodiyar_gps_tracking_channel"
        const val NOTIFICATION_ID = 4401
        const val ACTION_START = "com.example.action.STAFF_GPS_START"
        const val ACTION_STOP = "com.example.action.STAFF_GPS_STOP"
        const val ACTION_REFRESH_CONFIG = "com.example.action.STAFF_GPS_REFRESH_CONFIG"
        const val WARMUP_WINDOW_MS = 5_000L
        const val FORCE_LOCK_TIMEOUT_MS = 20_000L
        const val BEST_POINT_MAX_SAMPLES = 5

        fun isFreshFix(loc: Location): Boolean {
            val ageMs = System.currentTimeMillis() - loc.time
            return loc.time <= 0L || ageMs <= FORCE_LOCK_TIMEOUT_MS
        }

        suspend fun persistFixToLocalStore(
            context: Context,
            loc: Location,
            isTrackingActive: Boolean
        ): StaffGpsLocationEntity = kotlinx.coroutines.withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            val prefs = StaffGpsTrackingPrefs.read(appCtx)
            val now = if (loc.time > 0L) loc.time else System.currentTimeMillis()
            val accuracy = if (loc.hasAccuracy()) loc.accuracy else 999f
            val speed = if (loc.hasSpeed()) loc.speed else 0f
            val heading = if (loc.hasBearing()) loc.bearing else 0f
            val altitude = if (loc.hasAltitude()) loc.altitude else 0.0
            val isDrift = StaffGpsAnalyticsEngine.isDriftPoint(accuracy, speed)
            val battery = readBatteryLevel(appCtx)
            val network = readNetworkStatus(appCtx)
            val staffId = prefs.staffId.ifBlank { prefs.ownerUid.ifBlank { "STAFF_LOCAL" } }
            val uniqueId = "${staffId}_${now}_${UUID.randomUUID().toString().take(8)}"

            val entity = StaffGpsLocationEntity(
                uniqueLocationId = uniqueId,
                ownerUid = prefs.ownerUid.ifBlank { staffId },
                staffId = staffId,
                staffName = prefs.staffName.ifBlank { "વન સ્ટાફ" },
                designation = prefs.designation.ifBlank { "વનરક્ષક" },
                beatId = prefs.beatId.ifBlank { "ખોડિયાર રાઉન્ડ" },
                deviceId = prefs.deviceId,
                latitude = loc.latitude,
                longitude = loc.longitude,
                accuracy = accuracy,
                speed = speed,
                heading = heading,
                altitude = altitude,
                timestamp = now,
                batteryLevel = battery,
                networkStatus = network,
                syncStatus = "PENDING",
                isDriftFiltered = isDrift
            )
            val dao = KhodiyarDatabase.getInstance(appCtx).staffGpsDao()
            dao.insertLocationIgnoreDuplicate(entity)
            val prevStatus = dao.getStatusByStaff(staffId)
            dao.upsertStatus(
                StaffGpsStatusEntity(
                    staffId = staffId,
                    ownerUid = entity.ownerUid,
                    staffName = entity.staffName,
                    designation = entity.designation,
                    beatId = entity.beatId,
                    deviceId = entity.deviceId,
                    isTrackingActive = isTrackingActive,
                    consentGiven = prefs.consentGiven,
                    latitude = entity.latitude,
                    longitude = entity.longitude,
                    accuracy = entity.accuracy,
                    speed = entity.speed,
                    heading = entity.heading,
                    altitude = entity.altitude,
                    lastLocationAt = now,
                    lastSyncAt = prevStatus?.lastSyncAt ?: 0L,
                    batteryLevel = battery,
                    networkStatus = network,
                    permissionState = currentPermissionState(appCtx),
                    routeColorHex = prefs.routeColorHex,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            val source = StaffGpsAnalyticsEngine.resolveSignalSource(loc.provider, accuracy)
            StaffGpsTrackingPrefs.setLastSignalSource(appCtx, source)
            entity
        }

        /**
         * Executes a 5-second smart GNSS satellite warm-up (with 20s hard timeout),
         * strictly refusing cached fixes (maxUpdateAge = 0, PRIORITY_HIGH_ACCURACY),
         * collecting up to 5 readings and delivering the single lowest-accuracy (best) fix.
         */
        fun acquireHighAccuracyFix(
            context: Context,
            onProgress: (sampleCount: Int, bestAccuracyM: Float?) -> Unit = { _, _ -> },
            onResult: (bestLocation: Location?, signalSource: String) -> Unit
        ): () -> Unit {
            val appCtx = context.applicationContext
            if (!hasForegroundLocationPermission(appCtx) || !isLocationProviderEnabled(appCtx)) {
                onResult(null, "મોબાઈલ નેટવર્ક (ઓછી ચોકસાઈ)")
                return {}
            }
            val client = LocationServices.getFusedLocationProviderClient(appCtx)
            val handler = Handler(Looper.getMainLooper())
            val samples = mutableListOf<Location>()
            var finished = false
            var warmupTimerStarted = false
            var warmupRunnable: Runnable? = null
            var timeoutRunnable: Runnable? = null
            var callback: LocationCallback? = null

            fun finish() {
                if (finished) return
                finished = true
                warmupRunnable?.let { handler.removeCallbacks(it) }
                timeoutRunnable?.let { handler.removeCallbacks(it) }
                callback?.let { cb -> runCatching { client.removeLocationUpdates(cb) } }
                val best = samples.minByOrNull { if (it.hasAccuracy()) it.accuracy else 999f }
                val src = if (best != null) {
                    StaffGpsAnalyticsEngine.resolveSignalSource(best.provider, best.accuracy)
                } else {
                    "મોબાઈલ નેટવર્ક (ઓછી ચોકસાઈ)"
                }
                onResult(best, src)
            }

            val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000L)
                .setMinUpdateIntervalMillis(500L)
                .setMinUpdateDistanceMeters(0f)
                .setMaxUpdateAgeMillis(0L)        // Strictly fresh GNSS readings only
                .setWaitForAccurateLocation(true)
                .setDurationMillis(FORCE_LOCK_TIMEOUT_MS)
                .build()

            val cb = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    if (finished) return
                    val fresh = result.locations.filter { isFreshFix(it) }
                    if (fresh.isEmpty()) return
                    samples.addAll(fresh)
                    val bestAcc = samples.minOfOrNull { if (it.hasAccuracy()) it.accuracy else 999f }
                    onProgress(samples.size, bestAcc)
                    if (samples.size >= BEST_POINT_MAX_SAMPLES) {
                        finish()
                        return
                    }
                    if (!warmupTimerStarted) {
                        warmupTimerStarted = true
                        val r = Runnable { finish() }
                        warmupRunnable = r
                        handler.postDelayed(r, WARMUP_WINDOW_MS)
                    }
                }
            }
            callback = cb

            val tOut = Runnable { finish() }
            timeoutRunnable = tOut
            handler.postDelayed(tOut, FORCE_LOCK_TIMEOUT_MS)

            try {
                client.requestLocationUpdates(req, cb, Looper.getMainLooper())
            } catch (_: SecurityException) {
                finish()
            }

            return { finish() }
        }

        fun start(context: Context) {
            if (!hasForegroundLocationPermission(context)) return
            val intent = Intent(context, StaffGpsTrackingService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, StaffGpsTrackingService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        fun refreshConfig(context: Context) {
            val prefs = StaffGpsTrackingPrefs.read(context)
            if (!prefs.consentGiven || !prefs.trackingEnabled || !hasForegroundLocationPermission(context)) return
            val intent = Intent(context, StaffGpsTrackingService::class.java).apply {
                action = ACTION_REFRESH_CONFIG
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun hasForegroundLocationPermission(context: Context): Boolean {
            return ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
        }

        fun hasBackgroundLocationPermission(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return hasForegroundLocationPermission(context)
            return ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }

        fun isLocationProviderEnabled(context: Context): Boolean {
            val lm = context.getSystemService(LocationManager::class.java) ?: return false
            return runCatching {
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }.getOrDefault(false)
        }

        fun currentPermissionState(context: Context): String {
            if (!isLocationProviderEnabled(context)) return "GPS_OFF"
            if (!hasForegroundLocationPermission(context)) return "DENIED"
            if (!hasBackgroundLocationPermission(context)) return "FOREGROUND_ONLY"
            return "GRANTED_ALL"
        }

        fun readBatteryLevel(context: Context): Int {
            return runCatching {
                val bm = context.getSystemService(BatteryManager::class.java)
                val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                if (pct in 0..100) pct else -1
            }.getOrDefault(-1)
        }

        fun readNetworkStatus(context: Context): String {
            return runCatching {
                val cm = context.getSystemService(ConnectivityManager::class.java) ?: return "OFFLINE"
                val net = cm.activeNetwork ?: return "OFFLINE"
                val caps = cm.getNetworkCapabilities(net) ?: return "OFFLINE"
                when {
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "MOBILE"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
                    else -> "ONLINE"
                }
            }.getOrDefault("OFFLINE")
        }
    }
}
