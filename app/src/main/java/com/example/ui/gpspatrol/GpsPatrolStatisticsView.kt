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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInFull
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.smartgps.SmartGpsFormatAndExport
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.util.PatrolChartMode
import com.example.util.PatrolChartSample
import com.example.util.PatrolStatistics
import com.example.util.PatrolStatisticsEngine
import java.util.Locale

private val StatsDividerColor = Color.White.copy(alpha = 0.10f)
private val StatsLabelColor = Color.White.copy(alpha = 0.62f)
private val StatsToggleBg = Color(0xFF212627)
private val StatsToggleActiveText = Color(0xFF1A2322)
private val StatsSpeedLine = Color(0xFFA7D7C5)
private val StatsElevLine = Color(0xFF7DD3C0)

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
    var fullscreenChart by remember { mutableStateOf<String?>(null) } // "SPEED" or "ELEV"

    val altUnit = if (useFeet) "ft" else "m"
    val vSpeedUnit = if (useFeet) "ft/s" else "m/s"
    val spdUnit = if (distanceUnit == GpsDistanceUnit.MI) "mph" else "km/h"
    val effectiveMoveSec = movementDurationOverrideSec ?: stats.movementDurationSeconds
    val hasPoints = stats.pointCount > 0
    val hasSpeedData = stats.pointCount >= 2 && stats.maxSpeedKmh > 0.05
    val hasAltData = stats.hasValidAltitude && (stats.maxAltitudeMeters > 0.0 || stats.minAltitudeMeters > 0.0)

    fun fmtTrackLen(km: Double): String {
        if (!hasPoints) return "---"
        return when (distanceUnit) {
            GpsDistanceUnit.KM -> {
                if (km < 1.0) String.format(Locale.US, "%.0f m", km * 1000.0)
                else String.format(Locale.US, "%.2f km", km)
            }
            GpsDistanceUnit.MI -> String.format(Locale.US, "%.2f mi", km * 0.621371)
        }
    }

    fun fmtSpdOrDash(kmh: Double, available: Boolean): String {
        if (!available || kmh <= 0.0) return "---"
        val v = if (distanceUnit == GpsDistanceUnit.MI) kmh * 0.621371 else kmh
        return String.format(Locale.US, "%.1f %s", v, spdUnit)
    }

    fun fmtAltOrDash(m: Double, available: Boolean = hasAltData): String {
        if (!available) return "---"
        val v = if (useFeet) PatrolStatisticsEngine.metersToFeet(m) else m
        return String.format(Locale.US, "%.0f %s", v, altUnit)
    }

    fun fmtVSpeedOrDash(mps: Double): String {
        if (!hasAltData || mps <= 0.0001) return "---"
        val v = if (useFeet) PatrolStatisticsEngine.metersToFeet(mps) else mps
        return String.format(Locale.US, "%.2f %s", v, vSpeedUnit)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PatrolStatsBg)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
    ) {
        // Top Trip Header Row: Date & Timestamp + Point count: X | Share (<) & Download (↓)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = tripDateLabel,
                    fontFamily = HeaderEnglishSansFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Point count: ${stats.pointCount}",
                    style = GpsTabularStyle.copy(
                        fontSize = 12.5.sp,
                        color = StatsLabelColor
                    ),
                    maxLines = 1
                )
                if (tripTitle.isNotBlank()) {
                    Text(
                        text = tripTitle,
                        fontFamily = GujaratiFontFamily,
                        fontSize = 11.5.sp,
                        color = PatrolMintAccent.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onShare, modifier = Modifier.testTag("stats_share_btn")) {
                Icon(Icons.Filled.Share, contentDescription = "Share", tint = Color.White.copy(alpha = 0.9f))
            }
            IconButton(onClick = onDownload, modifier = Modifier.testTag("stats_download_btn")) {
                Icon(Icons.Filled.Download, contentDescription = "Download", tint = Color.White.copy(alpha = 0.9f))
            }
        }

        HorizontalDivider(color = StatsDividerColor, thickness = 1.dp)

        // Metrics Grid (2-Column clean hairline layout, "---" when unavailable)
        StatsMetricRow(
            leftLabel = "TRACK LENGTH",
            leftValue = fmtTrackLen(stats.trackLengthKm),
            rightLabel = "MAX SPEED",
            rightValue = fmtSpdOrDash(stats.maxSpeedKmh, hasSpeedData)
        )
        HorizontalDivider(color = StatsDividerColor, thickness = 1.dp)
        StatsMetricRow(
            leftLabel = "RECORD DURATION",
            leftValue = SmartGpsFormatAndExport.formatDuration(stats.recordDurationSeconds),
            rightLabel = "AVERAGE SPEED",
            rightValue = fmtSpdOrDash(stats.avgSpeedKmh, hasPoints && stats.avgSpeedKmh > 0.0)
        )
        HorizontalDivider(color = StatsDividerColor, thickness = 1.dp)
        StatsMetricRow(
            leftLabel = "MOVEMENT DURATION",
            leftValue = SmartGpsFormatAndExport.formatDuration(effectiveMoveSec),
            rightLabel = "AVERAGE SPEED MOVING",
            rightValue = fmtSpdOrDash(stats.avgMovingSpeedKmh, hasPoints && stats.avgMovingSpeedKmh > 0.0)
        )
        HorizontalDivider(color = StatsDividerColor, thickness = 1.dp)

        // Chart Section 1: SPEED CHART
        StatisticsChartSection(
            title = "SPEED CHART",
            samples = stats.samples,
            axisMode = speedAxis,
            onAxisChange = { speedAxis = it },
            lineColor = StatsSpeedLine,
            valueUnit = spdUnit,
            valueSelector = { s ->
                if (distanceUnit == GpsDistanceUnit.MI) s.speedKmh * 0.621371 else s.speedKmh
            },
            distanceUnit = distanceUnit,
            onExpand = { fullscreenChart = "SPEED" },
            isFullscreen = false,
            testTagPrefix = "speed"
        )

        HorizontalDivider(color = StatsDividerColor, thickness = 1.dp)

        // Elevation Metrics Grid (2-Column, "---" when unavailable)
        StatsMetricRow(
            leftLabel = "ALTITUDE DIFFERENCE",
            leftValue = fmtAltOrDash(stats.altitudeDiffMeters),
            rightLabel = "VERTICAL ASCENT",
            rightValue = fmtAltOrDash(stats.verticalAscentMeters, hasAltData && stats.verticalAscentMeters > 0.0)
        )
        HorizontalDivider(color = StatsDividerColor, thickness = 1.dp)
        StatsMetricRow(
            leftLabel = "MAX ALTITUDE",
            leftValue = fmtAltOrDash(stats.maxAltitudeMeters),
            rightLabel = "VERTICAL DISTANCE",
            rightValue = fmtAltOrDash(stats.verticalDistanceMeters, hasAltData && stats.verticalDistanceMeters > 0.0)
        )
        HorizontalDivider(color = StatsDividerColor, thickness = 1.dp)
        StatsMetricRow(
            leftLabel = "MIN ALTITUDE",
            leftValue = fmtAltOrDash(stats.minAltitudeMeters),
            rightLabel = "VERTICAL SPEED",
            rightValue = fmtVSpeedOrDash(stats.verticalSpeedMps)
        )
        HorizontalDivider(color = StatsDividerColor, thickness = 1.dp)

        // Chart Section 2: ELEVATION CHART
        StatisticsChartSection(
            title = "ELEVATION CHART",
            samples = stats.elevationSamples,
            axisMode = elevAxis,
            onAxisChange = { elevAxis = it },
            lineColor = StatsElevLine,
            valueUnit = altUnit,
            valueSelector = { s ->
                if (useFeet) PatrolStatisticsEngine.metersToFeet(s.altitudeMeters) else s.altitudeMeters
            },
            distanceUnit = distanceUnit,
            onExpand = { fullscreenChart = "ELEV" },
            isFullscreen = false,
            testTagPrefix = "elev"
        )

        HorizontalDivider(color = StatsDividerColor, thickness = 1.dp)

        // Compact Slope Summary
        val hasSlope = hasAltData && (stats.maxSlopeDeg != 0.0 || stats.minSlopeDeg != 0.0)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "SLOPE",
                fontFamily = HeaderEnglishSansFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = StatsLabelColor
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CompactSlopeCell("MAX SLOPE", if (hasSlope) GpsPatrolHelpers.formatSlope(stats.maxSlopeDeg, slopeUnit) else "---", Modifier.weight(1f))
                CompactSlopeCell("MIN SLOPE", if (hasSlope) GpsPatrolHelpers.formatSlope(stats.minSlopeDeg, slopeUnit) else "---", Modifier.weight(1f))
                CompactSlopeCell("AVG SLOPE", if (hasSlope) GpsPatrolHelpers.formatSlope(stats.avgSlopeDeg, slopeUnit) else "---", Modifier.weight(1f))
            }
        }

        if (showForestPatrolStats) {
            HorizontalDivider(color = StatsDividerColor, thickness = 1.dp)
            val stopSec = (stats.recordDurationSeconds - effectiveMoveSec).coerceAtLeast(0L)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "વન પેટ્રોલિંગ વિગત",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PatrolMintAccent
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CompactSlopeCell("ચઢાણ", fmtAltOrDash(stats.verticalAscentMeters), Modifier.weight(1f))
                    CompactSlopeCell(
                        "ઉતરાણ",
                        fmtAltOrDash((stats.verticalDistanceMeters - stats.verticalAscentMeters).coerceAtLeast(0.0)),
                        Modifier.weight(1f)
                    )
                    CompactSlopeCell("રોકાણ સમય", SmartGpsFormatAndExport.formatDuration(stopSec), Modifier.weight(1f))
                }
            }
        }

        // Bottom clearance so floating Stop/Pause/Resume FABs + GNSS bar never cover content
        Spacer(Modifier.height(185.dp))
    }

    // Fullscreen expanded chart dialog
    fullscreenChart?.let { kind ->
        val isSpeed = kind == "SPEED"
        Dialog(
            onDismissRequest = { fullscreenChart = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = PatrolStatsBg,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PatrolHeaderSlate)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isSpeed) "SPEED CHART" else "ELEVATION CHART",
                            fontFamily = HeaderEnglishSansFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            letterSpacing = 0.8.sp,
                            color = Color.White,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 10.dp)
                        )
                        IconButton(onClick = { fullscreenChart = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                    StatisticsChartSection(
                        title = if (isSpeed) "SPEED CHART" else "ELEVATION CHART",
                        samples = if (isSpeed) stats.samples else stats.elevationSamples,
                        axisMode = if (isSpeed) speedAxis else elevAxis,
                        onAxisChange = { m -> if (isSpeed) speedAxis = m else elevAxis = m },
                        lineColor = if (isSpeed) StatsSpeedLine else StatsElevLine,
                        valueUnit = if (isSpeed) spdUnit else altUnit,
                        valueSelector = if (isSpeed) {
                            { s -> if (distanceUnit == GpsDistanceUnit.MI) s.speedKmh * 0.621371 else s.speedKmh }
                        } else {
                            { s -> if (useFeet) PatrolStatisticsEngine.metersToFeet(s.altitudeMeters) else s.altitudeMeters }
                        },
                        distanceUnit = distanceUnit,
                        onExpand = null,
                        isFullscreen = true,
                        testTagPrefix = if (isSpeed) "speed_fs" else "elev_fs",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsMetricRow(
    leftLabel: String,
    leftValue: String,
    rightLabel: String,
    rightValue: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        StatsMetricCell(leftLabel, leftValue, Modifier.weight(1f))
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(StatsDividerColor)
        )
        StatsMetricCell(rightLabel, rightValue, Modifier.weight(1f))
    }
}

@Composable
private fun StatsMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            fontFamily = HeaderEnglishSansFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.5.sp,
            color = StatsLabelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = GpsTabularStyle.copy(
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = if (value == "---") Color.White.copy(alpha = 0.45f) else Color.White
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CompactSlopeCell(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = StatsToggleBg,
        border = BorderStroke(0.8.dp, StatsDividerColor),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                fontFamily = GujaratiFontFamily,
                fontSize = 10.sp,
                color = StatsLabelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = GpsTabularStyle.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (value == "---") Color.White.copy(alpha = 0.45f) else PatrolMintAccent
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StatisticsChartSection(
    title: String,
    samples: List<PatrolChartSample>,
    axisMode: PatrolChartMode,
    onAxisChange: (PatrolChartMode) -> Unit,
    lineColor: Color,
    valueUnit: String,
    valueSelector: (PatrolChartSample) -> Double,
    distanceUnit: GpsDistanceUnit,
    onExpand: (() -> Unit)?,
    isFullscreen: Boolean,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    var scrubIndex by remember(samples) { mutableStateOf<Int?>(null) }

    val xValues = remember(samples, axisMode) {
        samples.map { s ->
            when (axisMode) {
                PatrolChartMode.DISTANCE -> s.distanceKm
                PatrolChartMode.DURATION_S -> s.elapsedSec
                PatrolChartMode.DURATION_O -> s.movingSec
            }
        }
    }
    val yValues = remember(samples, valueSelector) { samples.map(valueSelector) }
    val rawMinY = remember(yValues) { yValues.minOrNull() ?: 0.0 }
    val rawMaxY = remember(yValues) { yValues.maxOrNull() ?: 0.0 }
    val minY = if (rawMaxY - rawMinY < 0.01) (rawMinY - 1.0).coerceAtLeast(0.0) else rawMinY
    val maxY = if (rawMaxY - rawMinY < 0.01) rawMaxY + 1.0 else rawMaxY
    val spanY = (maxY - minY).coerceAtLeast(0.1)
    val minX = remember(xValues) { xValues.minOrNull() ?: 0.0 }
    val maxX = remember(xValues) { xValues.maxOrNull() ?: 1.0 }
    val spanX = (maxX - minX).takeIf { it > 0.0001 } ?: 1.0

    fun fmtXTick(v: Double): String = when (axisMode) {
        PatrolChartMode.DISTANCE -> {
            val d = if (distanceUnit == GpsDistanceUnit.MI) v * 0.621371 else v
            val unit = if (distanceUnit == GpsDistanceUnit.MI) "mi" else "km"
            if (d < 1.0 && distanceUnit == GpsDistanceUnit.KM) String.format(Locale.US, "%.0fm", d * 1000.0)
            else String.format(Locale.US, "%.2f%s", d, unit)
        }
        PatrolChartMode.DURATION_S, PatrolChartMode.DURATION_O -> {
            val sec = v.toLong().coerceAtLeast(0L)
            val m = sec / 60L
            val s = sec % 60L
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }

    val activePt = scrubIndex?.let { samples.getOrNull(it) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Centered uppercase title + fullscreen expand icon on right
        Box(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = title,
                fontFamily = HeaderEnglishSansFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.0.sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center)
            )
            if (onExpand != null) {
                IconButton(
                    onClick = onExpand,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .testTag("${testTagPrefix}_expand_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenInFull,
                        contentDescription = "Expand $title",
                        tint = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (activePt != null) {
            val v = valueSelector(activePt)
            val xVal = when (axisMode) {
                PatrolChartMode.DISTANCE -> activePt.distanceKm
                PatrolChartMode.DURATION_S -> activePt.elapsedSec
                PatrolChartMode.DURATION_O -> activePt.movingSec
            }
            Text(
                text = "${String.format(Locale.US, "%.1f %s", v, valueUnit)}  •  ${fmtXTick(xVal)}",
                style = GpsTabularStyle.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = PatrolMintAccent
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Chart Area with Y-axis ticks + dark grid + smooth curve
        val chartHeight = if (isFullscreen) 320.dp else 170.dp
        if (samples.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(chartHeight)
                    .background(Color(0xFF252A2C), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Need at least 2 GPS points to plot graph",
                    fontFamily = HeaderEnglishSansFamily,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.48f)
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chartHeight),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Y-axis tick labels
                    Column(
                        modifier = Modifier
                            .width(46.dp)
                            .fillMaxHeight()
                            .padding(vertical = 2.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        for (i in 0..3) {
                            val valAtTick = maxY - ((maxY - minY) * i / 3.0)
                            val fmt = if (valueUnit == "m" || valueUnit == "ft") {
                                String.format(Locale.US, "%.0f", valAtTick)
                            } else {
                                String.format(Locale.US, "%.1f", valAtTick)
                            }
                            Text(
                                text = "$fmt",
                                style = GpsTabularStyle.copy(fontSize = 10.sp, color = StatsLabelColor),
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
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
                        val padBot = 8f
                        val h = (size.height - padTop - padBot).coerceAtLeast(12f)
                        val w = size.width

                        // Horizontal & vertical dark grid lines
                        for (i in 0..3) {
                            val y = padTop + (h * i / 3f)
                            drawLine(Color.White.copy(alpha = 0.09f), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                        }
                        for (i in 0..3) {
                            val x = w * i / 3f
                            drawLine(Color.White.copy(alpha = 0.06f), Offset(x, padTop), Offset(x, padTop + h), strokeWidth = 1f)
                        }

                        val pts = samples.indices.map { i ->
                            val px = (((xValues[i] - minX) / spanX).toFloat()).coerceIn(0f, 1f) * w
                            val py = padTop + h - (((yValues[i] - minY) / spanY).toFloat()).coerceIn(0f, 1f) * h
                            Offset(px, py)
                        }

                        val linePath = Path().apply {
                            moveTo(pts.first().x, pts.first().y)
                            for (i in 1 until pts.size) {
                                val prev = pts[i - 1]
                                val cur = pts[i]
                                val cx = (prev.x + cur.x) / 2f
                                cubicTo(cx, prev.y, cx, cur.y, cur.x, cur.y)
                            }
                        }
                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(pts.last().x, padTop + h)
                            lineTo(pts.first().x, padTop + h)
                            close()
                        }

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(lineColor.copy(alpha = 0.30f), Color.Transparent),
                                startY = padTop,
                                endY = padTop + h
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = lineColor,
                            style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )

                        scrubIndex?.let { idx ->
                            val p = pts.getOrNull(idx) ?: return@let
                            drawLine(Color.White.copy(alpha = 0.5f), Offset(p.x, padTop), Offset(p.x, padTop + h), strokeWidth = 1.6f)
                            drawCircle(lineColor, radius = 7f, center = p)
                            drawCircle(PatrolStatsBg, radius = 3.2f, center = p)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                // X-axis tick labels + unit indicator
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 52.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(fmtXTick(minX), style = GpsTabularStyle.copy(fontSize = 10.sp, color = StatsLabelColor))
                    Text(fmtXTick((minX + maxX) / 2.0), style = GpsTabularStyle.copy(fontSize = 10.sp, color = StatsLabelColor))
                    Text(fmtXTick(maxX), style = GpsTabularStyle.copy(fontSize = 10.sp, color = StatsLabelColor))
                }
                Text(
                    text = "Y: $valueUnit",
                    style = GpsTabularStyle.copy(fontSize = 9.5.sp, color = StatsLabelColor.copy(alpha = 0.7f)),
                    modifier = Modifier.padding(start = 52.dp, top = 2.dp)
                )
            }
        }

        // 3-Way Segmented Toggle Bar: DISTANCE | DURATION (S) | DURATION (O)
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = StatsToggleBg,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                PatrolChartMode.entries.forEach { mode ->
                    val sel = axisMode == mode
                    Surface(
                        onClick = { onAxisChange(mode) },
                        shape = RoundedCornerShape(6.dp),
                        color = if (sel) PatrolMintAccent else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .testTag("${testTagPrefix}_axis_${mode.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                            Text(
                                text = mode.labelEn,
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 10.5.sp,
                                fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (sel) StatsToggleActiveText else Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
