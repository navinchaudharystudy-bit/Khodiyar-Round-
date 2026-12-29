package com.example.ui.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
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
import com.example.ui.theme.HrmsExecBorder
import com.example.util.PatrolStatisticsEngine
import com.example.util.SmartPatrolEngine
import java.util.Locale

private val HudTabularStyle = TextStyle(
    fontFamily = HeaderEnglishSansFamily,
    fontFeatureSettings = "tnum"
)

enum class PatrolViewTab {
    MAP,
    STATISTICS
}

@Composable
fun PatrolModeToggleBar(
    selectedTab: PatrolViewTab,
    onSelectTab: (PatrolViewTab) -> Unit,
    onOpenHistoryDrawer: () -> Unit,
    historyCount: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, HrmsExecBorder),
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Hamburger menu icon to open Patrol History Drawer
            IconButton(
                onClick = onOpenHistoryDrawer,
                modifier = Modifier.testTag("patrol_history_menu_button")
            ) {
                Box(contentAlignment = Alignment.TopEnd) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = "પેટ્રોલિંગ ઇતિહાસ મેનૂ",
                        tint = HeaderDeepGreen,
                        modifier = Modifier.requiredSize(24.dp)
                    )
                    if (historyCount > 0) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(HeaderRoyalGold)
                        )
                    }
                }
            }

            // 1-Tap MAP / STATISTICS Segmented Toggle
            PatrolToggleSegment(
                label = "MAP",
                icon = Icons.Filled.Map,
                selected = selectedTab == PatrolViewTab.MAP,
                onClick = { onSelectTab(PatrolViewTab.MAP) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("patrol_tab_map")
            )
            PatrolToggleSegment(
                label = "STATISTICS",
                icon = Icons.Filled.ShowChart,
                selected = selectedTab == PatrolViewTab.STATISTICS,
                onClick = { onSelectTab(PatrolViewTab.STATISTICS) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("patrol_tab_statistics")
            )
        }
    }
}

@Composable
private fun PatrolToggleSegment(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) HeaderDeepGreen else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.7f)) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) HeroPillGoldBg else HeaderDeepGreen,
                modifier = Modifier.requiredSize(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = HudTabularStyle.copy(
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) Color.White else HeaderDeepGreen
                ),
                maxLines = 1
            )
        }
    }
}

/**
 * Always-visible Live GNSS Bottom Strip + Expandable HUD Panel.
 * Collapsed: Live Speed (km/h) | GNSS/Accuracy (± m) | Expand Arrow.
 * Expanded: Large Speed, Elevation (ft/m), Bearing (°), DMS Coordinates + Copy button.
 */
@Composable
fun PatrolLiveGnssBottomStrip(
    speedKmh: Float,
    accuracyMeters: Float,
    altitudeMeters: Double,
    bearingDegrees: Float,
    latitude: Double,
    longitude: Double,
    isRecording: Boolean,
    onCopyMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val dmsText = remember(latitude, longitude) { SmartPatrolEngine.formatDms(latitude, longitude) }
    val altFeet = PatrolStatisticsEngine.metersToFeet(altitudeMeters)

    val accuracyColor = when {
        accuracyMeters <= 0f -> Color.White.copy(alpha = 0.65f)
        accuracyMeters <= 10f -> Color(0xFF4ADE80)
        accuracyMeters <= 25f -> HeroPillGoldBg
        else -> Color(0xFFFCA5A5)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = HeaderDeepGreen,
        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.55f)),
        shadowElevation = 5.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Always-visible compact strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isRecording) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEF4444))
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.Speed,
                        contentDescription = "લાઈવ સ્પીડ",
                        tint = HeroPillGoldBg,
                        modifier = Modifier.requiredSize(18.dp)
                    )
                    Text(
                        text = "${String.format(Locale.US, "%.1f", speedKmh.coerceAtLeast(0f))} km/h",
                        style = HudTabularStyle.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.GpsFixed,
                        contentDescription = "GNSS ચોકસાઈ",
                        tint = accuracyColor,
                        modifier = Modifier.requiredSize(16.dp)
                    )
                    Text(
                        text = if (accuracyMeters > 0f) "GNSS ±${accuracyMeters.toInt()} m" else "GNSS —",
                        style = HudTabularStyle.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accuracyColor
                        )
                    )
                }

                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                    contentDescription = if (expanded) "HUD બંધ કરો" else "લાઈવ HUD ખોલો",
                    tint = HeroPillGoldBg,
                    modifier = Modifier.requiredSize(24.dp)
                )
            }

            // Expandable Full Live HUD Panel
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF072518))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = HeaderRoyalGold.copy(alpha = 0.25f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "સ્પીડ (Speed)",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                color = HeroPillGoldBg
                            )
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%.1f", speedKmh.coerceAtLeast(0f)),
                                    style = HudTabularStyle.copy(
                                        fontSize = 32.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                )
                                Text(
                                    text = "km/h",
                                    style = HudTabularStyle.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White.copy(alpha = 0.78f)
                                    ),
                                    modifier = Modifier.padding(bottom = 5.dp)
                                )
                            }
                            Text(
                                text = if (accuracyMeters > 0f) "±${String.format(Locale.US, "%.1f", accuracyMeters)} m ચોકસાઈ" else "GPS સિગ્નલ શોધી રહ્યું છે...",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                color = accuracyColor
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Landscape, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(16.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("ઊંચાઈ (Elevation)", fontFamily = GujaratiFontFamily, fontSize = 10.sp, color = Color.White.copy(alpha = 0.7f))
                                    Text(
                                        text = "${String.format(Locale.US, "%.0f", altitudeMeters)} m / ${String.format(Locale.US, "%.0f", altFeet)} ft",
                                        style = HudTabularStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Explore, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(16.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("દિશા (Bearing)", fontFamily = GujaratiFontFamily, fontSize = 10.sp, color = Color.White.copy(alpha = 0.7f))
                                    Text(
                                        text = "${String.format(Locale.US, "%.0f", bearingDegrees)}°",
                                        style = HudTabularStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    )
                                }
                            }
                        }
                    }

                    // Live Coordinates in DMS format + Copy Button
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "લાઈવ કોઓર્ડિનેટ્સ (DMS)",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 10.5.sp,
                                    color = HeroPillGoldBg
                                )
                                Text(
                                    text = dmsText,
                                    style = HudTabularStyle.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(dmsText))
                                    onCopyMessage("કોઓર્ડિનેટ્સ કોપી થયા: $dmsText")
                                },
                                modifier = Modifier.testTag("patrol_hud_copy_dms_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "DMS કોઓર્ડિનેટ્સ કોપી કરો",
                                    tint = HeroPillGoldBg,
                                    modifier = Modifier.requiredSize(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
