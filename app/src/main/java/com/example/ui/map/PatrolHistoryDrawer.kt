package com.example.ui.map

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.safeModalFooterPadding
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import com.example.ui.theme.HrmsExecBg
import com.example.ui.theme.HrmsExecBorder
import com.example.ui.theme.HrmsExecSlate
import com.example.ui.theme.SosEmergencyRed
import com.example.util.PatrolHistoryMeta
import com.example.util.PatrolStatisticsEngine
import com.example.util.SmartPatrolEngine
import com.example.util.SmartPatrolExportEngine
import com.example.util.SmartPatrolRecord
import java.util.Locale

private val HistoryNumStyle = TextStyle(
    fontFamily = HeaderEnglishSansFamily,
    fontFeatureSettings = "tnum"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatrolHistoryDrawerSheet(
    records: List<SmartPatrolRecord>,
    metaMap: Map<String, PatrolHistoryMeta>,
    onDismiss: () -> Unit,
    onShowOnMap: (List<SmartPatrolRecord>) -> Unit,
    onOpenStats: (SmartPatrolRecord) -> Unit,
    onReplayRoute: (SmartPatrolRecord) -> Unit,
    onUpdateTitleNote: (patrolId: String, title: String, note: String) -> Unit,
    onSetBinned: (patrolIds: Collection<String>, binned: Boolean) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var showBinOnly by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var editingRecord by remember { mutableStateOf<SmartPatrolRecord?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editNote by remember { mutableStateOf("") }

    val totalCount = records.count { metaMap[it.patrolId]?.isBinned != true }
    val binCount = records.count { metaMap[it.patrolId]?.isBinned == true }

    val filtered = remember(records, metaMap, searchQuery, showBinOnly) {
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        records.filter { rec ->
            val meta = metaMap[rec.patrolId]
            val isBinned = meta?.isBinned == true
            if (showBinOnly != isBinned) return@filter false
            if (q.isEmpty()) return@filter true
            rec.date.lowercase(Locale.getDefault()).contains(q) ||
                rec.beatName.lowercase(Locale.getDefault()).contains(q) ||
                rec.staffName.lowercase(Locale.getDefault()).contains(q) ||
                (meta?.customTitle?.lowercase(Locale.getDefault())?.contains(q) == true) ||
                (meta?.customNote?.lowercase(Locale.getDefault())?.contains(q) == true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = HrmsExecBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .safeModalFooterPadding(horizontal = 14.dp, top = 0.dp, minBottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Drawer Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "પેટ્રોલિંગ ઇતિહાસ (History)",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = HeaderDeepGreen
                    )
                    Text(
                        text = "total: $totalCount  •  selected: ${selectedIds.size}  •  in the bin: $binCount",
                        style = HistoryNumStyle.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HrmsExecSlate
                        )
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = HeaderDeepGreen)
                }
            }

            // Search bar (date, beat, name)
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("તારીખ, બીટ અથવા નામથી શોધો...", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = HeaderDeepGreen) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("patrol_history_search_input")
            )

            // Active / Bin toggle chips
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = { showBinOnly = false; selectedIds = emptySet() },
                    color = if (!showBinOnly) HeaderDeepGreen else Color.White,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, if (!showBinOnly) HeaderRoyalGold else HrmsExecBorder),
                    modifier = Modifier.heightIn(min = 40.dp)
                ) {
                    Text(
                        text = "સક્રિય ($totalCount)",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (!showBinOnly) HeroPillGoldBg else HeaderDeepGreen,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
                Surface(
                    onClick = { showBinOnly = true; selectedIds = emptySet() },
                    color = if (showBinOnly) SosEmergencyRed else Color.White,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, if (showBinOnly) SosEmergencyRed else HrmsExecBorder),
                    modifier = Modifier.heightIn(min = 40.dp)
                ) {
                    Text(
                        text = "બિન / કાઢેલા ($binCount)",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (showBinOnly) Color.White else SosEmergencyRed,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }

            // List of Patrol Cards
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (showBinOnly) "બિનમાં કોઈ પેટ્રોલિંગ રેકોર્ડ નથી." else "કોઈ પેટ્રોલિંગ રેકોર્ડ મળ્યો નથી.",
                                fontFamily = GujaratiFontFamily,
                                color = HrmsExecSlate
                            )
                        }
                    }
                }
                items(filtered, key = { it.patrolId }) { rec ->
                    val meta = metaMap[rec.patrolId] ?: PatrolHistoryMeta()
                    val isSelected = rec.patrolId in selectedIds
                    val stats = remember(rec) { PatrolStatisticsEngine.computeFromRecord(rec) }
                    val startTime = rec.segments.firstOrNull()?.entryTime.orEmpty().ifBlank { "--:--" }
                    val title = meta.customTitle.ifBlank { rec.beatName }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedIds = if (isSelected) selectedIds - rec.patrolId else selectedIds + rec.patrolId
                            },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) HeaderDeepGreen.copy(alpha = 0.07f) else Color.White
                        ),
                        border = BorderStroke(
                            width = if (isSelected) 1.6.dp else 1.dp,
                            color = if (isSelected) HeaderRoyalGold else HrmsExecBorder
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                    contentDescription = if (isSelected) "પસંદ કરેલ" else "પસંદ કરો",
                                    tint = if (isSelected) HeaderDeepGreen else HrmsExecSlate,
                                    modifier = Modifier.requiredSize(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        fontFamily = GujaratiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = HeaderDeepGreen,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${rec.date} • $startTime  |  ${rec.staffName}",
                                        style = HistoryNumStyle.copy(fontSize = 11.5.sp, color = HrmsExecSlate),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(onClick = { onOpenStats(rec); onDismiss() }) {
                                    Text("આંકડા", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${PatrolStatisticsEngine.formatDecimal(stats.trackLengthKm, 2)} km",
                                    style = HistoryNumStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                                )
                                Text(
                                    text = SmartPatrolEngine.formatTimerHHmmss(stats.recordDurationSeconds),
                                    style = HistoryNumStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = HrmsExecSlate)
                                )
                                Text(
                                    text = "Markers: ${stats.markerCount}, visited: ${stats.visitedMarkersPercent}%",
                                    style = HistoryNumStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = Color(0xFF0277BD))
                                )
                            }

                            if (meta.customNote.isNotBlank()) {
                                Text(
                                    text = meta.customNote,
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 11.5.sp,
                                    color = HrmsExecSlate,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // 5 Quick Actions on Selected Card
                            if (isSelected) {
                                HorizontalDivider(color = HrmsExecBorder)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    QuickHistoryActionChip(
                                        label = "નકશા પર જુઓ",
                                        icon = Icons.Filled.Map,
                                        onClick = { onShowOnMap(listOf(rec)); onDismiss() }
                                    )
                                    QuickHistoryActionChip(
                                        label = "Share",
                                        icon = Icons.Filled.Share,
                                        onClick = {
                                            val text = SmartPatrolExportEngine.buildPatrolWhatsAppSummary(rec)
                                            val send = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, text)
                                            }
                                            context.startActivity(Intent.createChooser(send, "પેટ્રોલિંગ શેર કરો"))
                                        }
                                    )
                                    QuickHistoryActionChip(
                                        label = "નામ/નોંધ બદલો",
                                        icon = Icons.Filled.Edit,
                                        onClick = {
                                            editingRecord = rec
                                            editTitle = meta.customTitle.ifBlank { rec.beatName }
                                            editNote = meta.customNote
                                        }
                                    )
                                    QuickHistoryActionChip(
                                        label = "રૂટ ફરી જુઓ",
                                        icon = Icons.Filled.PlayCircle,
                                        onClick = { onReplayRoute(rec); onDismiss() }
                                    )
                                    if (!showBinOnly) {
                                        QuickHistoryActionChip(
                                            label = "કાઢો (Bin)",
                                            icon = Icons.Filled.DeleteOutline,
                                            tint = SosEmergencyRed,
                                            onClick = {
                                                onSetBinned(listOf(rec.patrolId), true)
                                                selectedIds = selectedIds - rec.patrolId
                                                onShowMessage("પેટ્રોલિંગ બિન (Bin) માં ખસેડ્યું.")
                                            }
                                        )
                                    } else {
                                        QuickHistoryActionChip(
                                            label = "પાછું લાવો",
                                            icon = Icons.Filled.RestoreFromTrash,
                                            tint = HeaderDeepGreen,
                                            onClick = {
                                                onSetBinned(listOf(rec.patrolId), false)
                                                selectedIds = selectedIds - rec.patrolId
                                                onShowMessage("પેટ્રોલિંગ પાછું સક્રિય થયું.")
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Footer Actions: Show on Map | Clear Selection | Remove Selected
            HorizontalDivider(color = HrmsExecBorder)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val chosen = records.filter { it.patrolId in selectedIds }
                        if (chosen.isNotEmpty()) {
                            onShowOnMap(chosen)
                            onDismiss()
                        } else onShowMessage("પહેલા ઓછામાં ઓછો 1 રેકોર્ડ પસંદ કરો.")
                    },
                    enabled = selectedIds.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .heightIn(min = 48.dp)
                        .testTag("patrol_history_show_on_map_btn")
                ) {
                    Text("Show on Map", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { selectedIds = emptySet() },
                    enabled = selectedIds.isNotEmpty(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Clear", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        if (selectedIds.isNotEmpty()) {
                            onSetBinned(selectedIds, !showBinOnly)
                            onShowMessage(
                                if (showBinOnly) "${selectedIds.size} રેકોર્ડ પાછા લાવ્યા."
                                else "${selectedIds.size} રેકોર્ડ બિનમાં ખસેડ્યા."
                            )
                            selectedIds = emptySet()
                        }
                    },
                    enabled = selectedIds.isNotEmpty(),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (showBinOnly) HeaderDeepGreen else SosEmergencyRed),
                    modifier = Modifier
                        .weight(1.1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (showBinOnly) "Restore" else "Remove",
                        color = if (showBinOnly) HeaderDeepGreen else SosEmergencyRed,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }

    // Rename / Edit Note Dialog
    editingRecord?.let { rec ->
        AlertDialog(
            onDismissRequest = { editingRecord = null },
            title = {
                Text(
                    "નામ / નોંધ બદલો",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text("પેટ્રોલિંગ નામ / શીર્ષક") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editNote,
                        onValueChange = { editNote = it },
                        label = { Text("વધારાની નોંધ") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateTitleNote(rec.patrolId, editTitle, editNote)
                        editingRecord = null
                        onShowMessage("પેટ્રોલિંગ નામ અને નોંધ અપડેટ થયા.")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen)
                ) {
                    Text("સાચવો")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingRecord = null }) {
                    Text("રદ કરો")
                }
            }
        )
    }
}

@Composable
private fun QuickHistoryActionChip(
    label: String,
    icon: ImageVector,
    tint: Color = HeaderDeepGreen,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = tint.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.28f)),
        modifier = Modifier.heightIn(min = 40.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.requiredSize(15.dp))
            Text(
                text = label,
                fontFamily = GujaratiFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = tint,
                maxLines = 1
            )
        }
    }
}
