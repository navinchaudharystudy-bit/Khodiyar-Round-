package com.example.ui.gpspatrol

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.GnssStatus
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.FileProvider
import com.example.data.local.PatrolSessionEntity
import com.example.data.remote.FirebaseSafeAccess
import com.example.data.remote.SafeFirestoreWrite
import com.example.ui.smartgps.ParsedPatrolPoint
import com.example.ui.smartgps.SmartGpsFormatAndExport
import com.example.util.PatrolChartMode
import com.example.util.PatrolStatistics
import com.example.util.PatrolStatisticsEngine
import com.example.util.SmartTrackPoint
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class GpsMapProvider(val label: String) {
    OSM("OSM"),
    GOOGLE("GOOGLE"),
    CARTO("CARTO")
}

enum class GpsMapStyle(val label: String, val guHint: String) {
    SCHEME("SCHEME", "રોડ મેપ"),
    SATELLITE("SATELLITE", "ગિરનાર સેટેલાઈટ"),
    TERRAIN("TERRAIN", "ડુંગર / કોન્ટૂર")
}

enum class GpsTrackColorMode(val labelEn: String, val labelGu: String) {
    SOLID("Solid", "એક જ કલર"),
    SPEED("Speed", "સ્પીડ મુજબ"),
    ELEVATION("Elevation", "ઊંચાઈ મુજબ")
}

enum class GpsExportFormat(val ext: String, val mime: String, val label: String) {
    GPX("gpx", "application/gpx+xml", "GPX"),
    KML("kml", "application/vnd.google-earth.kml+xml", "KML"),
    KMZ("kmz", "application/vnd.google-earth.kmz", "KMZ")
}

enum class GpsSettingsTab(val label: String) {
    RECORDING("Recording"),
    LOCATION("Location"),
    DISPLAY("Display"),
    DATA("Data"),
    PRIVACY("Privacy"),
    ADVANCED("Advanced")
}

enum class GpsMeasurementUnit(val label: String) {
    KM_M("km / m / DMS"),
    MI_FT("mi / ft / DMS"),
    KM_FT("km / ft / Decimal")
}

enum class GpsDistanceUnit(val label: String, val suffix: String) {
    KM("Kilometers (km)", "km"),
    MI("Miles (mi)", "mi")
}

enum class GpsAltitudeUnit(val label: String, val suffix: String) {
    M("Meters (m)", "m"),
    FT("Feet (ft)", "ft")
}

enum class GpsSlopeUnit(val label: String, val suffix: String) {
    DEG("Degrees (°)", "°"),
    PCT("Percent (%)", "%")
}

enum class GpsCoordFormat(val label: String) {
    DMS("D° M' S\""),
    DECIMAL("Decimal (21.486234°)"),
    DMM("D° M.m'")
}

enum class GpsNightMode(val label: String) {
    AUTO("Automatic"),
    DARK("Always Dark"),
    LIGHT("Always Light")
}

enum class GpsAppLanguage(val label: String) {
    SYSTEM("System default"),
    GU("ગુજરાતી"),
    EN("English")
}

enum class GpsPowerAutoMode(
    val shortLabel: String,
    val guHint: String,
    val intervalMs: Long,
    val minDistM: Float
) {
    ACTIVE_HIGH_ACCURACY("Active High-Accuracy", "પગપાળા / ગાઢ જંગલ", 1_500L, 3f),
    BALANCED("Balanced / Normal", "સામાન્ય પેટ્રોલિંગ", 5_000L, 10f),
    POWER_SAVER_PASSIVE("Power Saver / Passive", "લાંબી ડ્યુટી / રાતપાળી", 20_000L, 30f),
    OFF_MANUAL("Off / Manual Only", "માત્ર મેન્યુઅલ", 0L, 0f)
}

enum class GpsRecordProfile(
    val label: String,
    val guHint: String,
    val intervalMs: Long,
    val minDistM: Float
) {
    P_1S_50M("1 sec • 50 m • 10 m • 500 m", "સામાન્ય / સ્ટાન્ડર્ડ", 1_000L, 5f),
    HIGH_ACCURACY("High Accuracy (1 sec • 5 m)", "પગપાળા પેટ્રોલિંગ / બીટ સર્વે માટે", 1_000L, 5f),
    BATTERY_SAVER("Battery Saver (10 sec • 50 m)", "લાંબા નાઈટ પેટ્રોલિંગ માટે", 10_000L, 50f),
    VEHICLE_PATROL("Vehicle Patrol (3 sec • 20 m)", "ગાડી / બાઈક પેટ્રોલિંગ માટે", 3_000L, 20f)
}

data class GpsRecordedPoint(
    val lat: Double,
    val lng: Double,
    val alt: Double = 0.0,
    val speed: Double = 0.0,
    val heading: Float = 0f,
    val accuracy: Float = 0f,
    val timestamp: Long = System.currentTimeMillis()
)

data class GpsActiveTripDraft(
    val beat: String,
    val startedAtMs: Long,
    val points: List<GpsRecordedPoint>,
    val updatedAtMs: Long
)

data class GpsMapDisplaySettings(
    val provider: GpsMapProvider = GpsMapProvider.GOOGLE,
    val style: GpsMapStyle = GpsMapStyle.SATELLITE,
    val navigationMode: Boolean = false,
    val directionalArrows: Boolean = true,
    val showMarkers: Boolean = true,
    val showEndpoints: Boolean = true,
    val showConnections: Boolean = false,
    val trackColorMode: GpsTrackColorMode = GpsTrackColorMode.SOLID
)

data class GpsPatrolMarker(
    val id: String = "mk_${UUID.randomUUID().toString().take(8)}",
    val tripId: String = "",
    val name: String = "Current location",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val elevationM: Double? = null,
    val speedKmh: Double = 0.0,
    val courseDeg: Float = 0f,
    val accuracyM: Float? = null,
    val timestampMs: Long = System.currentTimeMillis(),
    val description: String = "",
    val comment: String = "",
    val maneuver: String = "",
    val emoji: String = "📍",
    val visited: Boolean = true
)

data class GpsTripMeta(
    val tripId: String,
    val customName: String = "",
    val customTime: String = "",
    val description: String = "",
    val comment: String = "",
    val isBinned: Boolean = false,
    val binnedAtMs: Long = 0L,
    val maneuversRemoved: Boolean = false,
    val lastSyncedAtMs: Long = 0L
)

data class GpsPatrolAdvancedSettings(
    // Recording
    val recordProfile: GpsRecordProfile = GpsRecordProfile.P_1S_50M,
    val markStops: Boolean = true,
    val askBeforeEnding: Boolean = true,
    val defaultTrackName: String = "GPS પેટ્રોલિંગ • તારીખ",
    // Location & Auto GPS Mode
    val gpsPowerMode: GpsPowerAutoMode = GpsPowerAutoMode.BALANCED,
    val locationSource: String = "This device",
    val useCompass: Boolean = true,
    val altitudeBaseline: String = "WGS84 (default)",
    val altitudeCorrectionM: Double = 0.0,
    val gpsTimeCorrectionSec: Int = 0,
    val handlingGpsIssuesEnabled: Boolean = true,
    val gpsIssueHandling: String = "ઓટો-રીકનેક્ટ અને સ્મૂથિંગ",
    // Display & Units
    val measurementUnit: GpsMeasurementUnit = GpsMeasurementUnit.KM_M,
    val distanceUnit: GpsDistanceUnit = GpsDistanceUnit.KM,
    val altitudeUnit: GpsAltitudeUnit = GpsAltitudeUnit.M,
    val slopeUnit: GpsSlopeUnit = GpsSlopeUnit.DEG,
    val coordFormat: GpsCoordFormat = GpsCoordFormat.DECIMAL,
    val defaultChartAxis: PatrolChartMode = PatrolChartMode.DISTANCE,
    val showZoomButtons: Boolean = true,
    val showMyLocationButton: Boolean = true,
    val followMyLocation: Boolean = true,
    val showTrafficLight: Boolean = true,
    val showStatusPanel: Boolean = true,
    val autoHideControls: Boolean = false,
    val keepScreenOn: Boolean = true,
    // Appearance
    val nightMode: GpsNightMode = GpsNightMode.AUTO,
    val appLanguage: GpsAppLanguage = GpsAppLanguage.GU,
    val showForestPatrolStats: Boolean = true,
    // Data
    val backupFolderLabel: String = "Internal/KhodiyarGpsBackups",
    val exportExtendedData: Boolean = true,
    // Privacy
    val usageStatistics: Boolean = false,
    val crashReports: Boolean = true,
    val diagnostics: Boolean = true
)

data class GnssLiveInfo(
    val usedSatellites: Int = 0,
    val visibleSatellites: Int = 0
)

data class GpsGuideState(
    val tripId: String,
    val tripName: String,
    val points: List<ParsedPatrolPoint>,
    val reversed: Boolean = false
)

/**
 * Offline-first local persistence store for GPS પેટ્રોલિંગ (Geo-Tracker style).
 * Keeps markers, trip metadata/bin, map layers, and 6-tab settings safely in local storage
 * without altering existing Room tables or Firebase collections (`khodiyarroundfieldapp`).
 */
object GpsPatrolLocalStore {
    private const val PREFS_NAME = "gps_patrol_geotracker_store"
    private const val KEY_DISPLAY = "map_display_json"
    private const val KEY_ADVANCED = "advanced_settings_json"
    private const val KEY_MARKERS = "markers_json"
    private const val KEY_TRIP_META = "trip_meta_json"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadDisplaySettings(context: Context): GpsMapDisplaySettings {
        val raw = prefs(context).getString(KEY_DISPLAY, null).orEmpty()
        if (raw.isBlank()) return GpsMapDisplaySettings()
        return runCatching {
            val o = JSONObject(raw)
            GpsMapDisplaySettings(
                provider = GpsMapProvider.entries.firstOrNull { it.name == o.optString("provider") } ?: GpsMapProvider.GOOGLE,
                style = GpsMapStyle.entries.firstOrNull { it.name == o.optString("style") } ?: GpsMapStyle.SATELLITE,
                navigationMode = o.optBoolean("navigationMode", false),
                directionalArrows = o.optBoolean("directionalArrows", true),
                showMarkers = o.optBoolean("showMarkers", true),
                showEndpoints = o.optBoolean("showEndpoints", true),
                showConnections = o.optBoolean("showConnections", false),
                trackColorMode = GpsTrackColorMode.entries.firstOrNull { it.name == o.optString("trackColorMode") } ?: GpsTrackColorMode.SOLID
            )
        }.getOrDefault(GpsMapDisplaySettings())
    }

    fun saveDisplaySettings(context: Context, s: GpsMapDisplaySettings) {
        val o = JSONObject().apply {
            put("provider", s.provider.name)
            put("style", s.style.name)
            put("navigationMode", s.navigationMode)
            put("directionalArrows", s.directionalArrows)
            put("showMarkers", s.showMarkers)
            put("showEndpoints", s.showEndpoints)
            put("showConnections", s.showConnections)
            put("trackColorMode", s.trackColorMode.name)
        }
        prefs(context).edit().putString(KEY_DISPLAY, o.toString()).apply()
    }

    fun loadAdvancedSettings(context: Context): GpsPatrolAdvancedSettings {
        val raw = prefs(context).getString(KEY_ADVANCED, null).orEmpty()
        if (raw.isBlank()) return GpsPatrolAdvancedSettings()
        return runCatching {
            val o = JSONObject(raw)
            GpsPatrolAdvancedSettings(
                recordProfile = GpsRecordProfile.entries.firstOrNull { it.name == o.optString("recordProfile") } ?: GpsRecordProfile.P_1S_50M,
                markStops = o.optBoolean("markStops", true),
                askBeforeEnding = o.optBoolean("askBeforeEnding", true),
                defaultTrackName = o.optString("defaultTrackName", "GPS પેટ્રોલિંગ • તારીખ").ifBlank { "GPS પેટ્રોલિંગ • તારીખ" },
                gpsPowerMode = GpsPowerAutoMode.entries.firstOrNull { it.name == o.optString("gpsPowerMode") } ?: GpsPowerAutoMode.BALANCED,
                locationSource = o.optString("locationSource", "This device").ifBlank { "This device" },
                useCompass = o.optBoolean("useCompass", true),
                altitudeBaseline = o.optString("altitudeBaseline", "WGS84 (default)").ifBlank { "WGS84 (default)" },
                altitudeCorrectionM = o.optDouble("altitudeCorrectionM", 0.0),
                gpsTimeCorrectionSec = o.optInt("gpsTimeCorrectionSec", 0),
                handlingGpsIssuesEnabled = o.optBoolean("handlingGpsIssuesEnabled", true),
                gpsIssueHandling = o.optString("gpsIssueHandling", "ઓટો-રીકનેક્ટ અને સ્મૂથિંગ"),
                measurementUnit = GpsMeasurementUnit.entries.firstOrNull { it.name == o.optString("measurementUnit") } ?: GpsMeasurementUnit.KM_M,
                distanceUnit = GpsDistanceUnit.entries.firstOrNull { it.name == o.optString("distanceUnit") } ?: GpsDistanceUnit.KM,
                altitudeUnit = GpsAltitudeUnit.entries.firstOrNull { it.name == o.optString("altitudeUnit") } ?: GpsAltitudeUnit.M,
                slopeUnit = GpsSlopeUnit.entries.firstOrNull { it.name == o.optString("slopeUnit") } ?: GpsSlopeUnit.DEG,
                coordFormat = GpsCoordFormat.entries.firstOrNull { it.name == o.optString("coordFormat") } ?: GpsCoordFormat.DECIMAL,
                defaultChartAxis = PatrolChartMode.entries.firstOrNull { it.name == o.optString("defaultChartAxis") } ?: PatrolChartMode.DISTANCE,
                showZoomButtons = o.optBoolean("showZoomButtons", true),
                showMyLocationButton = o.optBoolean("showMyLocationButton", true),
                followMyLocation = o.optBoolean("followMyLocation", true),
                showTrafficLight = o.optBoolean("showTrafficLight", true),
                showStatusPanel = o.optBoolean("showStatusPanel", true),
                autoHideControls = o.optBoolean("autoHideControls", false),
                keepScreenOn = o.optBoolean("keepScreenOn", true),
                nightMode = GpsNightMode.entries.firstOrNull { it.name == o.optString("nightMode") } ?: GpsNightMode.AUTO,
                appLanguage = GpsAppLanguage.entries.firstOrNull { it.name == o.optString("appLanguage") } ?: GpsAppLanguage.GU,
                showForestPatrolStats = o.optBoolean("showForestPatrolStats", true),
                backupFolderLabel = o.optString("backupFolderLabel", "Internal/KhodiyarGpsBackups"),
                exportExtendedData = o.optBoolean("exportExtendedData", true),
                usageStatistics = o.optBoolean("usageStatistics", false),
                crashReports = o.optBoolean("crashReports", true),
                diagnostics = o.optBoolean("diagnostics", true)
            )
        }.getOrDefault(GpsPatrolAdvancedSettings())
    }

    fun saveAdvancedSettings(context: Context, s: GpsPatrolAdvancedSettings) {
        val o = JSONObject().apply {
            put("recordProfile", s.recordProfile.name)
            put("markStops", s.markStops)
            put("askBeforeEnding", s.askBeforeEnding)
            put("defaultTrackName", s.defaultTrackName)
            put("gpsPowerMode", s.gpsPowerMode.name)
            put("locationSource", s.locationSource)
            put("useCompass", s.useCompass)
            put("altitudeBaseline", s.altitudeBaseline)
            put("altitudeCorrectionM", s.altitudeCorrectionM)
            put("gpsTimeCorrectionSec", s.gpsTimeCorrectionSec)
            put("handlingGpsIssuesEnabled", s.handlingGpsIssuesEnabled)
            put("gpsIssueHandling", s.gpsIssueHandling)
            put("measurementUnit", s.measurementUnit.name)
            put("distanceUnit", s.distanceUnit.name)
            put("altitudeUnit", s.altitudeUnit.name)
            put("slopeUnit", s.slopeUnit.name)
            put("coordFormat", s.coordFormat.name)
            put("defaultChartAxis", s.defaultChartAxis.name)
            put("showZoomButtons", s.showZoomButtons)
            put("showMyLocationButton", s.showMyLocationButton)
            put("followMyLocation", s.followMyLocation)
            put("showTrafficLight", s.showTrafficLight)
            put("showStatusPanel", s.showStatusPanel)
            put("autoHideControls", s.autoHideControls)
            put("keepScreenOn", s.keepScreenOn)
            put("nightMode", s.nightMode.name)
            put("appLanguage", s.appLanguage.name)
            put("showForestPatrolStats", s.showForestPatrolStats)
            put("backupFolderLabel", s.backupFolderLabel)
            put("exportExtendedData", s.exportExtendedData)
            put("usageStatistics", s.usageStatistics)
            put("crashReports", s.crashReports)
            put("diagnostics", s.diagnostics)
        }
        prefs(context).edit().putString(KEY_ADVANCED, o.toString()).apply()
    }

    private const val KEY_ACTIVE_DRAFT = "active_trip_draft_json"

    fun saveActiveTripDraft(context: Context, draft: GpsActiveTripDraft) {
        val ptsArr = JSONArray()
        draft.points.forEach { p ->
            ptsArr.put(
                JSONObject().apply {
                    put("lat", p.lat)
                    put("lng", p.lng)
                    put("alt", p.alt)
                    put("speed", p.speed)
                    put("heading", p.heading.toDouble())
                    put("accuracy", p.accuracy.toDouble())
                    put("timestamp", p.timestamp)
                }
            )
        }
        val root = JSONObject().apply {
            put("beat", draft.beat)
            put("startedAtMs", draft.startedAtMs)
            put("updatedAtMs", draft.updatedAtMs)
            put("points", ptsArr)
        }
        prefs(context).edit().putString(KEY_ACTIVE_DRAFT, root.toString()).apply()
    }

    fun loadActiveTripDraft(context: Context): GpsActiveTripDraft? {
        val raw = prefs(context).getString(KEY_ACTIVE_DRAFT, null).orEmpty()
        if (raw.isBlank()) return null
        return runCatching {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("points") ?: return null
            val pts = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val lat = o.optDouble("lat", 0.0)
                    val lng = o.optDouble("lng", 0.0)
                    if (lat != 0.0 && lng != 0.0) {
                        add(
                            GpsRecordedPoint(
                                lat = lat,
                                lng = lng,
                                alt = o.optDouble("alt", 0.0),
                                speed = o.optDouble("speed", 0.0),
                                heading = o.optDouble("heading", 0.0).toFloat(),
                                accuracy = o.optDouble("accuracy", 0.0).toFloat(),
                                timestamp = o.optLong("timestamp", 0L)
                            )
                        )
                    }
                }
            }
            if (pts.isEmpty()) null
            else GpsActiveTripDraft(
                beat = root.optString("beat", ""),
                startedAtMs = root.optLong("startedAtMs", System.currentTimeMillis()),
                points = pts,
                updatedAtMs = root.optLong("updatedAtMs", System.currentTimeMillis())
            )
        }.getOrNull()
    }

    fun clearActiveTripDraft(context: Context) {
        prefs(context).edit().remove(KEY_ACTIVE_DRAFT).apply()
    }

    fun loadMarkers(context: Context): List<GpsPatrolMarker> {
        val raw = prefs(context).getString(KEY_MARKERS, "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        GpsPatrolMarker(
                            id = o.optString("id", "mk_$i"),
                            tripId = o.optString("tripId"),
                            name = o.optString("name", "Current location"),
                            lat = o.optDouble("lat", 0.0),
                            lng = o.optDouble("lng", 0.0),
                            elevationM = if (o.has("elevationM") && !o.isNull("elevationM")) o.optDouble("elevationM") else null,
                            speedKmh = o.optDouble("speedKmh", 0.0),
                            courseDeg = o.optDouble("courseDeg", 0.0).toFloat(),
                            accuracyM = if (o.has("accuracyM") && !o.isNull("accuracyM")) o.optDouble("accuracyM").toFloat() else null,
                            timestampMs = o.optLong("timestampMs", 0L),
                            description = o.optString("description"),
                            comment = o.optString("comment"),
                            maneuver = o.optString("maneuver"),
                            emoji = o.optString("emoji", "📍").ifBlank { "📍" },
                            visited = o.optBoolean("visited", true)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveMarkers(context: Context, markers: List<GpsPatrolMarker>) {
        val arr = JSONArray()
        markers.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("tripId", m.tripId)
                    put("name", m.name)
                    put("lat", m.lat)
                    put("lng", m.lng)
                    if (m.elevationM != null) put("elevationM", m.elevationM)
                    put("speedKmh", m.speedKmh)
                    put("courseDeg", m.courseDeg.toDouble())
                    if (m.accuracyM != null) put("accuracyM", m.accuracyM.toDouble())
                    put("timestampMs", m.timestampMs)
                    put("description", m.description)
                    put("comment", m.comment)
                    put("maneuver", m.maneuver)
                    put("emoji", m.emoji)
                    put("visited", m.visited)
                }
            )
        }
        prefs(context).edit().putString(KEY_MARKERS, arr.toString()).apply()
    }

    fun loadTripMeta(context: Context): Map<String, GpsTripMeta> {
        val raw = prefs(context).getString(KEY_TRIP_META, "{}") ?: "{}"
        return runCatching {
            val root = JSONObject(raw)
            val map = mutableMapOf<String, GpsTripMeta>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val o = root.optJSONObject(id) ?: continue
                map[id] = GpsTripMeta(
                    tripId = id,
                    customName = o.optString("customName"),
                    customTime = o.optString("customTime"),
                    description = o.optString("description"),
                    comment = o.optString("comment"),
                    isBinned = o.optBoolean("isBinned", false),
                    binnedAtMs = o.optLong("binnedAtMs", 0L),
                    maneuversRemoved = o.optBoolean("maneuversRemoved", false),
                    lastSyncedAtMs = o.optLong("lastSyncedAtMs", 0L)
                )
            }
            map
        }.getOrDefault(emptyMap())
    }

    fun saveTripMeta(context: Context, map: Map<String, GpsTripMeta>) {
        val root = JSONObject()
        map.forEach { (id, m) ->
            root.put(
                id,
                JSONObject().apply {
                    put("customName", m.customName)
                    put("customTime", m.customTime)
                    put("description", m.description)
                    put("comment", m.comment)
                    put("isBinned", m.isBinned)
                    put("binnedAtMs", m.binnedAtMs)
                    put("maneuversRemoved", m.maneuversRemoved)
                    put("lastSyncedAtMs", m.lastSyncedAtMs)
                }
            )
        }
        prefs(context).edit().putString(KEY_TRIP_META, root.toString()).apply()
    }

    fun estimateStorageMb(context: Context, patrolCount: Int): Double {
        val p = prefs(context)
        val totalChars = p.getString(KEY_DISPLAY, "").orEmpty().length +
            p.getString(KEY_ADVANCED, "").orEmpty().length +
            p.getString(KEY_MARKERS, "").orEmpty().length +
            p.getString(KEY_TRIP_META, "").orEmpty().length
        return (totalChars * 2.0 + patrolCount * 4096.0) / (1024.0 * 1024.0)
    }

    fun exportFullBackupJson(context: Context): String {
        val p = prefs(context)
        return JSONObject().apply {
            put("app", "khodiyarroundfieldapp_gps_patrol")
            put("exportedAtMs", System.currentTimeMillis())
            put("display", JSONObject(p.getString(KEY_DISPLAY, "{}") ?: "{}"))
            put("advanced", JSONObject(p.getString(KEY_ADVANCED, "{}") ?: "{}"))
            put("markers", JSONArray(p.getString(KEY_MARKERS, "[]") ?: "[]"))
            put("tripMeta", JSONObject(p.getString(KEY_TRIP_META, "{}") ?: "{}"))
        }.toString(2)
    }

    fun importFullBackupJson(context: Context, json: String): Boolean {
        return runCatching {
            val root = JSONObject(json)
            val ed = prefs(context).edit()
            root.optJSONObject("display")?.let { ed.putString(KEY_DISPLAY, it.toString()) }
            root.optJSONObject("advanced")?.let { ed.putString(KEY_ADVANCED, it.toString()) }
            root.optJSONArray("markers")?.let { ed.putString(KEY_MARKERS, it.toString()) }
            root.optJSONObject("tripMeta")?.let { ed.putString(KEY_TRIP_META, it.toString()) }
            ed.apply()
            true
        }.getOrDefault(false)
    }

    fun eraseLocalAppContent(context: Context) {
        prefs(context).edit().clear().apply()
    }
}

object GpsPatrolHelpers {
    fun buildStatsFromTrip(
        points: List<ParsedPatrolPoint>,
        fallbackDistanceKm: Double,
        fallbackDurationSec: Long,
        markers: List<GpsPatrolMarker>
    ): PatrolStatistics {
        val smartPts = points.mapIndexed { idx, p ->
            SmartTrackPoint(
                lat = p.lat,
                lng = p.lng,
                timestamp = if (p.timestampMs > 0L) p.timestampMs else idx * 3000L,
                altitude = p.altitudeM ?: 0.0,
                speedKmh = p.speedKmh.toFloat()
            )
        }
        val visited = markers.count { it.visited }
        val pct = if (markers.isEmpty()) 0 else ((visited * 100.0) / markers.size).toInt().coerceIn(0, 100)
        return PatrolStatisticsEngine.computeFromPoints(
            points = smartPts,
            fallbackDistanceKm = fallbackDistanceKm,
            fallbackDurationSeconds = fallbackDurationSec,
            markerCount = markers.size,
            visitedMarkersPercent = pct
        )
    }

    fun buildTrackOverlayJson(
        points: List<ParsedPatrolPoint>,
        settings: GpsMapDisplaySettings,
        fitBounds: Boolean,
        isGuide: Boolean = false
    ): String {
        val arr = JSONArray()
        points.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("lat", p.lat)
                    put("lng", p.lng)
                    put("speed", p.speedKmh)
                    if (p.altitudeM != null) put("alt", p.altitudeM)
                }
            )
        }
        return JSONObject().apply {
            put("points", arr)
            put("colorMode", settings.trackColorMode.name)
            put("showArrows", settings.directionalArrows)
            put("showEndpoints", settings.showEndpoints)
            put("fitBounds", fitBounds)
            put("isGuide", isGuide)
        }.toString()
    }

    fun buildMarkersOverlayJson(
        markers: List<GpsPatrolMarker>,
        settings: GpsMapDisplaySettings
    ): String {
        val arr = JSONArray()
        markers.forEach { m ->
            if (m.lat != 0.0 && m.lng != 0.0) {
                arr.put(
                    JSONObject().apply {
                        put("id", m.id)
                        put("name", m.name)
                        put("lat", m.lat)
                        put("lng", m.lng)
                        put("emoji", m.emoji)
                        put("visited", m.visited)
                    }
                )
            }
        }
        return JSONObject().apply {
            put("markers", arr)
            put("showMarkers", settings.showMarkers)
            put("showConnections", settings.showConnections)
        }.toString()
    }

    fun exportAndShareTrip(
        context: Context,
        patrol: PatrolSessionEntity,
        meta: GpsTripMeta?,
        markers: List<GpsPatrolMarker>,
        format: GpsExportFormat,
        includeExtendedData: Boolean
    ): Boolean {
        return try {
            val pts = SmartGpsFormatAndExport.parseRoutePoints(patrol)
            val title = meta?.customName?.ifBlank { "${patrol.beat} (${patrol.date})" }
                ?: "${patrol.beat} (${patrol.date})"
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeId = patrol.id.ifBlank { "trip_${System.currentTimeMillis()}" }
                .replace(Regex("[^a-zA-Z0-9_-]"), "_")

            val file = when (format) {
                GpsExportFormat.GPX -> {
                    val xml = buildGpx(title, pts, markers, includeExtendedData)
                    File(dir, "GPS_Patrol_$safeId.gpx").apply { writeText(xml) }
                }
                GpsExportFormat.KML -> {
                    val kml = buildKml(title, patrol, markers, pts, includeExtendedData)
                    File(dir, "GPS_Patrol_$safeId.kml").apply { writeText(kml) }
                }
                GpsExportFormat.KMZ -> {
                    val kml = buildKml(title, patrol, markers, pts, includeExtendedData)
                    val out = File(dir, "GPS_Patrol_$safeId.kmz")
                    ZipOutputStream(FileOutputStream(out)).use { zos ->
                        zos.putNextEntry(ZipEntry("doc.kml"))
                        zos.write(kml.toByteArray(Charsets.UTF_8))
                        zos.closeEntry()
                    }
                    out
                }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = format.mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "GPS પેટ્રોલિંગ (${format.label}): $title")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${format.label}: $title"))
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun buildGpx(
        title: String,
        pts: List<ParsedPatrolPoint>,
        markers: List<GpsPatrolMarker>,
        extended: Boolean
    ): String {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<gpx version="1.1" creator="KhodiyarGPSPatrol" xmlns="http://www.topografix.com/GPX/1/1">""")
            markers.forEach { m ->
                appendLine("""  <wpt lat="${m.lat}" lon="${m.lng}">""")
                appendLine("    <name>${esc(m.name)}</name>")
                if (m.description.isNotBlank()) appendLine("    <desc>${esc(m.description)}</desc>")
                m.elevationM?.let { appendLine("    <ele>$it</ele>") }
                if (m.timestampMs > 0L) appendLine("    <time>${iso.format(Date(m.timestampMs))}</time>")
                appendLine("  </wpt>")
            }
            appendLine("  <trk><name>${esc(title)}</name><trkseg>")
            pts.forEach { p ->
                append("""    <trkpt lat="${p.lat}" lon="${p.lng}">""")
                p.altitudeM?.let { append("<ele>$it</ele>") }
                if (p.timestampMs > 0L) append("<time>${iso.format(Date(p.timestampMs))}</time>")
                if (extended) {
                    append("<extensions><speed>${String.format(Locale.US, "%.2f", p.speedKmh / 3.6)}</speed></extensions>")
                }
                appendLine("</trkpt>")
            }
            appendLine("  </trkseg></trk></gpx>")
        }
    }

    private fun buildKml(
        title: String,
        patrol: PatrolSessionEntity,
        markers: List<GpsPatrolMarker>,
        pts: List<ParsedPatrolPoint>,
        extended: Boolean
    ): String {
        val coords = pts.joinToString("\n        ") { "${it.lng},${it.lat},${it.altitudeM ?: 0.0}" }
        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<kml xmlns="http://www.opengis.net/kml/2.2"><Document>""")
            appendLine("  <name>${esc(title)}</name>")
            if (extended) {
                appendLine("  <description>${esc("${patrol.employeeName} | ${patrol.beat} | ${String.format(Locale.US, "%.2f km", patrol.distanceKm)}")}</description>")
            }
            markers.forEach { m ->
                appendLine("  <Placemark><name>${esc("${m.emoji} ${m.name}")}</name>")
                if (m.description.isNotBlank() || m.comment.isNotBlank()) {
                    appendLine("    <description>${esc("${m.description} ${m.comment}".trim())}</description>")
                }
                appendLine("    <Point><coordinates>${m.lng},${m.lat},${m.elevationM ?: 0.0}</coordinates></Point></Placemark>")
            }
            if (pts.isNotEmpty()) {
                appendLine("  <Placemark><name>${esc(title)}</name>")
                appendLine("    <LineString><tessellate>1</tessellate><coordinates>$coords</coordinates></LineString></Placemark>")
            }
            appendLine("</Document></kml>")
        }
    }

    private fun esc(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    /**
     * Syncs a single patrol trip safely into the existing Firestore `patrols` collection
     * using SafeFirestoreWrite (never deleting or altering existing collections).
     */
    suspend fun syncTripToCloud(
        context: Context,
        patrol: PatrolSessionEntity,
        meta: GpsTripMeta?,
        markers: List<GpsPatrolMarker>
    ): Result<Unit> {
        val db = FirebaseSafeAccess.firestoreOrNull(context)
            ?: return Result.failure(IllegalStateException("ક્લાઉડ ડેટાબેઝ ઉપલબ્ધ નથી."))
        val markerArr = JSONArray()
        markers.forEach { m ->
            markerArr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("name", m.name)
                    put("lat", m.lat)
                    put("lng", m.lng)
                    put("visited", m.visited)
                    put("emoji", m.emoji)
                }
            )
        }
        val payload = hashMapOf<String, Any?>(
            "employeeName" to patrol.employeeName,
            "beat" to patrol.beat,
            "date" to patrol.date,
            "startTime" to patrol.startTime,
            "endTime" to patrol.endTime,
            "distanceKm" to patrol.distanceKm,
            "routePoints" to patrol.routePoints,
            "status" to patrol.status,
            "notes" to (meta?.description?.ifBlank { patrol.notes } ?: patrol.notes),
            "customTitle" to (meta?.customName ?: ""),
            "comment" to (meta?.comment ?: ""),
            "markersJson" to markerArr.toString(),
            "totalDurationMinutes" to patrol.totalDurationMinutes,
            "updatedAtMillis" to System.currentTimeMillis()
        )
        return SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = db,
            collection = "patrols",
            docId = patrol.id.ifBlank { "patrol_${System.currentTimeMillis()}" },
            rawData = payload,
            isCreate = false,
            moduleLabel = "GPS પેટ્રોલિંગ સિંક",
            useMerge = true
        )
    }

    @SuppressLint("MissingPermission")
    fun registerGnssSatelliteListener(
        context: Context,
        onUpdate: (GnssLiveInfo) -> Unit
    ): () -> Unit {
        val lm = context.getSystemService(LocationManager::class.java) ?: return {}
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return {}
        val callback = object : GnssStatus.Callback() {
            override fun onSatelliteStatusChanged(status: GnssStatus) {
                var used = 0
                val total = status.satelliteCount
                for (i in 0 until total) {
                    if (status.usedInFix(i)) used++
                }
                onUpdate(GnssLiveInfo(usedSatellites = used, visibleSatellites = total))
            }
        }
        val registered = runCatching {
            lm.registerGnssStatusCallback(callback, Handler(Looper.getMainLooper()))
        }.getOrDefault(false)
        return {
            if (registered) {
                runCatching { lm.unregisterGnssStatusCallback(callback) }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun resetAgpsData(context: Context): Boolean {
        val lm = context.getSystemService(LocationManager::class.java) ?: return false
        return runCatching {
            lm.sendExtraCommand(LocationManager.GPS_PROVIDER, "delete_aiding_data", null)
        }.getOrDefault(false)
    }

    fun formatDistance(km: Double, unit: GpsDistanceUnit): String = when (unit) {
        GpsDistanceUnit.KM -> String.format(Locale.US, "%.2f km", km)
        GpsDistanceUnit.MI -> String.format(Locale.US, "%.2f mi", km * 0.621371)
    }

    fun formatAltitude(meters: Double?, unit: GpsAltitudeUnit): String {
        if (meters == null || meters.isNaN()) return "--"
        return when (unit) {
            GpsAltitudeUnit.M -> String.format(Locale.US, "%.0f m", meters)
            GpsAltitudeUnit.FT -> String.format(Locale.US, "%.0f ft", meters * 3.28084)
        }
    }

    fun formatSlope(deg: Double, unit: GpsSlopeUnit): String = when (unit) {
        GpsSlopeUnit.DEG -> String.format(Locale.US, "%.1f°", deg)
        GpsSlopeUnit.PCT -> {
            val pct = kotlin.math.tan(Math.toRadians(deg.coerceIn(-60.0, 60.0))) * 100.0
            String.format(Locale.US, "%.1f%%", pct)
        }
    }

    fun formatCoordinatePair(lat: Double?, lng: Double?, format: GpsCoordFormat): String {
        if (lat == null || lng == null) return "-- , --"
        fun toDms(value: Double, pos: Char, neg: Char): String {
            val hemi = if (value >= 0) pos else neg
            val absV = kotlin.math.abs(value)
            val d = absV.toInt()
            val mFull = (absV - d) * 60.0
            val m = mFull.toInt()
            val s = (mFull - m) * 60.0
            return String.format(Locale.US, "%d°%02d'%04.1f\"%c", d, m, s, hemi)
        }
        fun toDmm(value: Double, pos: Char, neg: Char): String {
            val hemi = if (value >= 0) pos else neg
            val absV = kotlin.math.abs(value)
            val d = absV.toInt()
            val m = (absV - d) * 60.0
            return String.format(Locale.US, "%d°%06.3f'%c", d, m, hemi)
        }
        return when (format) {
            GpsCoordFormat.DECIMAL -> String.format(Locale.US, "%.6f°, %.6f°", lat, lng)
            GpsCoordFormat.DMS -> "${toDms(lat, 'N', 'S')}  ${toDms(lng, 'E', 'W')}"
            GpsCoordFormat.DMM -> "${toDmm(lat, 'N', 'S')}  ${toDmm(lng, 'E', 'W')}"
        }
    }

    /**
     * Auto-Pause (Stop Detection): if speed < 0.8 km/h for > 2 minutes,
     * exclude the stationary stretch from Movement Duration while keeping Record Duration ticking.
     */
    fun computeMovementDurationSeconds(points: List<ParsedPatrolPoint>): Long {
        if (points.size < 2) return 0L
        var movingMs = 0L
        var stationaryRunMs = 0L
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val cur = points[i]
            val dt = (cur.timestampMs - prev.timestampMs).coerceIn(0L, 300_000L)
            if (cur.speedKmh < 0.8) {
                stationaryRunMs += dt
                if (stationaryRunMs <= 120_000L) {
                    // Wait until 2 minutes elapse before treating as full stop
                    movingMs += dt
                }
            } else {
                stationaryRunMs = 0L
                movingMs += dt
            }
        }
        return movingMs / 1000L
    }
}
