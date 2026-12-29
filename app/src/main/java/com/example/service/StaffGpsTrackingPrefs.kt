package com.example.service

import android.content.Context
import android.provider.Settings
import java.util.UUID

enum class SmartGpsPowerMode(
    val key: String,
    val titleGu: String,
    val shortLabelGu: String,
    val intervalMs: Long,
    val minDistanceM: Float,
    val intervalLabelGu: String,
    val descGu: String
) {
    HIGH_ACCURACY(
        key = "HIGH_ACCURACY",
        titleGu = "સામાન્ય (High Accuracy)",
        shortLabelGu = "સામાન્ય GPS",
        intervalMs = 12_000L,
        minDistanceM = 10f,
        intervalLabelGu = "દર 10–15 સેકંડ / 10m",
        descGu = "સતત સચોટ મેપિંગ માટે, ડાયરેક્ટ GPS સેટેલાઈટ."
    ),
    BALANCED(
        key = "BALANCED",
        titleGu = "બેટરી સેવર (Balanced)",
        shortLabelGu = "બેટરી સેવર",
        intervalMs = 35_000L,
        minDistanceM = 25f,
        intervalLabelGu = "દર 30–45 સેકંડ / 25m",
        descGu = "આખા દિવસની ડ્યુટી માટે સંતુલિત GPS અને બેટરી."
    ),
    ULTRA_ECO(
        key = "ULTRA_ECO",
        titleGu = "અલ્ટ્રા બેટરી સેવર (Ultra Eco Mode)",
        shortLabelGu = "અલ્ટ્રા ઇકો",
        intervalMs = 60_000L,
        minDistanceM = 35f,
        intervalLabelGu = "સ્ટેશનરી: 3–5 મિનિટ • બેચ સિંક: 10–15 મિ.",
        descGu = "લાંબી ડ્યુટી અને નાઈટ પેટ્રોલિંગ માટે સ્માર્ટ સ્લીપ, બેચ સિંક અને ઓટો લો-બેટરી પ્રોટેક્શન."
    ),
    PASSIVE(
        key = "PASSIVE",
        titleGu = "પેસિવ મોડ (Zero Battery — શેર્ડ GPS)",
        shortLabelGu = "પેસિવ GPS",
        intervalMs = 120_000L,
        minDistanceM = 0f,
        intervalLabelGu = "કેશ/શેર્ડ • 0 વધારાની બેટરી",
        descGu = "જ્યારે Google Maps કે અન્ય એપ GPS વાપરતી હોય ત્યારે તે જ લોકેશન ઓટોમેટિક લેશે. વધારાની બેટરી વપરાશે નહીં."
    );

    companion object {
        fun fromKey(key: String?): SmartGpsPowerMode =
            entries.firstOrNull { it.key == key } ?: BALANCED
    }
}

data class StaffGpsPrefsSnapshot(
    val trackingEnabled: Boolean,
    val consentGiven: Boolean,
    val consentTimestampMillis: Long,
    val intervalMs: Long,
    val minDistanceMeters: Float,
    val staffId: String,
    val staffName: String,
    val designation: String,
    val beatId: String,
    val ownerUid: String,
    val deviceId: String,
    val routeColorHex: String,
    val lastAlertReason: String,
    val autoReportHourIst: Int,
    val autoReportMinuteIst: Int,
    val lastSignalSource: String,
    val powerMode: SmartGpsPowerMode = SmartGpsPowerMode.BALANCED,
    val autoLowBatteryEco: Boolean = true,
    val lastBatchSyncMs: Long = 0L,
    val passiveSmartFallback: Boolean = true
)

/**
 * SharedPreferences store for persistent 24x7 GPS tracking configuration, consent state,
 * power mode, and identity needed by ForegroundService & BootReceiver even when the UI process restarts.
 */
object StaffGpsTrackingPrefs {
    private const val PREF_NAME = "khodiyar_staff_gps_prefs"

    private const val KEY_TRACKING_ENABLED = "tracking_enabled"
    private const val KEY_CONSENT_GIVEN = "consent_given"
    private const val KEY_CONSENT_TS = "consent_ts"
    private const val KEY_INTERVAL_MS = "interval_ms"
    private const val KEY_MIN_DIST_M = "min_distance_m"
    private const val KEY_STAFF_ID = "staff_id"
    private const val KEY_STAFF_NAME = "staff_name"
    private const val KEY_DESIGNATION = "designation"
    private const val KEY_BEAT_ID = "beat_id"
    private const val KEY_OWNER_UID = "owner_uid"
    private const val KEY_DEVICE_ID = "device_id"
    private const val KEY_ROUTE_COLOR = "route_color"
    private const val KEY_LAST_ALERT = "last_alert_reason"
    private const val KEY_REPORT_HOUR_IST = "report_hour_ist"
    private const val KEY_REPORT_MINUTE_IST = "report_minute_ist"
    private const val KEY_LAST_REPORT_DATE = "last_auto_report_date"
    private const val KEY_LAST_SIGNAL_SOURCE = "last_signal_source"
    private const val KEY_POWER_MODE = "smart_power_mode"
    private const val KEY_AUTO_LOW_BATT_ECO = "auto_low_batt_eco"
    private const val KEY_LAST_BATCH_SYNC_MS = "last_batch_sync_ms"
    private const val KEY_PASSIVE_SMART_FALLBACK = "passive_smart_fallback"

    const val DEFAULT_INTERVAL_MS = 60_000L
    const val DEFAULT_MIN_DISTANCE_METERS = 100f
    const val DEFAULT_REPORT_HOUR_IST = 23
    const val DEFAULT_REPORT_MINUTE_IST = 55

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun read(context: Context): StaffGpsPrefsSnapshot {
        val p = prefs(context)
        val deviceId = p.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() }
            ?: resolveOrCreateDeviceId(context).also {
                p.edit().putString(KEY_DEVICE_ID, it).apply()
            }
        return StaffGpsPrefsSnapshot(
            trackingEnabled = p.getBoolean(KEY_TRACKING_ENABLED, false),
            consentGiven = p.getBoolean(KEY_CONSENT_GIVEN, false),
            consentTimestampMillis = p.getLong(KEY_CONSENT_TS, 0L),
            intervalMs = p.getLong(KEY_INTERVAL_MS, DEFAULT_INTERVAL_MS).coerceIn(10_000L, 15 * 60_000L),
            minDistanceMeters = p.getFloat(KEY_MIN_DIST_M, DEFAULT_MIN_DISTANCE_METERS).coerceIn(10f, 1_000f),
            staffId = p.getString(KEY_STAFF_ID, "").orEmpty(),
            staffName = p.getString(KEY_STAFF_NAME, "").orEmpty(),
            designation = p.getString(KEY_DESIGNATION, "").orEmpty(),
            beatId = p.getString(KEY_BEAT_ID, "").orEmpty(),
            ownerUid = p.getString(KEY_OWNER_UID, "").orEmpty(),
            deviceId = deviceId,
            routeColorHex = p.getString(KEY_ROUTE_COLOR, "#14452F").orEmpty().ifBlank { "#14452F" },
            lastAlertReason = p.getString(KEY_LAST_ALERT, "").orEmpty(),
            autoReportHourIst = p.getInt(KEY_REPORT_HOUR_IST, DEFAULT_REPORT_HOUR_IST).coerceIn(0, 23),
            autoReportMinuteIst = p.getInt(KEY_REPORT_MINUTE_IST, DEFAULT_REPORT_MINUTE_IST).coerceIn(0, 59),
            lastSignalSource = p.getString(KEY_LAST_SIGNAL_SOURCE, "").orEmpty(),
            powerMode = SmartGpsPowerMode.fromKey(p.getString(KEY_POWER_MODE, null)),
            autoLowBatteryEco = p.getBoolean(KEY_AUTO_LOW_BATT_ECO, true),
            lastBatchSyncMs = p.getLong(KEY_LAST_BATCH_SYNC_MS, 0L),
            passiveSmartFallback = p.getBoolean(KEY_PASSIVE_SMART_FALLBACK, true)
        )
    }

    fun updateIdentity(
        context: Context,
        ownerUid: String,
        staffId: String,
        staffName: String,
        designation: String,
        beatId: String,
        routeColorHex: String
    ) {
        prefs(context).edit()
            .putString(KEY_OWNER_UID, ownerUid)
            .putString(KEY_STAFF_ID, staffId)
            .putString(KEY_STAFF_NAME, staffName)
            .putString(KEY_DESIGNATION, designation)
            .putString(KEY_BEAT_ID, beatId)
            .putString(KEY_ROUTE_COLOR, routeColorHex.ifBlank { "#14452F" })
            .apply()
    }

    fun setConsentAndTracking(context: Context, consentGiven: Boolean, trackingEnabled: Boolean) {
        val editor = prefs(context).edit()
            .putBoolean(KEY_CONSENT_GIVEN, consentGiven)
            .putBoolean(KEY_TRACKING_ENABLED, consentGiven && trackingEnabled)
        if (consentGiven) {
            editor.putLong(KEY_CONSENT_TS, System.currentTimeMillis())
        }
        editor.apply()
    }

    fun setTrackingEnabled(context: Context, enabled: Boolean) {
        val consent = prefs(context).getBoolean(KEY_CONSENT_GIVEN, false)
        prefs(context).edit().putBoolean(KEY_TRACKING_ENABLED, consent && enabled).apply()
    }

    fun setPowerMode(context: Context, mode: SmartGpsPowerMode) {
        prefs(context).edit()
            .putString(KEY_POWER_MODE, mode.key)
            .putLong(KEY_INTERVAL_MS, mode.intervalMs)
            .putFloat(KEY_MIN_DIST_M, mode.minDistanceM.coerceAtLeast(10f))
            .apply()
    }

    fun setAutoLowBatteryEco(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_LOW_BATT_ECO, enabled).apply()
    }

    fun setPassiveSmartFallback(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_PASSIVE_SMART_FALLBACK, enabled).apply()
    }

    fun setLastBatchSyncMs(context: Context, ts: Long) {
        prefs(context).edit().putLong(KEY_LAST_BATCH_SYNC_MS, ts).apply()
    }

    fun updateTrackingConfig(
        context: Context,
        intervalMs: Long,
        minDistanceMeters: Float,
        reportHourIst: Int = DEFAULT_REPORT_HOUR_IST,
        reportMinuteIst: Int = DEFAULT_REPORT_MINUTE_IST
    ) {
        prefs(context).edit()
            .putLong(KEY_INTERVAL_MS, intervalMs.coerceIn(10_000L, 15 * 60_000L))
            .putFloat(KEY_MIN_DIST_M, minDistanceMeters.coerceIn(10f, 1_000f))
            .putInt(KEY_REPORT_HOUR_IST, reportHourIst.coerceIn(0, 23))
            .putInt(KEY_REPORT_MINUTE_IST, reportMinuteIst.coerceIn(0, 59))
            .apply()
    }

    fun setLastAlertReason(context: Context, reason: String) {
        prefs(context).edit().putString(KEY_LAST_ALERT, reason).apply()
    }

    fun setLastSignalSource(context: Context, source: String) {
        prefs(context).edit().putString(KEY_LAST_SIGNAL_SOURCE, source).apply()
    }

    fun getLastAutoReportDate(context: Context): String =
        prefs(context).getString(KEY_LAST_REPORT_DATE, "").orEmpty()

    fun setLastAutoReportDate(context: Context, dateStr: String) {
        prefs(context).edit().putString(KEY_LAST_REPORT_DATE, dateStr).apply()
    }

    private fun resolveOrCreateDeviceId(context: Context): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()?.takeIf { it.isNotBlank() && it != "9774d56d682e549c" }
        return androidId ?: ("KR-${UUID.randomUUID().toString().take(12)}")
    }
}
