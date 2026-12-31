package com.example.ui.staff

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.NotoSansGujaratiFontFamily

private fun copyGpsCoordinates(context: Context, gpsRaw: String) {
    val cleanCoords = gpsRaw.removePrefix("GPS:").trim().ifBlank { gpsRaw.trim() }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("GPS", cleanCoords))
    Toast.makeText(context, "GPS કોપી થઈ ગયું", Toast.LENGTH_SHORT).show()
}

/**
 * Real-time Admin / Super Admin Live Staff Tracking Dashboard.
 * Reads live updates from Firestore `karmyogi_punch_status` for [todayIso].
 */
@Composable
fun KarmyogiAdminLiveView(
    todayIso: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var liveRecords by remember { mutableStateOf<List<KarmyogiLiveStaffRecord>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") } // ALL, IN, OUT, LEAVE
    var beatFilter by remember { mutableStateOf("બધા") }
    var selectedRecord by remember { mutableStateOf<KarmyogiLiveStaffRecord?>(null) }

    DisposableEffect(context, todayIso) {
        isLoading = true
        errorMsg = null
        val reg = KarmyogiLiveSyncRepository.listenTodayAllStaff(
            context = context,
            dateIso = todayIso,
            onResult = { list ->
                liveRecords = list
                isLoading = false
                errorMsg = null
            },
            onError = { err ->
                errorMsg = err
                isLoading = false
            }
        )
        onDispose { reg?.remove() }
    }

    val availableBeats = remember(liveRecords) {
        listOf("બધા") + liveRecords.mapNotNull { it.beatName.takeIf(String::isNotBlank) }.distinct().sorted()
    }

    val totalCount = liveRecords.size
    val inCount = liveRecords.count { it.currentStatus == "IN" }
    val outCount = liveRecords.count { it.currentStatus == "OUT" }
    val leaveCount = liveRecords.count { it.currentStatus == "LEAVE" || it.currentStatus == "WO" }

    val filteredRecords = remember(liveRecords, searchQuery, statusFilter, beatFilter) {
        liveRecords.filter { rec ->
            val matchesStatus = when (statusFilter) {
                "IN" -> rec.currentStatus == "IN"
                "OUT" -> rec.currentStatus == "OUT"
                "LEAVE" -> rec.currentStatus == "LEAVE" || rec.currentStatus == "WO"
                else -> true
            }
            val matchesBeat = beatFilter == "બધા" || rec.beatName.equals(beatFilter, ignoreCase = true)
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                rec.displayName.lowercase().contains(q) ||
                rec.beatName.lowercase().contains(q) ||
                rec.roundName.lowercase().contains(q) ||
                rec.hrmsId.lowercase().contains(q)
            matchesStatus && matchesBeat && matchesQuery
        }
    }

    selectedRecord?.let { rec ->
        KarmyogiStaffHistorySheet(
            record = rec,
            onDismiss = { selectedRecord = null }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(KarmyogiWarmIvory),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Top Summary Counters
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiveCounterCard("કુલ સ્ટાફ", totalCount, KarmyogiForestGreen, Modifier.weight(1f))
                LiveCounterCard("ફરજ પર (IN)", inCount, KarmyogiStatusGreen, Modifier.weight(1f))
                LiveCounterCard("આઉટ (OUT)", outCount, KarmyogiRustRed, Modifier.weight(1f))
                LiveCounterCard("રજા પર", leaveCount, KarmyogiHeritageGold, Modifier.weight(1f))
            }
        }

        // 2. Search Input
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = KarmyogiForestGreen) },
                placeholder = { Text("નામ, બીટ, રાઉન્ડ કે HRMS ID શોધો...", fontFamily = NotoSansGujaratiFontFamily, fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = KarmyogiCardWhite,
                    unfocusedContainerColor = KarmyogiCardWhite,
                    focusedBorderColor = KarmyogiForestGreen,
                    unfocusedBorderColor = KarmyogiBorder
                ),
                modifier = Modifier.fillMaxWidth().testTag("admin_live_search_input")
            )
        }

        // 3. Status Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "ALL" to "બધા",
                    "IN" to "IN (ફરજ પર)",
                    "OUT" to "OUT (બહાર)",
                    "LEAVE" to "રજા પર"
                ).forEach { (key, label) ->
                    val selected = statusFilter == key
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (selected) KarmyogiForestGreen else KarmyogiCardWhite,
                        border = BorderStroke(1.dp, if (selected) KarmyogiForestGreen else KarmyogiBorder),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { statusFilter = key }
                            .testTag("admin_live_filter_${key.lowercase()}")
                    ) {
                        Text(
                            text = label,
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp,
                            color = if (selected) Color.White else KarmyogiTextPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // 4. Beat Filter Chips (if multiple beats present)
        if (availableBeats.size > 2) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    availableBeats.forEach { beat ->
                        val selected = beatFilter == beat
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (selected) KarmyogiHeritageGold else KarmyogiCardWhite,
                            border = BorderStroke(0.8.dp, if (selected) KarmyogiHeritageGold else KarmyogiBorder),
                            modifier = Modifier
                                .heightIn(min = 34.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable { beatFilter = beat }
                        ) {
                            Text(
                                text = beat,
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else KarmyogiTextMuted,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // 5. Loading / Error / Empty / Live List
        when {
            isLoading -> {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = KarmyogiForestGreen)
                    }
                }
            }
            errorMsg != null -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = KarmyogiRustRedBg,
                        border = BorderStroke(1.dp, KarmyogiRustRed.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMsg.orEmpty(),
                            fontFamily = NotoSansGujaratiFontFamily,
                            color = KarmyogiRustRed,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
            filteredRecords.isEmpty() -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = KarmyogiCardWhite,
                        border = BorderStroke(1.dp, KarmyogiBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 28.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.HowToReg, contentDescription = null, tint = KarmyogiHeritageGold, modifier = Modifier.size(34.dp))
                            Text(
                                text = "આજે હજુ કોઈ સ્ટાફ Punch In/Out નોંધાયું નથી.",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp,
                                color = KarmyogiTextPrimary
                            )
                            Text(
                                text = "સ્ટાફ Punch In અથવા રજા નોંધતા જ અહીં લાઈવ અપડેટ દેખાશે.",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 11.5.sp,
                                color = KarmyogiTextMuted
                            )
                        }
                    }
                }
            }
            else -> {
                items(filteredRecords, key = { it.docId }) { rec ->
                    LiveStaffStatusCard(
                        record = rec,
                        onCopyGps = { gps -> copyGpsCoordinates(context, gps) },
                        onClick = { selectedRecord = rec }
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveCounterCard(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = KarmyogiCardWhite,
        border = BorderStroke(1.dp, KarmyogiBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = count.toString(),
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = accent
            )
            Text(
                text = label,
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 9.8.sp,
                fontWeight = FontWeight.SemiBold,
                color = KarmyogiTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LiveStaffStatusCard(
    record: KarmyogiLiveStaffRecord,
    onCopyGps: (String) -> Unit,
    onClick: () -> Unit
) {
    val (statusLabel, badgeBg, badgeColor) = when (record.currentStatus) {
        "IN" -> Triple("IN • ફરજ પર", KarmyogiStatusGreenBg, KarmyogiStatusGreen)
        "OUT" -> Triple("OUT • બહાર", KarmyogiRustRedBg, KarmyogiRustRed)
        "LEAVE" -> Triple(record.leaveLabel.ifBlank { "રજા પર" }.take(12), Color(0xFFFFF8E6), KarmyogiHeritageGold)
        else -> Triple("WO • રજા", KarmyogiWarmIvory, KarmyogiTextMuted)
    }

    val liveMinutes = remember(record) {
        computeTotalActiveMinutes(record.punches, includeOpenSession = (record.currentStatus == "IN"))
            .coerceAtLeast(record.totalActiveMinutes)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = KarmyogiCardWhite,
        border = BorderStroke(1.dp, KarmyogiBorder),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("admin_live_staff_card_${record.ownerUid}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.HowToReg,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = record.displayName,
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp,
                            color = KarmyogiForestGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOf(record.designation, record.beatName, record.roundName)
                                .filter { it.isNotBlank() }
                                .joinToString(" • "),
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 11.sp,
                            color = KarmyogiTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeBg,
                    border = BorderStroke(0.8.dp, badgeColor.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = statusLabel,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider(thickness = 0.6.dp, color = KarmyogiBorder)

            // Uniform Dual-Timestamp Audit Strip (નોંધેલો સમય • ઓટો પંચ સમય • કુલ કલાકો)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = KarmyogiWarmIvory,
                border = BorderStroke(0.6.dp, KarmyogiBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AuditMiniColumn(
                        label = "નોંધેલો સમય",
                        value = record.effectiveLastSelectedTime.ifBlank { "-" },
                        valueColor = KarmyogiForestGreen,
                        modifier = Modifier.weight(1f)
                    )
                    AuditMiniColumn(
                        label = "ઓટો પંચ સમય",
                        value = record.effectiveLastActualPunchTime.ifBlank { "-" },
                        valueColor = KarmyogiHeritageGold,
                        modifier = Modifier.weight(1f)
                    )
                    AuditMiniColumn(
                        label = "કુલ કલાકો",
                        value = formatDurationGu(liveMinutes),
                        valueColor = KarmyogiTextPrimary,
                        modifier = Modifier.weight(1.1f),
                        alignEnd = true
                    )
                }
            }

            if (record.lastGpsSummary.isNotBlank()) {
                val hasCoords = record.lastGpsSummary.contains(",")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocationOn,
                            contentDescription = null,
                            tint = KarmyogiHeritageGold,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = record.lastGpsSummary,
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 11.sp,
                            color = KarmyogiTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (hasCoords) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = KarmyogiStatusGreenBg,
                            border = BorderStroke(0.8.dp, KarmyogiForestGreen.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onCopyGps(record.lastGpsSummary) }
                                .testTag("admin_live_copy_gps_${record.ownerUid}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = "GPS કોપી કરો",
                                    tint = KarmyogiForestGreen,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Copy",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = KarmyogiForestGreen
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
private fun AuditMiniColumn(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false
) {
    Column(
        modifier = modifier,
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = label,
            fontFamily = NotoSansGujaratiFontFamily,
            fontSize = 9.5.sp,
            color = KarmyogiTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontFamily = NotoSansGujaratiFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.2.sp,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KarmyogiStaffHistorySheet(
    record: KarmyogiLiveStaffRecord,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = KarmyogiCardWhite,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = record.displayName,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = KarmyogiForestGreen
                )
                Text(
                    text = listOf(record.designation, record.beatName, record.roundName, record.rangeName)
                        .filter { it.isNotBlank() }
                        .joinToString(" • "),
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 12.sp,
                    color = KarmyogiTextMuted
                )
                if (record.hrmsId.isNotBlank() || record.mobileNumber.isNotBlank()) {
                    Text(
                        text = listOf(
                            record.hrmsId.takeIf(String::isNotBlank)?.let { "ID: $it" },
                            record.mobileNumber.takeIf(String::isNotBlank)?.let { "મો: $it" }
                        ).filterNotNull().joinToString(" • "),
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.5.sp,
                        color = KarmyogiHeritageGold
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = KarmyogiStatusGreenBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "આજના કુલ કામના કલાકો: ${formatDurationGu(computeTotalActiveMinutes(record.punches, includeOpenSession = (record.currentStatus == "IN")))}",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = KarmyogiForestGreen,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }

            Text(
                text = "આજનો આખો આવ-જાવ લોગ (${record.punches.size})",
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = KarmyogiForestGreen
            )

            if (record.punches.isEmpty()) {
                Text(
                    text = if (record.currentStatus == "LEAVE") "આજે રજા પર: ${record.leaveLabel}" else "કોઈ આવ-જાવ એન્ટ્રી નથી.",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 13.sp,
                    color = KarmyogiTextMuted
                )
            } else {
                record.punches.forEach { ev ->
                    KarmyogiMovementTimelineRow(
                        event = ev,
                        showAuditTimes = true,
                        onCopyGps = { gps -> copyGpsCoordinates(context, gps) }
                    )
                }
            }
        }
    }
}
