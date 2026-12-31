package com.example.ui.gpscamera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderEnglishSansFamily
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

internal val CameraForestGreen = Color(0xFF143627)
internal val CameraHeritageGold = Color(0xFFB58D31)
internal val CameraGoldLight = Color(0xFFEBD17E)

@Composable
internal fun GpsCameraTopBar(
    orientationLocked: Boolean,
    wbAuto: Boolean,
    aeLocked: Boolean,
    gridLevelOn: Boolean,
    timer: GpsTimerOption,
    evDisplay: Float,
    evVisible: Boolean,
    flashMode: GpsFlashMode,
    autoAiEnabled: Boolean,
    onBack: () -> Unit,
    onToggleOrientationLock: () -> Unit,
    onToggleWbAuto: () -> Unit,
    onToggleAeLock: () -> Unit,
    onToggleGridLevel: () -> Unit,
    onCycleTimer: () -> Unit,
    onToggleEvSlider: () -> Unit,
    onCycleFlash: () -> Unit,
    onToggleAutoAi: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val neutralTint = Color.White.copy(alpha = 0.88f)
    val scrollState = rememberScrollState()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(CameraForestGreen)
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left pinned: ← BACK
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onBack)
                .padding(horizontal = 6.dp, vertical = 8.dp)
                .testTag("gps_camera_back_btn")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "BACK",
                tint = CameraGoldLight,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(2.dp))
            Text(
                text = "BACK",
                style = TextStyle(
                    fontFamily = HeaderEnglishSansFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.4.sp,
                    color = Color.White
                ),
                maxLines = 1,
                softWrap = false
            )
        }

        // Center-Right scrollable quick controls so nothing clips on compact phones
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(scrollState)
                .padding(horizontal = 2.dp)
        ) {
            // 1. Orientation Lock
            TopBarQuickAction(
                onClick = onToggleOrientationLock,
                testTag = "gps_camera_orient_lock_btn"
            ) {
                Icon(
                    imageVector = if (orientationLocked) Icons.Filled.ScreenLockRotation else Icons.Filled.ScreenRotation,
                    contentDescription = "ઓરિએન્ટેશન લોક",
                    tint = if (orientationLocked) CameraHeritageGold else neutralTint,
                    modifier = Modifier.size(17.dp)
                )
            }

            // 2. WB Auto
            TopBarQuickAction(
                onClick = onToggleWbAuto,
                testTag = "gps_camera_wb_btn"
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "WB",
                        style = TextStyle(
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 9.5.sp,
                            lineHeight = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (wbAuto) CameraGoldLight else neutralTint
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = if (wbAuto) "Auto" else "Lock",
                        style = TextStyle(
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 7.5.sp,
                            lineHeight = 8.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (wbAuto) Color.White.copy(alpha = 0.85f) else CameraHeritageGold
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // 3. AE Lock
            TopBarQuickAction(
                onClick = onToggleAeLock,
                testTag = "gps_camera_ae_lock_btn"
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (aeLocked) CameraHeritageGold.copy(alpha = 0.28f) else Color.Transparent)
                        .border(
                            width = if (aeLocked) 1.dp else 0.dp,
                            color = if (aeLocked) CameraHeritageGold else Color.Transparent,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (aeLocked) "AE*" else "AE",
                        style = TextStyle(
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (aeLocked) CameraGoldLight else neutralTint
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // 4. Grid / Level (On / Off)
            TopBarQuickAction(
                onClick = onToggleGridLevel,
                testTag = "gps_camera_grid_level_btn"
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = if (gridLevelOn) Icons.Filled.GridOn else Icons.Filled.GridOff,
                        contentDescription = "ગ્રીડ અને લેવલ",
                        tint = if (gridLevelOn) CameraGoldLight else neutralTint,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (gridLevelOn) "On" else "Off",
                        style = TextStyle(
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (gridLevelOn) CameraGoldLight else neutralTint.copy(alpha = 0.72f)
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // 5. Timer (Off / 3s / 5s)
            TopBarQuickAction(
                onClick = onCycleTimer,
                testTag = "gps_camera_timer_btn"
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = "ટાઈમર",
                        tint = if (timer != GpsTimerOption.OFF) CameraGoldLight else neutralTint,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = timer.label,
                        style = TextStyle(
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (timer != GpsTimerOption.OFF) CameraGoldLight else neutralTint.copy(alpha = 0.72f),
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // 6. Exposure (±EV) — opens tap-free EV slider
            TopBarQuickAction(
                onClick = onToggleEvSlider,
                testTag = "gps_camera_ev_header_btn"
            ) {
                val evLabel = if (kotlin.math.abs(evDisplay) < 0.05f) "±EV"
                else String.format(Locale.US, "%+.1f", evDisplay)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (evVisible || kotlin.math.abs(evDisplay) >= 0.05f) CameraHeritageGold.copy(alpha = 0.25f) else Color.Transparent)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = evLabel,
                        style = TextStyle(
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (evVisible || kotlin.math.abs(evDisplay) >= 0.05f) CameraGoldLight else neutralTint,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // 7. Flash (Auto / On / Off / Torch)
            TopBarQuickAction(
                onClick = onCycleFlash,
                testTag = "gps_camera_flash_btn"
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = when (flashMode) {
                            GpsFlashMode.AUTO -> Icons.Filled.FlashAuto
                            GpsFlashMode.ON -> Icons.Filled.FlashOn
                            GpsFlashMode.OFF -> Icons.Filled.FlashOff
                            GpsFlashMode.TORCH -> Icons.Filled.Highlight
                        },
                        contentDescription = "ફ્લેશ: ${flashMode.labelGu}",
                        tint = if (flashMode == GpsFlashMode.OFF) neutralTint.copy(alpha = 0.65f) else CameraGoldLight,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = flashMode.labelGu,
                        style = TextStyle(
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (flashMode == GpsFlashMode.OFF) neutralTint.copy(alpha = 0.72f) else Color.White
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // 8. Auto / AI rounded pill (moved from bottom bar)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onToggleAutoAi)
                    .padding(horizontal = 3.dp)
                    .testTag("gps_camera_auto_ai_pill")
            ) {
                Surface(
                    color = if (autoAiEnabled) Color.White.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (autoAiEnabled) Color.White.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.16f)
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(if (autoAiEnabled) CameraHeritageGold else Color.White.copy(alpha = 0.45f))
                        )
                        Text(
                            text = "Auto / AI",
                            style = TextStyle(
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                letterSpacing = 0.2.sp
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Far Right pinned: Settings Gear Icon ONLY
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.testTag("gps_camera_settings_btn")
        ) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = "સેટિંગ્સ",
                tint = neutralTint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun TopBarQuickAction(
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 34.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp)
            .testTag(testTag),
        content = content
    )
}

/**
 * Exact 2-line compact live telemetry watermark overlay matching burned JPEG watermark:
 * Line 1: ● GPS: 21.5050848, 70.4782943 (±3.0m) • Altitude: 86.2 m • Heading: 33° (NE)
 * Line 2: 31/12/2026 12:22:00 | Storage: 157.1 GB • 8MP MAX • વિસ્તાર: દુબડી
 */
@Composable
internal fun GpsLiveTelemetryHud(
    liveDateTime: String,
    storageGb: String,
    gpsFix: GpsCameraFix,
    orientation: GpsOrientationState,
    decimalPlaces: Int,
    areaName: String,
    resolutionLabel: String,
    settings: GpsCameraSettings,
    modifier: Modifier = Modifier
) {
    val signalColor = when (gpsFix.signalQuality) {
        GpsSignalQuality.PERFECT -> Color(0xFF4ADE80)
        GpsSignalQuality.FAIR -> Color(0xFFFACC15)
        GpsSignalQuality.WEAK, GpsSignalQuality.SEARCHING -> Color(0xFFEF4444)
    }

    val line1Parts = mutableListOf<String>()
    if (settings.showGps) {
        val gpsText = if (gpsFix.hasFix) {
            "GPS: ${gpsFix.formatLatLng(decimalPlaces)} (${gpsFix.formatAccuracy()})"
        } else {
            "GPS: N/A"
        }
        line1Parts.add(gpsText)
    }
    if (settings.showAltitude) {
        line1Parts.add("Altitude: ${gpsFix.formatAltitude()}")
    }
    if (settings.showHeading) {
        line1Parts.add("Heading: ${orientation.formatHeading(gpsFix.bearingDeg)}")
    }
    val line1Text = line1Parts.joinToString(" • ")

    val line2Meta = mutableListOf<String>()
    if (storageGb.isNotBlank()) line2Meta.add("Storage: $storageGb")
    if (resolutionLabel.isNotBlank()) line2Meta.add(resolutionLabel)
    val cleanArea = areaName.trim()
    if (cleanArea.isNotBlank()) line2Meta.add("વિસ્તાર: $cleanArea")

    val line2Text = buildString {
        if (settings.showDateTime) append(liveDateTime)
        if (line2Meta.isNotEmpty()) {
            if (isNotEmpty()) append(" | ")
            append(line2Meta.joinToString(" • "))
        }
    }

    if (line1Text.isBlank() && line2Text.isBlank()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(CameraForestGreen.copy(alpha = 0.80f))
    ) {
        HorizontalDivider(color = CameraHeritageGold.copy(alpha = 0.50f), thickness = 0.75.dp)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            if (line1Text.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (settings.showGps) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(signalColor)
                        )
                    }
                    Text(
                        text = line1Text,
                        style = TextStyle(
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 9.5.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = CameraGoldLight,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (line2Text.isNotBlank()) {
                Text(
                    text = line2Text,
                    style = TextStyle(
                        fontFamily = GujaratiFontFamily,
                        fontSize = 9.sp,
                        lineHeight = 11.5.sp,
                        color = Color.White.copy(alpha = 0.94f),
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        HorizontalDivider(color = CameraHeritageGold.copy(alpha = 0.42f), thickness = 0.6.dp)
    }
}

/**
 * Compact horizontal Zoom bar docked centered right above the mode strip:
 * [ 1.0x ]  ( - )  --|---|---|---|---|--  ( + )
 */
@Composable
internal fun HorizontalZoomSliderBar(
    zoomRatio: Float,
    minZoom: Float,
    maxZoom: Float,
    onZoomSelected: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeMin = minZoom.coerceAtLeast(1f)
    val safeMax = maxZoom.coerceAtLeast(10f)
    val lnMin = ln(safeMin.toDouble())
    val lnMax = ln(safeMax.toDouble())

    val sliderPos = if (lnMax > lnMin) {
        ((ln(zoomRatio.coerceIn(safeMin, safeMax).toDouble()) - lnMin) / (lnMax - lnMin)).toFloat().coerceIn(0f, 1f)
    } else 0f

    fun posToZoom(pos: Float): Float {
        val clamped = pos.coerceIn(0f, 1f).toDouble()
        return exp(lnMin + clamped * (lnMax - lnMin)).toFloat().coerceIn(safeMin, safeMax)
    }

    fun stepZoom(factor: Double) {
        onZoomSelected((zoomRatio.toDouble() * factor).toFloat().coerceIn(safeMin, safeMax))
    }

    Surface(
        color = Color.Black.copy(alpha = 0.42f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier
            .padding(horizontal = 16.dp)
            .widthIn(max = 320.dp)
            .fillMaxWidth()
            .height(40.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = String.format(Locale.US, "%.1fx", zoomRatio),
                style = TextStyle(
                    fontFamily = HeaderEnglishSansFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CameraGoldLight,
                    fontFeatureSettings = "tnum",
                    textAlign = TextAlign.Center
                ),
                maxLines = 1,
                modifier = Modifier
                    .width(40.dp)
                    .padding(start = 4.dp)
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { stepZoom(1.0 / 1.25) }
                    .testTag("gps_camera_zoom_minus_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Remove,
                    contentDescription = "ઝૂમ ઘટાડો",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }

            // Tick marks behind Slider track + Heritage Gold indicator handle
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .padding(horizontal = 10.dp)
                ) {
                    val tickCount = 13
                    val midY = size.height / 2f
                    for (i in 0 until tickCount) {
                        val x = size.width * (i.toFloat() / (tickCount - 1))
                        val isMajor = i % 3 == 0
                        val halfH = if (isMajor) size.height * 0.44f else size.height * 0.24f
                        drawLine(
                            color = Color.White.copy(alpha = if (isMajor) 0.55f else 0.28f),
                            start = Offset(x, midY - halfH),
                            end = Offset(x, midY + halfH),
                            strokeWidth = if (isMajor) 2f else 1.2f,
                            cap = StrokeCap.Round
                        )
                    }
                }

                Slider(
                    value = sliderPos,
                    onValueChange = { onZoomSelected(posToZoom(it)) },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = CameraHeritageGold,
                        activeTrackColor = CameraHeritageGold.copy(alpha = 0.85f),
                        inactiveTrackColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gps_camera_zoom_slider")
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { stepZoom(1.25) }
                    .testTag("gps_camera_zoom_plus_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "ઝૂમ વધારો",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Tap-to-Focus golden ring + adjacent compact Exposure/Brightness (EV) slider.
 * Hidden by default; appears when user taps viewfinder or header ±EV button.
 */
@Composable
internal fun TapFocusRingAndEvOverlay(
    visible: Boolean,
    focusOffset: Offset,
    evDisplayValue: Float,
    onEvDisplayChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val containerW = constraints.maxWidth.toFloat()
            val containerH = constraints.maxHeight.toFloat()
            val ringSizePx = with(density) { 64.dp.toPx() }
            val sliderW = with(density) { 46.dp.toPx() }
            val sliderH = with(density) { 156.dp.toPx() }
            val gapPx = with(density) { 10.dp.toPx() }
            val topSafePx = with(density) { 116.dp.toPx() }
            val bottomSafePx = with(density) { 190.dp.toPx() }

            val centerX = focusOffset.x.coerceIn(ringSizePx * 0.6f, (containerW - ringSizePx * 0.6f).coerceAtLeast(ringSizePx * 0.6f))
            val centerY = focusOffset.y.coerceIn(topSafePx, (containerH - bottomSafePx).coerceAtLeast(topSafePx))

            val showOnRight = centerX + ringSizePx / 2f + gapPx + sliderW <= containerW - with(density) { 8.dp.toPx() }
            val sliderX = if (showOnRight) {
                centerX + ringSizePx / 2f + gapPx
            } else {
                (centerX - ringSizePx / 2f - gapPx - sliderW).coerceAtLeast(with(density) { 8.dp.toPx() })
            }
            val sliderY = (centerY - sliderH / 2f).coerceIn(
                topSafePx * 0.85f,
                (containerH - bottomSafePx * 0.7f - sliderH).coerceAtLeast(topSafePx * 0.85f)
            )

            // Heritage Gold Focus Ring
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (centerX - ringSizePx / 2f).roundToInt(),
                            (centerY - ringSizePx / 2f).roundToInt()
                        )
                    }
                    .size(64.dp)
                    .border(2.dp, CameraHeritageGold, CircleShape)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(CameraGoldLight)
                )
            }

            // Compact Adjacent Brightness / EV Slider
            Surface(
                color = Color.Black.copy(alpha = 0.48f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CameraHeritageGold.copy(alpha = 0.55f)),
                modifier = Modifier
                    .offset { IntOffset(sliderX.roundToInt(), sliderY.roundToInt()) }
                    .width(46.dp)
                    .height(156.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Icon(
                        imageVector = Icons.Filled.WbSunny,
                        contentDescription = "બ્રાઈટનેસ EV",
                        tint = CameraGoldLight,
                        modifier = Modifier.size(16.dp)
                    )

                    VerticalSlider(
                        value = evDisplayValue.coerceIn(-2f, 2f),
                        onValueChange = { onEvDisplayChange(it.coerceIn(-2f, 2f)) },
                        valueRange = -2f..2f,
                        thumbColor = CameraHeritageGold,
                        trackColor = CameraGoldLight,
                        modifier = Modifier
                            .height(100.dp)
                            .testTag("gps_camera_tap_ev_slider")
                    )

                    Text(
                        text = String.format(Locale.US, "%+.1f", evDisplayValue),
                        style = TextStyle(
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun VerticalSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    thumbColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        colors = SliderDefaults.colors(
            thumbColor = thumbColor,
            activeTrackColor = trackColor,
            inactiveTrackColor = Color.White.copy(alpha = 0.35f)
        ),
        modifier = modifier
            .graphicsLayer {
                rotationZ = 270f
                transformOrigin = TransformOrigin(0f, 0f)
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = constraints.minHeight,
                        maxWidth = constraints.maxHeight,
                        minHeight = constraints.minWidth,
                        maxHeight = constraints.maxWidth
                    )
                )
                layout(placeable.height, placeable.width) {
                    placeable.place(-placeable.width, 0)
                }
            }
    )
}
