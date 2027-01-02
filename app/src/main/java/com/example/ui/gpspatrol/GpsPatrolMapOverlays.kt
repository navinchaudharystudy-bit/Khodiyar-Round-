package com.example.ui.gpspatrol

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.PatrolSessionEntity
import com.example.ui.smartgps.SmartGpsFormatAndExport
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val PatrolForestGreen = Color(0xFF143627)
internal val PatrolHeaderSlate = Color(0xFF2C4E49)
internal val PatrolStatsBg = Color(0xFF2B3032)
internal val PatrolStatsBarBg = Color(0xFF222728)
internal val PatrolMintAccent = Color(0xFFA7D7C5)
internal val PatrolHeritageGold = Color(0xFFB58D31)
internal val GpsDarkPanel = Color(0xFF23282A)
internal val GpsDarkSurface = Color(0xFF2B3032)
internal val GpsDropdownBg = Color(0xFF1E2425)
internal val GpsDropdownBorder = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
internal val GpsDropdownShape = RoundedCornerShape(12.dp)
internal val GpsRecordRed = Color(0xFFE53935)
internal val GpsSaveGreen = Color(0xFF16A34A)
internal val GpsTabularStyle = TextStyle(
    fontFamily = HeaderEnglishSansFamily,
    fontFeatureSettings = "tnum"
)

@Composable
internal fun GpsCircularMapButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color = Color.White,
    containerColor: Color = Color.Black.copy(alpha = 0.50f),
    borderColor: Color = Color.White.copy(alpha = 0.16f),
    tag: String = "",
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 4.dp,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .then(if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(21.dp))
        }
    }
}

@Composable
internal fun GpsScaleBarBadge(label: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color.Black.copy(alpha = 0.52f),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.22f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label.ifBlank { "5 m" },
                style = GpsTabularStyle.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                ),
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .width(58.dp)
                    .height(2.5.dp)
                    .background(Color.White.copy(alpha = 0.9f))
            )
        }
    }
}

/**
 * Single vertical right-edge column with 4 equally spaced (12.dp) frosted circular controls:
 * 1. + (Zoom In)
 * 2. - (Zoom Out)
 * 3. ◎ (Live Location Target — Heritage Gold border & icon)
 * 4. ▶ (Start / Play Track Recording — switches to Pause/Stop while recording)
 */
@Composable
internal fun GpsRightControlsColumn(
    isTracking: Boolean,
    isPaused: Boolean,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onMyLocation: () -> Unit,
    onRecordOrPause: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GpsCircularMapButton(
            icon = Icons.Filled.Add,
            contentDescription = "Zoom In",
            tag = "gps_zoom_in_btn",
            onClick = onZoomIn
        )
        GpsCircularMapButton(
            icon = Icons.Filled.Remove,
            contentDescription = "Zoom Out",
            tag = "gps_zoom_out_btn",
            onClick = onZoomOut
        )
        GpsCircularMapButton(
            icon = Icons.Filled.MyLocation,
            contentDescription = "My Location",
            tint = PatrolMintAccent,
            borderColor = PatrolMintAccent.copy(alpha = 0.75f),
            tag = "gps_my_location_btn",
            onClick = onMyLocation
        )
    }
}

/**
 * Floating bottom-right recording controls shared across BOTH MAP and STATISTICS:
 * - Dark circle Stop (red ■) button when tracking/paused
 * - Larger red circle Start / Pause / Resume (▶ / ⏸) button
 */
@Composable
internal fun GpsRecordingActionFabs(
    isTracking: Boolean,
    isPaused: Boolean,
    onRecordOrPause: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isTracking) {
            Surface(
                onClick = onStop,
                shape = CircleShape,
                color = Color(0xFF1D2223),
                border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.22f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("gps_patrol_stop_fab")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Stop,
                        contentDescription = "Stop Recording",
                        tint = GpsRecordRed,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
        Surface(
            onClick = onRecordOrPause,
            shape = CircleShape,
            color = GpsRecordRed,
            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.30f)),
            shadowElevation = 8.dp,
            modifier = Modifier
                .size(58.dp)
                .testTag("gps_patrol_record_fab")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = when {
                        !isTracking || isPaused -> Icons.Filled.PlayArrow
                        else -> Icons.Filled.Pause
                    },
                    contentDescription = when {
                        !isTracking -> "Start Track Recording"
                        isPaused -> "Resume Recording"
                        else -> "Pause Recording"
                    },
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}

@Composable
internal fun GpsCompactStatusBar(
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    speedKmh: Double,
    gnssInfo: GnssLiveInfo,
    accuracyMeters: Float?,
    liveLat: Double?,
    liveLng: Double?,
    liveAlt: Double?,
    headingDeg: Float,
    elapsedSeconds: Long,
    distanceKm: Double,
    isTracking: Boolean,
    tracking24x7Enabled: Boolean,
    showTrafficLight: Boolean,
    activeGpsMode: GpsPowerAutoMode,
    coordFormat: GpsCoordFormat,
    distanceUnit: GpsDistanceUnit,
    altitudeUnit: GpsAltitudeUnit,
    movementDurationSec: Long,
    onSelectGpsMode: (GpsPowerAutoMode) -> Unit,
    onToggle24x7: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenSos: () -> Unit,
    onCopyCoords: () -> Unit,
    modifier: Modifier = Modifier
) {
    val satUsed = gnssInfo.usedSatellites
    val satVis = gnssInfo.visibleSatellites
    val gnssText = if (satVis > 0) "GNSS $satUsed/$satVis" else "GNSS --/--"
    val accText = if (accuracyMeters != null && accuracyMeters > 0f) "±${accuracyMeters.toInt()} m" else "±-- m"

    val altDisplay = if (liveAlt != null && !liveAlt.isNaN() && liveAlt != 0.0) {
        GpsPatrolHelpers.formatAltitude(liveAlt, altitudeUnit)
    } else "---"

    Surface(
        color = PatrolStatsBarBg.copy(alpha = 0.96f),
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .testTag("gps_compact_status_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f), thickness = 0.8.dp)
            // Dark Telemetry Row: ^ | 0 km/h | GNSS XX/YY | ±X m | 00:00:00 | X m
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                    contentDescription = "સ્ટેટસ પેનલ ખોલો/બંધ કરો",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = String.format(Locale.US, "%.0f km/h", speedKmh.coerceAtLeast(0.0)),
                    style = GpsTabularStyle.copy(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    ),
                    maxLines = 1
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.09f),
                    border = BorderStroke(0.9.dp, PatrolMintAccent.copy(alpha = 0.40f))
                ) {
                    Text(
                        text = "$gnssText | $accText",
                        style = GpsTabularStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PatrolMintAccent
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = SmartGpsFormatAndExport.formatDuration(elapsedSeconds),
                    style = GpsTabularStyle.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isTracking) PatrolMintAccent else Color.White.copy(alpha = 0.85f)
                    ),
                    maxLines = 1
                )
                Text(
                    text = altDisplay,
                    style = GpsTabularStyle.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.82f)
                    ),
                    maxLines = 1
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GpsDarkSurface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusMetricTile("અંતર", GpsPatrolHelpers.formatDistance(distanceKm, distanceUnit), Modifier.weight(1f))
                        StatusMetricTile("ગતિ સમય", SmartGpsFormatAndExport.formatDuration(movementDurationSec), Modifier.weight(1f))
                        StatusMetricTile("ઊંચાઈ", GpsPatrolHelpers.formatAltitude(liveAlt, altitudeUnit), Modifier.weight(1f))
                        StatusMetricTile("દિશા", String.format(Locale.US, "%.0f°", headingDeg), Modifier.weight(1f))
                    }
                    // Manual 4-Mode GPS Power Switcher
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "GPS મોડ સ્વિચર (Auto / Manual)",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 10.5.sp,
                            color = HeroPillGoldBg
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GpsPowerAutoMode.entries.forEach { mode ->
                                val selected = mode == activeGpsMode
                                Surface(
                                    onClick = { onSelectGpsMode(mode) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) HeaderRoyalGold else GpsDarkPanel,
                                    border = BorderStroke(1.dp, if (selected) HeroPillGoldBg else HeaderRoyalGold.copy(alpha = 0.35f)),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = mode.shortLabel,
                                            fontFamily = HeaderEnglishSansFamily,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) HeaderDeepGreen else Color.White,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = mode.guHint,
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 9.5.sp,
                                            color = if (selected) HeaderDeepGreen.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.7f),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Surface(
                        onClick = onCopyCoords,
                        shape = RoundedCornerShape(10.dp),
                        color = GpsDarkPanel,
                        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = GpsPatrolHelpers.formatCoordinatePair(liveLat, liveLng, coordFormat),
                                style = GpsTabularStyle.copy(fontSize = 11.sp, color = Color.White),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Filled.ContentCopy, contentDescription = "કોપી", tint = HeroPillGoldBg, modifier = Modifier.size(16.dp))
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onToggle24x7,
                            border = BorderStroke(1.dp, if (tracking24x7Enabled) Color(0xFF4ADE80) else HeaderRoyalGold),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = if (tracking24x7Enabled) "24×7 ચાલુ" else "24×7 બંધ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                color = if (tracking24x7Enabled) Color(0xFF4ADE80) else Color.White,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenCamera,
                            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("કેમેરા", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp, color = Color.White)
                        }
                        OutlinedButton(
                            onClick = onOpenSos,
                            border = BorderStroke(1.dp, Color(0xFFFCA5A5).copy(alpha = 0.7f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("SOS", fontFamily = HeaderEnglishSansFamily, fontSize = 11.5.sp, color = Color(0xFFFCA5A5))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusMetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = GpsDarkPanel,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, fontFamily = GujaratiFontFamily, fontSize = 10.sp, color = HeroPillGoldBg.copy(alpha = 0.85f), maxLines = 1)
            Text(value, style = GpsTabularStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White), maxLines = 1)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MapLayersBottomSheet(
    settings: GpsMapDisplaySettings,
    onChange: (GpsMapDisplaySettings) -> Unit,
    onOpenAllDisplaySettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var colorExpanded by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GpsDarkPanel,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Map Layers",
                    fontFamily = HeaderEnglishSansFamily,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenAllDisplaySettings()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "All display settings",
                        fontFamily = HeaderEnglishSansFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HeroPillGoldBg
                    )
                }
            }

            // Provider switch
            Text("Provider", fontFamily = HeaderEnglishSansFamily, fontSize = 12.sp, color = HeroPillGoldBg)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GpsMapProvider.entries.forEach { p ->
                    val sel = settings.provider == p
                    val display = if (p == GpsMapProvider.CARTO) "MAPBOX / CARTO" else p.label
                    Surface(
                        onClick = { onChange(settings.copy(provider = p)) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (sel) HeaderRoyalGold else GpsDarkSurface,
                        border = BorderStroke(1.dp, if (sel) HeroPillGoldBg else Color.White.copy(alpha = 0.2f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                            Text(
                                text = display,
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = if (p == GpsMapProvider.CARTO) 10.sp else 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) HeaderDeepGreen else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Style switch
            Text("Style", fontFamily = HeaderEnglishSansFamily, fontSize = 12.sp, color = HeroPillGoldBg)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GpsMapStyle.entries.forEach { st ->
                    val sel = settings.style == st
                    Surface(
                        onClick = { onChange(settings.copy(style = st)) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (sel) HeaderRoyalGold else GpsDarkSurface,
                        border = BorderStroke(1.dp, if (sel) HeroPillGoldBg else Color.White.copy(alpha = 0.2f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = st.label,
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) HeaderDeepGreen else Color.White,
                                maxLines = 1
                            )
                            Text(
                                text = st.guHint,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 9.5.sp,
                                color = if (sel) HeaderDeepGreen.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.7f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.14f))

            LayerToggleRow("Navigation mode", "ચાલવાની દિશા મુજબ નકશો ફરે", settings.navigationMode) {
                onChange(settings.copy(navigationMode = it))
            }
            LayerToggleRow("Directional arrows", "ટ્રેક પર દિશાના તીર", settings.directionalArrows) {
                onChange(settings.copy(directionalArrows = it))
            }
            LayerToggleRow("Show markers", "માર્કર પિન્સ બતાવો", settings.showMarkers) {
                onChange(settings.copy(showMarkers = it))
            }
            LayerToggleRow("Show endpoints", "શરૂઆત / અંતના ધ્વજ બતાવો", settings.showEndpoints) {
                onChange(settings.copy(showEndpoints = it))
            }
            LayerToggleRow("Show connections", "માર્કર્સ વચ્ચેની લાઈન", settings.showConnections) {
                onChange(settings.copy(showConnections = it))
            }

            // Track color dropdown
            ExposedDropdownMenuBox(
                expanded = colorExpanded,
                onExpandedChange = { colorExpanded = !colorExpanded }
            ) {
                OutlinedTextField(
                    value = "${settings.trackColorMode.labelEn} (${settings.trackColorMode.labelGu})",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Track color", color = HeroPillGoldBg) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = colorExpanded) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = HeaderRoyalGold,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = colorExpanded,
                    onDismissRequest = { colorExpanded = false },
                    containerColor = GpsDropdownBg,
                    shape = GpsDropdownShape,
                    border = GpsDropdownBorder
                ) {
                    GpsTrackColorMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text("${mode.labelEn} (${mode.labelGu})", fontFamily = GujaratiFontFamily, color = Color.White) },
                            onClick = {
                                onChange(settings.copy(trackColorMode = mode))
                                colorExpanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LayerToggleRow(
    title: String,
    subtitleGu: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontFamily = HeaderEnglishSansFamily, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(subtitleGu, fontFamily = GujaratiFontFamily, fontSize = 11.sp, color = Color.White.copy(alpha = 0.68f))
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = HeaderDeepGreen,
                checkedTrackColor = HeroPillGoldBg
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NewMarkerDialog(
    liveLat: Double,
    liveLng: Double,
    liveAlt: Double?,
    speedKmh: Double,
    courseDeg: Float,
    accuracyM: Float?,
    patrols: List<PatrolSessionEntity>,
    activeTripId: String,
    onSave: (GpsPatrolMarker) -> Unit,
    onDismiss: () -> Unit
) {
    val emojis = listOf("📍", "🦁", "💧", "🚨", "🌲", "⛺", "🔥", "📸", "🧭", "🚩")
    var name by remember { mutableStateOf("Current location") }
    var selectedTripId by remember { mutableStateOf(activeTripId.ifBlank { patrols.firstOrNull()?.id.orEmpty() }) }
    var tripMenuOpen by remember { mutableStateOf(false) }
    var timeText by remember {
        mutableStateOf(SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(Date()))
    }
    val autoDesc = remember(speedKmh, courseDeg, liveAlt, accuracyM) {
        buildString {
            append(String.format(Locale.US, "Speed: %.1f km/h", speedKmh))
            append(String.format(Locale.US, " | Course: %.0f°", courseDeg))
            liveAlt?.let { append(String.format(Locale.US, " | Elevation: %.0f m", it)) }
            accuracyM?.let { append(String.format(Locale.US, " | Accuracy: ±%.0f m", it)) }
        }
    }
    var description by remember { mutableStateOf(autoDesc) }
    var visited by remember { mutableStateOf(true) }
    var selectedEmoji by remember { mutableStateOf("📍") }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var showManeuverField by remember { mutableStateOf(false) }
    var maneuver by remember { mutableStateOf("") }
    var showCommentField by remember { mutableStateOf(false) }
    var comment by remember { mutableStateOf("") }

    val selectedTripLabel = remember(selectedTripId, patrols, activeTripId) {
        if (selectedTripId.isNotBlank() && selectedTripId == activeTripId) {
            "ચાલુ GPS પેટ્રોલિંગ"
        } else {
            patrols.firstOrNull { it.id == selectedTripId }?.let { "${it.beat} (${it.date})" }
                ?: "ચાલુ GPS પેટ્રોલિંગ"
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            border = BorderStroke(1.5.dp, HeaderRoyalGold),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Top Header: New marker, × cancel, green ✓ save
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(HeaderDeepGreen)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "New marker",
                        fontFamily = HeaderEnglishSansFamily,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = HeroPillGoldBg,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("marker_cancel_btn")) {
                        Icon(Icons.Filled.Close, contentDescription = "રદ કરો", tint = Color.White)
                    }
                    Surface(
                        onClick = {
                            onSave(
                                GpsPatrolMarker(
                                    tripId = selectedTripId,
                                    name = name.trim().ifBlank { "Current location" },
                                    lat = liveLat,
                                    lng = liveLng,
                                    elevationM = liveAlt,
                                    speedKmh = speedKmh,
                                    courseDeg = courseDeg,
                                    accuracyM = accuracyM,
                                    timestampMs = System.currentTimeMillis(),
                                    description = description.trim(),
                                    comment = comment.trim(),
                                    maneuver = maneuver.trim(),
                                    emoji = selectedEmoji,
                                    visited = visited
                                )
                            )
                            onDismiss()
                        },
                        shape = CircleShape,
                        color = GpsSaveGreen,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("marker_save_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Check, contentDescription = "સેવ કરો", tint = Color.White)
                        }
                    }
                }

                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ClearableField("Name", name, { name = it })

                    ExposedDropdownMenuBox(
                        expanded = tripMenuOpen,
                        onExpandedChange = { tripMenuOpen = !tripMenuOpen }
                    ) {
                        OutlinedTextField(
                            value = selectedTripLabel,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Trip / પેટ્રોલિંગ", fontFamily = GujaratiFontFamily) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = tripMenuOpen) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = tripMenuOpen,
                            onDismissRequest = { tripMenuOpen = false },
                            containerColor = GpsDropdownBg,
                            shape = GpsDropdownShape,
                            border = GpsDropdownBorder
                        ) {
                            DropdownMenuItem(
                                text = { Text("ચાલુ GPS પેટ્રોલિંગ", fontFamily = GujaratiFontFamily, color = Color.White) },
                                onClick = {
                                    selectedTripId = activeTripId
                                    tripMenuOpen = false
                                }
                            )
                            patrols.take(25).forEach { p ->
                                DropdownMenuItem(
                                    text = { Text("${p.beat} (${p.date})", fontFamily = GujaratiFontFamily, color = Color.White) },
                                    onClick = {
                                        selectedTripId = p.id
                                        tripMenuOpen = false
                                    }
                                )
                            }
                        }
                    }

                    ClearableField("Time", timeText, { timeText = it })
                    ClearableField("Description", description, { description = it }, maxLines = 3)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { visited = !visited },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Visited",
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen
                        )
                        Switch(checked = visited, onCheckedChange = { visited = it })
                    }

                    if (showEmojiPicker) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            emojis.forEach { em ->
                                Surface(
                                    onClick = { selectedEmoji = em },
                                    shape = CircleShape,
                                    color = if (selectedEmoji == em) HeroPillGoldBg else Color(0xFFF1F5F9),
                                    border = BorderStroke(1.dp, if (selectedEmoji == em) HeaderDeepGreen else Color(0xFFCBD5E1)),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(em, fontSize = 20.sp)
                                    }
                                }
                            }
                        }
                    }

                    if (showManeuverField) {
                        ClearableField("Maneuver", maneuver, { maneuver = it })
                    }
                    if (showCommentField) {
                        ClearableField("Comment", comment, { comment = it }, maxLines = 3)
                    }

                    // Bottom pill buttons: Emoji, + Maneuver, + Comment
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = { showEmojiPicker = !showEmojiPicker },
                            label = { Text("$selectedEmoji Emoji", fontFamily = HeaderEnglishSansFamily) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        AssistChip(
                            onClick = { showManeuverField = !showManeuverField },
                            label = { Text("+ Maneuver", fontFamily = HeaderEnglishSansFamily) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        AssistChip(
                            onClick = { showCommentField = !showCommentField },
                            label = { Text("+ Comment", fontFamily = HeaderEnglishSansFamily) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ClearableField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    maxLines: Int = 1
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontFamily = HeaderEnglishSansFamily) },
        singleLine = maxLines == 1,
        maxLines = maxLines,
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                }
            }
        },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
internal fun SearchByCoordinatesDialog(
    onGo: (lat: Double, lng: Double) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Search by coordinates", fontFamily = HeaderEnglishSansFamily, fontWeight = FontWeight.Bold, color = HeaderDeepGreen) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it; err = null },
                    label = { Text("Lat, Lng (e.g. 21.5222, 70.5280)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    isError = err != null,
                    supportingText = err?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parts = input.split(",", " ").map { it.trim() }.filter { it.isNotEmpty() }
                    val lat = parts.getOrNull(0)?.toDoubleOrNull()
                    val lng = parts.getOrNull(1)?.toDoubleOrNull()
                    if (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
                        err = "કૃપા કરીને સાચા Lat, Lng દાખલ કરો."
                    } else {
                        onGo(lat, lng)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Go", fontFamily = HeaderEnglishSansFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    )
}

@Composable
internal fun AboutGpsPatrolDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("GPS પેટ્રોલિંગ • About", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = HeaderDeepGreen) },
        text = {
            Text(
                text = "ગુજરાત વન વિભાગ • ખોડિયાર રાઉન્ડ\n\nઓફલાઈન-ફર્સ્ટ Geo-Tracker GPS ટ્રેકિંગ અને નેવિગેશન સિસ્ટમ. તમામ ટ્રેક, માર્કર્સ અને સેટિંગ્સ પહેલા ફોનમાં સુરક્ષિત રહે છે અને Sync કરવાથી Firebase (khodiyarroundfieldapp) સાથે અપડેટ થાય છે.",
                fontFamily = GujaratiFontFamily,
                fontSize = 13.5.sp,
                lineHeight = 20.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("OK")
            }
        }
    )
}
