package com.example.ui.gpspatrol

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.StaffGpsStatusEntity
import com.example.ui.smartgps.SmartGpsFormatAndExport
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg

/**
 * Separate `24×7 સ્ટાફ` live tracking tab inside GPS પેટ્રોલિંગ.
 * Strictly gated to Super Admin (N.K. Chaudhari) & Forester/Admin roles.
 */
@Composable
internal fun GpsPatrolStaffTab(
    staffStatuses: List<StaffGpsStatusEntity>,
    coordFormat: GpsCoordFormat,
    trackingEnabled: Boolean,
    onToggleTracking: () -> Unit,
    onRefreshSync: () -> Unit,
    onFocusStaffOnMap: (StaffGpsStatusEntity) -> Unit,
    onShowAllOnMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val nowMs = System.currentTimeMillis()
    val onlineCount = remember(staffStatuses, nowMs) {
        staffStatuses.count { isStaffOnline(it, nowMs) }
    }
    val offlineCount = (staffStatuses.size - onlineCount).coerceAtLeast(0)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0F1B15))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Summary + Quick Actions Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = GpsDarkPanel,
            border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "24×7 સ્ટાફ લાઈવ ટ્રેકિંગ",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp,
                            color = HeroPillGoldBg
                        )
                        Text(
                            text = "માત્ર સુપર એડમિન અને વનપાલ (Forester) માટે",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                    IconButton(onClick = onRefreshSync, modifier = Modifier.testTag("staff_tab_refresh_btn")) {
                        Icon(Icons.Filled.Refresh, contentDescription = "રીફ્રેશ", tint = HeroPillGoldBg)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StaffSummaryPill("કુલ સ્ટાફ", "${staffStatuses.size}", Color.White, Modifier.weight(1f))
                    StaffSummaryPill("ઓનલાઈન", "$onlineCount", Color(0xFF4ADE80), Modifier.weight(1f))
                    StaffSummaryPill("ઓફલાઈન", "$offlineCount", Color(0xFFF87171), Modifier.weight(1f))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onToggleTracking,
                        border = BorderStroke(1.dp, if (trackingEnabled) Color(0xFF4ADE80) else HeaderRoyalGold),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("staff_tab_toggle_24x7_btn")
                    ) {
                        Text(
                            text = if (trackingEnabled) "મારું 24×7 ચાલુ" else "મારું 24×7 ચાલુ કરો",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.5.sp,
                            color = if (trackingEnabled) Color(0xFF4ADE80) else Color.White,
                            maxLines = 1
                        )
                    }
                    Button(
                        onClick = onShowAllOnMap,
                        colors = ButtonDefaults.buttonColors(containerColor = HeaderRoyalGold),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("staff_tab_show_all_map_btn")
                    ) {
                        Icon(Icons.Filled.Map, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "બધા નકશા પર",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (staffStatuses.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Groups, contentDescription = null, tint = HeroPillGoldBg.copy(alpha = 0.6f), modifier = Modifier.size(44.dp))
                    Text(
                        text = "હાલ કોઈ સ્ટાફનું લાઈવ GPS લોકેશન મળ્યું નથી.",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 13.5.sp,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    TextButton(onClick = onRefreshSync, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("ક્લાઉડમાંથી અપડેટ કરો", fontFamily = GujaratiFontFamily, color = HeroPillGoldBg)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(staffStatuses, key = { it.staffId }) { staff ->
                    val online = isStaffOnline(staff, nowMs)
                    val accColor = when {
                        staff.accuracy <= 0f -> Color(0xFF94A3B8)
                        staff.accuracy <= 5f -> Color(0xFF4ADE80)
                        staff.accuracy <= 15f -> Color(0xFFFACC15)
                        else -> Color(0xFFF87171)
                    }
                    val accText = if (staff.accuracy > 0f) "±${staff.accuracy.toInt()} m" else "±-- m"
                    val batteryText = if (staff.batteryLevel >= 0) "${staff.batteryLevel}%" else "--%"
                    val batteryColor = when {
                        staff.batteryLevel in 0..20 -> Color(0xFFF87171)
                        staff.batteryLevel in 21..45 -> Color(0xFFFACC15)
                        staff.batteryLevel > 45 -> Color(0xFF4ADE80)
                        else -> Color.White.copy(alpha = 0.6f)
                    }
                    val coordText = if (staff.latitude != 0.0 && staff.longitude != 0.0) {
                        GpsPatrolHelpers.formatCoordinatePair(staff.latitude, staff.longitude, coordFormat)
                    } else {
                        "લોકેશન ઉપલબ્ધ નથી"
                    }
                    val tsLabel = if (staff.lastLocationAt > 0L) {
                        SmartGpsFormatAndExport.formatDateTime(staff.lastLocationAt)
                    } else "N/A"

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = GpsDarkPanel,
                        border = BorderStroke(
                            1.dp,
                            if (online) Color(0xFF4ADE80).copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (online) Color(0xFF4ADE80) else Color(0xFFF87171))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = staff.staffName.ifBlank { "વન સ્ટાફ" },
                                        fontFamily = GujaratiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.5.sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${staff.designation.ifBlank { "બીટ ગાર્ડ" }} • ${staff.beatId.ifBlank { "ખોડિયાર રાઉન્ડ" }}",
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 11.5.sp,
                                        color = HeroPillGoldBg.copy(alpha = 0.9f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (online) Color(0xFF14532D) else Color(0xFF3A1214),
                                    border = BorderStroke(1.dp, if (online) Color(0xFF4ADE80) else Color(0xFFF87171))
                                ) {
                                    Text(
                                        text = if (online) "Online" else "Offline",
                                        fontFamily = HeaderEnglishSansFamily,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (online) Color(0xFF86EFAC) else Color(0xFFFCA5A5),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StaffMetaChip(Icons.Filled.BatteryStd, batteryText, batteryColor, Modifier.weight(1f))
                                StaffMetaChip(Icons.Filled.GpsFixed, accText, accColor, Modifier.weight(1f))
                                StaffMetaChip(Icons.Filled.Schedule, tsLabel.substringAfter(" ", tsLabel), Color.White.copy(alpha = 0.85f), Modifier.weight(1.2f))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = coordText,
                                        style = GpsTabularStyle.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f)),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "અપડેટ: $tsLabel",
                                        style = GpsTabularStyle.copy(fontSize = 10.sp, color = Color.White.copy(alpha = 0.6f)),
                                        maxLines = 1
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onFocusStaffOnMap(staff) },
                                    enabled = staff.latitude != 0.0 && staff.longitude != 0.0,
                                    border = BorderStroke(1.dp, HeaderRoyalGold),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.MyLocation, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "નકશા પર જુઓ",
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 11.sp,
                                        color = Color.White,
                                        maxLines = 1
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

private fun isStaffOnline(staff: StaffGpsStatusEntity, nowMs: Long): Boolean {
    if (staff.networkStatus.equals("ONLINE", ignoreCase = true) && nowMs - staff.lastLocationAt < 15 * 60_000L) {
        return true
    }
    return staff.isTrackingActive && staff.lastLocationAt > 0L && (nowMs - staff.lastLocationAt) < 15 * 60_000L
}

@Composable
private fun StaffSummaryPill(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = GpsDarkSurface,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, fontFamily = GujaratiFontFamily, fontSize = 10.5.sp, color = Color.White.copy(alpha = 0.72f))
            Text(value, style = GpsTabularStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = valueColor))
        }
    }
}

@Composable
private fun StaffMetaChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = GpsDarkSurface,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Text(
                text = text,
                style = GpsTabularStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
