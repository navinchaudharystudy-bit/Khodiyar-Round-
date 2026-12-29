package com.example.ui.earth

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.ui.components.SafeModalDialogProperties
import com.example.ui.components.safeCenteredModalFooterPadding
import com.example.ui.components.safeModalBackdropPadding
import com.example.ui.theme.*
import java.util.Locale

private val TabularStyle = TextStyle(
    fontFamily = HeaderEnglishSansFamily,
    fontFeatureSettings = "tnum"
)

@Composable
internal fun EarthPinFormDialog(
    lat: Double,
    lng: Double,
    altitudeMeters: Double?,
    onDismiss: () -> Unit,
    onSave: (category: EarthPinCategory, title: String, note: String) -> Unit
) {
    var category by remember { mutableStateOf(EarthPinCategory.LION_WILDLIFE) }
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss, properties = SafeModalDialogProperties) {
        Box(modifier = Modifier.fillMaxSize().safeModalBackdropPadding(), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
                shape = RoundedCornerShape(22.dp),
                color = Color.White,
                shadowElevation = 10.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(HeaderDeepGreen)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Drop Waypoint / Pin", fontFamily = HeaderEnglishSansFamily, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                            Text(
                                "${EarthFormatters.formatCoord(lat)}, ${EarthFormatters.formatCoord(lng)} • Alt: ${EarthFormatters.formatAltitude(altitudeMeters)}",
                                style = TabularStyle,
                                fontSize = 11.5.sp,
                                color = HeroPillGoldBg
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Category", fontWeight = FontWeight.SemiBold, color = HeaderDeepGreen, fontSize = 13.sp)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EarthPinCategory.entries.forEach { cat ->
                                val selected = category == cat
                                Surface(
                                    onClick = { category = cat },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) HeaderDeepGreen else HrmsExecBg,
                                    border = BorderStroke(1.dp, if (selected) HeaderRoyalGold else Color(0xFFCBD5E1)),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(cat.emoji, fontSize = 15.sp)
                                        Text(
                                            cat.label,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) Color.White else HeaderDeepGreen
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Title / Landmark Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("earth_pin_title_input")
                        )

                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            label = { Text("Field Note (Optional)") },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("earth_pin_note_input")
                        )
                    }

                    HorizontalDivider(color = Color(0xFFE2E8F0))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .safeCenteredModalFooterPadding(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Cancel") }
                        Button(
                            onClick = {
                                onSave(category, title.trim().ifBlank { category.label }, note.trim())
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("earth_pin_save_button")
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp), tint = HeaderRoyalGold)
                            Spacer(Modifier.width(6.dp))
                            Text("Save Pin", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EarthStopPatrolDialog(
    defaultBeat: String,
    distanceMeters: Double,
    elapsedSeconds: Long,
    pointCount: Int,
    onDismiss: () -> Unit,
    onConfirmSave: (name: String, beatName: String) -> Unit
) {
    var name by remember { mutableStateOf("Patrol ${EarthFormatters.formatTimestamp(System.currentTimeMillis()).take(10)}") }
    var beat by remember { mutableStateOf(defaultBeat.ifBlank { "Khodiyar Round" }) }

    Dialog(onDismissRequest = onDismiss, properties = SafeModalDialogProperties) {
        Box(modifier = Modifier.fillMaxSize().safeModalBackdropPadding(), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
                shape = RoundedCornerShape(22.dp),
                color = Color.White,
                shadowElevation = 10.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().background(HeaderDeepGreen).padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Save Patrol Track", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            color = HrmsExecBg,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                StatMiniColumn("Distance", EarthFormatters.formatDistance(distanceMeters))
                                StatMiniColumn("Duration", EarthFormatters.formatDuration(elapsedSeconds))
                                StatMiniColumn("Points", pointCount.toString())
                            }
                        }
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Track Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = beat,
                            onValueChange = { beat = it },
                            label = { Text("Beat / Round") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    HorizontalDivider(color = Color(0xFFE2E8F0))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .safeCenteredModalFooterPadding(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Cancel") }
                        Button(
                            onClick = { onConfirmSave(name.trim().ifBlank { "Girnar Patrol" }, beat.trim().ifBlank { "Khodiyar Round" }) },
                            colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("earth_patrol_confirm_save")
                        ) { Text("Save Track", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EarthTracksManagerDialog(
    tracks: List<EarthPatrolTrack>,
    overlays: List<EarthOverlayLayer>,
    onDismiss: () -> Unit,
    onViewTrack: (EarthPatrolTrack) -> Unit,
    onExportGpx: (EarthPatrolTrack) -> Unit,
    onExportKml: (EarthPatrolTrack) -> Unit,
    onDeleteTrack: (String) -> Unit,
    onToggleOverlay: (String) -> Unit,
    onDeleteOverlay: (String) -> Unit,
    onImportOverlayClick: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = SafeModalDialogProperties) {
        Box(modifier = Modifier.fillMaxSize().safeModalBackdropPadding(), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp).fillMaxHeight(0.82f),
                shape = RoundedCornerShape(22.dp),
                color = Color.White,
                shadowElevation = 10.dp
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().background(HeaderDeepGreen).padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Tracks & Map Overlays", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                            Text("GPX / KML Export • GeoJSON / KML Import", fontSize = 11.sp, color = HeroPillGoldBg)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Imported Boundaries (${overlays.size})", fontWeight = FontWeight.Bold, color = HeaderDeepGreen, fontSize = 13.5.sp)
                                OutlinedButton(
                                    onClick = onImportOverlayClick,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("earth_import_overlay_btn")
                                ) {
                                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Import KML/GeoJSON", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        if (overlays.isEmpty()) {
                            item {
                                Text("No boundary files imported yet.", fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                        } else {
                            items(overlays, key = { it.id }) { ov ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = HrmsExecBg,
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = ov.visible,
                                            onCheckedChange = { onToggleOverlay(ov.id) }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(ov.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${ov.polygons.size} polygons • ${ov.lines.size} lines", fontSize = 11.sp, color = Color(0xFF64748B))
                                        }
                                        IconButton(onClick = { onDeleteOverlay(ov.id) }) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete overlay", tint = SosEmergencyRed)
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            HorizontalDivider(color = Color(0xFFE2E8F0))
                            Spacer(Modifier.height(4.dp))
                            Text("Saved Patrol Tracks (${tracks.size})", fontWeight = FontWeight.Bold, color = HeaderDeepGreen, fontSize = 13.5.sp)
                        }

                        if (tracks.isEmpty()) {
                            item {
                                Text("No patrol tracks recorded yet. Tap Start Patrol on the map.", fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                        } else {
                            items(tracks, key = { it.id }) { trk ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.White,
                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                    shadowElevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(trk.name, fontWeight = FontWeight.Bold, color = HeaderDeepGreen, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${trk.beatName} • ${EarthFormatters.formatTimestamp(trk.startTimeMillis)}", style = TabularStyle, fontSize = 11.sp, color = Color(0xFF64748B))
                                            }
                                            IconButton(onClick = { onDeleteTrack(trk.id) }) {
                                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete track", tint = SosEmergencyRed)
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                            StatMiniColumn("Distance", EarthFormatters.formatDistance(trk.distanceMeters))
                                            StatMiniColumn("Duration", EarthFormatters.formatDuration(trk.elapsedSeconds))
                                            StatMiniColumn("Pts", trk.points.size.toString())
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                            OutlinedButton(
                                                onClick = { onViewTrack(trk) },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp),
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) { Text("View", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                                            Button(
                                                onClick = { onExportGpx(trk) },
                                                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp),
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) { Text(".GPX", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                                            Button(
                                                onClick = { onExportKml(trk) },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB45309)),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp),
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) { Text(".KML", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0xFFE2E8F0))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .safeCenteredModalFooterPadding(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Done", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EarthBottomInfoCard(
    title: String,
    subtitle: String,
    lat: Double?,
    lng: Double?,
    altitudeMeters: Double?,
    accuracyMeters: Float? = null,
    speedKmh: Double? = null,
    note: String = "",
    timestampMillis: Long? = null,
    badgeEmoji: String? = null,
    onClose: () -> Unit,
    onOpenGoogleMaps: () -> Unit,
    onDeletePin: (() -> Unit)? = null,
    showOpenMapsButton: Boolean = true,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xF5FFFFFF),
        border = BorderStroke(1.2.dp, HeaderRoyalGold.copy(alpha = 0.7f)),
        shadowElevation = 10.dp
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!badgeEmoji.isNullOrBlank()) {
                    Box(
                        modifier = Modifier.size(38.dp).clip(CircleShape).background(HeaderDeepGreen.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) { Text(badgeEmoji, fontSize = 18.sp) }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Bold, color = HeaderDeepGreen, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, fontSize = 11.5.sp, color = Color(0xFF475569), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (onDeletePin != null) {
                    IconButton(onClick = onDeletePin) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete pin", tint = SosEmergencyRed)
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color(0xFF64748B))
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StatMiniColumn("Lat", EarthFormatters.formatCoord(lat))
                StatMiniColumn("Lng", EarthFormatters.formatCoord(lng))
                StatMiniColumn("Alt", EarthFormatters.formatAltitude(altitudeMeters))
                if (speedKmh != null) {
                    StatMiniColumn("Speed", EarthFormatters.formatSpeed(speedKmh))
                } else {
                    StatMiniColumn("Acc", EarthFormatters.formatAccuracy(accuracyMeters))
                }
            }

            if (note.isNotBlank()) {
                Text(note, fontSize = 12.sp, color = Color(0xFF334155))
            }
            if (timestampMillis != null) {
                Text("Saved: ${EarthFormatters.formatTimestamp(timestampMillis)}", style = TabularStyle, fontSize = 10.5.sp, color = Color(0xFF64748B))
            }

            if (showOpenMapsButton) {
                Button(
                    onClick = onOpenGoogleMaps,
                    colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Directions, contentDescription = null, tint = HeaderRoyalGold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open in Google Maps", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun StatMiniColumn(label: String, value: String) {
    Column {
        Text(label, fontSize = 10.sp, color = Color(0xFF64748B), fontWeight = FontWeight.Medium)
        Text(value, style = TabularStyle, fontSize = 12.sp, color = HeaderDeepGreen, fontWeight = FontWeight.Bold)
    }
}

internal fun formatAreaSummary(areaSqM: Double): String {
    if (areaSqM <= 0.0) return "---"
    val ha = areaSqM / 10_000.0
    val acres = areaSqM / 4_046.8564224
    val sqKm = areaSqM / 1_000_000.0
    return if (sqKm >= 1.0) {
        String.format(Locale.US, "%.2f km² (%.1f ha)", sqKm, ha)
    } else {
        String.format(Locale.US, "%.2f ha • %.2f acres", ha, acres)
    }
}
