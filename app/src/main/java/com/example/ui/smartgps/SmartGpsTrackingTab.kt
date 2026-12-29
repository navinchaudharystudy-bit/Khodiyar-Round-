package com.example.ui.smartgps

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
import com.example.data.local.StaffGpsStatusEntity
import com.example.service.SmartGpsPowerMode
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import java.util.Locale

@Composable
internal fun SmartGpsTrackingTab(
    staffName: String,
    designation: String,
    beatName: String,
    trackingEnabled: Boolean,
    powerMode: SmartGpsPowerMode,
    autoLowBatteryEco: Boolean,
    passiveSmartFallback: Boolean,
    signalSource: String,
    myStatus: StaffGpsStatusEntity?,
    liveLat: Double?,
    liveLng: Double?,
    liveAlt: Double?,
    liveAcc: Float?,
    batteryPct: Int,
    networkStatus: String,
    pendingSyncCount: Int,
    isForcingLock: Boolean,
    forceLockProgressText: String,
    lastAlertReason: String,
    onToggleTracking: () -> Unit,
    onSelectPowerMode: (SmartGpsPowerMode) -> Unit,
    onToggleAutoLowBattery: (Boolean) -> Unit,
    onTogglePassiveFallback: (Boolean) -> Unit,
    onOpenAmoledMode: () -> Unit,
    onForceGpsLock: () -> Unit,
    onSyncNow: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val effectiveLat = liveLat ?: myStatus?.latitude?.takeIf { it != 0.0 }
    val effectiveLng = liveLng ?: myStatus?.longitude?.takeIf { it != 0.0 }
    val effectiveAlt = liveAlt ?: myStatus?.altitude?.takeIf { it != 0.0 }
    val effectiveAcc = liveAcc ?: myStatus?.accuracy?.takeIf { it > 0f }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8FAFC)),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Main Status Card (#0B3624)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = HeaderDeepGreen),
                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.65f))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(if (trackingEnabled) Color(0xFF4ADE80) else Color(0xFFF59E0B))
                            )
                            Text(
                                text = if (trackingEnabled) "24×7 GPS ટ્રેકિંગ સક્રિય છે" else "24×7 GPS ટ્રેકિંગ થોભાવેલ છે",
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.5.sp,
                                color = HeroPillGoldBg
                            )
                        }
                        Surface(
                            color = Color.Black.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = onOpenAmoledMode)
                                .testTag("smart_gps_pocket_mode_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.DarkMode, contentDescription = "પોકેટ / ડાર્ક મોડ", tint = HeroPillGoldBg, modifier = Modifier.size(14.dp))
                                Text("પોકેટ / ડાર્ક", fontFamily = GujaratiFontFamily, fontSize = 10.sp, color = Color.White)
                            }
                        }
                    }

                    Text(
                        text = "$staffName • $designation • $beatName",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.5.sp,
                        color = Color.White.copy(alpha = 0.92f)
                    )

                    Surface(
                        color = Color.Black.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "અંતરાલ: ${powerMode.intervalLabelGu}\nAnti-Noise & Drift Filter: ચોકસાઈ ≤ 35m • બેચ કતાર: $pendingSyncCount",
                            style = TextStyle(fontFamily = GujaratiFontFamily, fontSize = 11.5.sp, color = Color(0xFFD1FAE5), fontFeatureSettings = "tnum"),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }

                    if (lastAlertReason.isNotBlank()) {
                        Surface(
                            color = Color(0xFF7F1D1D).copy(alpha = 0.85f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "⚠ $lastAlertReason",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                color = Color.White,
                                modifier = Modifier.fillMaxWidth().padding(8.dp)
                            )
                        }
                    }

                    Button(
                        onClick = onToggleTracking,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (trackingEnabled) Color(0xFFD97706) else HeroPillGoldBg,
                            contentColor = if (trackingEnabled) Color.White else HeaderDeepGreen
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("smart_gps_toggle_24x7_btn")
                    ) {
                        Icon(
                            if (trackingEnabled) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (trackingEnabled) "ટ્રેકિંગ થોભાવો" else "ટ્રેકિંગ ચાલુ કરો",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp
                        )
                    }
                }
            }
        }

        // 2. Unified 4-Mode Smart Power & GPS Selector
        item {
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
                        text = "4-મોડ સ્માર્ટ પાવર & GPS સિલેક્ટર",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = HeaderDeepGreen
                    )

                    SmartGpsPowerMode.entries.forEach { mode ->
                        val selected = powerMode == mode
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) HeaderDeepGreen.copy(alpha = 0.08f) else Color(0xFFF8FAFC),
                            border = BorderStroke(
                                width = if (selected) 1.8.dp else 1.dp,
                                color = if (selected) HeaderDeepGreen else Color(0xFFE2E8F0)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectPowerMode(mode) }
                                .testTag("smart_gps_mode_${mode.key.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { onSelectPowerMode(mode) },
                                    colors = RadioButtonDefaults.colors(selectedColor = HeaderDeepGreen),
                                    modifier = Modifier.size(24.dp).padding(top = 2.dp)
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = mode.titleGu,
                                        fontFamily = GujaratiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = HeaderDeepGreen
                                    )
                                    Text(
                                        text = mode.intervalLabelGu,
                                        style = TextStyle(
                                            fontFamily = HeaderEnglishSansFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFFB48A2D),
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                    Text(
                                        text = mode.descGu,
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 11.5.sp,
                                        color = Color(0xFF475569)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0xFFE2E8F0))

                    // Auto Low-Battery Protection (<= 15%)
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("ઓટો લો-બેટરી પ્રોટેક્શન (≤ 15%)", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = Color(0xFF1E293B))
                            Text("બેટરી 15% કે ઓછી થાય ત્યારે આપમેળે અલ્ટ્રા બેટરી સેવર ચાલુ થશે", fontFamily = GujaratiFontFamily, fontSize = 11.sp, color = Color(0xFF64748B))
                        }
                        Switch(checked = autoLowBatteryEco, onCheckedChange = onToggleAutoLowBattery)
                    }

                    // Passive Mode Smart Fallback
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("પેસિવ સ્માર્ટ ફોલબેક", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = Color(0xFF1E293B))
                            Text("2–3 મિનિટમાં કોઈ કેશ લોકેશન ન મળે તો લાઈવ પેટ્રોલિંગ માટે સામાન્ય GPS વાપરશે", fontFamily = GujaratiFontFamily, fontSize = 11.sp, color = Color(0xFF64748B))
                        }
                        Switch(checked = passiveSmartFallback, onCheckedChange = onTogglePassiveFallback)
                    }
                }
            }
        }

        // 3. Device & Sync Status Table
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "ડિવાઈસ અને સિંક સ્થિતિ",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = HeaderDeepGreen
                    )

                    val accLabel = when {
                        effectiveAcc == null -> "N/A"
                        effectiveAcc <= 8f -> "ઉત્તમ • ${SmartGpsFormatAndExport.formatAcc(effectiveAcc)}"
                        effectiveAcc <= 20f -> "મધ્યમ • ${SmartGpsFormatAndExport.formatAcc(effectiveAcc)}"
                        else -> "નબળું • ${SmartGpsFormatAndExport.formatAcc(effectiveAcc)}"
                    }
                    val coordStr = if (effectiveLat != null && effectiveLng != null) {
                        "${SmartGpsFormatAndExport.formatCoord7(effectiveLat)}, ${SmartGpsFormatAndExport.formatCoord7(effectiveLng)}"
                    } else "N/A"

                    StatusTableRow("GPS ચોકસાઈ", accLabel)
                    StatusTableRow("સિગ્નલ સ્ત્રોત", signalSource.ifBlank { if (powerMode == SmartGpsPowerMode.PASSIVE) "પેસિવ (Google/સિસ્ટમ કેશ)" else "GPS સેટેલાઈટ (ડાયરેક્ટ)" })
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("કોઓર્ડિનેટ્સ", fontFamily = GujaratiFontFamily, fontSize = 12.sp, color = Color(0xFF475569))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = coordStr,
                                style = TextStyle(fontFamily = HeaderEnglishSansFamily, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = HeaderDeepGreen, fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (coordStr != "N/A") {
                                IconButton(
                                    onClick = {
                                        SmartGpsFormatAndExport.copyText(context, "GPS Coordinates", coordStr)
                                        onShowMessage("કોઓર્ડિનેટ્સ કોપી થયા ✓")
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "કોપી કરો", tint = HeaderDeepGreen, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                    StatusTableRow("ઊંચાઈ (Altitude)", SmartGpsFormatAndExport.formatAlt(effectiveAlt))
                    StatusTableRow("છેલ્લો સિંક", SmartGpsFormatAndExport.formatDateTime(myStatus?.lastSyncAt ?: 0L))
                    StatusTableRow("નેટવર્ક", if (networkStatus == "OFFLINE") "ઓફલાઈન ($pendingSyncCount બાકી)" else "$networkStatus ($pendingSyncCount બાકી)")
                    StatusTableRow("બેટરી (%)", if (batteryPct in 0..100) "$batteryPct%" else "N/A")
                    StatusTableRow("વર્તમાન પાવર મોડ", powerMode.shortLabelGu)

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onForceGpsLock,
                            enabled = !isForcingLock,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.GpsFixed, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isForcingLock) forceLockProgressText.ifBlank { "શોધી રહ્યું..." } else "GPS લોક",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = onSyncNow,
                            colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(17.dp), tint = HeroPillGoldBg)
                            Spacer(Modifier.width(4.dp))
                            Text("હમણાં સિંક કરો", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusTableRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontFamily = GujaratiFontFamily,
            fontSize = 12.sp,
            color = Color(0xFF475569)
        )
        Text(
            text = value,
            style = TextStyle(
                fontFamily = GujaratiFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF0F172A),
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
