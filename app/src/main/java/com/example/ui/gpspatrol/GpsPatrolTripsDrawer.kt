package com.example.ui.gpspatrol

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.PatrolSessionEntity
import com.example.ui.smartgps.SmartGpsFormatAndExport
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import java.util.Locale

@Composable
internal fun GpsPatrolTripsDrawerContent(
    patrols: List<PatrolSessionEntity>,
    metaMap: Map<String, GpsTripMeta>,
    markers: List<GpsPatrolMarker>,
    onShowTripOnMap: (PatrolSessionEntity) -> Unit,
    onGuideTrip: (PatrolSessionEntity, Boolean) -> Unit,
    onContinueRecording: (PatrolSessionEntity) -> Unit,
    onShareTripFormat: (PatrolSessionEntity, GpsExportFormat) -> Unit,
    onSyncTrip: (PatrolSessionEntity) -> Unit,
    onEditTripMeta: (GpsTripMeta) -> Unit,
    onRemoveManeuvers: (String) -> Unit,
    onSetBinned: (Collection<String>, Boolean) -> Unit,
    onCreateNewTrip: () -> Unit,
    onSyncAll: () -> Unit,
    onCloseDrawer: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var showBinOnly by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var formatDialogTrip by remember { mutableStateOf<PatrolSessionEntity?>(null) }
    var editPropsTrip by remember { mutableStateOf<PatrolSessionEntity?>(null) }

    val totalCount = remember(patrols, metaMap) { patrols.count { metaMap[it.id]?.isBinned != true } }
    val binCount = remember(patrols, metaMap) { patrols.count { metaMap[it.id]?.isBinned == true } }

    val filtered = remember(patrols, metaMap, search, showBinOnly) {
        val q = search.trim().lowercase(Locale.getDefault())
        patrols.filter { p ->
            val binned = metaMap[p.id]?.isBinned == true
            if (showBinOnly != binned) return@filter false
            if (q.isEmpty()) return@filter true
            val title = metaMap[p.id]?.customName?.ifBlank { p.beat } ?: p.beat
            title.lowercase(Locale.getDefault()).contains(q) ||
                p.date.lowercase(Locale.getDefault()).contains(q) ||
                p.employeeName.lowercase(Locale.getDefault()).contains(q)
        }
    }

    ModalDrawerSheet(
        drawerContainerColor = GpsDarkPanel,
        drawerContentColor = Color.White,
        modifier = Modifier.widthIn(max = 350.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Drawer Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HeaderDeepGreen)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (showBinOnly) "GPS પેટ્રોલિંગ • Bin" else "GPS પેટ્રોલિંગ",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = HeroPillGoldBg
                        )
                        Text(
                            text = "total: $totalCount, selected: ${selectedIds.size}, in the bin: $binCount",
                            style = GpsTabularStyle.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f))
                        )
                    }
                    IconButton(onClick = onCloseDrawer) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search for trips here", fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.65f)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = HeaderRoyalGold,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.35f)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Trips List
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (showBinOnly) "ડસ્ટબિન ખાલી છે." else "હજી કોઈ GPS પેટ્રોલિંગ ટ્રીપ નથી.",
                                fontFamily = GujaratiFontFamily,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { patrol ->
                        val meta = metaMap[patrol.id]
                        val tripMarkers = markers.filter { it.tripId == patrol.id }
                        val visitedPct = if (tripMarkers.isEmpty()) 0 else {
                            (tripMarkers.count { it.visited } * 100) / tripMarkers.size
                        }
                        val isSelected = patrol.id in selectedIds
                        var menuOpen by remember { mutableStateOf(false) }
                        val displayName = meta?.customName?.ifBlank { "${patrol.beat} • ${patrol.date}" }
                            ?: "${patrol.beat} • ${patrol.date}"

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) Color(0xFF1A3A2B) else GpsDarkSurface,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) HeaderRoyalGold else Color.White.copy(alpha = 0.14f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedIds = if (isSelected) selectedIds - patrol.id else selectedIds + patrol.id
                                }
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                        contentDescription = "Select",
                                        tint = if (isSelected) HeroPillGoldBg else Color.White.copy(alpha = 0.55f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = displayName,
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${String.format(Locale.US, "%.2f km", patrol.distanceKm)}  •  ${SmartGpsFormatAndExport.formatDuration(patrol.totalDurationMinutes * 60L)}",
                                            style = GpsTabularStyle.copy(fontSize = 11.5.sp, color = HeroPillGoldBg)
                                        )
                                        Text(
                                            text = "Markers: ${tripMarkers.size}, visited: $visitedPct%",
                                            style = GpsTabularStyle.copy(fontSize = 10.5.sp, color = Color.White.copy(alpha = 0.72f))
                                        )
                                    }
                                    Box {
                                        IconButton(onClick = { menuOpen = true }) {
                                            Icon(Icons.Filled.MoreVert, contentDescription = "More", tint = Color.White)
                                        }
                                        DropdownMenu(
                                            expanded = menuOpen,
                                            onDismissRequest = { menuOpen = false },
                                            containerColor = GpsDropdownBg,
                                            shape = GpsDropdownShape,
                                            border = GpsDropdownBorder
                                        ) {
                                            DropdownMenuItem(text = { Text("Guide over this route", color = Color.White) }, onClick = {
                                                menuOpen = false; onGuideTrip(patrol, false); onCloseDrawer()
                                            })
                                            DropdownMenuItem(text = { Text("Guide over the route backwards", color = Color.White) }, onClick = {
                                                menuOpen = false; onGuideTrip(patrol, true); onCloseDrawer()
                                            })
                                            DropdownMenuItem(text = { Text("Continue recording", color = Color.White) }, onClick = {
                                                menuOpen = false; onContinueRecording(patrol); onCloseDrawer()
                                            })
                                            DropdownMenuItem(text = { Text("Show on map", color = Color.White) }, onClick = {
                                                menuOpen = false; onShowTripOnMap(patrol); onCloseDrawer()
                                            })
                                            DropdownMenuItem(text = { Text("Share as file", color = Color.White) }, onClick = {
                                                menuOpen = false; formatDialogTrip = patrol
                                            })
                                            DropdownMenuItem(text = { Text("Sync this trip", color = Color.White) }, onClick = {
                                                menuOpen = false; onSyncTrip(patrol)
                                            })
                                            DropdownMenuItem(text = { Text("Edit properties", color = Color.White) }, onClick = {
                                                menuOpen = false; editPropsTrip = patrol
                                            })
                                            DropdownMenuItem(text = { Text("Remove generated maneuvers", color = Color.White) }, onClick = {
                                                menuOpen = false; onRemoveManeuvers(patrol.id)
                                            })
                                            DropdownMenuItem(
                                                text = { Text(if (showBinOnly) "Restore trip" else "Remove trip", color = Color(0xFFFCA5A5)) },
                                                onClick = {
                                                    menuOpen = false
                                                    onSetBinned(listOf(patrol.id), !showBinOnly)
                                                }
                                            )
                                        }
                                    }
                                }

                                // 5 direct icons on selected trip: Map, Share, Edit, Guide, ⋮
                                if (isSelected) {
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.14f))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        IconButton(onClick = { onShowTripOnMap(patrol); onCloseDrawer() }) {
                                            Icon(Icons.Filled.Map, contentDescription = "Map", tint = HeroPillGoldBg)
                                        }
                                        IconButton(onClick = { formatDialogTrip = patrol }) {
                                            Icon(Icons.Filled.Share, contentDescription = "Share", tint = Color.White)
                                        }
                                        IconButton(onClick = { editPropsTrip = patrol }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = Color.White)
                                        }
                                        IconButton(onClick = { onGuideTrip(patrol, false); onCloseDrawer() }) {
                                            Icon(Icons.Filled.Navigation, contentDescription = "Guide", tint = Color(0xFF4ADE80))
                                        }
                                        IconButton(onClick = { menuOpen = true }) {
                                            Icon(Icons.Filled.MoreVert, contentDescription = "More", tint = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Selection & Quick Actions Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HeaderDeepGreen)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (selectedIds.isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = {
                                filtered.firstOrNull { it.id in selectedIds }?.let { onShowTripOnMap(it) }
                                onCloseDrawer()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = HeaderRoyalGold),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        ) {
                            Text("SHOW ON MAP", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = HeaderDeepGreen, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { selectedIds = emptySet() },
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        ) {
                            Text("CLEAR", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                onSetBinned(selectedIds, !showBinOnly)
                                selectedIds = emptySet()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        ) {
                            Text(if (showBinOnly) "RESTORE" else "REMOVE", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { onCreateNewTrip(); onCloseDrawer() }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("નવી", fontFamily = GujaratiFontFamily, color = Color.White)
                    }
                    TextButton(onClick = onSyncAll, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.Sync, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sync", fontFamily = HeaderEnglishSansFamily, color = Color.White)
                    }
                    TextButton(onClick = { showBinOnly = !showBinOnly; selectedIds = emptySet() }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(
                            if (showBinOnly) Icons.Filled.List else Icons.Filled.DeleteOutline,
                            contentDescription = null,
                            tint = HeroPillGoldBg,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (showBinOnly) "All" else "Bin ($binCount)", fontFamily = HeaderEnglishSansFamily, color = Color.White)
                    }
                }
            }
        }
    }

    // Export Format Radio Dialog: GPX, KML, KMZ
    formatDialogTrip?.let { trip ->
        var chosen by remember { mutableStateOf(GpsExportFormat.GPX) }
        AlertDialog(
            onDismissRequest = { formatDialogTrip = null },
            title = { Text("Choose format", fontFamily = HeaderEnglishSansFamily, fontWeight = FontWeight.Bold, color = HeaderDeepGreen) },
            text = {
                Column {
                    GpsExportFormat.entries.forEach { fmt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { chosen = fmt },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = chosen == fmt, onClick = { chosen = fmt })
                            Spacer(Modifier.width(8.dp))
                            Text(fmt.label, fontFamily = HeaderEnglishSansFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onShareTripFormat(trip, chosen)
                        formatDialogTrip = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Share") }
            },
            dismissButton = {
                TextButton(onClick = { formatDialogTrip = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            }
        )
    }

    // Edit Properties Modal
    editPropsTrip?.let { trip ->
        val existingMeta = metaMap[trip.id] ?: GpsTripMeta(tripId = trip.id)
        var name by remember { mutableStateOf(existingMeta.customName.ifBlank { "${trip.beat} • ${trip.date}" }) }
        var time by remember { mutableStateOf(existingMeta.customTime.ifBlank { "${trip.date} ${trip.startTime}" }) }
        var desc by remember { mutableStateOf(existingMeta.description.ifBlank { trip.notes }) }
        var comment by remember { mutableStateOf(existingMeta.comment) }

        AlertDialog(
            onDismissRequest = { editPropsTrip = null },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Edit properties", fontFamily = HeaderEnglishSansFamily, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                    IconButton(onClick = { editPropsTrip = null }) {
                        Icon(Icons.Filled.Close, contentDescription = "Close")
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ClearableField("Name", name, { name = it })
                    ClearableField("Time", time, { time = it })
                    ClearableField("+ Description", desc, { desc = it }, maxLines = 2)
                    ClearableField("+ Comment", comment, { comment = it }, maxLines = 2)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEditTripMeta(
                            existingMeta.copy(
                                customName = name.trim(),
                                customTime = time.trim(),
                                description = desc.trim(),
                                comment = comment.trim()
                            )
                        )
                        editPropsTrip = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GpsSaveGreen),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save")
                }
            }
        )
    }
}
