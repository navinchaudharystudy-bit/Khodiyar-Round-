package com.example.ui.gpscamera

import java.util.Locale

enum class GpsCaseTag(val labelGu: String, val shortBadge: String) {
    PATROL("સામાન્ય પેટ્રોલિંગ", "પેટ્રોલિંગ"),
    POR_OFFENSE("POR / ગુનો", "POR"),
    WILDLIFE_LION("વન્યજીવ / સિંહ", "વન્યજીવ"),
    WATER_POINT("વોટર પોઈન્ટ", "વોટર પોઈન્ટ"),
    PANCHANAMA("પંચનામું", "પંચનામું"),
    BIODIVERSITY_PBR("જૈવવિવિધતા (PBR)", "PBR");

    companion object {
        fun fromName(name: String?): GpsCaseTag =
            entries.firstOrNull { it.name == name } ?: PATROL
    }
}

enum class GpsFlashMode(val labelGu: String) {
    AUTO("Auto"),
    ON("On"),
    OFF("Off"),
    TORCH("Torch");

    fun next(): GpsFlashMode = when (this) {
        AUTO -> ON
        ON -> OFF
        OFF -> TORCH
        TORCH -> AUTO
    }
}

enum class GpsTimerOption(val seconds: Int, val label: String) {
    OFF(0, "Off"),
    THREE(3, "3s"),
    FIVE(5, "5s");

    fun next(): GpsTimerOption = when (this) {
        OFF -> THREE
        THREE -> FIVE
        FIVE -> OFF
    }
}

enum class GpsCaptureMode(val labelGu: String) {
    NIGHT("NIGHT"),
    MACRO("MACRO"),
    PHOTO("PHOTO"),
    PORTRAIT("PORTRAIT"),
    VIDEO("VIDEO"),
    PRO("PRO")
}

enum class GpsSignalQuality(val labelGu: String) {
    PERFECT("ઉત્તમ"),
    FAIR("મધ્યમ"),
    WEAK("નબળું"),
    SEARCHING("શોધાઈ રહ્યું")
}

enum class GpsAttachTarget(val labelGu: String) {
    DAILY_DIARY("દૈનિક ડાયરી"),
    DIGITAL_DIARY("ડિજિટલ ડાયરી"),
    INCIDENT_POR("POR / ઘટના"),
    PBR_WILDLIFE("જૈવવિવિધતા (PBR)")
}

enum class GpsMediaType {
    PHOTO,
    VIDEO
}

data class GpsCameraSettings(
    val showGps: Boolean = true,
    val showAltitude: Boolean = true,
    val showHeading: Boolean = true,
    val showDateTime: Boolean = true,
    val showBeatName: Boolean = false,
    val showMiniMapQr: Boolean = false,
    val showProofCode: Boolean = true,
    val showOfficerName: Boolean = true,
    val showClickedVia: Boolean = true,
    val showCustomNote: Boolean = true,
    val officerName: String = "N.K. Chaudhari",
    val beatNameOverride: String = "",
    val silentShutter: Boolean = false,
    val decimalPlaces: Int = 7 // 5, 6, 7, or 8
)

data class GpsCameraFix(
    val hasFix: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Float = 0f,
    val altitudeMeters: Double? = null,
    val bearingDeg: Float? = null,
    val provider: String = "",
    val timestampMs: Long = 0L,
    val isLocked: Boolean = false
) {
    val signalQuality: GpsSignalQuality
        get() = when {
            !hasFix -> GpsSignalQuality.SEARCHING
            accuracyMeters <= 5.5f -> GpsSignalQuality.PERFECT
            accuracyMeters <= 15.0f -> GpsSignalQuality.FAIR
            else -> GpsSignalQuality.WEAK
        }

    fun formatLatLng(decimals: Int = 7): String {
        if (!hasFix) return "GPS શોધાઈ રહ્યું છે..."
        val d = decimals.coerceIn(5, 8)
        return String.format(Locale.US, "%.${d}f, %.${d}f", latitude, longitude)
    }

    fun formatAccuracy(): String {
        if (!hasFix) return "±--"
        return String.format(Locale.US, "±%.1fm", accuracyMeters)
    }

    fun formatAltitude(): String {
        val alt = altitudeMeters ?: return "N/A"
        return String.format(Locale.US, "%.1f m", alt)
    }
}

data class GpsOrientationState(
    val headingDeg: Float? = null,
    val rollDeg: Float = 0f,
    val pitchDeg: Float = 0f
) {
    val isLevel: Boolean
        get() = kotlin.math.abs(rollDeg) <= 1.8f

    fun formatHeading(fallbackBearing: Float? = null): String {
        val deg = headingDeg ?: fallbackBearing ?: return "N/A"
        val normalized = ((deg % 360f) + 360f) % 360f
        return String.format(Locale.US, "%d° (%s)", normalized.toInt(), cardinalDirection(normalized))
    }

    companion object {
        fun cardinalDirection(deg: Float): String {
            val d = ((deg % 360f) + 360f) % 360f
            return when {
                d >= 337.5f || d < 22.5f -> "N"
                d < 67.5f -> "NE"
                d < 112.5f -> "E"
                d < 157.5f -> "SE"
                d < 202.5f -> "S"
                d < 247.5f -> "SW"
                d < 292.5f -> "W"
                else -> "NW"
            }
        }
    }
}

data class GpsEvidenceItem(
    val id: String,
    val proofCode: String,
    val filePath: String,
    val thumbnailPath: String,
    val mediaType: GpsMediaType,
    val categoryTag: GpsCaseTag,
    val note: String,
    val hasGpsFix: Boolean,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val altitudeMeters: Double?,
    val headingDeg: Float?,
    val beatName: String,
    val officerName: String,
    val timestampMs: Long,
    val dateTimeDisplay: String,
    val sha256Hash: String,
    val fileSizeBytes: Long = 0L,
    val attachedTo: String = ""
) {
    fun formatLatLng(decimals: Int = 7): String {
        if (!hasGpsFix) return "GPS N/A"
        val d = decimals.coerceIn(5, 8)
        return String.format(Locale.US, "%.${d}f, %.${d}f", latitude, longitude)
    }

    fun formatAltitude(): String = altitudeMeters?.let { String.format(Locale.US, "%.1f m", it) } ?: "N/A"

    fun formatHeading(): String {
        val deg = headingDeg ?: return "N/A"
        val normalized = ((deg % 360f) + 360f) % 360f
        return String.format(Locale.US, "%d° (%s)", normalized.toInt(), GpsOrientationState.cardinalDirection(normalized))
    }

    val shortSha256: String
        get() = if (sha256Hash.length >= 12) sha256Hash.take(12).uppercase(Locale.US) else sha256Hash.uppercase(Locale.US)
}
