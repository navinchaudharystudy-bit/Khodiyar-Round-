package com.example.ui.smartgps

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.PatrolSessionEntity
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import com.example.util.GpsOutOfBeatEvent
import com.example.util.GpsStoppageEvent
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
internal fun SmartGpsHistoryTab(
    patrols: List<PatrolSessionEntity>,
    stoppages: List<GpsStoppageEvent>,
    outOfBeatAlerts: List<GpsOutOfBeatEvent>,
    onViewRouteOnMap: (PatrolSessionEntity) -> Unit,
    onAddRouteToDiary: (PatrolSessionEntity) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedPatrolId by remember(patrols) { mutableStateOf(patrols.firstOrNull()?.id) }
    val selectedPatrol = remember(patrols, selectedPatrolId) {
        patrols.firstOrNull { it.id == selectedPatrolId } ?: patrols.firstOrNull()
    }
    val selectedPoints = remember(selectedPatrol) {
        selectedPatrol?.let { SmartGpsFormatAndExport.parseRoutePoints(it) }.orEmpty()
    }

    var isPlaying by remember(selectedPatrolId) { mutableStateOf(false) }
    var replaySpeed by remember { mutableIntStateOf(1) } // 1x, 2x, 4x
    var replayIdx by remember(selectedPatrolId) { mutableIntStateOf(0) }
    var showExportMenuForId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isPlaying, replaySpeed, selectedPoints.size) {
        if (!isPlaying || selectedPoints.size < 2) return@LaunchedEffect
        while (isPlaying) {
            delay((500L / replaySpeed.coerceAtLeast(1)).coerceAtLeast(100L))
            if (replayIdx >= selectedPoints.lastIndex) {
                isPlaying = false
            } else {
                replayIdx++
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC)),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Timeline Replay Player
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = HeaderDeepGreen),
                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.65f))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "ટાઈમલાઈન રિપ્લે પ્લેયર",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = HeroPillGoldBg
                        )
                        if (selectedPatrol != null) {
                            Text(
                                text = "${selectedPatrol.beat} • ${selectedPatrol.date}",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }

                    if (selectedPoints.size < 2) {
                        Text(
                            text = "રિપ્લે જોવા માટે નીચેથી કોઈ રૂટ પસંદ કરો (ઓછામાં ઓછા 2 GPS પોઈન્ટ્સ જરૂરી).",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                    } else {
                        val cur = selectedPoints[replayIdx.coerceIn(0, selectedPoints.lastIndex)]
                        Surface(
                            color = Color.Black.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "પોઈન્ટ ${replayIdx + 1}/${selectedPoints.size}  •  સમય: ${SmartGpsFormatAndExport.formatTimeShort(cur.timestampMs)}  •  ઝડપ: ${String.format(Locale.US, "%.1f km/h", cur.speedKmh)}",
                                    style = TextStyle(fontFamily = GujaratiFontFamily, fontSize = 11.5.sp, color = HeroPillGoldBg, fontFeatureSettings = "tnum")
                                )
                                Text(
                                    text = "Lat: ${SmartGpsFormatAndExport.formatCoord7(cur.lat)} | Lng: ${SmartGpsFormatAndExport.formatCoord7(cur.lng)} | Alt: ${SmartGpsFormatAndExport.formatAlt(cur.altitudeM)}",
                                    style = TextStyle(fontFamily = HeaderEnglishSansFamily, fontSize = 10.5.sp, color = Color.White, fontFeatureSettings = "tnum")
                                )
                                Text(
                                    text = "સ્ટોપેજ: ${stoppages.size}  •  બીટ બહાર: ${outOfBeatAlerts.size}",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 10.5.sp,
                                    color = Color(0xFFD1FAE5)
                                )
                            }
                        }

                        Slider(
                            value = replayIdx.toFloat(),
                            onValueChange = { replayIdx = it.toInt().coerceIn(0, selectedPoints.lastIndex) },
                            valueRange = 0f..selectedPoints.lastIndex.toFloat(),
                            colors = SliderDefaults.colors(thumbColor = HeroPillGoldBg, activeTrackColor = HeaderRoyalGold)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (replayIdx >= selectedPoints.lastIndex) replayIdx = 0
                                    isPlaying = !isPlaying
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = HeroPillGoldBg, contentColor = HeaderDeepGreen),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text(if (isPlaying) "રોકો" else "Play (${replaySpeed}x)", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                            }
                            listOf(1, 2, 4).forEach { sp ->
                                FilterChip(
                                    selected = replaySpeed == sp,
                                    onClick = { replaySpeed = sp },
                                    label = { Text("${sp}x", fontFamily = HeaderEnglishSansFamily, fontWeight = FontWeight.Bold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = HeaderRoyalGold,
                                        selectedLabelColor = HeaderDeepGreen,
                                        labelColor = Color.White
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Elevation & Speed Statistics Graphs
        if (selectedPoints.size >= 2) {
            item {
                val avgSpeed = selectedPoints.map { it.speedKmh }.average().takeIf { !it.isNaN() } ?: 0.0
                val maxSpeed = selectedPoints.maxOfOrNull { it.speedKmh } ?: 0.0
                val altitudes = selectedPoints.mapNotNull { it.altitudeM }
                val hasAltData = altitudes.size >= 2

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "એલિવેશન & ઝડપ આંકડા",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = HeaderDeepGreen
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MiniStatChip(label = "સરેરાશ ઝડપ", value = String.format(Locale.US, "%.1f km/h", avgSpeed), modifier = Modifier.weight(1f))
                            MiniStatChip(label = "મહત્તમ ઝડપ", value = String.format(Locale.US, "%.1f km/h", maxSpeed), modifier = Modifier.weight(1f))
                            MiniStatChip(
                                label = "કુલ અંતર",
                                value = String.format(Locale.US, "%.2f km", selectedPatrol?.distanceKm ?: 0.0),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text("ઝડપ ગ્રાફ (km/h)", fontFamily = GujaratiFontFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                        SimpleLineChart(
                            values = selectedPoints.map { it.speedKmh.toFloat() },
                            lineColor = HeaderDeepGreen,
                            fillColor = Color(0xFF16A34A).copy(alpha = 0.16f)
                        )

                        Text(
                            text = if (hasAltData) "અંતર વિરુદ્ધ ઊંચાઈ (Altitude m)" else "અંતર વિરુદ્ધ ઊંચાઈ (આ રૂટમાં Altitude ઉપલબ્ધ નથી — N/A)",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF334155)
                        )
                        if (hasAltData) {
                            SimpleLineChart(
                                values = altitudes.map { it.toFloat() },
                                lineColor = Color(0xFFD97706),
                                fillColor = HeaderRoyalGold.copy(alpha = 0.2f)
                            )
                        }
                    }
                }
            }
        }

        // 3. Patrol History Cards (4 quick buttons each)
        item {
            Text(
                text = "પેટ્રોલિંગ રૂટ ઇતિહાસ (${patrols.size})",
                fontFamily = GujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = HeaderDeepGreen
            )
        }

        if (patrols.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Text(
                        text = "હજી કોઈ પૂર્ણ થયેલ પેટ્રોલિંગ રૂટ ઉપલબ્ધ નથી.",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 13.sp,
                        color = Color(0xFF64748B),
                        modifier = Modifier.fillMaxWidth().padding(20.dp)
                    )
                }
            }
        } else {
            items(patrols, key = { it.id }) { patrol ->
                val isSelected = patrol.id == selectedPatrol?.id
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(if (isSelected) 1.6.dp else 1.dp, if (isSelected) HeaderDeepGreen else Color(0xFFE2E8F0))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${patrol.beat} • ${patrol.date}",
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = HeaderDeepGreen
                                )
                                Text(
                                    text = "${patrol.employeeName.ifBlank { "વન સ્ટાફ" }}  •  ${patrol.startTime}–${patrol.endTime.ifBlank { "ચાલુ" }}",
                                    style = TextStyle(fontFamily = GujaratiFontFamily, fontSize = 11.5.sp, color = Color(0xFF475569), fontFeatureSettings = "tnum")
                                )
                            }
                            Surface(color = HeaderDeepGreen.copy(alpha = 0.08f), shape = RoundedCornerShape(50)) {
                                Text(
                                    text = String.format(Locale.US, "%.2f km", patrol.distanceKm),
                                    style = TextStyle(fontFamily = HeaderEnglishSansFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = HeaderDeepGreen, fontFeatureSettings = "tnum"),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // 4 required quick buttons in a clean 2x2 row layout
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    selectedPatrolId = patrol.id
                                    onViewRouteOnMap(patrol)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                            ) {
                                Text("▶ નકશો જુઓ", fontFamily = GujaratiFontFamily, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    selectedPatrolId = patrol.id
                                    replayIdx = 0
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                            ) {
                                Text("📈 આંકડા", fontFamily = GujaratiFontFamily, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedButton(
                                    onClick = { showExportMenuForId = patrol.id },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                                ) {
                                    Text("GPX / KML", fontFamily = HeaderEnglishSansFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                                }
                                DropdownMenu(
                                    expanded = showExportMenuForId == patrol.id,
                                    onDismissRequest = { showExportMenuForId = null }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("GPX 1.1 એક્સપોર્ટ", fontFamily = GujaratiFontFamily) },
                                        onClick = {
                                            showExportMenuForId = null
                                            val ok = SmartGpsFormatAndExport.exportRouteGpxAndShare(context, patrol)
                                            if (!ok) onShowMessage("આ રૂટમાં GPX પોઈન્ટ્સ નથી.")
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("KML (Google Earth) એક્સપોર્ટ", fontFamily = GujaratiFontFamily) },
                                        onClick = {
                                            showExportMenuForId = null
                                            val ok = SmartGpsFormatAndExport.exportRouteKmlAndShare(context, patrol)
                                            if (!ok) onShowMessage("આ રૂટમાં KML પોઈન્ટ્સ નથી.")
                                        }
                                    )
                                }
                            }
                            Button(
                                onClick = { onAddRouteToDiary(patrol) },
                                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                            ) {
                                Text("ડાયરીમાં જોડો", fontFamily = GujaratiFontFamily, fontSize = 11.sp, color = Color.White, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStatChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = Color(0xFFF8FAFC),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(label, fontFamily = GujaratiFontFamily, fontSize = 10.sp, color = Color(0xFF64748B), maxLines = 1)
            Text(
                text = value,
                style = TextStyle(fontFamily = HeaderEnglishSansFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = HeaderDeepGreen, fontFeatureSettings = "tnum"),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SimpleLineChart(
    values: List<Float>,
    lineColor: Color,
    fillColor: Color
) {
    if (values.size < 2) return
    val minV = values.minOrNull() ?: 0f
    val maxV = values.maxOrNull() ?: 1f
    val span = (maxV - minV).takeIf { it > 0.01f } ?: 1f

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .background(Color(0xFFF8FAFC), RoundedCornerShape(10.dp))
            .padding(8.dp)
    ) {
        val w = size.width
        val h = size.height
        val linePath = Path()
        val fillPath = Path()
        values.forEachIndexed { idx, v ->
            val x = (idx.toFloat() / (values.lastIndex.coerceAtLeast(1))) * w
            val y = h - (((v - minV) / span) * (h - 6.dp.toPx())) - 3.dp.toPx()
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()
        drawPath(fillPath, brush = Brush.verticalGradient(listOf(fillColor, Color.Transparent)))
        drawPath(linePath, color = lineColor, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
        drawLine(Color(0xFFCBD5E1), Offset(0f, h), Offset(w, h), strokeWidth = 1.dp.toPx())
    }
}
