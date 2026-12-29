package com.example.ui.map

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.BeatBoundaryEntity
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.theme.*
import com.example.util.GeoFenceAndBoundaryEngine
import com.example.util.GeoFenceMultiLayerExtensions
import com.example.util.KmlExporter
import com.example.util.PatrolObservation
import com.example.util.ReportAndExportEngine
import com.example.util.SmartPatrolEngine
import com.example.util.SmartPatrolExportEngine
import com.example.util.SmartPatrolRecord
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun PatrolTrackReplayDialog(
    record: SmartPatrolRecord,
    beatBoundaries: List<BeatBoundaryEntity>,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val pts = record.trackPoints
    val mapController = rememberGisMapController()

    var isPlaying by remember { mutableStateOf(false) }
    var speedMult by remember { mutableIntStateOf(1) }
    var progress by remember { mutableFloatStateOf(if (pts.size >= 2) 1f else 0f) }
    var currentLayer by remember { mutableStateOf(GisMapLayer.HYBRID) }

    LaunchedEffect(isPlaying, speedMult, pts.size) {
        if (isPlaying && pts.size >= 2) {
            if (progress >= 0.999f) progress = 0f
            while (isPlaying && progress < 1f) {
                delay(80L)
                val step = 0.012f * speedMult
                progress = (progress + step).coerceAtMost(1f)
                if (progress >= 1f) {
                    isPlaying = false
                }
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    SmartPatrolExportEngine.writePatrolPdfReport(context, out, record)
                }
                onShowMessage("સત્તાવાર પેટ્રોલિંગ PDF રિપોર્ટ સેવ થયો.")
            }.onFailure {
                onShowMessage("PDF સેવ કરવામાં ભૂલ આવી.")
            }
        }
    }

    val coveredSet = remember(record.coveredGridIds) { record.coveredGridIds.toSet() }
    val beatOverlays = remember(beatBoundaries) {
        beatBoundaries.map { entity ->
            val style = GirnarBeatStyles.firstOrNull { it.beatName == entity.beatName }
            val colorHex = style?.colorHex ?: entity.colorHex.ifBlank { "#166534" }
            val polys = GeoFenceMultiLayerExtensions.getAllPolygonsForBoundary(entity)
            val lines = GeoFenceMultiLayerExtensions.decodePointListsJson(entity.lineStringsJson)
            val mainPoly = polys.firstOrNull().orEmpty()
            val buffer = if (mainPoly.size >= 3) {
                GeoFenceAndBoundaryEngine.buildOutwardBufferPolygon(
                    mainPoly,
                    GeoFenceAndBoundaryEngine.REVENUE_BUFFER_METERS
                )
            } else emptyList()
            val grids = GeoFenceMultiLayerExtensions.getAllGridCellsFromBoundaries(listOf(entity))
            GisBeatOverlay(
                id = entity.id,
                name = entity.beatName,
                colorHex = colorHex,
                visible = true,
                polygons = polys,
                lineStrings = lines,
                buffer = buffer,
                gridCells = grids
            )
        }
    }

    val activeIdx = remember(progress, pts.size) {
        if (pts.isEmpty()) 0 else (progress * (pts.size - 1)).toInt().coerceIn(0, pts.lastIndex)
    }
    val activePoint = pts.getOrNull(activeIdx)
    val replayOverlay = remember(pts, activeIdx, record.stayPoints, record.observations) {
        GisReplayOverlay(
            points = pts,
            playedIndex = activeIdx,
            stayPoints = record.stayPoints,
            observations = record.observations
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = com.example.ui.components.SafeModalDialogProperties
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(color = GirnarDeepGreen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ટ્રેક રીપ્લે મેપ • ${record.beatName}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "${record.date} • ${record.staffName} • ${String.format(Locale.US, "%.2f", record.totalDistanceKm)} km",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Real Offline-First Leaflet Satellite Replay Map
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, GirnarDeepGreen.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                            .testTag("patrol_replay_leaflet_map")
                    ) {
                        GirnarLeafletMapView(
                            controller = mapController,
                            layer = currentLayer,
                            beats = beatOverlays,
                            markers = emptyList(),
                            coveredGridIds = coveredSet,
                            replay = replayOverlay,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Quick layer toggle pill
                        Surface(
                            onClick = {
                                currentLayer = when (currentLayer) {
                                    GisMapLayer.HYBRID -> GisMapLayer.TERRAIN
                                    GisMapLayer.TERRAIN -> GisMapLayer.OSM
                                    GisMapLayer.OSM -> GisMapLayer.HYBRID
                                }
                                mapController.setLayer(currentLayer)
                            },
                            color = Color.White.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(12.dp),
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.Layers, contentDescription = "લેયર બદલો", tint = GirnarDeepGreen, modifier = Modifier.size(18.dp))
                                Text(
                                    text = when (currentLayer) {
                                        GisMapLayer.HYBRID -> "Satellite"
                                        GisMapLayer.TERRAIN -> "Terrain"
                                        GisMapLayer.OSM -> "OSM"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = GirnarDeepGreen
                                )
                            }
                        }
                    }

                    // Play Replay Controls Card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { if (pts.size >= 2) isPlaying = !isPlaying },
                                    enabled = pts.size >= 2,
                                    colors = ButtonDefaults.buttonColors(containerColor = GirnarDeepGreen),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("play_replay_button")
                                ) {
                                    Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isPlaying) "Pause" else "Play Replay")
                                }
                                OutlinedButton(
                                    onClick = { isPlaying = false; progress = 0f },
                                    enabled = pts.size >= 2,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.Replay, contentDescription = "ફરી શરૂ")
                                }
                                Spacer(Modifier.weight(1f))
                                listOf(1, 2, 4).forEach { mult ->
                                    FilterChip(
                                        selected = speedMult == mult,
                                        onClick = { speedMult = mult },
                                        label = { Text("${mult}x") },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                            Slider(
                                value = progress,
                                onValueChange = { isPlaying = false; progress = it },
                                enabled = pts.size >= 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (activePoint != null) {
                                Text(
                                    text = "સમય: ${SmartPatrolEngine.formatTimeHHmm(activePoint.timestamp)} • GPS: ${String.format(Locale.US, "%.5f, %.5f", activePoint.lat, activePoint.lng)} • ઝડપ: ${String.format(Locale.US, "%.1f", activePoint.speedKmh)} km/h",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GirnarDeepGreen
                                )
                            } else {
                                Text(
                                    text = "આ પેટ્રોલિંગમાં GPS ટ્રેક પોઈન્ટ્સ ઉપલબ્ધ નથી.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Google Earth Primary CTA
                    Button(
                        onClick = {
                            KmlExporter.openPatrolInGoogleEarth(context, record)
                                .onFailure { onShowMessage("Google Earth / KML ખોલી શકાયું નથી.") }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = GirnarDeepGreen),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("replay_open_google_earth_button")
                    ) {
                        Icon(Icons.Filled.Public, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Google Earth માં ખોલો (.kml)", fontWeight = FontWeight.Bold)
                    }

                    // One-click Export Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { pdfLauncher.launch("Patrol_${record.patrolId.take(10)}.pdf") },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("replay_export_pdf_button")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF / Print")
                        }
                        FilledTonalButton(
                            onClick = {
                                ReportAndExportEngine.openWhatsAppShare(
                                    context,
                                    SmartPatrolExportEngine.buildPatrolWhatsAppSummary(record)
                                )
                                onShowMessage("WhatsApp ગુજરાતી સારાંશ તૈયાર થયો.")
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("replay_export_whatsapp_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("WhatsApp")
                        }
                        OutlinedButton(
                            onClick = {
                                SmartPatrolExportEngine.shareExportFile(
                                    context,
                                    "patrol_${record.patrolId.take(10)}.gpx",
                                    SmartPatrolExportEngine.buildGpxXml(record),
                                    "application/gpx+xml",
                                    "GPX ટ્રેક શેર કરો"
                                ).onFailure { onShowMessage("GPX એક્સપોર્ટમાં ભૂલ આવી.") }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("replay_export_gpx_button")
                        ) { Text("GPX") }
                        OutlinedButton(
                            onClick = {
                                SmartPatrolExportEngine.shareExportFile(
                                    context,
                                    "patrol_${record.patrolId.take(10)}.kml",
                                    SmartPatrolExportEngine.buildKmlXml(record),
                                    "application/vnd.google-earth.kml+xml",
                                    "KML ટ્રેક શેર કરો"
                                ).onFailure { onShowMessage("KML એક્સપોર્ટમાં ભૂલ આવી.") }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("replay_export_kml_button")
                        ) { Text("KML Share") }
                    }

                    // Legend strip
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ReplayLegendDot("Entry/Start", StatusPresentGreen)
                        ReplayLegendDot("Exit/End", SosEmergencyRed)
                        ReplayLegendDot("Stay Point", StatusWarningAmber)
                        ReplayLegendDot("ફોટો/અવલોકન", StatusWaterBlue)
                        ReplayLegendDot("100m બફર", SosEmergencyRed)
                    }

                    // Segments & Coverage Summary
                    if (record.segments.isNotEmpty() || record.coveredGridIds.isNotEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("બીટ / KML સેગમેન્ટ્સ (${record.segments.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                record.segments.forEach { seg ->
                                    Text(
                                        text = "• ${seg.kmlName}: ${seg.entryTime}–${seg.exitTime} (${seg.durationMinutes} મિ., ${String.format(Locale.US, "%.2f", seg.distanceKm)} km)",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                if (record.coveredGridIds.isNotEmpty()) {
                                    Text(
                                        text = "🟩 કવર ગ્રીડ (${String.format(Locale.US, "%.1f", record.coveragePercent)}%): ${record.coveredGridIds.joinToString(", ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = GirnarDeepGreen
                                    )
                                }
                                if (record.unpatrolledGridIds.isNotEmpty()) {
                                    Text(
                                        text = "⬜ બાકી ગ્રીડ: ${record.unpatrolledGridIds.joinToString(", ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Stay Points
                    if (record.stayPoints.isNotEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("સ્ટે પોઈન્ટ્સ (${record.stayPoints.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                record.stayPoints.forEachIndexed { idx, st ->
                                    Text(
                                        text = "${idx + 1}. ${st.startTime}–${st.endTime} (${st.durationMinutes} મિ.) • ${String.format(Locale.US, "%.5f, %.5f", st.lat, st.lng)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    // Observations & Photos
                    if (record.observations.isNotEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("ફિલ્ડ અવલોકનો / ફોટા (${record.observations.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                record.observations.forEach { obs ->
                                    ObservationPreviewRow(obs)
                                }
                            }
                        }
                    }

                    // Integrity Flag Banner
                    if (record.integrityFlag) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SosEmergencyContainer),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Flag, contentDescription = null, tint = SosEmergencyRed)
                                Text(
                                    text = "Integrity Flag: ${record.integrityReason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SosEmergencyRed
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReplayLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun ObservationPreviewRow(obs: PatrolObservation) {
    val decodedThumb = remember(obs.photoBase64) {
        if (obs.photoBase64.isBlank()) null
        else runCatching {
            val bytes = Base64.decode(obs.photoBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (obs.photoPath.isNotBlank()) {
            PhotoPreviewThumb(obs.photoPath, obs.category)
        } else if (decodedThumb != null) {
            Image(
                bitmap = decodedThumb,
                contentDescription = obs.category,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp))
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text("[${obs.timestamp}] ${obs.category}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Text(obs.note, style = MaterialTheme.typography.bodySmall)
            Text(
                String.format(Locale.US, "GPS: %.5f, %.5f", obs.lat, obs.lng),
                style = MaterialTheme.typography.labelSmall,
                color = StatusWaterBlue
            )
        }
    }
}
