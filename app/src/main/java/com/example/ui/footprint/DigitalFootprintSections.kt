package com.example.ui.footprint

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.data.local.PatrolSessionEntity
import com.example.data.preferences.OfficerSession
import com.example.ui.components.EmptyFieldState
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.DigitalFootprintPdfExporter
import com.example.util.ReportAndExportEngine
import com.example.util.SmartPatrolEngine
import com.example.util.SmartPatrolExportEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private val FootprintDeepGreen = Color(0xFF0B3624)
private val FootprintGold = Color(0xFFD4AF37)
private val FootprintGoldSoft = Color(0xFFEBD17E)
private val FootprintCreamBg = Color(0xFFF8FAF7)
private val FootprintTabular = TextStyle(
    fontFamily = HeaderEnglishSansFamily,
    fontFeatureSettings = "tnum"
)

@Composable
fun ActivityTimelineSection(
    events: List<FootprintTimelineEvent>,
    onShowMessage: (String) -> Unit
) {
    var activeFilter by remember { mutableStateOf<FootprintEventKind?>(null) }
    val filtered = remember(events, activeFilter) {
        if (activeFilter == null) events else events.filter { it.kind == activeFilter }
    }
    val grouped = remember(filtered) {
        filtered.groupBy { it.dateIso }.entries.sortedByDescending { it.key }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(FootprintCreamBg)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = activeFilter == null,
                    onClick = { activeFilter = null },
                    label = {
                        Text("બધા (${events.size})", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.SemiBold)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = FootprintDeepGreen,
                        selectedLabelColor = Color.White,
                        containerColor = Color.White,
                        labelColor = FootprintDeepGreen
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FootprintEventKind.entries.forEach { kind ->
                    val count = events.count { it.kind == kind }
                    if (count > 0) {
                        val selected = activeFilter == kind
                        FilterChip(
                            selected = selected,
                            onClick = { activeFilter = if (selected) null else kind },
                            leadingIcon = {
                                Icon(
                                    kind.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (selected) FootprintGoldSoft else kind.accentColor
                                )
                            },
                            label = {
                                Text("${kind.labelGu} ($count)", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.SemiBold)
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = FootprintDeepGreen,
                                selectedLabelColor = Color.White,
                                containerColor = Color.White,
                                labelColor = FootprintDeepGreen
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        if (grouped.isEmpty()) {
            item {
                EmptyFieldState(
                    icon = Icons.Filled.Timeline,
                    title = "કોઈ ટાઈમલાઈન પ્રવૃત્તિ નથી",
                    subtitle = "પસંદ કરેલ સમયગાળામાં કોઈ હાજરી, પેટ્રોલિંગ, ફોટો અથવા ડાયરી રેકોર્ડ મળ્યો નથી."
                )
            }
        } else {
            grouped.forEach { (dateIso, dayEvents) ->
                item(key = "hdr_$dateIso") {
                    Surface(
                        color = FootprintDeepGreen.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.8.dp, FootprintGold.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = DateTimeHelper.formatDisplayDate(dateIso),
                                style = FootprintTabular.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = FootprintDeepGreen
                            )
                            Text(
                                text = "${dayEvents.size} પ્રવૃત્તિ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = FootprintDeepGreen
                            )
                        }
                    }
                }

                items(dayEvents, key = { it.id }) { ev ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(ev.kind.accentColor.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ev.kind.icon,
                                contentDescription = ev.kind.labelGu,
                                tint = ev.kind.accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(0.8.dp, FootprintDeepGreen.copy(alpha = 0.14f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = ev.kind.accentColor.copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            text = ev.kind.labelGu,
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ev.kind.accentColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (ev.timeText.isNotBlank()) {
                                        Text(
                                            text = ev.timeText,
                                            style = FootprintTabular.copy(fontSize = 11.sp),
                                            color = Color(0xFF64748B)
                                        )
                                    }
                                }
                                Text(
                                    text = ev.title,
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = FootprintDeepGreen,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (ev.detail.isNotBlank()) {
                                    Text(
                                        text = ev.detail,
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 12.sp,
                                        color = Color(0xFF334155),
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                val meta = listOf(ev.actorName, ev.beat.substringBefore(" ("))
                                    .filter { it.isNotBlank() }
                                    .joinToString(" • ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 10.5.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PatrolHistorySection(
    patrols: List<PatrolSessionEntity>,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sorted = remember(patrols) { patrols.sortedByDescending { it.createdAtMillis } }
    val totalKm = remember(sorted) { sorted.sumOf { it.distanceKm } }
    val totalMins = remember(sorted) { sorted.sumOf { it.totalDurationMinutes } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(FootprintCreamBg)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = FootprintDeepGreen),
                border = BorderStroke(1.2.dp, FootprintGold.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    PatrolMiniStat("કુલ રૂટ", sorted.size.toString())
                    PatrolMiniStat("કુલ અંતર", "${ReportAndExportEngine.formatDistanceKm(totalKm)} km")
                    PatrolMiniStat("કુલ સમય", if (totalMins >= 60) "${totalMins / 60}h ${totalMins % 60}m" else "${totalMins}m")
                }
            }
        }

        if (sorted.isEmpty()) {
            item {
                EmptyFieldState(
                    icon = Icons.Filled.Route,
                    title = "કોઈ GPS પેટ્રોલિંગ ટ્રેક નથી",
                    subtitle = "GPS પેટ્રોલિંગ પૂર્ણ કર્યા પછી બધા GPX/KML રૂટ અહીં ઓટોમેટિક દેખાશે."
                )
            }
        } else {
            items(sorted, key = { it.id }) { patrol ->
                val avgSpeed = if (patrol.totalDurationMinutes > 0 && patrol.distanceKm > 0.0) {
                    patrol.distanceKm / (patrol.totalDurationMinutes / 60.0)
                } else 0.0
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, FootprintDeepGreen.copy(alpha = 0.18f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = patrol.beat.substringBefore(" (").ifBlank { "ખોડિયાર રાઉન્ડ" },
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = FootprintDeepGreen
                                )
                                Text(
                                    text = "${DateTimeHelper.formatDisplayDate(patrol.date)} • ${patrol.startTime} - ${patrol.endTime}",
                                    style = FootprintTabular.copy(fontSize = 11.5.sp),
                                    color = Color(0xFF64748B)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = FootprintDeepGreen
                            ) {
                                Text(
                                    text = "${String.format(Locale.US, "%.2f", patrol.distanceKm)} km",
                                    style = FootprintTabular.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                    color = FootprintGoldSoft,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "સમય: ${patrol.totalDurationMinutes} મિનિટ",
                                style = FootprintTabular.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = Color(0xFF334155)
                            )
                            Text(
                                text = "ઝડપ: ${if (avgSpeed > 0.0) String.format(Locale.US, "%.1f km/h", avgSpeed) else "-"}",
                                style = FootprintTabular.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = Color(0xFF334155)
                            )
                            Text(
                                text = "કવરેજ: ${String.format(Locale.US, "%.0f%%", patrol.coveragePercent)}",
                                style = FootprintTabular.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = FootprintDeepGreen
                            )
                        }

                        if (patrol.notes.isNotBlank()) {
                            Text(
                                text = patrol.notes,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.sp,
                                color = Color(0xFF475569),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val ok = withContext(Dispatchers.IO) {
                                            exportPatrolTrackFile(context, patrol, "gpx")
                                        }
                                        if (!ok) onShowMessage("GPX એક્સપોર્ટમાં ભૂલ આવી.")
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, FootprintDeepGreen),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = FootprintDeepGreen)
                                Spacer(Modifier.width(4.dp))
                                Text("GPX શેર", style = FootprintTabular.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold), color = FootprintDeepGreen)
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        val ok = withContext(Dispatchers.IO) {
                                            exportPatrolTrackFile(context, patrol, "kml")
                                        }
                                        if (!ok) onShowMessage("KML એક્સપોર્ટમાં ભૂલ આવી.")
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = FootprintDeepGreen),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(16.dp), tint = FootprintGoldSoft)
                                Spacer(Modifier.width(4.dp))
                                Text("KML શેર", style = FootprintTabular.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold), color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PatrolMiniStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = FootprintTabular.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
            color = FootprintGoldSoft
        )
        Text(
            text = label,
            fontFamily = GujaratiFontFamily,
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.88f)
        )
    }
}

@Composable
fun EvidenceVaultSection(
    items: List<FootprintEvidenceItem>,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(FootprintCreamBg)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (items.isEmpty()) {
            item {
                EmptyFieldState(
                    icon = Icons.Filled.VerifiedUser,
                    title = "કોઈ GPS પુરાવો મળ્યો નથી",
                    subtitle = "GPS કેમેરાના વોટરમાર્ક ફોટા, ડિજિટલ ડાયરી અટેચમેન્ટ અને વન્યજીવ પુરાવા SHA-256 હેશ સાથે અહીં સુરક્ષિત રહેશે."
                )
            }
        } else {
            items(items, key = { it.id }) { ev ->
                val exists = remember(ev.localPath) { DigitalFootprintEngine.isLocalFilePresent(ev.localPath) }
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, FootprintGold.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(FootprintDeepGreen.copy(alpha = 0.08f))
                                    .clickable {
                                        if (exists) openEvidenceFile(context, ev, onShowMessage)
                                        else onShowMessage("આ ફાઈલ હાલમાં આ ફોનમાં ઉપલબ્ધ નથી.")
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    exists && !ev.isPdf && !ev.isVideo -> PhotoPreviewThumb(ev.localPath, ev.title)
                                    ev.isPdf -> Icon(Icons.Filled.PictureAsPdf, contentDescription = "PDF", tint = HeaderSosRed, modifier = Modifier.size(34.dp))
                                    ev.isVideo -> Icon(Icons.Filled.Videocam, contentDescription = "Video", tint = FootprintDeepGreen, modifier = Modifier.size(34.dp))
                                    else -> Icon(Icons.Filled.Image, contentDescription = "Photo", tint = FootprintDeepGreen, modifier = Modifier.size(32.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = FootprintDeepGreen
                                    ) {
                                        Text(
                                            text = ev.sourceLabel,
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = FootprintGoldSoft,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = ev.proofCode,
                                        style = FootprintTabular.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
                                        color = Color(0xFF475569)
                                    )
                                }
                                Text(
                                    text = ev.title,
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = FootprintDeepGreen,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${DateTimeHelper.formatDisplayDate(ev.dateIso)}${if (ev.timeText.isNotBlank()) " • ${ev.timeText}" else ""}",
                                    style = FootprintTabular.copy(fontSize = 11.sp),
                                    color = Color(0xFF64748B)
                                )
                                if (ev.hasGps) {
                                    Text(
                                        text = "GPS: ${ev.formatLatLng()}${if (ev.accuracyMeters > 0f) " (±${String.format(Locale.US, "%.1f", ev.accuracyMeters)}m)" else ""}",
                                        style = FootprintTabular.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                        color = Color(0xFF15803D)
                                    )
                                }
                            }
                        }

                        // SHA-256 Security Hash Strip
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = FootprintCreamBg,
                            border = BorderStroke(0.8.dp, FootprintDeepGreen.copy(alpha = 0.2f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Shield, contentDescription = "SHA-256", tint = FootprintDeepGreen, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "SHA-256: ${ev.shortSha256}",
                                        style = FootprintTabular.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                        color = FootprintDeepGreen,
                                        maxLines = 1
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        val copyText = buildString {
                                            append("${ev.title}\nID: ${ev.proofCode}\nSHA-256: ${ev.sha256Hex}")
                                            if (ev.hasGps) append("\nGPS: ${ev.formatLatLng()}")
                                        }
                                        ReportAndExportEngine.copyToClipboard(context, "Evidence SHA-256", copyText)
                                        onShowMessage("SHA-256 & પુરાવા વિગત કોપી થઈ ✓")
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("કોપી", fontFamily = GujaratiFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = FootprintDeepGreen)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WildlifeAndWaterLogSection(dataset: FootprintDataset) {
    var tab by remember { mutableIntStateOf(0) } // 0=All, 1=Wildlife, 2=Water, 3=Naka/POR

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(FootprintCreamBg)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = listOf(
                    "બધું (${dataset.kpi.wildlifeAndBeatCount})",
                    "વન્યજીવ/PBR (${dataset.wildlife.size})",
                    "વોટરહોલ (${dataset.waterPoints.size})",
                    "નાકા/POR (${dataset.nakaRecords.size + dataset.incidents.size})"
                )
                tabs.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = tab == idx,
                        onClick = { tab = idx },
                        label = { Text(label, fontFamily = GujaratiFontFamily, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = FootprintDeepGreen,
                            selectedLabelColor = Color.White,
                            containerColor = Color.White,
                            labelColor = FootprintDeepGreen
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        val showEmpty = (tab == 0 && dataset.kpi.wildlifeAndBeatCount == 0) ||
            (tab == 1 && dataset.wildlife.isEmpty()) ||
            (tab == 2 && dataset.waterPoints.isEmpty()) ||
            (tab == 3 && dataset.nakaRecords.isEmpty() && dataset.incidents.isEmpty())

        if (showEmpty) {
            item {
                EmptyFieldState(
                    icon = Icons.Filled.Pets,
                    title = "કોઈ વન્યજીવ કે બીટ લોગ નથી",
                    subtitle = "પસંદ કરેલ સમયગાળામાં સિંહ દર્શન, પગમાર્ક, પાણી કુંડ કે નાકા રેકોર્ડ ઉપલબ્ધ નથી."
                )
            }
        }

        if (tab == 0 || tab == 1) {
            items(dataset.wildlife, key = { "wl_${it.id}" }) { w ->
                CompactFootprintLogCard(
                    badge = "વન્યજીવ / PBR",
                    badgeColor = Color(0xFF92400E),
                    title = "${w.species} (કુલ: ${w.totalCount})",
                    subtitle = "${DateTimeHelper.formatDisplayDate(w.date)} ${w.time} • ${w.beat.substringBefore(" (")}",
                    body = listOf(w.indirectSigns, w.behaviour, w.notes).filter { it.isNotBlank() }.joinToString(" • ")
                )
            }
        }

        if (tab == 0 || tab == 2) {
            items(dataset.waterPoints, key = { "wp_${it.id}" }) { wp ->
                CompactFootprintLogCard(
                    badge = "વોટરહોલ • ${wp.waterLevel}",
                    badgeColor = Color(0xFF0369A1),
                    title = wp.name,
                    subtitle = "${DateTimeHelper.formatDisplayDate(wp.inspectionDate)} • ${wp.beat.substringBefore(" (")}",
                    body = wp.notes
                )
            }
        }

        if (tab == 0 || tab == 3) {
            items(dataset.nakaRecords, key = { "nk_${it.id}" }) { nk ->
                CompactFootprintLogCard(
                    badge = "નાકા નોંધ",
                    badgeColor = Color(0xFF475569),
                    title = "${nk.vehicleNumber} (${nk.vehicleType})",
                    subtitle = "${DateTimeHelper.formatDisplayDate(nk.date)} ${nk.entryTime} • ${nk.visitorCount} મુલાકાતી",
                    body = listOf(nk.visitPurpose, nk.notes).filter { it.isNotBlank() }.joinToString(" • ")
                )
            }
            items(dataset.incidents, key = { "inc_${it.id}" }) { inc ->
                CompactFootprintLogCard(
                    badge = "POR / ઘટના",
                    badgeColor = Color(0xFFB91C1C),
                    title = "${inc.incidentType}${if (inc.porNumber.isNotBlank()) " (${inc.porNumber})" else ""}",
                    subtitle = "${inc.dateTime} • ${inc.reportingStaff}",
                    body = inc.details
                )
            }
        }
    }
}

@Composable
private fun CompactFootprintLogCard(
    badge: String,
    badgeColor: Color,
    title: String,
    subtitle: String,
    body: String
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(0.9.dp, badgeColor.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = badgeColor.copy(alpha = 0.12f)
            ) {
                Text(
                    text = badge,
                    fontFamily = GujaratiFontFamily,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
            Text(
                text = title,
                fontFamily = GujaratiFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = FootprintDeepGreen
            )
            Text(
                text = subtitle,
                style = FootprintTabular.copy(fontSize = 11.5.sp),
                color = Color(0xFF64748B)
            )
            if (body.isNotBlank()) {
                Text(
                    text = body,
                    fontFamily = GujaratiFontFamily,
                    fontSize = 12.sp,
                    color = Color(0xFF334155),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun AuditPdfReportSection(
    session: OfficerSession,
    dataset: FootprintDataset,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isExporting by remember { mutableStateOf(false) }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            isExporting = true
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            DigitalFootprintPdfExporter.writeAuditA4Pdf(
                                context = context,
                                outputStream = out,
                                dataset = dataset,
                                officerName = session.displayName.ifBlank { dataset.staffFilterLabel },
                                roleLabel = session.role.gujaratiTitle,
                                beatLabel = session.assignedBeat.ifBlank { session.role.defaultBeat }
                            )
                        } ?: error("Output stream null")
                    }
                }
                isExporting = false
                if (res.isSuccess) onShowMessage("સત્તાવાર A4 PDF ઓડિટ રિપોર્ટ સેવ થઈ ગયો ✓")
                else onShowMessage("PDF બનાવવામાં ભૂલ આવી.")
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(FootprintCreamBg)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.2.dp, FootprintGold),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(FootprintDeepGreen),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = FootprintGoldSoft)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ગુજરાત વન વિભાગ A4 ઓડિટ રિપોર્ટ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = FootprintDeepGreen
                            )
                            Text(
                                text = "સમયગાળો: ${dataset.dateFilter.labelGu} • ${dataset.staffFilterLabel}",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.sp,
                                color = Color(0xFF475569)
                            )
                        }
                    }

                    HorizontalDivider(color = FootprintGold.copy(alpha = 0.4f))

                    Text(
                        text = "આ સત્તાવાર A4 PDF માં નીચેના તમામ વિભાગો સહી બ્લોક સાથે સામેલ થશે:",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FootprintDeepGreen
                    )
                    AuditRowLine("ડિજિટલ & દૈનિક ડાયરી નોંધો", "${dataset.digitalDiaries.size} રેકોર્ડ")
                    AuditRowLine("દૈનિક ટાઈમલાઈન પ્રવૃત્તિ", "${dataset.timelineEvents.size} ઇવેન્ટ")
                    AuditRowLine("GPS પેટ્રોલિંગ રૂટ", "${dataset.patrols.size} રૂટ (${ReportAndExportEngine.formatDistanceKm(dataset.kpi.patrolKm)} km)")
                    AuditRowLine("GPS પુરાવા & SHA-256 હેશ", "${dataset.evidenceItems.size} પુરાવા")
                    AuditRowLine("વન્યજીવ, વોટરહોલ & નાકા લોગ", "${dataset.kpi.wildlifeAndBeatCount} નોંધ")

                    Spacer(Modifier.height(4.dp))

                    Button(
                        onClick = {
                            val fileStamp = DateTimeHelper.todayIso()
                            val filterKey = dataset.dateFilter.name.lowercase(Locale.US)
                            pdfLauncher.launch("GFD_DigitalFootprint_${filterKey}_$fileStamp.pdf")
                        },
                        enabled = !isExporting,
                        colors = ButtonDefaults.buttonColors(containerColor = FootprintDeepGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("footprint_export_a4_pdf_btn")
                    ) {
                        if (isExporting) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = FootprintGoldSoft, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        } else {
                            Icon(Icons.Filled.Download, contentDescription = null, tint = FootprintGoldSoft)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = if (isExporting) "PDF તૈયાર થઈ રહી છે..." else "A4 PDF ડાઉનલોડ / સેવ કરો",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val msg = DigitalFootprintEngine.buildWhatsAppSummary(
                                dataset,
                                session.assignedBeat.ifBlank { session.role.defaultBeat }
                            )
                            ReportAndExportEngine.openWhatsAppShare(context, msg)
                            onShowMessage("WhatsApp સારાંશ શેર ખોલ્યું છે.")
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, FootprintDeepGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("footprint_share_whatsapp_btn")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, tint = FootprintDeepGreen)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "WhatsApp સારાંશ શેર કરો",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = FootprintDeepGreen
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditRowLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color(0xFF15803D), modifier = Modifier.size(16.dp))
            Text(label, fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, color = Color(0xFF1E293B))
        }
        Text(value, style = FootprintTabular.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold), color = FootprintDeepGreen)
    }
}

private fun openEvidenceFile(context: Context, ev: FootprintEvidenceItem, onShowMessage: (String) -> Unit) {
    val file = File(ev.localPath)
    if (!file.exists()) {
        onShowMessage("આ ફાઇલ આ ફોનમાં ઉપલબ્ધ નથી.")
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = when {
            ev.isPdf -> "application/pdf"
            ev.isVideo -> "video/*"
            else -> "image/*"
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, ev.title))
    }.onFailure {
        onShowMessage("ફાઇલ ખોલવા માટે યોગ્ય એપ મળી નથી.")
    }
}

private fun exportPatrolTrackFile(context: Context, patrol: PatrolSessionEntity, ext: String): Boolean {
    return runCatching {
        val record = SmartPatrolEngine.decodePatrolEntity(patrol)
        val xml = if (ext == "gpx") SmartPatrolExportEngine.buildGpxXml(record) else SmartPatrolExportEngine.buildKmlXml(record)
        val dir = File(context.cacheDir, "footprint_tracks").apply { mkdirs() }
        val safeBeat = patrol.beat.substringBefore(" (").replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "patrol" }
        val file = File(dir, "GFD_${safeBeat}_${patrol.date}.$ext")
        file.writeText(xml, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = if (ext == "gpx") "application/gpx+xml" else "application/vnd.google-earth.kml+xml"
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "GPS પેટ્રોલિંગ રૂટ (${patrol.date})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "${ext.uppercase(Locale.US)} રૂટ શેર કરો"))
        true
    }.getOrDefault(false)
}
