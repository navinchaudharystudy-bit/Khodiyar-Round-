package com.example.ui.map

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.MapFolderEntity
import com.example.data.preferences.OfficerSession
import com.example.ui.components.GeoTaggedPhotoPickerRow
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.theme.*
import com.example.util.GeoFenceAndBoundaryEngine
import com.example.util.GeoFenceZoneStatus
import com.example.util.GisTileCache
import com.example.util.KmlPillarStore
import com.example.util.LocationHelper
import com.example.util.NakaConfig
import com.example.util.PillarConditionStatus
import com.example.util.PillarStatusRecord
import com.example.util.ReportAndExportEngine
import com.example.util.StoredKmlPillar
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.*

internal data class BeatMapStyle(
    val beatName: String,
    val colorHex: String,
    val color: Color
)

// Official Gujarat Forest beat color palette
internal val GirnarBeatStyles = listOf(
    BeatMapStyle("દુબડી બીટ", "#166534", Color(0xFF166534)),
    BeatMapStyle("સામુદ્રી બીટ", "#1D4ED8", Color(0xFF1D4ED8)),
    BeatMapStyle("વિછૂડા બીટ", "#EA580C", Color(0xFFEA580C))
)

internal enum class MapPinKind(val label: String, val filterLabel: String) {
    PILLARS("પિન્સ", "પિન્સ"),
    WATER("વોટર પોઈન્ટ", "વોટર પોઈન્ટ"),
    NAKA("નાકા", "નાકા"),
    WILDLIFE("સિંહ / વન્યજીવ", "સિંહ અવલોકન"),
    SOS("SOS એલર્ટ", "SOS")
}

internal data class ForestMapPin(
    val id: String,
    val label: String,
    val subtitle: String,
    val timeLabel: String = "",
    val photoPath: String = "",
    val lat: Double,
    val lng: Double,
    val color: Color,
    val colorHex: String,
    val kind: MapPinKind,
    val markerCode: String = kind.name,
    val isRevenueAlert: Boolean = false
)

internal data class InspectedLocationPoint(
    val lat: Double,
    val lng: Double,
    val altitudeMeters: Double = 0.0,
    val isOfficerGps: Boolean = false,
    val title: String = "પસંદ કરેલ સ્થળ",
    val accuracyMeters: Float = 0f
)

internal enum class ElevationUnit(val label: String) {
    AUTO("Auto (meters and kilometers)"),
    METERS("Meters"),
    KILOMETERS("Kilometers"),
    FEET("Feet"),
    YARDS("Yards"),
    MILES("Miles");

    fun format(meters: Double): String {
        if (meters <= 0.0 && meters > -0.01) return "-"
        return when (this) {
            AUTO -> if (abs(meters) >= 1000.0) {
                String.format(Locale.US, "%.2f km", meters / 1000.0)
            } else {
                String.format(Locale.US, "%.2f m", meters)
            }
            METERS -> String.format(Locale.US, "%.2f m", meters)
            KILOMETERS -> String.format(Locale.US, "%.3f km", meters / 1000.0)
            FEET -> String.format(Locale.US, "%.2f ft", meters * 3.280839895)
            YARDS -> String.format(Locale.US, "%.2f yd", meters * 1.093613298)
            MILES -> String.format(Locale.US, "%.4f mi", meters / 1609.344)
        }
    }
}

internal data class GpsAccuracyBadgeStyle(
    val label: String,
    val containerColor: Color,
    val contentColor: Color
)

internal fun gpsAccuracyBadgeStyle(accuracyMeters: Float): GpsAccuracyBadgeStyle {
    val rounded = accuracyMeters.roundToInt().coerceAtLeast(1)
    return when {
        accuracyMeters <= 0f -> GpsAccuracyBadgeStyle(
            label = "GPS શોધે છે...",
            containerColor = Color(0xFFFEF3C7),
            contentColor = Color(0xFF92400E)
        )
        accuracyMeters <= 5f -> GpsAccuracyBadgeStyle(
            label = "±${rounded}m • ઉત્તમ",
            containerColor = Color(0xFFDCFCE7),
            contentColor = Color(0xFF166534)
        )
        accuracyMeters <= 15f -> GpsAccuracyBadgeStyle(
            label = "±${rounded}m • મધ્યમ",
            containerColor = Color(0xFFFEF3C7),
            contentColor = Color(0xFF92400E)
        )
        else -> GpsAccuracyBadgeStyle(
            label = "±${rounded}m • નબળું",
            containerColor = Color(0xFFFEE2E2),
            contentColor = Color(0xFF991B1B)
        )
    }
}

internal fun formatAreaSummary(areaSqMeters: Double): String {
    if (areaSqMeters <= 0.0) return ""
    val ha = areaSqMeters / 10_000.0
    val acres = areaSqMeters / 4_046.8564224
    return String.format(
        Locale.US,
        "%.0f sq.m • %.2f હેક્ટર • %.2f એકર",
        areaSqMeters,
        ha,
        acres
    )
}

internal val GirnarGold = Color(0xFFD4AF37)
internal val GirnarGoldBright = Color(0xFFFACC15)
internal val GirnarDeepGreen = Color(0xFF14452F)
private val TabularMapTextStyle = TextStyle(
    fontFamily = HeaderEnglishSansFamily,
    fontFeatureSettings = "tnum"
)

internal fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val earthRadius = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLng = Math.toRadians(lng2 - lng1)
    val a = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    return earthRadius * c
}

internal fun formatDistanceFromOfficer(meters: Double): String {
    return if (meters < 1000.0) {
        "${meters.roundToInt()} મી."
    } else {
        String.format(Locale.US, "%.2f km", meters / 1000.0)
    }
}

internal fun findNearestPillar(
    lat: Double,
    lng: Double,
    pillars: List<StoredKmlPillar>
): Pair<StoredKmlPillar, Double>? {
    if (pillars.isEmpty()) return null
    return pillars
        .map { p -> p to haversineMeters(lat, lng, p.lat, p.lng) }
        .minByOrNull { it.second }
}

internal fun triggerBoundaryVibration(context: Context) {
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator?.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0, 260, 120, 260), -1)
            )
        } else {
            @Suppress("DEPRECATION")
            val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 260, 120, 260), -1))
            } else {
                @Suppress("DEPRECATION")
                vib?.vibrate(longArrayOf(0, 260, 120, 260), -1)
            }
        }
    }
}

internal fun openGoogleMapsDirections(context: Context, lat: Double, lng: Double, onError: (String) -> Unit) {
    val uri = Uri.parse(
        String.format(Locale.US, "https://www.google.com/maps/dir/?api=1&destination=%.6f,%.6f", lat, lng)
    )
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(intent)
    }.onFailure {
        onError("Google Maps ખોલી શકાયું નથી.")
    }
}

internal fun copyGpsToClipboard(context: Context, lat: Double, lng: Double, onDone: (String) -> Unit) {
    val text = String.format(Locale.US, "%.6f, %.6f", lat, lng)
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText("GPS Coordinates", text))
    onDone("GPS કોપી થયા")
}

internal fun shareLocationOnWhatsApp(
    context: Context,
    title: String,
    lat: Double,
    lng: Double,
    altitudeMeters: Double = 0.0,
    nearestPillarText: String = "",
    borderStatusText: String = "",
    onDone: (String) -> Unit
) {
    val dms = KmlPillarStore.formatDms(lat, lng)
    val mapsUrl = String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", lat, lng)
    val msg = buildString {
        appendLine("📍 $title")
        appendLine("• DMS: $dms")
        appendLine(String.format(Locale.US, "• GPS: %.6f, %.6f", lat, lng))
        if (altitudeMeters > 0.0) {
            appendLine("• ઊંચાઈ: ${altitudeMeters.roundToInt()} મી.")
        }
        if (borderStatusText.isNotBlank()) {
            appendLine("• બીટ સ્થિતિ: $borderStatusText")
        }
        if (nearestPillarText.isNotBlank()) {
            appendLine("• નજીકનો થાંભલો: $nearestPillarText")
        }
        append("🗺 Google Maps: $mapsUrl")
    }
    ReportAndExportEngine.openWhatsAppShare(context, msg)
    onDone("WhatsApp લોકેશન મેસેજ તૈયાર થયો.")
}

/**
 * Non-blocking Google Earth-style Live Location / Tapped Point card.
 * Renders directly inside the map container Box without a scrim so the user can
 * pinch-zoom, tap +/-, and pan the map while the card remains open.
 */
@Composable
internal fun MyLocationGoogleEarthSheet(
    point: InspectedLocationPoint,
    beatBoundaries: List<BeatBoundaryEntity>,
    pillars: List<StoredKmlPillar>,
    elevationUnit: ElevationUnit,
    onElevationUnitChange: (ElevationUnit) -> Unit,
    onSaveToProjectClick: () -> Unit,
    onStartMeasure: (Double, Double) -> Unit,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dmsText = remember(point.lat, point.lng) { KmlPillarStore.formatDms(point.lat, point.lng) }
    var unitMenuExpanded by remember { mutableStateOf(false) }

    val eval = remember(point.lat, point.lng, beatBoundaries) {
        GeoFenceAndBoundaryEngine.evaluatePointAgainstBoundaries(point.lat, point.lng, beatBoundaries)
    }
    val borderCompactLabel = remember(eval) {
        when (eval.status) {
            GeoFenceZoneStatus.INSIDE_SAFE -> eval.nearestBeatName.ifBlank { "બીટ અંદર" }
            GeoFenceZoneStatus.BORDER_BUFFER_100M -> "⚠ ${eval.distanceMeters.roundToInt()}m બફર"
            GeoFenceZoneStatus.REVENUE_OUTSIDE -> "⚠ બહાર (${eval.distanceMeters.roundToInt()}m)"
            GeoFenceZoneStatus.NO_BOUNDARY -> "અપલોડ નથી"
        }
    }
    val borderFullLabel = remember(eval) {
        when (eval.status) {
            GeoFenceZoneStatus.INSIDE_SAFE -> "✓ ${eval.nearestBeatName.ifBlank { "બીટ" }} ની અંદર"
            GeoFenceZoneStatus.BORDER_BUFFER_100M -> "⚠ ${eval.nearestBeatName.ifBlank { "બીટ" }} બોર્ડરથી ${eval.distanceMeters.roundToInt()} m (100m બફર)"
            GeoFenceZoneStatus.REVENUE_OUTSIDE -> "⚠ બોર્ડરની બહાર (${eval.distanceMeters.roundToInt()} m દૂર)"
            GeoFenceZoneStatus.NO_BOUNDARY -> "બીટ બોર્ડર અપલોડ નથી"
        }
    }
    val borderStatusColor = when (eval.status) {
        GeoFenceZoneStatus.INSIDE_SAFE -> Color(0xFF166534)
        GeoFenceZoneStatus.BORDER_BUFFER_100M -> Color(0xFFB45309)
        GeoFenceZoneStatus.REVENUE_OUTSIDE -> SosEmergencyRed
        GeoFenceZoneStatus.NO_BOUNDARY -> Color(0xFF475569)
    }

    val nearest = remember(point.lat, point.lng, pillars) {
        findNearestPillar(point.lat, point.lng, pillars)
    }
    val nearestText = remember(nearest) {
        nearest?.let { (pl, dist) -> "થાંભલો નં. ${pl.name} • ${formatDistanceFromOfficer(dist)} દૂર" } ?: ""
    }
    val accuracyBadge = remember(point.accuracyMeters) { gpsAccuracyBadgeStyle(point.accuracyMeters) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFF7F4E8),
        border = BorderStroke(1.2.dp, HeaderRoyalGold.copy(alpha = 0.80f)),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_location_nonblocking_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Top Line: Icon + Title + GPS Badge + Copy & Close
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(HeaderDeepGreen),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (point.isOfficerGps) Icons.Filled.MyLocation else Icons.Filled.Place,
                        contentDescription = point.title,
                        tint = HeroPillGoldBg,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = point.title,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (point.isOfficerGps) {
                            Surface(
                                color = accuracyBadge.containerColor,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(0.5.dp, accuracyBadge.contentColor.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = accuracyBadge.label,
                                    style = TabularMapTextStyle.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = accuracyBadge.contentColor,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = dmsText,
                        style = TabularMapTextStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        color = StatusWaterBlue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(0.8.dp, HeaderRoyalGold.copy(alpha = 0.45f), CircleShape)
                        .clickable { copyGpsToClipboard(context, point.lat, point.lng, onShowMessage) }
                        .testTag("loc_sheet_copy_gps"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.ContentCopy,
                        contentDescription = "GPS કોપી કરો",
                        tint = HeaderDeepGreen,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(0.8.dp, HeaderRoyalGold.copy(alpha = 0.45f), CircleShape)
                        .clickable(onClick = onDismiss)
                        .testTag("loc_sheet_close_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "બંધ કરો",
                        tint = HeaderDeepGreen,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // 3 Compact Equal Boxes Row: Decimal GPS | ઊંચાઈ | બીટ બોર્ડર
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Box 1: Decimal GPS
                Surface(
                    color = Color(0xFFFAF8F2),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.8.dp, HeaderRoyalGold.copy(alpha = 0.40f)),
                    modifier = Modifier.weight(1.22f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = "GPS",
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen.copy(alpha = 0.65f),
                            maxLines = 1
                        )
                        Text(
                            text = String.format(Locale.US, "%.5f, %.5f", point.lat, point.lng),
                            style = TabularMapTextStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = HeaderDeepGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Box 2: ઊંચાઈ (clickable unit dropdown)
                Box(modifier = Modifier.weight(0.84f)) {
                    Surface(
                        onClick = { unitMenuExpanded = true },
                        color = Color(0xFFFAF8F2),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(0.8.dp, HeaderRoyalGold.copy(alpha = 0.40f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("loc_sheet_elevation_dropdown")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Text(
                                    text = "ઊંચાઈ",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HeaderDeepGreen.copy(alpha = 0.65f),
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Filled.ArrowDropDown,
                                    contentDescription = "એકમ બદલો",
                                    tint = HeaderDeepGreen.copy(alpha = 0.65f),
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            Text(
                                text = elevationUnit.format(point.altitudeMeters),
                                style = TabularMapTextStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                                color = HeaderDeepGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = unitMenuExpanded,
                        onDismissRequest = { unitMenuExpanded = false },
                        containerColor = Color(0xFF0B3624)
                    ) {
                        ElevationUnit.entries.forEach { unit ->
                            val isSelected = unit == elevationUnit
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = unit.label,
                                        style = TabularMapTextStyle.copy(
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (isSelected) HeroPillGoldBg else Color.White
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Filled.Check else Icons.Filled.Height,
                                        contentDescription = null,
                                        tint = if (isSelected) HeroPillGoldBg else Color.White.copy(alpha = 0.6f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                onClick = {
                                    onElevationUnitChange(unit)
                                    unitMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                // Box 3: બીટ બોર્ડર
                Surface(
                    color = Color(0xFFFAF8F2),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.8.dp, HeaderRoyalGold.copy(alpha = 0.40f)),
                    modifier = Modifier.weight(0.94f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = "બીટ બોર્ડર",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen.copy(alpha = 0.65f),
                            maxLines = 1
                        )
                        Text(
                            text = borderCompactLabel,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = borderStatusColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Single Thin Row of 4 Equal Buttons: સેવ કરો | માપન | મેપ્સ | WhatsApp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // 1. સેવ કરો (Primary Forest Green)
                CompactLocationActionButton(
                    icon = Icons.Filled.BookmarkAdd,
                    label = "સેવ કરો",
                    bgColor = HeaderDeepGreen,
                    contentColor = Color.White,
                    iconTint = HeroPillGoldBg,
                    borderColor = HeaderRoyalGold.copy(alpha = 0.70f),
                    onClick = onSaveToProjectClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("loc_sheet_save_to_project_button")
                )
                // 2. માપન
                CompactLocationActionButton(
                    icon = Icons.Filled.Straighten,
                    label = "માપન",
                    bgColor = Color.White,
                    contentColor = HeaderDeepGreen,
                    iconTint = HeaderDeepGreen,
                    borderColor = HeaderRoyalGold.copy(alpha = 0.45f),
                    onClick = {
                        onStartMeasure(point.lat, point.lng)
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("loc_sheet_measure_button")
                )
                // 3. મેપ્સ
                CompactLocationActionButton(
                    icon = Icons.Filled.Directions,
                    label = "મેપ્સ",
                    bgColor = Color.White,
                    contentColor = HeaderDeepGreen,
                    iconTint = HeaderDeepGreen,
                    borderColor = HeaderRoyalGold.copy(alpha = 0.45f),
                    onClick = { openGoogleMapsDirections(context, point.lat, point.lng, onShowMessage) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("loc_sheet_gmaps_button")
                )
                // 4. WhatsApp
                CompactLocationActionButton(
                    icon = Icons.Filled.Share,
                    label = "WhatsApp",
                    bgColor = Color.White,
                    contentColor = HeaderDeepGreen,
                    iconTint = Color(0xFF15803D),
                    borderColor = HeaderRoyalGold.copy(alpha = 0.45f),
                    onClick = {
                        shareLocationOnWhatsApp(
                            context = context,
                            title = point.title,
                            lat = point.lat,
                            lng = point.lng,
                            altitudeMeters = point.altitudeMeters,
                            nearestPillarText = nearestText,
                            borderStatusText = borderFullLabel,
                            onDone = onShowMessage
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("loc_sheet_whatsapp_button")
                )
            }
        }
    }
}

@Composable
private fun CompactLocationActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    bgColor: Color,
    contentColor: Color,
    iconTint: Color,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = bgColor,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(0.9.dp, borderColor),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(36.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = label,
                fontFamily = GujaratiFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun SavePointToProjectDialog(
    point: InspectedLocationPoint,
    elevationUnit: ElevationUnit,
    folders: List<MapFolderEntity>,
    initialFolderId: String?,
    session: OfficerSession,
    onDismiss: () -> Unit,
    onConfirmSave: (folderId: String, name: String, note: String, photoPath: String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val dmsText = remember(point.lat, point.lng) { KmlPillarStore.formatDms(point.lat, point.lng) }
    val orderedFolders = remember(folders) {
        val byParent = folders.groupBy { it.parentId }
        val result = mutableListOf<Pair<MapFolderEntity, Int>>()
        val visited = mutableSetOf<String>()
        fun visit(parentId: String?, level: Int) {
            byParent[parentId].orEmpty()
                .sortedWith(compareBy<MapFolderEntity> { it.sortOrder }.thenBy { it.name.lowercase() })
                .forEach { fld ->
                    if (visited.add(fld.id)) {
                        result.add(fld to level)
                        visit(fld.id, level + 1)
                    }
                }
        }
        visit(null, 0)
        // Add any orphaned folders
        folders.filter { it.id !in visited }.forEach { result.add(it to 0) }
        result
    }

    var selectedFolderId by remember(initialFolderId, orderedFolders) {
        mutableStateOf(
            initialFolderId?.takeIf { id -> orderedFolders.any { it.first.id == id } }
                ?: orderedFolders.firstOrNull { it.first.id == "mf_dubadi_beat" }?.first?.id
                ?: orderedFolders.firstOrNull()?.first?.id
                ?: ""
        )
    }
    var pointName by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var photoPath by remember { mutableStateOf("") }
    val selectedFolderName = orderedFolders.firstOrNull { it.first.id == selectedFolderId }?.first?.name ?: "ગુજરાત ફોરેસ્ટ"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFF8FAF7),
        shape = RoundedCornerShape(18.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.BookmarkAdd, contentDescription = null, tint = HeaderDeepGreen)
                Text(
                    text = "પ્રોજેક્ટમાં સેવ કરો",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen,
                    fontSize = 17.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = HeaderDeepGreen,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "DMS: $dmsText",
                            style = TabularMapTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            color = HeroPillGoldBg
                        )
                        Text(
                            text = String.format(Locale.US, "GPS: %.6f, %.6f • ઊંચાઈ: %s", point.lat, point.lng, elevationUnit.format(point.altitudeMeters)),
                            style = TabularMapTextStyle.copy(fontSize = 10.5.sp),
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }

                OutlinedTextField(
                    value = pointName,
                    onValueChange = { pointName = it },
                    label = { Text("પોઈન્ટનું નામ", fontFamily = GujaratiFontFamily) },
                    placeholder = { Text("દા.ત. નવો વોટર પોઈન્ટ / થાંભલો", fontFamily = GujaratiFontFamily, fontSize = 12.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeaderDeepGreen,
                        focusedLabelColor = HeaderDeepGreen
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("save_project_name_input")
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("નોંધ (વૈકલ્પિક)", fontFamily = GujaratiFontFamily) },
                    minLines = 2,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeaderDeepGreen,
                        focusedLabelColor = HeaderDeepGreen
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("save_project_note_input")
                )

                Text(
                    text = "ફોલ્ડર પસંદ કરો (GIS લેયર મેનેજર):",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen
                )

                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HeaderDeepGreen.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (orderedFolders.isEmpty()) {
                            Text(
                                text = "કોઈ ફોલ્ડર ઉપલબ્ધ નથી.",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.sp,
                                color = Color(0xFF64748B),
                                modifier = Modifier.padding(8.dp)
                            )
                        } else {
                            orderedFolders.forEach { (fld, level) ->
                                val isSel = fld.id == selectedFolderId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSel) HeaderDeepGreen else Color.Transparent)
                                        .clickable { selectedFolderId = fld.id }
                                        .padding(start = (8 + level * 12).dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                                        .testTag("save_project_folder_${fld.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSel) Icons.Filled.FolderOpen else Icons.Filled.Folder,
                                        contentDescription = null,
                                        tint = if (isSel) HeroPillGoldBg else parseColorSafe(fld.colorHex, HeaderDeepGreen),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = fld.name,
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSel) Color.White else HeaderDeepGreen,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isSel) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = HeroPillGoldBg,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                GeoTaggedPhotoPickerRow(
                    photoPath = photoPath,
                    latitude = point.lat,
                    longitude = point.lng,
                    beatName = selectedFolderName,
                    staffName = session.displayName.ifBlank { session.role.badgeTitle },
                    onPhotoReady = { photoPath = it },
                    onMessage = onShowMessage
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val safeName = pointName.trim().ifBlank { point.title.ifBlank { "નવો GIS પોઈન્ટ" } }
                    val safeFolder = selectedFolderId.ifBlank { orderedFolders.firstOrNull()?.first?.id.orEmpty() }
                    if (safeFolder.isNotBlank()) {
                        onConfirmSave(safeFolder, safeName, note.trim(), photoPath)
                    } else {
                        onShowMessage("કૃપા કરીને ફોલ્ડર પસંદ કરો.")
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen, contentColor = Color.White),
                border = BorderStroke(1.dp, HeaderRoyalGold),
                modifier = Modifier.heightIn(min = 48.dp).testTag("save_project_confirm_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("સેવ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("રદ કરો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PillarConditionBottomSheet(
    pillar: StoredKmlPillar,
    existingStatus: PillarStatusRecord?,
    officerLocation: GisLiveLocation?,
    session: OfficerSession,
    onSaveStatus: (status: PillarConditionStatus, note: String, photoPath: String) -> Unit,
    onStartMeasureFromPillar: (Double, Double) -> Unit,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedStatus by remember(existingStatus) {
        mutableStateOf(existingStatus?.status ?: PillarConditionStatus.GOOD)
    }
    var note by remember(existingStatus) { mutableStateOf(existingStatus?.note.orEmpty()) }
    var photoPath by remember(existingStatus) { mutableStateOf(existingStatus?.photoPath.orEmpty()) }

    val dmsText = remember(pillar.lat, pillar.lng) { KmlPillarStore.formatDms(pillar.lat, pillar.lng) }
    val distanceText = remember(pillar.lat, pillar.lng, officerLocation) {
        if (officerLocation != null && (officerLocation.lat != 0.0 || officerLocation.lng != 0.0)) {
            formatDistanceFromOfficer(haversineMeters(officerLocation.lat, officerLocation.lng, pillar.lat, pillar.lng))
        } else null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(GirnarGoldBright.copy(alpha = 0.28f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = pillar.name.take(4),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Black,
                        color = GirnarDeepGreen
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "થાંભલો નં. ${pillar.name}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${pillar.beatName}" + (if (distanceText != null) " • $distanceText દૂર" else ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                color = ForestSageTint.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("DMS: $dmsText", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = StatusWaterBlue)
                    Text(String.format(Locale.US, "GPS: %.6f, %.6f", pillar.lat, pillar.lng), style = MaterialTheme.typography.labelSmall, color = GirnarDeepGreen)
                    if (existingStatus != null) {
                        Text(
                            text = "છેલ્લી નોંધ: ${existingStatus.status.labelGu} (${existingStatus.updatedDate})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Text("થાંભલાની હાલત પસંદ કરો", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PillarConditionStatus.entries.forEach { st ->
                    val statusColor = Color(android.graphics.Color.parseColor(st.colorHex))
                    FilterChip(
                        selected = selectedStatus == st,
                        onClick = { selectedStatus = st },
                        leadingIcon = {
                            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(statusColor))
                        },
                        label = { Text(st.labelGu, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("pillar_status_${st.code.lowercase()}")
                    )
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("નોંધ (વૈકલ્પિક)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth().testTag("pillar_note_input")
            )

            GeoTaggedPhotoPickerRow(
                photoPath = photoPath,
                latitude = pillar.lat,
                longitude = pillar.lng,
                beatName = pillar.beatName,
                staffName = session.displayName.ifBlank { session.role.badgeTitle },
                onPhotoReady = { photoPath = it },
                onMessage = onShowMessage
            )

            Button(
                onClick = { onSaveStatus(selectedStatus, note, photoPath) },
                colors = ButtonDefaults.buttonColors(containerColor = GirnarDeepGreen),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("save_pillar_status_button")
            ) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("હાલત સેવ & Firestore સિંક કરો", fontWeight = FontWeight.Bold)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { openGoogleMapsDirections(context, pillar.lat, pillar.lng, onShowMessage) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HeaderDeepGreen,
                        contentColor = Color.White
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.60f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 60.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Google Maps\nરસ્તો",
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        onStartMeasureFromPillar(pillar.lat, pillar.lng)
                        onDismiss()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.White,
                        contentColor = HeaderDeepGreen
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, HeaderDeepGreen.copy(alpha = 0.25f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 60.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Filled.Straighten, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Measure\nઅંતર માપો",
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        shareLocationOnWhatsApp(
                            context = context,
                            title = "થાંભલો નં. ${pillar.name} (${pillar.beatName})",
                            lat = pillar.lat,
                            lng = pillar.lng,
                            borderStatusText = "સ્થિતિ: ${selectedStatus.labelGu}",
                            onDone = onShowMessage
                        )
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.White,
                        contentColor = HeaderDeepGreen
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, HeaderDeepGreen.copy(alpha = 0.25f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 60.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = "WhatsApp\nશેર કરો",
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MarkerDetailBottomSheet(
    pin: ForestMapPin,
    officerLocation: GisLiveLocation?,
    onStartMeasure: ((Double, Double) -> Unit)? = null,
    onEditNaka: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val distanceText = remember(pin.lat, pin.lng, officerLocation) {
        if (officerLocation != null && (officerLocation.lat != 0.0 || officerLocation.lng != 0.0)) {
            formatDistanceFromOfficer(haversineMeters(officerLocation.lat, officerLocation.lng, pin.lat, pin.lng))
        } else null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(pin.color.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    val icon = when (pin.kind) {
                        MapPinKind.PILLARS -> Icons.Filled.PushPin
                        MapPinKind.WATER -> Icons.Filled.WaterDrop
                        MapPinKind.NAKA -> Icons.Filled.DirectionsCar
                        MapPinKind.WILDLIFE -> Icons.Filled.Pets
                        MapPinKind.SOS -> Icons.Filled.Emergency
                    }
                    Icon(icon, contentDescription = pin.kind.label, tint = pin.color, modifier = Modifier.size(24.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(pin.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = pin.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (pin.isRevenueAlert) SosEmergencyRed else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (pin.kind == MapPinKind.NAKA && onEditNaka != null) {
                    IconButton(onClick = { onDismiss(); onEditNaka() }) {
                        Icon(Icons.Filled.Edit, contentDescription = "નાકા એડિટ કરો", tint = HeaderRoyalGold)
                    }
                }
                IconButton(onClick = { copyGpsToClipboard(context, pin.lat, pin.lng, onShowMessage) }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "GPS કોપી કરો", tint = HeaderDeepGreen)
                }
            }

            if (pin.photoPath.isNotBlank()) {
                PhotoPreviewThumb(photoPath = pin.photoPath, contentDescription = pin.label)
            }

            Surface(
                color = ForestSageTint.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (pin.timeLabel.isNotBlank()) {
                        Text("સમય: ${pin.timeLabel}", style = MaterialTheme.typography.bodySmall, color = HeaderDeepGreen)
                    }
                    Text("DMS: ${KmlPillarStore.formatDms(pin.lat, pin.lng)}", style = MaterialTheme.typography.bodySmall, color = StatusWaterBlue, fontWeight = FontWeight.SemiBold)
                    Text(String.format(Locale.US, "GPS: %.6f, %.6f", pin.lat, pin.lng), style = MaterialTheme.typography.bodySmall, color = HeaderDeepGreen)
                    Text("ઊંચાઈ (Elevation): -", style = MaterialTheme.typography.bodySmall, color = HeaderDeepGreen)
                    if (distanceText != null) {
                        Text("તમારાથી અંતર: $distanceText", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = HeaderDeepGreen)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { openGoogleMapsDirections(context, pin.lat, pin.lng, onShowMessage) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HeaderDeepGreen,
                        contentColor = Color.White
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.60f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 60.dp).testTag("marker_google_maps_button")
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Google Maps\nરસ્તો",
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        onStartMeasure?.invoke(pin.lat, pin.lng)
                        onDismiss()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.White,
                        contentColor = HeaderDeepGreen
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, HeaderDeepGreen.copy(alpha = 0.25f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 60.dp).testTag("marker_measure_button")
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Filled.Straighten, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Measure\nઅંતર માપો",
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        shareLocationOnWhatsApp(
                            context = context,
                            title = pin.label,
                            lat = pin.lat,
                            lng = pin.lng,
                            borderStatusText = pin.subtitle,
                            onDone = onShowMessage
                        )
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.White,
                        contentColor = HeaderDeepGreen
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, HeaderDeepGreen.copy(alpha = 0.25f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 60.dp).testTag("marker_whatsapp_button")
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = "WhatsApp\nશેર કરો",
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MapLegendInfoSheet(
    offlineCachingEnabled: Boolean,
    boundaryCount: Int,
    pillarCount: Int,
    markerCount: Int,
    isOnline: Boolean = true,
    prefetchLat: Double = 21.5222,
    prefetchLng: Double = 70.5176,
    currentLayerKey: String = "hybrid",
    onToggleOfflineCaching: (Boolean) -> Unit,
    onClearTileCache: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cachedTiles by remember { mutableIntStateOf(GisTileCache.getCachedTileCount(context)) }
    var cachedMb by remember { mutableDoubleStateOf(GisTileCache.getCachedSizeMb(context)) }
    var isPrefetching by remember { mutableStateOf(false) }
    var prefetchProgress by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        containerColor = Color(0xFFF7F4E8)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "ઓફલાઇન મેપ અને વિગત",
                    fontFamily = GujaratiFontFamily,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = if (isOnline) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(0.8.dp, HeaderRoyalGold.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = if (isOnline) "● ઓનલાઈન" else "● ઓફલાઈન મોડ",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isOnline) Color(0xFF166534) else Color(0xFF92400E),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Surface(
                color = Color.White,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("માર્કર અને થાંભલા સ્થિતિ", fontFamily = GujaratiFontFamily, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                    LegendInfoRow("━ બીટ બોર્ડર (Google Earth Gold #FACC15)", GirnarGoldBright)
                    LegendInfoRow("┅ ૧૦૦ મીટર Exact Geodesic રેવન્યુ બફર (Turf.js)", Color(0xFFEF4444))
                    LegendInfoRow("● થાંભલો: સારો", StatusPresentGreen)
                    LegendInfoRow("● થાંભલો: ક્ષતિગ્રસ્ત", SosEmergencyRed)
                    LegendInfoRow("● થાંભલો: રંગકામ બાકી", StatusWarningAmber)
                    LegendInfoRow("💧 વોટર પોઈન્ટ", StatusWaterBlue)
                    LegendInfoRow("🚧 નાકા ચેકપોસ્ટ", EarthBarkBrown)
                    LegendInfoRow("🦁 સિંહ / વન્યજીવ અવલોકન", GirnarLionAmber)
                    LegendInfoRow("🆘 SOS એલર્ટ", SosEmergencyRed)
                }
            }

            Surface(
                color = Color.White,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ઓફલાઇન મેપ ટાઇલ કેશિંગ", fontFamily = GujaratiFontFamily, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                            Text(
                                text = "ટાઇલ્સ: $cachedTiles (${String.format(Locale.US, "%.1f", cachedMb)} MB) • બોર્ડર: $boundaryCount • પિન્સ: $pillarCount • માર્કર્સ: $markerCount",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF475569)
                            )
                        }
                        Switch(checked = offlineCachingEnabled, onCheckedChange = onToggleOfflineCaching)
                    }
                    Text(
                        text = "નેટ બંધ હોય ત્યારે પણ કેશ થયેલી સેટેલાઈટ ટાઈલ્સ, KML/GeoJSON, પિન્સ, GPS માપન અને લાઈવ ટ્રેક લોકલ સ્ટોરેજમાં સેવ થઈને નેટ આવતા ઓટો-સિંક થાય છે.",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 11.sp,
                        color = Color(0xFF475569)
                    )
                    Button(
                        onClick = {
                            if (!isOnline) {
                                onShowMessage("નવી ટાઈલ્સ ડાઉનલોડ કરવા માટે ઈન્ટરનેટ ચાલુ કરો. હાલની $cachedTiles ટાઈલ્સ ઓફલાઈન ઉપલબ્ધ છે.")
                                return@Button
                            }
                            isPrefetching = true
                            prefetchProgress = "શરૂ થઈ રહ્યું છે..."
                            scope.launch {
                                val (ok, total) = GisTileCache.prefetchAreaTiles(
                                    context = context,
                                    centerLat = prefetchLat,
                                    centerLng = prefetchLng,
                                    layerKey = currentLayerKey
                                ) { done, tot ->
                                    prefetchProgress = "$done / $tot ટાઈલ્સ..."
                                }
                                isPrefetching = false
                                cachedTiles = GisTileCache.getCachedTileCount(context)
                                cachedMb = GisTileCache.getCachedSizeMb(context)
                                prefetchProgress = ""
                                onShowMessage("ઓફલાઈન વિસ્તાર સેવ થયો ($ok/$total ટાઈલ્સ)!")
                            }
                        },
                        enabled = !isPrefetching,
                        colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen, contentColor = Color.White),
                        border = BorderStroke(1.dp, HeaderRoyalGold),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("offline_prefetch_area_button")
                    ) {
                        if (isPrefetching) {
                            CircularProgressIndicator(modifier = Modifier.size(17.dp), color = HeroPillGoldBg, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(prefetchProgress, fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Filled.DownloadForOffline, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("આ વિસ્તાર ઓફલાઈન સેવ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            onClearTileCache()
                            cachedTiles = GisTileCache.getCachedTileCount(context)
                            cachedMb = GisTileCache.getCachedSizeMb(context)
                        },
                        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ટાઇલ કેશ સાફ કરો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen)
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendInfoRow(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(color))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

private val QuickPinCategories = listOf(
    "વોટર પોઈન્ટ",
    "સિંહ અવલોકન",
    "નાકા નોંધ",
    "અન્ય નોંધ"
)

@Composable
internal fun QuickPinDialog(
    session: OfficerSession,
    defaultBeat: String,
    initialLocation: GisLiveLocation?,
    presetCoords: Pair<Double, Double>? = null,
    onDismiss: () -> Unit,
    onSaveQuickPin: (category: String, title: String, note: String, lat: Double, lng: Double, photoPath: String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var category by remember { mutableStateOf(QuickPinCategories.first()) }
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var photoPath by remember { mutableStateOf("") }
    var lat by remember(presetCoords) { mutableDoubleStateOf(presetCoords?.first ?: initialLocation?.lat ?: 21.5222) }
    var lng by remember(presetCoords) { mutableDoubleStateOf(presetCoords?.second ?: initialLocation?.lng ?: 70.5176) }
    var isFromMapLongPress by remember(presetCoords) { mutableStateOf(presetCoords != null) }
    var isFetchingGps by remember { mutableStateOf(false) }

    LaunchedEffect(presetCoords) {
        if (presetCoords == null && LocationHelper.hasLocationPermission(context)) {
            isFetchingGps = true
            LocationHelper.getCurrentLocation(context)?.let { coord ->
                lat = coord.latitude
                lng = coord.longitude
                isFromMapLongPress = false
            }
            isFetchingGps = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFF7F4E8),
        shape = RoundedCornerShape(20.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.AddLocationAlt, contentDescription = null, tint = HeaderDeepGreen)
                Text(
                    text = "નવો પિન ઉમેરો",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = HeaderDeepGreen,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    isFetchingGps -> "High-Accuracy GPS મેળવી રહ્યું છે..."
                                    isFromMapLongPress -> "📍 મેપ પર લોંગ-પ્રેસથી પસંદ કરેલ:"
                                    else -> "📍 લાઈવ GPS લોકેશન:"
                                },
                                fontFamily = GujaratiFontFamily,
                                fontSize = 10.sp,
                                color = HeroPillGoldBg
                            )
                            Text(
                                text = String.format(Locale.US, "%.6f, %.6f", lat, lng),
                                style = TabularMapTextStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                        if (isFromMapLongPress) {
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        if (LocationHelper.hasLocationPermission(context)) {
                                            isFetchingGps = true
                                            LocationHelper.getCurrentLocation(context)?.let { coord ->
                                                lat = coord.latitude
                                                lng = coord.longitude
                                                isFromMapLongPress = false
                                            }
                                            isFetchingGps = false
                                        } else {
                                            onShowMessage("લાઈવ GPS માટે લોકેશન મંજૂરી આપો.")
                                        }
                                    }
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("લાઈવ GPS", fontFamily = GujaratiFontFamily, fontSize = 10.5.sp, color = HeroPillGoldBg, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickPinCategories.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat, fontFamily = GujaratiFontFamily, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HeaderDeepGreen,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("નામ / શીર્ષક", fontFamily = GujaratiFontFamily) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeaderDeepGreen,
                        focusedLabelColor = HeaderDeepGreen,
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("quick_pin_title_input")
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("નોંધ / વિગત", fontFamily = GujaratiFontFamily) },
                    minLines = 2,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeaderDeepGreen,
                        focusedLabelColor = HeaderDeepGreen,
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("quick_pin_note_input")
                )
                GeoTaggedPhotoPickerRow(
                    photoPath = photoPath,
                    latitude = lat,
                    longitude = lng,
                    beatName = defaultBeat,
                    staffName = session.displayName.ifBlank { session.role.badgeTitle },
                    onPhotoReady = { photoPath = it },
                    onMessage = onShowMessage
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val safeTitle = title.trim().ifBlank { "$category પિન" }
                    val safeNote = note.trim().ifBlank { safeTitle }
                    onSaveQuickPin(category, safeTitle, safeNote, lat, lng, photoPath)
                },
                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen, contentColor = Color.White),
                border = BorderStroke(1.dp, HeaderRoyalGold),
                modifier = Modifier.heightIn(min = 48.dp).testTag("save_quick_pin_button")
            ) {
                Icon(Icons.Filled.AddLocationAlt, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("નકશા પર પિન કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("રદ કરો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen)
            }
        }
    )
}

@Composable
internal fun EditableNakaDialog(
    current: NakaConfig,
    liveLocation: GisLiveLocation?,
    onDismiss: () -> Unit,
    onSave: (NakaConfig) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember(current) { mutableStateOf(current.name) }
    var latText by remember(current) { mutableStateOf(String.format(Locale.US, "%.6f", current.lat)) }
    var lngText by remember(current) { mutableStateOf(String.format(Locale.US, "%.6f", current.lng)) }
    var description by remember(current) { mutableStateOf(current.description) }
    var isFetching by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFF7F4E8),
        shape = RoundedCornerShape(18.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Home, contentDescription = null, tint = HeaderDeepGreen)
                Text(
                    text = "નાકા / હોમ વિગત એડિટ કરો",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen,
                    fontSize = 16.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("નાકાનું નામ", fontFamily = GujaratiFontFamily) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeaderDeepGreen,
                        focusedLabelColor = HeaderDeepGreen,
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("naka_edit_name_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it },
                        label = { Text("Latitude", fontFamily = HeaderEnglishSansFamily, fontSize = 11.5.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HeaderDeepGreen,
                            focusedLabelColor = HeaderDeepGreen,
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        ),
                        modifier = Modifier.weight(1f).testTag("naka_edit_lat_input")
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it },
                        label = { Text("Longitude", fontFamily = HeaderEnglishSansFamily, fontSize = 11.5.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HeaderDeepGreen,
                            focusedLabelColor = HeaderDeepGreen,
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        ),
                        modifier = Modifier.weight(1f).testTag("naka_edit_lng_input")
                    )
                }

                OutlinedButton(
                    onClick = {
                        if (liveLocation != null && (liveLocation.lat != 0.0 || liveLocation.lng != 0.0)) {
                            latText = String.format(Locale.US, "%.6f", liveLocation.lat)
                            lngText = String.format(Locale.US, "%.6f", liveLocation.lng)
                            onShowMessage("હાલનું લાઈવ GPS લોકેશન ભરવામાં આવ્યું.")
                        } else {
                            scope.launch {
                                if (!LocationHelper.hasLocationPermission(context)) {
                                    onShowMessage("લાઈવ GPS માટે લોકેશન મંજૂરી આપો.")
                                    return@launch
                                }
                                isFetching = true
                                val coord = LocationHelper.getCurrentLocation(context)
                                isFetching = false
                                if (coord != null) {
                                    latText = String.format(Locale.US, "%.6f", coord.latitude)
                                    lngText = String.format(Locale.US, "%.6f", coord.longitude)
                                } else {
                                    onShowMessage("GPS લોકેશન મળ્યું નથી.")
                                }
                            }
                        }
                    },
                    enabled = !isFetching,
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.White,
                        contentColor = HeaderDeepGreen
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isFetching) "GPS મેળવે છે..." else "હાલનું લાઈવ GPS વાપરો",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("વિગત / નોંધ (વૈકલ્પિક)", fontFamily = GujaratiFontFamily) },
                    minLines = 2,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = HeaderDeepGreen,
                        focusedLabelColor = HeaderDeepGreen,
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("naka_edit_desc_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val lat = latText.trim().toDoubleOrNull()
                    val lng = lngText.trim().toDoubleOrNull()
                    if (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
                        onShowMessage("કૃપા કરીને સાચા Latitude અને Longitude દાખલ કરો.")
                        return@Button
                    }
                    onSave(
                        current.copy(
                            name = name.trim().ifBlank { NakaConfig.DEFAULT_NAME },
                            lat = lat,
                            lng = lng,
                            description = description.trim()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen, contentColor = Color.White),
                border = BorderStroke(1.dp, HeaderRoyalGold),
                modifier = Modifier.heightIn(min = 48.dp).testTag("naka_edit_save_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("સેવ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("રદ કરો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen)
            }
        }
    )
}
