package com.example.ui.home

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.view.Display
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class OfflineCompassState(
    val azimuthDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val rollDegrees: Float = 0f,
    val hasSensor: Boolean = false,
    val sensorAccuracy: Int = SensorManager.SENSOR_STATUS_UNRELIABLE
)

private data class GujaratiDirectionInfo(
    val shortGu: String,
    val shortEn: String,
    val fullLabel: String
)

private fun directionInfoFor(degrees: Float): GujaratiDirectionInfo {
    val norm = ((degrees % 360f) + 360f) % 360f
    return when {
        norm >= 337.5f || norm < 22.5f -> GujaratiDirectionInfo("ઉ", "N", "ઉત્તર • N")
        norm < 67.5f -> GujaratiDirectionInfo("ઈ", "NE", "ઉત્તર-પૂર્વ (ઈશાન) • NE")
        norm < 112.5f -> GujaratiDirectionInfo("પૂ", "E", "પૂર્વ • E")
        norm < 157.5f -> GujaratiDirectionInfo("અ", "SE", "દક્ષિણ-પૂર્વ (અગ્નિ) • SE")
        norm < 202.5f -> GujaratiDirectionInfo("દ", "S", "દક્ષિણ • S")
        norm < 247.5f -> GujaratiDirectionInfo("નૈ", "SW", "દક્ષિણ-પશ્ચિમ (નૈઋત્ય) • SW")
        norm < 292.5f -> GujaratiDirectionInfo("પ", "W", "પશ્ચિમ • W")
        else -> GujaratiDirectionInfo("વા", "NW", "ઉત્તર-પશ્ચિમ (વાયવ્ય) • NW")
    }
}

private fun shortestAngleSmooth(current: Float, target: Float, alpha: Float = 0.15f): Float {
    val delta = ((target - current + 540f) % 360f) - 180f
    return ((current + alpha * delta) % 360f + 360f) % 360f
}

@Composable
fun rememberOfflineCompassState(): OfflineCompassState {
    val context = LocalContext.current
    var state by remember { mutableStateOf(OfflineCompassState()) }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val displayManager = context.getSystemService(DisplayManager::class.java)
        if (sensorManager == null) {
            state = OfflineCompassState(hasSensor = false)
            return@DisposableEffect onDispose {}
        }

        val rotationVector = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnet = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        if (rotationVector == null && (accel == null || magnet == null)) {
            state = OfflineCompassState(hasSensor = false)
            return@DisposableEffect onDispose {}
        }

        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        var hasGravity = false
        var hasMagnet = false
        var smoothedAzimuth: Float? = null
        var smoothedPitch = 0f
        var smoothedRoll = 0f
        val rotMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orientation = FloatArray(3)

        fun pushOrientation(rawAzimuthDeg: Float, rawPitchDeg: Float, rawRollDeg: Float, accuracy: Int) {
            val normalized = ((rawAzimuthDeg % 360f) + 360f) % 360f
            val nextAzimuth = if (smoothedAzimuth == null) {
                normalized
            } else {
                shortestAngleSmooth(smoothedAzimuth!!, normalized, alpha = 0.15f)
            }
            smoothedAzimuth = nextAzimuth
            smoothedPitch += 0.15f * (rawPitchDeg - smoothedPitch)
            smoothedRoll += 0.15f * (rawRollDeg - smoothedRoll)
            state = OfflineCompassState(
                azimuthDegrees = nextAzimuth,
                pitchDegrees = smoothedPitch,
                rollDegrees = smoothedRoll,
                hasSensor = true,
                sensorAccuracy = accuracy
            )
        }

        fun applyDisplayRemap() {
            val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
            when (rotation) {
                Surface.ROTATION_90 -> SensorManager.remapCoordinateSystem(
                    rotMatrix, SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X, remappedMatrix
                )
                Surface.ROTATION_180 -> SensorManager.remapCoordinateSystem(
                    rotMatrix, SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y, remappedMatrix
                )
                Surface.ROTATION_270 -> SensorManager.remapCoordinateSystem(
                    rotMatrix, SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X, remappedMatrix
                )
                else -> System.arraycopy(rotMatrix, 0, remappedMatrix, 0, 9)
            }
        }

        var lastAccuracy = SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                        applyDisplayRemap()
                        SensorManager.getOrientation(remappedMatrix, orientation)
                        pushOrientation(
                            rawAzimuthDeg = Math.toDegrees(orientation[0].toDouble()).toFloat(),
                            rawPitchDeg = Math.toDegrees(orientation[1].toDouble()).toFloat(),
                            rawRollDeg = Math.toDegrees(orientation[2].toDouble()).toFloat(),
                            accuracy = lastAccuracy
                        )
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        System.arraycopy(event.values, 0, gravity, 0, 3)
                        hasGravity = true
                        if (hasMagnet && SensorManager.getRotationMatrix(rotMatrix, null, gravity, geomagnetic)) {
                            applyDisplayRemap()
                            SensorManager.getOrientation(remappedMatrix, orientation)
                            pushOrientation(
                                rawAzimuthDeg = Math.toDegrees(orientation[0].toDouble()).toFloat(),
                                rawPitchDeg = Math.toDegrees(orientation[1].toDouble()).toFloat(),
                                rawRollDeg = Math.toDegrees(orientation[2].toDouble()).toFloat(),
                                accuracy = lastAccuracy
                            )
                        }
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                        hasMagnet = true
                        if (hasGravity && SensorManager.getRotationMatrix(rotMatrix, null, gravity, geomagnetic)) {
                            applyDisplayRemap()
                            SensorManager.getOrientation(remappedMatrix, orientation)
                            pushOrientation(
                                rawAzimuthDeg = Math.toDegrees(orientation[0].toDouble()).toFloat(),
                                rawPitchDeg = Math.toDegrees(orientation[1].toDouble()).toFloat(),
                                rawRollDeg = Math.toDegrees(orientation[2].toDouble()).toFloat(),
                                accuracy = lastAccuracy
                            )
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                lastAccuracy = accuracy
            }
        }

        if (rotationVector != null) {
            sensorManager.registerListener(listener, rotationVector, SensorManager.SENSOR_DELAY_UI)
        } else {
            if (accel != null) sensorManager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
            if (magnet != null) sensorManager.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_UI)
        }

        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    return state
}

@Composable
fun HeroOfflineCompassWidget(
    compass: OfflineCompassState,
    onClick: () -> Unit,
    widgetSize: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val degInt = compass.azimuthDegrees.roundToInt() % 360
    val dirInfo = remember(degInt) { directionInfoFor(degInt.toFloat()) }
    val readout = if (compass.hasSensor) "${dirInfo.shortGu} $degInt°" else "N —°"
    val darkGreen = Color(0xFF0F3823)
    val orangeGold = Color(0xFFD97706)

    Surface(
        color = Color.White,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(0.75.dp, darkGreen.copy(alpha = 0.12f)),
        shadowElevation = 6.dp,
        modifier = modifier
            .size(widgetSize)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("hero_offline_compass_widget")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 4.dp, bottom = 3.dp, start = 2.dp, end = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Circular dark-green dial with orange-gold North needle on crisp white badge
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .padding(1.dp)
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = (size.minDimension / 2f) - 1.dp.toPx()

                // Outer dark green ring
                drawCircle(
                    color = darkGreen.copy(alpha = 0.85f),
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.4.dp.toPx())
                )
                // Tiny North tick in orange-gold
                drawLine(
                    color = orangeGold,
                    start = Offset(cx, cy - r),
                    end = Offset(cx, cy - r + 2.6.dp.toPx()),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round
                )

                val angle = if (compass.hasSensor) -compass.azimuthDegrees else 0f
                rotate(degrees = angle, pivot = Offset(cx, cy)) {
                    val needleLen = r * 0.78f
                    val halfW = r * 0.25f
                    val northPath = Path().apply {
                        moveTo(cx, cy - needleLen)
                        lineTo(cx - halfW, cy)
                        lineTo(cx + halfW, cy)
                        close()
                    }
                    val southPath = Path().apply {
                        moveTo(cx, cy + needleLen)
                        lineTo(cx - halfW, cy)
                        lineTo(cx + halfW, cy)
                        close()
                    }
                    drawPath(northPath, color = orangeGold)
                    drawPath(southPath, color = darkGreen)
                    drawCircle(color = Color.White, radius = r * 0.14f, center = Offset(cx, cy))
                }
            }

            Text(
                text = readout,
                fontFamily = HeaderEnglishSansFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.5.sp,
                lineHeight = 9.5.sp,
                color = darkGreen,
                maxLines = 1,
                softWrap = false,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
fun FullScreenOfflineCompassDialog(
    compass: OfflineCompassState,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var lockedBearing by remember { mutableStateOf<Int?>(null) }
    var showCalibrateDialog by remember { mutableStateOf(false) }
    var showSpiritLevelDialog by remember { mutableStateOf(false) }
    var gpsLocation by remember { mutableStateOf<Location?>(null) }
    var hasLocationPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasLocationPerm = (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true)
    }

    // Satellite GPS chip listener (works both offline & online; network fallback only when available)
    DisposableEffect(context, hasLocationPerm) {
        if (!hasLocationPerm) return@DisposableEffect onDispose {}
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@DisposableEffect onDispose {}

        runCatching {
            val cached = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
            if (cached != null) gpsLocation = cached
        }

        val locListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val current = gpsLocation
                if (current == null || location.accuracy <= current.accuracy || location.provider == LocationManager.GPS_PROVIDER) {
                    gpsLocation = location
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        runCatching {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1200L, 0.5f, locListener)
            }
        }
        runCatching {
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000L, 2f, locListener)
            }
        }

        onDispose {
            runCatching { lm.removeUpdates(locListener) }
        }
    }

    val degInt = compass.azimuthDegrees.roundToInt() % 360
    val dirInfo = remember(degInt) { directionInfoFor(degInt.toFloat()) }
    val lockDelta = lockedBearing?.let { target ->
        ((target - degInt + 540) % 360) - 180
    }

    val forestGreen = CompassForestGreen
    val royalGold = CompassRoyalGold
    val royalGoldDark = CompassRoyalGoldDark
    val royalGoldSoft = CompassRoyalGoldLight

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val statusTopInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val safeDrawingBottom = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
        val effectiveNavInset = maxOf(navBottomInset, safeDrawingBottom)
        // Strict safe area: max(4.5rem, calc(env(safe-area-inset-bottom) + 3rem))
        val safeBottomPadding = maxOf(effectiveNavInset + 48.dp, 72.dp)

        Box(modifier = Modifier.fillMaxSize()) {
            // Full-screen Girnar mountain sunrise, forest, Asiatic lion, chital deer, peacock & watch-tower
            GirnarScenicCompassBackdrop(modifier = Modifier.fillMaxSize())

            val loc = gpsLocation
            val latCopy6 = loc?.let { String.format(Locale.US, "%.6f", it.latitude) }
            val lngCopy6 = loc?.let { String.format(Locale.US, "%.6f", it.longitude) }
            val altText = if (loc != null && loc.hasAltitude()) "${loc.altitude.roundToInt()} m" else null
            val accBadgeText = if (loc != null && loc.hasAccuracy()) {
                "GPS: ±${loc.accuracy.roundToInt()} m"
            } else {
                "GPS લોકેશન"
            }

            fun copyGpsToClipboard() {
                if (!hasLocationPerm) {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                    return
                }
                if (loc != null && latCopy6 != null && lngCopy6 != null) {
                    val clipPayload = buildString {
                        append("$latCopy6, $lngCopy6")
                        if (!altText.isNullOrBlank()) append(" | ઊંચાઈ: $altText")
                    }
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(ClipData.newPlainText("GPS Coordinates", clipPayload))
                    Toast.makeText(
                        context,
                        "GPS કોપી થયા: $latCopy6, $lngCopy6",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(context, "GPS લોકેશન શોધાઈ રહ્યું છે...", Toast.LENGTH_SHORT).show()
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                // Compact dial in upper ~55% (sky & mountain peaks): min(66vw, 255dp)
                val dialSize = minOf(maxWidth * 0.66f, 255.dp)

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Top
                ) {
                    // 1. Official Gujarat Forest Department Header (∞, Spirit Level 🎯, ×)
                    CurvedOfficialCompassHeader(
                        statusTopInset = statusTopInset,
                        onCalibrateClick = { showCalibrateDialog = true },
                        onSpiritLevelClick = { showSpiritLevelDialog = true },
                        onCloseClick = onDismiss
                    )

                    Spacer(Modifier.height(8.dp))

                    // 2. Royal Brass Dial positioned over sky & mountains
                    GirnarRoyalBrassDial(
                        azimuthDegrees = if (compass.hasSensor) compass.azimuthDegrees else 0f,
                        degInt = degInt,
                        directionFullLabel = dirInfo.fullLabel,
                        hasSensor = compass.hasSensor,
                        lockedBearing = lockedBearing,
                        dialSize = dialSize
                    )

                    // Subtle optional guidance pill only when bearing is locked
                    if (lockedBearing != null && lockDelta != null) {
                        Spacer(Modifier.height(6.dp))
                        val aligned = kotlin.math.abs(lockDelta) <= 4
                        val guideText = when {
                            aligned -> "✓ સીધી દિશા ($lockedBearing°)"
                            lockDelta > 0 -> "$lockDelta° જમણે • લક્ષ્ય: $lockedBearing°"
                            else -> "${-lockDelta}° ડાબે • લક્ષ્ય: $lockedBearing°"
                        }
                        Surface(
                            color = if (aligned) CompassForestGreen else CompassCreamWhite.copy(alpha = 0.96f),
                            shape = RoundedCornerShape(50),
                            shadowElevation = 3.dp,
                            border = BorderStroke(1.2.dp, if (aligned) CompassRoyalGoldLight else CompassRoyalGold)
                        ) {
                            Text(
                                text = guideText,
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = if (aligned) CompassRoyalGoldLight else CompassForestGreen,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // 3. Single Neat Row: 2 Pill Buttons (Lock Bearing | GPS + Copy)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 340.dp)
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isLocked = lockedBearing != null
                        // Left Button: દિશા લોક / અનલોક
                        Surface(
                            onClick = {
                                if (compass.hasSensor) {
                                    lockedBearing = if (isLocked) null else degInt
                                }
                            },
                            enabled = compass.hasSensor,
                            shape = RoundedCornerShape(50),
                            color = if (compass.hasSensor) CompassForestGreen else CompassForestGreen.copy(alpha = 0.55f),
                            border = BorderStroke(1.3.dp, CompassRoyalGold),
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("compass_lock_bearing_btn")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (isLocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                                    contentDescription = if (isLocked) "દિશા અનલોક" else "દિશા લોક",
                                    tint = CompassRoyalGoldLight,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (isLocked) "દિશા અનલોક" else "દિશા લોક ($degInt°)",
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        }

                        // Right Button: GPS + Copy icon
                        Surface(
                            onClick = { copyGpsToClipboard() },
                            shape = RoundedCornerShape(50),
                            color = CompassCreamWhite,
                            border = BorderStroke(1.3.dp, CompassRoyalGold),
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("compass_grid_copy_gps_btn")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LocationOn,
                                        contentDescription = "GPS લોકેશન",
                                        tint = CompassForestGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = accBadgeText,
                                        fontFamily = if (loc != null && loc.hasAccuracy()) HeaderEnglishSansFamily else GujaratiFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = CompassForestGreen,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "GPS કોપી કરો",
                                    tint = CompassForestGreen,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSpiritLevelDialog) {
        val isFlat = compass.hasSensor &&
            kotlin.math.abs(compass.pitchDegrees) <= 4f &&
            kotlin.math.abs(compass.rollDegrees) <= 4f
        AlertDialog(
            onDismissRequest = { showSpiritLevelDialog = false },
            containerColor = CompassCreamWhite,
            shape = RoundedCornerShape(20.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "સ્પિરિટ લેવલ (Bubble Level)",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = forestGreen
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CompassSpiritLevelIndicator(
                        pitchDegrees = compass.pitchDegrees,
                        rollDegrees = compass.rollDegrees,
                        hasSensor = compass.hasSensor,
                        modifier = Modifier.size(144.dp)
                    )
                    Surface(
                        color = if (isFlat) forestGreen else royalGold.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.2.dp, royalGold)
                    ) {
                        Text(
                            text = when {
                                !compass.hasSensor -> "સેન્સર ઉપલબ્ધ નથી"
                                isFlat -> "સમતળ ✓"
                                else -> "ઢાળ છે — ફોન સીધો રાખો"
                            },
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (isFlat) royalGoldSoft else forestGreen,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Pitch", fontFamily = HeaderEnglishSansFamily, fontSize = 11.sp, color = Color(0xFF475569))
                            Text(
                                text = if (compass.hasSensor) "${compass.pitchDegrees.roundToInt()}°" else "—",
                                fontFamily = HeaderEnglishSansFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = forestGreen,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Roll", fontFamily = HeaderEnglishSansFamily, fontSize = 11.sp, color = Color(0xFF475569))
                            Text(
                                text = if (compass.hasSensor) "${compass.rollDegrees.roundToInt()}°" else "—",
                                fontFamily = HeaderEnglishSansFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = forestGreen,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showSpiritLevelDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = forestGreen, contentColor = royalGoldSoft),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("બંધ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showCalibrateDialog) {
        val accLabel = when (compass.sensorAccuracy) {
            SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> "ઉત્તમ (High)"
            SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> "મધ્યમ (Medium)"
            SensorManager.SENSOR_STATUS_ACCURACY_LOW -> "ઓછી (Low)"
            else -> "કૅલિબ્રેશન જરૂરી"
        }
        val accColor = when (compass.sensorAccuracy) {
            SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> Color(0xFF15803D)
            SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> Color(0xFFB45309)
            else -> Color(0xFFB91C1C)
        }
        AlertDialog(
            onDismissRequest = { showCalibrateDialog = false },
            containerColor = CompassCreamWhite,
            shape = RoundedCornerShape(18.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.ScreenRotation, contentDescription = null, tint = royalGoldDark)
                    Text(
                        text = "હોકાયંત્ર કૅલિબ્રેટ કરો",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = forestGreen
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = accColor.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, accColor.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "સેન્સર સ્થિતિ: $accLabel",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = accColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    Text(
                        text = "ચોક્કસ દિશા માટે ફોનને હવામાં '8' (આઠડા) ના આકારમાં ધીમેથી 3-4 વખત ફેરવો. આસપાસ ચુંબક, વાહન કે વીજળીના તારથી દૂર રાખો.",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = Color(0xFF1E293B)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showCalibrateDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = forestGreen, contentColor = royalGoldSoft),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("સમજાઈ ગયું", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun CompassSpiritLevelIndicator(
    pitchDegrees: Float,
    rollDegrees: Float,
    hasSensor: Boolean,
    modifier: Modifier = Modifier
) {
    val isLevel = hasSensor && kotlin.math.abs(pitchDegrees) <= 4f && kotlin.math.abs(rollDegrees) <= 4f
    val forestGreen = Color(0xFF0B3624)
    val levelGreen = Color(0xFF15803D)
    val royalGold = Color(0xFFD4AF37)

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension / 2f - 1.dp.toPx()

        val strokeScale = (r / 12.dp.toPx()).coerceIn(1f, 2.2f)
        val bubbleR = (r * 0.22f).coerceAtLeast(3.8.dp.toPx())

        drawCircle(
            color = if (isLevel) levelGreen.copy(alpha = 0.14f) else Color(0xFFF1F5F1),
            radius = r,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = if (isLevel) levelGreen else royalGold.copy(alpha = 0.85f),
            radius = r,
            center = Offset(cx, cy),
            style = Stroke(width = 1.2.dp.toPx() * strokeScale)
        )
        // Center target ring for precision reading
        drawCircle(
            color = forestGreen.copy(alpha = 0.25f),
            radius = bubbleR * 1.25f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx() * strokeScale)
        )
        // Subtle '+' crosshair
        drawLine(
            color = forestGreen.copy(alpha = 0.25f),
            start = Offset(cx - r * 0.68f, cy),
            end = Offset(cx + r * 0.68f, cy),
            strokeWidth = 0.9.dp.toPx() * strokeScale
        )
        drawLine(
            color = forestGreen.copy(alpha = 0.25f),
            start = Offset(cx, cy - r * 0.68f),
            end = Offset(cx, cy + r * 0.68f),
            strokeWidth = 0.9.dp.toPx() * strokeScale
        )
        val normX = (rollDegrees / 25f).coerceIn(-1f, 1f)
        val normY = (pitchDegrees / 25f).coerceIn(-1f, 1f)
        val dotOffset = Offset(cx + normX * (r * 0.58f), cy - normY * (r * 0.58f))
        drawCircle(
            color = if (isLevel) levelGreen else royalGold,
            radius = bubbleR,
            center = dotOffset
        )
        if (isLevel) {
            drawCircle(
                color = royalGold,
                radius = bubbleR + 1.5.dp.toPx() * strokeScale,
                center = dotOffset,
                style = Stroke(width = 0.9.dp.toPx() * strokeScale)
            )
        }
    }
}


