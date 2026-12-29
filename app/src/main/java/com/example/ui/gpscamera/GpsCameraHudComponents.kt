package com.example.ui.gpscamera

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

@Composable
internal fun GpsCameraTopBar(
    hasNote: Boolean,
    nightMode: Boolean,
    gpsLocked: Boolean,
    showLevel: Boolean,
    aeLocked: Boolean,
    showGrid: Boolean,
    timer: GpsTimerOption,
    onBack: () -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleGpsLock: () -> Unit,
    onOpenNote: () -> Unit,
    onToggleLevel: () -> Unit,
    onToggleAeLock: () -> Unit,
    onToggleGrid: () -> Unit,
    onCycleTimer: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val neutralTint = Color.White.copy(alpha = 0.85f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(HeaderDeepGreen.copy(alpha = 0.90f))
            .statusBarsPadding()
            .padding(horizontal = 4.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: ← BACK (uppercase English)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onBack)
                .padding(horizontal = 5.dp, vertical = 8.dp)
                .testTag("gps_camera_back_btn")
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "BACK",
                tint = HeroPillGoldBg,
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

        // Right Controls right after ← BACK: Night | GPS Lock | Note | Level | AE | Grid | Timer | Settings
        // Weighted slots keep all 8 controls visible on 360dp phones with full 48dp vertical touch target
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier.weight(1f)
        ) {
            // 1. Night Mode icon (neutral OFF, gold ON)
            TopBarIconSlot(
                onClick = onToggleNightMode,
                testTag = "gps_camera_night_mode_btn",
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (nightMode) HeaderRoyalGold.copy(alpha = 0.28f) else Color.Transparent)
                ) {
                    Icon(
                        imageVector = Icons.Filled.NightlightRound,
                        contentDescription = "નાઈટ મોડ",
                        tint = if (nightMode) HeroPillGoldBg else neutralTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 2. GPS Lock icon (neutral OFF, green/gold locked)
            TopBarIconSlot(
                onClick = onToggleGpsLock,
                testTag = "gps_camera_lock_btn",
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (gpsLocked) Color(0xFF16A34A).copy(alpha = 0.35f) else Color.Transparent)
                ) {
                    Icon(
                        imageVector = if (gpsLocked) Icons.Filled.Lock else Icons.Filled.LocationOn,
                        contentDescription = if (gpsLocked) "GPS અનલોક" else "GPS લોક",
                        tint = if (gpsLocked) Color(0xFF4ADE80) else neutralTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 3. Note icon
            TopBarIconSlot(
                onClick = onOpenNote,
                testTag = "gps_camera_note_btn",
                modifier = Modifier.weight(1f)
            ) {
                Box(contentAlignment = Alignment.TopEnd) {
                    Icon(
                        imageVector = Icons.Filled.EditNote,
                        contentDescription = "લખાણ/નોંધ ઉમેરો",
                        tint = if (hasNote) HeroPillGoldBg else neutralTint,
                        modifier = Modifier.size(20.dp)
                    )
                    if (hasNote) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF4ADE80))
                        )
                    }
                }
            }

            // 4. Auto-Level icon (OFF / neutral white-gray by default)
            TopBarIconSlot(
                onClick = onToggleLevel,
                testTag = "gps_camera_level_btn",
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.Straighten,
                    contentDescription = "ઓટો-લેવલ",
                    tint = if (showLevel) Color(0xFF4ADE80) else neutralTint,
                    modifier = Modifier.size(18.dp)
                )
            }

            // 5. AE Lock text button (OFF / neutral white by default)
            TopBarIconSlot(
                onClick = onToggleAeLock,
                testTag = "gps_camera_ae_lock_btn",
                modifier = Modifier.weight(0.95f)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (aeLocked) HeroPillGoldBg.copy(alpha = 0.22f) else Color.Transparent)
                        .padding(horizontal = 3.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (aeLocked) "AE*" else "AE",
                        style = TextStyle(
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (aeLocked) HeroPillGoldBg else neutralTint
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // 6. Grid (3x3) icon (OFF / neutral white-gray by default)
            TopBarIconSlot(
                onClick = onToggleGrid,
                testTag = "gps_camera_grid_btn",
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (showGrid) Icons.Filled.GridOn else Icons.Filled.GridOff,
                    contentDescription = "ગ્રીડ (3x3)",
                    tint = if (showGrid) HeroPillGoldBg else neutralTint,
                    modifier = Modifier.size(17.dp)
                )
            }

            // 7. Timer control (OFF / neutral white by default)
            TopBarIconSlot(
                onClick = onCycleTimer,
                testTag = "gps_camera_timer_btn",
                modifier = Modifier.weight(if (timer != GpsTimerOption.OFF) 1.25f else 1f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = "ટાઈમર",
                        tint = if (timer != GpsTimerOption.OFF) HeroPillGoldBg else neutralTint,
                        modifier = Modifier.size(15.dp)
                    )
                    if (timer != GpsTimerOption.OFF) {
                        Text(
                            text = timer.label,
                            style = TextStyle(
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = HeroPillGoldBg,
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // 8. Settings icon
            TopBarIconSlot(
                onClick = onOpenSettings,
                testTag = "gps_camera_settings_btn",
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "સેટિંગ્સ",
                    tint = neutralTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun TopBarIconSlot(
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        content = content
    )
}

@Composable
internal fun GpsLiveTelemetryHud(
    liveDateTime: String,
    storageGb: String,
    gpsFix: GpsCameraFix,
    orientation: GpsOrientationState,
    decimalPlaces: Int,
    beatName: String,
    activeNote: String,
    resolutionLabel: String,
    modifier: Modifier = Modifier
) {
    val signalColor = when (gpsFix.signalQuality) {
        GpsSignalQuality.PERFECT -> Color(0xFF4ADE80)
        GpsSignalQuality.FAIR -> Color(0xFFFACC15)
        GpsSignalQuality.WEAK -> Color(0xFFEF4444)
        GpsSignalQuality.SEARCHING -> Color(0xFFEF4444)
    }

    val gpsLine = if (gpsFix.hasFix) {
        "GPS: ${gpsFix.formatLatLng(decimalPlaces)} (${gpsFix.formatAccuracy()} • ${gpsFix.signalQuality.labelGu})"
    } else {
        "GPS: શોધાઈ રહ્યું છે... (${gpsFix.signalQuality.labelGu})"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(HeaderDeepGreen.copy(alpha = 0.78f))
    ) {
        HorizontalDivider(color = HeaderRoyalGold.copy(alpha = 0.45f), thickness = 0.75.dp)

        // Compact half-height strip (py-1.5 px-2.5 equivalent)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(signalColor)
                )
                Text(
                    text = gpsLine,
                    style = TextStyle(
                        fontFamily = HeaderEnglishSansFamily,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = HeroPillGoldBg,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = "ઊંચાઈ: ${gpsFix.formatAltitude()} | Heading: ${orientation.formatHeading(gpsFix.bearingDeg)} | $beatName",
                style = TextStyle(
                    fontFamily = GujaratiFontFamily,
                    fontSize = 9.5.sp,
                    lineHeight = 11.5.sp,
                    color = Color.White.copy(alpha = 0.94f),
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = "$liveDateTime • Storage: $storageGb • $resolutionLabel",
                style = TextStyle(
                    fontFamily = HeaderEnglishSansFamily,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    color = Color(0xFFD1FAE5).copy(alpha = 0.92f),
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (activeNote.isNotBlank()) {
                Text(
                    text = "નોંધ: $activeNote",
                    style = TextStyle(
                        fontFamily = GujaratiFontFamily,
                        fontSize = 9.5.sp,
                        lineHeight = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFFEF08A)
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        HorizontalDivider(color = HeaderRoyalGold.copy(alpha = 0.40f), thickness = 0.6.dp)
    }
}

private val SLIDER_BOX_WIDTH = 56.dp
private val SLIDER_BOX_HEIGHT = 256.dp

/**
 * Symmetric Left ZOOM Control Box (56.dp x 256.dp) matching Right EV box identically.
 * Supports smooth logarithmic scaling from 1.0x up to hardwareMax / 100.0x unlimited digital zoom.
 */
@Composable
internal fun LeftZoomControlRail(
    zoomRatio: Float,
    minZoom: Float,
    maxZoom: Float,
    onZoomSelected: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeMin = minZoom.coerceAtLeast(1f)
    val safeMax = maxZoom.coerceAtLeast(10f)

    // Map zoom ratio logarithmically to [0f..1f] so 1x-5x has fine precision while reaching 100x smoothly.
    val lnMin = ln(safeMin.toDouble())
    val lnMax = ln(safeMax.toDouble())
    val sliderPos = if (lnMax > lnMin) {
        ((ln(zoomRatio.coerceIn(safeMin, safeMax).toDouble()) - lnMin) / (lnMax - lnMin)).toFloat().coerceIn(0f, 1f)
    } else 0f

    fun posToZoom(pos: Float): Float {
        val clamped = pos.coerceIn(0f, 1f).toDouble()
        return kotlin.math.exp(lnMin + clamped * (lnMax - lnMin)).toFloat().coerceIn(safeMin, safeMax)
    }

    fun stepZoom(deltaFactor: Double) {
        val next = (zoomRatio.toDouble() * deltaFactor).toFloat().coerceIn(safeMin, safeMax)
        onZoomSelected(next)
    }

    Surface(
        color = Color.Black.copy(alpha = 0.36f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier
            .padding(start = 8.dp)
            .width(SLIDER_BOX_WIDTH)
            .height(SLIDER_BOX_HEIGHT)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = { stepZoom(1.35) },
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 36.dp)
                    .size(34.dp)
                    .testTag("gps_camera_zoom_plus_btn")
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = "ઝૂમ વધારો",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }

            VerticalSlider(
                value = sliderPos,
                onValueChange = { pos -> onZoomSelected(posToZoom(pos)) },
                valueRange = 0f..1f,
                thumbColor = HeroPillGoldBg,
                trackColor = HeaderRoyalGold,
                modifier = Modifier.height(132.dp)
            )

            IconButton(
                onClick = { stepZoom(1.0 / 1.35) },
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 36.dp)
                    .size(34.dp)
                    .testTag("gps_camera_zoom_minus_btn")
            ) {
                Icon(
                    Icons.Filled.Remove,
                    contentDescription = "ઝૂમ ઘટાડો",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = String.format(Locale.US, "%.1fx", zoomRatio),
                style = TextStyle(
                    fontFamily = HeaderEnglishSansFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = HeroPillGoldBg,
                    fontFeatureSettings = "tnum",
                    textAlign = TextAlign.Center
                ),
                maxLines = 1
            )
        }
    }
}

/**
 * Symmetric Right BRIGHTNESS / EV Control Box (56.dp x 256.dp) identical in size & shape to Zoom box.
 */
@Composable
internal fun RightExposureControlRail(
    evDisplayValue: Float,
    onEvDisplayChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.Black.copy(alpha = 0.36f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier
            .padding(end = 8.dp)
            .width(SLIDER_BOX_WIDTH)
            .height(SLIDER_BOX_HEIGHT)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = { onEvDisplayChange((evDisplayValue + 0.5f).coerceIn(-2f, 2f)) },
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 36.dp)
                    .size(34.dp)
                    .testTag("gps_camera_ev_plus_btn")
            ) {
                Icon(
                    Icons.Filled.WbSunny,
                    contentDescription = "બ્રાઈટનેસ EV વધારો",
                    tint = HeroPillGoldBg,
                    modifier = Modifier.size(18.dp)
                )
            }

            VerticalSlider(
                value = evDisplayValue.coerceIn(-2f, 2f),
                onValueChange = { onEvDisplayChange(it.coerceIn(-2f, 2f)) },
                valueRange = -2f..2f,
                thumbColor = Color.White,
                trackColor = HeroPillGoldBg,
                modifier = Modifier.height(132.dp)
            )

            IconButton(
                onClick = { onEvDisplayChange(0f) },
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 36.dp)
                    .size(34.dp)
                    .testTag("gps_camera_ev_reset_btn")
            ) {
                Icon(
                    Icons.Filled.Exposure,
                    contentDescription = "EV રીસેટ",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }

            Text(
                text = String.format(Locale.US, "%+.1f EV", evDisplayValue),
                style = TextStyle(
                    fontFamily = HeaderEnglishSansFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    fontFeatureSettings = "tnum",
                    textAlign = TextAlign.Center
                ),
                maxLines = 1
            )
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
