package com.example.ui.gpspatrol

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.smartgps.SmartGpsFormatAndExport
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import com.example.util.PatrolChartMode
import com.example.util.PatrolChartSample
import com.example.util.PatrolStatistics
import com.example.util.PatrolStatisticsEngine
import java.util.Locale

@Composable
internal fun GpsPatrolStatisticsView(
    tripTitle: String,
    tripDateLabel: String,
    stats: PatrolStatistics,
    defaultAxis: PatrolChartMode,
    useFeet: Boolean,
    distanceUnit: GpsDistanceUnit = GpsDistanceUnit.KM,
    slopeUnit: GpsSlopeUnit = GpsSlopeUnit.DEG,
    showForestPatrolStats: Boolean = true,
    movementDurationOverrideSec: Long? = null,
    onShare: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier
) {
    var speedAxis by remember(defaultAxis) { mutableStateOf(defaultAxis) }
    var elevAxis by remember(defaultAxis) { mutableStateOf(defaultAxis) }

    val altUnit = if (useFeet) "ft" else "m"
    val vSpeedUnit = if (useFeet) "ft/s" else "m/s"
    val spdUnit = if (distanceUnit == GpsDistanceUnit.MI) "mph" else "km/h"
    fun fmtSpd(kmh: Double): String {
        val v = if (distanceUnit == GpsDistanceUnit.MI) kmh * 0.621371 else kmh
        return String.format(Locale.US, "%.1f %s", v, spdUnit)
    }
    fun fmtAlt(m: Double): String {
        val v = if (useFeet) PatrolStatisticsEngine.metersToFeet(m) else m
        return String.format(Locale.US, "%.0f %s", v, altUnit)
    }
    fun fmtVSpeed(mps: Double): String {
        val v = if (useFeet) PatrolStatisticsEngine.metersToFeet(mps) else mps
        return String.format(Locale.US, "%.2f %s", v, vSpeedUnit)
    }
    val effectiveMoveSec = movementDurationOverrideSec ?: stats.movementDurationSeconds

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0F1B15))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Summary Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = GpsDarkPanel,
            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = tripTitle.ifBlank { "GPS પેટ્રોલિંગ" },
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        color = HeroPillGoldBg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$tripDateLabel  •  Points: ${stats.pointCount}",
                        style = GpsTabularStyle.copy(fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.78f))
                    )
                }
                IconButton(onClick = onShare, modifier = Modifier.testTag("stats_share_btn")) {
                    Icon(Icons.Filled.Share, contentDescription = "Share", tint = HeroPillGoldBg)
                }
                IconButton(onClick = onDownload, modifier = Modifier.testTag("stats_download_btn")) {
                    Icon(Icons.Filled.Download, contentDescription = "Download", tint = Color.White)
                }
            }
        }

        // 2-Column Speed & Distance KPI Grid
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatKpiCard("TRACK LENGTH", GpsPatrolHelpers.formatDistance(stats.trackLengthKm, distanceUnit), Modifier.weight(1f))
                StatKpiCard("MAX SPEED", fmtSpd(stats.maxSpeedKmh), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatKpiCard("RECORD DURATION", SmartGpsFormatAndExport.formatDuration(stats.recordDurationSeconds), Modifier.weight(1f))
                StatKpiCard("AVERAGE SPEED", fmtSpd(stats.avgSpeedKmh), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatKpiCard("MOVEMENT DURATION", SmartGpsFormatAndExport.formatDuration(effectiveMoveSec), Modifier.weight(1f))
                StatKpiCard("AVERAGE SPEED MOVING", fmtSpd(stats.avgMovingSpeedKmh), Modifier.weight(1f))
            }
        }

        // Interactive Speed Chart
        InteractivePatrolChartCard(
            title = "Speed Chart (km/h)",
            samples = stats.samples,
            axisMode = speedAxis,
            onAxisChange = { speedAxis = it },
            lineColor = Color(0xFF38BDF8),
            valueUnit = "km/h",
            valueSelector = { it.speedKmh }
        )

        // Altitude & Vertical KPI Grid
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatKpiCard("ALTITUDE DIFFERENCE", fmtAlt(stats.altitudeDiffMeters), Modifier.weight(1f))
                StatKpiCard("VERTICAL ASCENT", fmtAlt(stats.verticalAscentMeters), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatKpiCard("MAX ALTITUDE", fmtAlt(stats.maxAltitudeMeters), Modifier.weight(1f))
                StatKpiCard("VERTICAL DISTANCE", fmtAlt(stats.verticalDistanceMeters), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatKpiCard("MIN ALTITUDE", fmtAlt(stats.minAltitudeMeters), Modifier.weight(1f))
                StatKpiCard("VERTICAL SPEED", fmtVSpeed(stats.verticalSpeedMps), Modifier.weight(1f))
            }
        }

        // Interactive Elevation Chart
        InteractivePatrolChartCard(
            title = "Elevation Chart ($altUnit)",
            samples = stats.elevationSamples,
            axisMode = elevAxis,
            onAxisChange = { elevAxis = it },
            lineColor = Color(0xFFEBD17E),
            valueUnit = altUnit,
            valueSelector = { if (useFeet) PatrolStatisticsEngine.metersToFeet(it.altitudeMeters) else it.altitudeMeters }
        )

        // Slope Section
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = GpsDarkPanel,
            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "SLOPE",
                    style = GpsTabularStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = HeroPillGoldBg)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    SlopeMiniTile("MAX SLOPE", GpsPatrolHelpers.formatSlope(stats.maxSlopeDeg, slopeUnit), Modifier.weight(1f))
                    SlopeMiniTile("MIN SLOPE", GpsPatrolHelpers.formatSlope(stats.minSlopeDeg, slopeUnit), Modifier.weight(1f))
                    SlopeMiniTile("AVERAGE SLOPE", GpsPatrolHelpers.formatSlope(stats.avgSlopeDeg, slopeUnit), Modifier.weight(1f))
                }
            }
        }

        if (showForestPatrolStats) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = GpsDarkPanel,
                border = BorderStroke(1.dp, Color(0xFF4ADE80).copy(alpha = 0.32f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "વન પેટ્રોલિંગ વિગત (Forest Patrol Statistics)",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = HeroPillGoldBg
                    )
                    val stopSec = (stats.recordDurationSeconds - effectiveMoveSec).coerceAtLeast(0L)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        SlopeMiniTile("ચઢાણ (Ascent)", fmtAlt(stats.verticalAscentMeters), Modifier.weight(1f))
                        SlopeMiniTile("ઉતરાણ (Descent)", fmtAlt((stats.verticalDistanceMeters - stats.verticalAscentMeters).coerceAtLeast(0.0)), Modifier.weight(1f))
                        SlopeMiniTile("રોકાણ સમય", SmartGpsFormatAndExport.formatDuration(stopSec), Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun StatKpiCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = GpsDarkPanel,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = label,
                fontFamily = HeaderEnglishSansFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = HeroPillGoldBg.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = GpsTabularStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SlopeMiniTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(10.dp), color = GpsDarkSurface, modifier = modifier) {
        Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontFamily = HeaderEnglishSansFamily, fontSize = 9.sp, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
            Text(value, style = GpsTabularStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = HeroPillGoldBg))
        }
    }
}

@Composable
private fun InteractivePatrolChartCard(
    title: String,
    samples: List<PatrolChartSample>,
    axisMode: PatrolChartMode,
    onAxisChange: (PatrolChartMode) -> Unit,
    lineColor: Color,
    valueUnit: String,
    valueSelector: (PatrolChartSample) -> Double
) {
    var scrubIndex by remember(samples) { mutableStateOf<Int?>(null) }

    val xValues = remember(samples, axisMode) {
        samples.map { s ->
            when (axisMode) {
                PatrolChartMode.DISTANCE -> s.distanceKm
                PatrolChartMode.DURATION_S -> s.movingSec
                PatrolChartMode.DURATION_O -> s.elapsedSec
            }
        }
    }
    val yValues = remember(samples, valueSelector) { samples.map(valueSelector) }
    val minY = remember(yValues) { yValues.minOrNull() ?: 0.0 }
    val maxY = remember(yValues) { yValues.maxOrNull() ?: 1.0 }
    val spanY = (maxY - minY).takeIf { it > 0.01 } ?: 1.0
    val minX = remember(xValues) { xValues.minOrNull() ?: 0.0 }
    val maxX = remember(xValues) { xValues.maxOrNull() ?: 1.0 }
    val spanX = (maxX - minX).takeIf { it > 0.001 } ?: 1.0

    val activePt = scrubIndex?.let { samples.getOrNull(it) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = GpsDarkPanel,
        border = BorderStroke(1.dp, lineColor.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontFamily = HeaderEnglishSansFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                val readout = if (activePt != null) {
                    val v = valueSelector(activePt)
                    val xLabel = when (axisMode) {
                        PatrolChartMode.DISTANCE -> String.format(Locale.US, "%.2f km", activePt.distanceKm)
                        PatrolChartMode.DURATION_S -> SmartGpsFormatAndExport.formatDuration(activePt.movingSec.toLong())
                        PatrolChartMode.DURATION_O -> SmartGpsFormatAndExport.formatDuration(activePt.elapsedSec.toLong())
                    }
                    String.format(Locale.US, "%.1f %s @ %s", v, valueUnit, xLabel)
                } else {
                    String.format(Locale.US, "Max %.1f %s", maxY, valueUnit)
                }
                Text(readout, style = GpsTabularStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = lineColor))
            }

            if (samples.size < 2) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "ગ્રાફ માટે ઓછામાં ઓછા 2 GPS પોઈન્ટ જરૂરી છે",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.6f)
                    )
                }
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                        .pointerInput(samples) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                scrubIndex = (frac * (samples.size - 1)).toInt().coerceIn(0, samples.lastIndex)
                            }
                        }
                        .pointerInput(samples) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                scrubIndex = (frac * (samples.size - 1)).toInt().coerceIn(0, samples.lastIndex)
                            }
                        }
                ) {
                    val padTop = 8f
                    val padBot = 10f
                    val h = (size.height - padTop - padBot).coerceAtLeast(10f)
                    val w = size.width

                    // Subtle horizontal grid lines
                    for (i in 0..3) {
                        val y = padTop + (h * i / 3f)
                        drawLine(Color.White.copy(alpha = 0.1f), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                    }

                    val linePath = Path()
                    val fillPath = Path()
                    samples.indices.forEach { i ->
                        val px = (((xValues[i] - minX) / spanX).toFloat()).coerceIn(0f, 1f) * w
                        val py = padTop + h - (((yValues[i] - minY) / spanY).toFloat()).coerceIn(0f, 1f) * h
                        if (i == 0) {
                            linePath.moveTo(px, py)
                            fillPath.moveTo(px, size.height - padBot)
                            fillPath.lineTo(px, py)
                        } else {
                            linePath.lineTo(px, py)
                            fillPath.lineTo(px, py)
                        }
                    }
                    fillPath.lineTo(w, size.height - padBot)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.35f), Color.Transparent))
                    )
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    scrubIndex?.let { idx ->
                        val sx = (((xValues[idx] - minX) / spanX).toFloat()).coerceIn(0f, 1f) * w
                        val sy = padTop + h - (((yValues[idx] - minY) / spanY).toFloat()).coerceIn(0f, 1f) * h
                        drawLine(Color.White.copy(alpha = 0.5f), Offset(sx, padTop), Offset(sx, size.height - padBot), strokeWidth = 2f)
                        drawCircle(lineColor, radius = 7f, center = Offset(sx, sy))
                        drawCircle(Color.White, radius = 3.5f, center = Offset(sx, sy))
                    }
                }
            }

            // X-axis switch: DISTANCE | DURATION (S) | DURATION (O)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PatrolChartMode.entries.forEach { mode ->
                    val sel = axisMode == mode
                    Surface(
                        onClick = { onAxisChange(mode) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (sel) HeaderRoyalGold else GpsDarkSurface,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                            Text(
                                text = mode.labelEn,
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) HeaderDeepGreen else Color.White.copy(alpha = 0.8f),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
