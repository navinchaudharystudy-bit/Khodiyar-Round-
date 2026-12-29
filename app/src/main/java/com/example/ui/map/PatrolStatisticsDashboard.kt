package com.example.ui.map

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import com.example.ui.theme.HrmsExecBg
import com.example.ui.theme.HrmsExecBorder
import com.example.ui.theme.HrmsExecSlate
import com.example.ui.theme.StatusWaterBlue
import com.example.util.PatrolChartMode
import com.example.util.PatrolChartSample
import com.example.util.PatrolStatistics
import com.example.util.PatrolStatisticsEngine
import com.example.util.SmartPatrolEngine
import com.example.util.SmartPatrolExportEngine
import com.example.util.SmartPatrolRecord
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

private val TabularNumStyle = TextStyle(
    fontFamily = HeaderEnglishSansFamily,
    fontFeatureSettings = "tnum"
)

@Composable
fun PatrolStatisticsDashboard(
    record: SmartPatrolRecord,
    stats: PatrolStatistics,
    customTitle: String = "",
    isLiveActive: Boolean = false,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var speedChartMode by remember { mutableStateOf(PatrolChartMode.DISTANCE) }
    var elevChartMode by remember { mutableStateOf(PatrolChartMode.DISTANCE) }
    var useFeetForElevation by remember { mutableStateOf(false) }
    var showShareMenu by remember { mutableStateOf(false) }
    var showDownloadMenu by remember { mutableStateOf(false) }

    val altUnit = if (useFeetForElevation) "ft" else "m"
    val vSpeedUnit = if (useFeetForElevation) "ft/s" else "m/s"
    fun fmtAlt(meters: Double): String {
        val v = if (useFeetForElevation) PatrolStatisticsEngine.metersToFeet(meters) else meters
        return "${PatrolStatisticsEngine.formatDecimal(v, 0)} $altUnit"
    }
    fun fmtVSpeed(mps: Double): String {
        val v = if (useFeetForElevation) PatrolStatisticsEngine.metersToFeet(mps) else mps
        return "${PatrolStatisticsEngine.formatDecimal(v, 2)} $vSpeedUnit"
    }

    val startEntry = record.segments.firstOrNull()?.entryTime.orEmpty().ifBlank { "--:--" }
    val endExit = record.segments.lastOrNull()?.exitTime.orEmpty().ifBlank { if (isLiveActive) "LIVE" else "--:--" }
    val displayTitle = customTitle.ifBlank { record.beatName.ifBlank { "પેટ્રોલિંગ" } }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(HrmsExecBg)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Official Heading Block: Date/Time + Point Count + Share / Download
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = HeaderDeepGreen),
            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.45f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isLiveActive) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444))
                            )
                        }
                        Text(
                            text = displayTitle,
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${record.date} • $startEntry – $endExit",
                        style = TabularNumStyle.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = HeroPillGoldBg
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = "પોઈન્ટ કાઉન્ટ: ${stats.pointCount}  •  માર્કર્સ: ${stats.markerCount}",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box {
                        IconButton(
                            onClick = { showShareMenu = true },
                            modifier = Modifier.testTag("patrol_stats_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = "શેર કરો",
                                tint = HeroPillGoldBg,
                                modifier = Modifier.requiredSize(22.dp)
                            )
                        }
                        DropdownMenu(expanded = showShareMenu, onDismissRequest = { showShareMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("WhatsApp સારાંશ") },
                                onClick = {
                                    showShareMenu = false
                                    val msg = SmartPatrolExportEngine.buildPatrolWhatsAppSummary(record)
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, msg)
                                    }
                                    context.startActivity(Intent.createChooser(send, "પેટ્રોલિંગ શેર કરો"))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("GPX ફાઈલ શેર કરો (.gpx)") },
                                onClick = {
                                    showShareMenu = false
                                    val xml = SmartPatrolExportEngine.buildGpxXml(record)
                                    SmartPatrolExportEngine.shareExportFile(
                                        context,
                                        "patrol_${record.patrolId}.gpx",
                                        xml,
                                        "application/gpx+xml",
                                        "GPX શેર કરો"
                                    ).onFailure { onShowMessage("GPX શેર થઈ શક્યું નહીં.") }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("KML ફાઈલ શેર કરો (.kml)") },
                                onClick = {
                                    showShareMenu = false
                                    val xml = SmartPatrolExportEngine.buildKmlXml(record)
                                    SmartPatrolExportEngine.shareExportFile(
                                        context,
                                        "patrol_${record.patrolId}.kml",
                                        xml,
                                        "application/vnd.google-earth.kml+xml",
                                        "KML શેર કરો"
                                    ).onFailure { onShowMessage("KML શેર થઈ શક્યું નહીં.") }
                                }
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showDownloadMenu = true },
                            modifier = Modifier.testTag("patrol_stats_download_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "ડાઉનલોડ કરો",
                                tint = HeroPillGoldBg,
                                modifier = Modifier.requiredSize(22.dp)
                            )
                        }
                        DropdownMenu(expanded = showDownloadMenu, onDismissRequest = { showDownloadMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("PDF રિપોર્ટ બનાવો") },
                                onClick = {
                                    showDownloadMenu = false
                                    runCatching {
                                        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                        val outFile = File(dir, "patrol_${record.patrolId}.pdf")
                                        outFile.outputStream().use { os ->
                                            SmartPatrolExportEngine.writePatrolPdfReport(context, os, record)
                                        }
                                        val uri = androidx.core.content.FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            outFile
                                        )
                                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(uri, "application/pdf")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(viewIntent, "PDF રિપોર્ટ ખોલો"))
                                    }.onFailure {
                                        onShowMessage("PDF રિપોર્ટ બની શક્યો નહીં.")
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("GPX ડાઉનલોડ/એક્સપોર્ટ") },
                                onClick = {
                                    showDownloadMenu = false
                                    val xml = SmartPatrolExportEngine.buildGpxXml(record)
                                    SmartPatrolExportEngine.shareExportFile(
                                        context,
                                        "patrol_${record.patrolId}.gpx",
                                        xml,
                                        "application/gpx+xml",
                                        "GPX સાચવો"
                                    ).onSuccess { onShowMessage("GPX ફાઈલ તૈયાર છે.") }
                                }
                            )
                        }
                    }
                }
            }
        }

        // 2. Track & Speed 2-Column Grid
        StatsSectionCard(
            title = "અંતર અને સ્પીડ (Track & Speed)",
            icon = Icons.Outlined.Route
        ) {
            StatsTwoColumnRow(
                leftLabel = "કુલ અંતર (Track Length)",
                leftValue = "${PatrolStatisticsEngine.formatDecimal(stats.trackLengthKm, 2)} km",
                rightLabel = "મહત્તમ સ્પીડ (Max Speed)",
                rightValue = "${PatrolStatisticsEngine.formatDecimal(stats.maxSpeedKmh, 1)} km/h"
            )
            HorizontalDivider(color = HrmsExecBorder, thickness = 0.8.dp)
            StatsTwoColumnRow(
                leftLabel = "કુલ સમય (Record Duration)",
                leftValue = SmartPatrolEngine.formatTimerHHmmss(stats.recordDurationSeconds),
                rightLabel = "સરેરાશ સ્પીડ (Avg Speed)",
                rightValue = "${PatrolStatisticsEngine.formatDecimal(stats.avgSpeedKmh, 1)} km/h"
            )
            HorizontalDivider(color = HrmsExecBorder, thickness = 0.8.dp)
            StatsTwoColumnRow(
                leftLabel = "ચાલવાનો સમય (Movement)",
                leftValue = SmartPatrolEngine.formatTimerHHmmss(stats.movementDurationSeconds),
                rightLabel = "ચાલતી સરેરાશ સ્પીડ",
                rightValue = "${PatrolStatisticsEngine.formatDecimal(stats.avgMovingSpeedKmh, 1)} km/h"
            )
        }

        // 3. Interactive Speed Chart
        InteractivePatrolChartCard(
            title = "સ્પીડ ગ્રાફ (Speed Chart)",
            unit = "km/h",
            icon = Icons.Outlined.Speed,
            lineColor = StatusWaterBlue,
            samples = stats.samples,
            mode = speedChartMode,
            onModeChange = { speedChartMode = it },
            valueSelector = { it.speedKmh },
            formatValue = { "${PatrolStatisticsEngine.formatDecimal(it, 1)} km/h" }
        )

        // 4. Elevation 2-Column Grid with ft/m toggle
        StatsSectionCard(
            title = "ઊંચાઈ વિગત (Elevation)",
            icon = Icons.Outlined.Landscape,
            headerTrailing = {
                Surface(
                    onClick = { useFeetForElevation = !useFeetForElevation },
                    color = if (useFeetForElevation) HeaderDeepGreen else HrmsExecBg,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("patrol_stats_alt_unit_toggle")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (useFeetForElevation) "ft ✓" else "m / ft",
                            style = TabularNumStyle.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (useFeetForElevation) HeroPillGoldBg else HeaderDeepGreen
                            ),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        ) {
            StatsTwoColumnRow(
                leftLabel = "ઊંચાઈનો તફાવત (Diff)",
                leftValue = fmtAlt(stats.altitudeDiffMeters),
                rightLabel = "ચઢાણ (Vertical Ascent)",
                rightValue = fmtAlt(stats.verticalAscentMeters)
            )
            HorizontalDivider(color = HrmsExecBorder, thickness = 0.8.dp)
            StatsTwoColumnRow(
                leftLabel = "મહત્તમ ઊંચાઈ (Max)",
                leftValue = fmtAlt(stats.maxAltitudeMeters),
                rightLabel = "કુલ ઊભું અંતર (Vert Dist)",
                rightValue = fmtAlt(stats.verticalDistanceMeters)
            )
            HorizontalDivider(color = HrmsExecBorder, thickness = 0.8.dp)
            StatsTwoColumnRow(
                leftLabel = "લઘુત્તમ ઊંચાઈ (Min)",
                leftValue = fmtAlt(stats.minAltitudeMeters),
                rightLabel = "ઊભી સ્પીડ (Vert Speed)",
                rightValue = fmtVSpeed(stats.verticalSpeedMps)
            )
        }

        // 5. Interactive Elevation Chart (valid non-zero smoothed samples, Y-axis padded min-5..max+5)
        InteractivePatrolChartCard(
            title = "ઊંચાઈ ગ્રાફ (Elevation Chart)",
            unit = altUnit,
            icon = Icons.Outlined.Landscape,
            lineColor = HeaderDeepGreen,
            samples = stats.elevationSamples,
            mode = elevChartMode,
            onModeChange = { elevChartMode = it },
            valueSelector = { if (useFeetForElevation) PatrolStatisticsEngine.metersToFeet(it.altitudeMeters) else it.altitudeMeters },
            formatValue = { "${PatrolStatisticsEngine.formatDecimal(it, 0)} $altUnit" },
            yPadding = if (useFeetForElevation) PatrolStatisticsEngine.metersToFeet(5.0) else 5.0,
            emptyMessage = "માન્ય GPS ઊંચાઈ (Altitude) ડેટા ઉપલબ્ધ નથી."
        )

        // 6. Slope Statistics 3-Column Row
        StatsSectionCard(
            title = "ઢાળ વિગત (Slope Statistics)",
            icon = Icons.Outlined.TrendingUp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SlopeStatChip(
                    label = "મહત્તમ ઢાળ",
                    value = "${PatrolStatisticsEngine.formatDecimal(stats.maxSlopeDeg, 1)}°",
                    accentColor = Color(0xFFB91C1C),
                    modifier = Modifier.weight(1f)
                )
                SlopeStatChip(
                    label = "લઘુત્તમ ઢાળ",
                    value = "${PatrolStatisticsEngine.formatDecimal(stats.minSlopeDeg, 1)}°",
                    accentColor = StatusWaterBlue,
                    modifier = Modifier.weight(1f)
                )
                SlopeStatChip(
                    label = "સરેરાશ ઢાળ",
                    value = "${PatrolStatisticsEngine.formatDecimal(stats.avgSlopeDeg, 1)}°",
                    accentColor = HeaderDeepGreen,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun StatsSectionCard(
    title: String,
    icon: ImageVector,
    headerTrailing: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, HrmsExecBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = HeaderDeepGreen,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = title,
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = HeaderDeepGreen
                    )
                }
                headerTrailing?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun StatsTwoColumnRow(
    leftLabel: String,
    leftValue: String,
    rightLabel: String,
    rightValue: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = leftLabel,
                fontFamily = GujaratiFontFamily,
                fontSize = 11.sp,
                color = HrmsExecSlate,
                maxLines = 2
            )
            Text(
                text = leftValue,
                style = TabularNumStyle.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen
                )
            )
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(38.dp)
                .background(HrmsExecBorder)
                .align(Alignment.CenterVertically)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = rightLabel,
                fontFamily = GujaratiFontFamily,
                fontSize = 11.sp,
                color = HrmsExecSlate,
                maxLines = 2
            )
            Text(
                text = rightValue,
                style = TabularNumStyle.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen
                )
            )
        }
    }
}

@Composable
private fun SlopeStatChip(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = accentColor.copy(alpha = 0.08f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                fontFamily = GujaratiFontFamily,
                fontSize = 11.sp,
                color = HrmsExecSlate,
                maxLines = 1
            )
            Text(
                text = value,
                style = TabularNumStyle.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            )
        }
    }
}

@Composable
private fun InteractivePatrolChartCard(
    title: String,
    unit: String,
    icon: ImageVector,
    lineColor: Color,
    samples: List<PatrolChartSample>,
    mode: PatrolChartMode,
    onModeChange: (PatrolChartMode) -> Unit,
    valueSelector: (PatrolChartSample) -> Double,
    formatValue: (Double) -> String,
    yPadding: Double = 0.0,
    emptyMessage: String = "ગ્રાફ માટે પૂરતા GPS પોઈન્ટ્સ ઉપલબ્ધ નથી."
) {
    var selectedFraction by remember(mode, samples.size) { mutableStateOf<Float?>(null) }

    val xSelector: (PatrolChartSample) -> Double = when (mode) {
        PatrolChartMode.DISTANCE -> { s -> s.distanceKm }
        PatrolChartMode.DURATION_S -> { s -> s.elapsedSec }
        PatrolChartMode.DURATION_O -> { s -> s.movingSec }
    }

    val chartPoints = remember(samples, mode, valueSelector) {
        if (samples.isEmpty()) emptyList()
        else samples.map { s -> xSelector(s) to valueSelector(s) }
    }

    val dataMinY = remember(chartPoints) { chartPoints.minOfOrNull { it.second } ?: 0.0 }
    val dataMaxY = remember(chartPoints) { chartPoints.maxOfOrNull { it.second } ?: 1.0 }
    val minY = remember(dataMinY, yPadding) {
        if (yPadding > 0.0) dataMinY - yPadding else dataMinY
    }
    val maxY = remember(dataMaxY, minY, yPadding) {
        val m = if (yPadding > 0.0) dataMaxY + yPadding else dataMaxY
        if (m <= minY) minY + 1.0 else m
    }
    val minX = remember(chartPoints) { chartPoints.firstOrNull()?.first ?: 0.0 }
    val maxX = remember(chartPoints) {
        val m = chartPoints.lastOrNull()?.first ?: 1.0
        if (m <= minX) minX + 1.0 else m
    }

    val scrubbedPair = remember(selectedFraction, chartPoints) {
        val f = selectedFraction ?: return@remember null
        if (chartPoints.isEmpty()) return@remember null
        val idx = (f * (chartPoints.size - 1)).toInt().coerceIn(0, chartPoints.lastIndex)
        chartPoints[idx]
    }

    StatsSectionCard(title = title, icon = icon) {
        // 3 toggle chips: DISTANCE | DURATION (S) | DURATION (O)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PatrolChartMode.entries.forEach { m ->
                val isSelected = m == mode
                Surface(
                    onClick = { onModeChange(m) },
                    shape = RoundedCornerShape(50),
                    color = if (isSelected) HeaderDeepGreen else HrmsExecBg,
                    border = BorderStroke(1.dp, if (isSelected) HeaderRoyalGold else HrmsExecBorder),
                    modifier = Modifier.heightIn(min = 40.dp)
                ) {
                    Text(
                        text = m.labelEn,
                        style = TabularNumStyle.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) HeroPillGoldBg else HrmsExecSlate
                        ),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        maxLines = 1
                    )
                }
            }
        }

        if (scrubbedPair != null) {
            val xLabel = if (mode == PatrolChartMode.DISTANCE) {
                "${PatrolStatisticsEngine.formatDecimal(scrubbedPair.first, 2)} km"
            } else {
                SmartPatrolEngine.formatTimerHHmmss(scrubbedPair.first.toLong())
            }
            Surface(
                color = lineColor.copy(alpha = 0.09f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$xLabel",
                        style = TabularNumStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = HrmsExecSlate)
                    )
                    Text(
                        text = formatValue(scrubbedPair.second),
                        style = TabularNumStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = lineColor)
                    )
                }
            }
        }

        if (chartPoints.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(HrmsExecBg, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = emptyMessage,
                    fontFamily = GujaratiFontFamily,
                    fontSize = 12.sp,
                    color = HrmsExecSlate
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(HrmsExecBg)
                    .padding(horizontal = 10.dp, vertical = 12.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(chartPoints.size) {
                            detectTapGestures { offset ->
                                selectedFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            }
                        }
                        .pointerInput(chartPoints.size) {
                            detectHorizontalDragGestures(
                                onDragEnd = {},
                                onHorizontalDrag = { change, _ ->
                                    selectedFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val rangeX = (maxX - minX).coerceAtLeast(1e-6)
                    val rangeY = (maxY - minY).coerceAtLeast(1e-6)

                    // Grid lines
                    val gridEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                    for (step in 0..3) {
                        val gy = h * (step / 3f)
                        drawLine(
                            color = Color(0xFFCBD5E1),
                            start = Offset(0f, gy),
                            end = Offset(w, gy),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = gridEffect
                        )
                    }

                    val pts = chartPoints.map { (x, y) ->
                        val px = ((x - minX) / rangeX).toFloat() * w
                        val py = h - (((y - minY) / rangeY).toFloat() * h)
                        Offset(px.coerceIn(0f, w), py.coerceIn(0f, h))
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
                        lineTo(pts.last().x, h)
                        lineTo(pts.first().x, h)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f))
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    selectedFraction?.let { f ->
                        val idx = (f * (pts.size - 1)).toInt().coerceIn(0, pts.lastIndex)
                        val pt = pts[idx]
                        drawLine(
                            color = HeaderRoyalGold,
                            start = Offset(pt.x, 0f),
                            end = Offset(pt.x, h),
                            strokeWidth = 1.5.dp.toPx()
                        )
                        drawCircle(color = Color.White, radius = 6.dp.toPx(), center = pt)
                        drawCircle(color = lineColor, radius = 4.dp.toPx(), center = pt)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (mode == PatrolChartMode.DISTANCE) {
                        "${PatrolStatisticsEngine.formatDecimal(minX, 1)} km"
                    } else SmartPatrolEngine.formatTimerHHmmss(minX.toLong()),
                    style = TabularNumStyle.copy(fontSize = 10.5.sp, color = HrmsExecSlate)
                )
                Text(
                    text = if (yPadding > 0.0) {
                        "Min: ${PatrolStatisticsEngine.formatDecimal(dataMinY, 0)} • Max: ${PatrolStatisticsEngine.formatDecimal(dataMaxY, 0)} $unit"
                    } else {
                        "Max: ${PatrolStatisticsEngine.formatDecimal(dataMaxY, 1)} $unit"
                    },
                    style = TabularNumStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = lineColor)
                )
                Text(
                    text = if (mode == PatrolChartMode.DISTANCE) {
                        "${PatrolStatisticsEngine.formatDecimal(maxX, 2)} km"
                    } else SmartPatrolEngine.formatTimerHHmmss(maxX.toLong()),
                    style = TabularNumStyle.copy(fontSize = 10.5.sp, color = HrmsExecSlate)
                )
            }
        }
    }
}
