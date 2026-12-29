package com.example.ui.more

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AuditLogEntity
import com.example.data.local.FieldNotificationEntity
import com.example.data.model.SyncState
import com.example.data.preferences.OfficerSession
import com.example.ui.components.EmptyFieldState
import com.example.ui.theme.*

private val AuditTabularStyle = TextStyle(
    fontFamily = HeaderEnglishSansFamily,
    fontFeatureSettings = "tnum"
)

@Composable
fun NotificationsSubScreen(
    notifications: List<FieldNotificationEntity>,
    onMarkRead: (FieldNotificationEntity) -> Unit,
    onMarkAllRead: () -> Unit
) {
    val filters = listOf("બધા", "વણવાંચેલા", "એલર્ટ / SOS", "પેટ્રોલિંગ / POR", "ટાસ્ક / સિસ્ટમ")
    var selectedFilter by remember { mutableStateOf("બધા") }

    val unreadCount = remember(notifications) { notifications.count { !it.read } }
    val filtered = remember(notifications, selectedFilter) {
        when (selectedFilter) {
            "વણવાંચેલા" -> notifications.filter { !it.read }
            "એલર્ટ / SOS" -> notifications.filter { n ->
                val text = "${n.category} ${n.title} ${n.body}".lowercase()
                text.contains("sos") || text.contains("alert") || text.contains("એલર્ટ") ||
                    text.contains("રેવન્યુ") || text.contains("vet") || text.contains("વેટ") ||
                    text.contains("પાણી") || text.contains("water") || text.contains("empty")
            }
            "પેટ્રોલિંગ / POR" -> notifications.filter { n ->
                val text = "${n.category} ${n.title} ${n.body}".lowercase()
                text.contains("patrol") || text.contains("પેટ્રોલ") || text.contains("por") ||
                    text.contains("ઘટના") || text.contains("incident") || text.contains("naka") ||
                    text.contains("નાકા")
            }
            "ટાસ્ક / સિસ્ટમ" -> notifications.filter { n ->
                val text = "${n.category} ${n.title} ${n.body}".lowercase()
                text.contains("task") || text.contains("ટાસ્ક") || text.contains("system") ||
                    text.contains("સિસ્ટમ") || text.contains("sync") || text.contains("સિંક") ||
                    text.contains("backup") || text.contains("બેકઅપ")
            }
            else -> notifications
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(HrmsExecBg),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Summary + Mark All Read Bar
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = HeaderDeepGreen),
                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(HeaderRoyalGold.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = "નોટિફિકેશન",
                            tint = HeaderRoyalGold,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "કુલ સૂચનાઓ: ${notifications.size}",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = Color.White
                        )
                        Text(
                            text = if (unreadCount > 0) "વણવાંચેલી: $unreadCount નવી સૂચના" else "બધી સૂચનાઓ વંચાયેલી છે",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.5.sp,
                            color = if (unreadCount > 0) HeroPillGoldBg else Color(0xFFCBD5E1)
                        )
                    }
                    Button(
                        onClick = onMarkAllRead,
                        enabled = unreadCount > 0,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HeaderRoyalGold,
                            contentColor = HeaderDeepGreen,
                            disabledContainerColor = Color.White.copy(alpha = 0.15f),
                            disabledContentColor = Color.White.copy(alpha = 0.45f)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("notifications_mark_all_read_btn")
                    ) {
                        Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "બધું વંચાયેલું",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Filter Chips Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filters.forEach { label ->
                    val selected = selectedFilter == label
                    FilterChip(
                        selected = selected,
                        onClick = { selectedFilter = label },
                        label = {
                            Text(
                                text = label,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = HeaderDeepGreen,
                            selectedLabelColor = Color.White,
                            containerColor = Color.White,
                            labelColor = HeaderDeepGreen
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = Color(0xFFCBD5E1),
                            selectedBorderColor = HeaderRoyalGold
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyFieldState(
                    icon = Icons.Filled.NotificationsNone,
                    title = "કોઈ સૂચના મળી નથી",
                    subtitle = if (selectedFilter == "બધા") {
                        "ખાલી પાણીના કુંડ, પેટ્રોલિંગ/POR, વેટ એલર્ટ અને ટાસ્ક રિમાઈન્ડર અહીં દેખાશે."
                    } else {
                        "'$selectedFilter' ફિલ્ટરમાં હાલ કોઈ સૂચના નથી."
                    }
                )
            }
        } else {
            items(filtered, key = { it.id }) { n ->
                val isCritical = n.category.contains("SOS", true) ||
                    n.title.contains("SOS", true) ||
                    n.title.contains("એલર્ટ") ||
                    n.title.contains("વેટ")
                val accent = when {
                    isCritical -> SosEmergencyRed
                    n.category.contains("WATER", true) || n.title.contains("પાણી") -> StatusWaterBlue
                    n.category.contains("TASK", true) || n.title.contains("ટાસ્ક") -> HeaderRoyalGold
                    else -> HeaderDeepGreen
                }

                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (n.read) Color.White else Color(0xFFFFFBEB)
                    ),
                    border = BorderStroke(
                        width = if (n.read) 1.dp else 1.2.dp,
                        color = if (n.read) Color(0xFFE2E8F0) else HeaderRoyalGold
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = if (n.read) 1.dp else 2.5.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { if (!n.read) onMarkRead(n) }
                        .testTag("notification_card_${n.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when {
                                    isCritical -> Icons.Filled.Warning
                                    n.category.contains("WATER", true) || n.title.contains("પાણી") -> Icons.Filled.WaterDrop
                                    n.category.contains("TASK", true) || n.title.contains("ટાસ્ક") -> Icons.Filled.TaskAlt
                                    else -> Icons.Filled.Notifications
                                },
                                contentDescription = n.category,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = n.title,
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = HeaderDeepGreen,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!n.read) {
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        color = SosEmergencyRed,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = "નવું",
                                            fontFamily = GujaratiFontFamily,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = n.body,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.5.sp,
                                color = Color(0xFF334155)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = n.dateTime,
                                    style = AuditTabularStyle,
                                    fontSize = 10.5.sp,
                                    color = Color(0xFF64748B)
                                )
                                Text(
                                    text = if (n.read) "વંચાયેલું" else "વાંચવા ટૅપ કરો",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (n.read) Color(0xFF64748B) else HeaderDeepGreen
                                )
                            }
                        }
                    }
                }
            }
        }

        // Safe-area bottom spacing so content clears Android navigation bar
        item { Spacer(Modifier.height(80.dp + navBottom)) }
    }
}

@Composable
fun SecurityAuditSubScreen(
    session: OfficerSession,
    syncState: SyncState,
    pendingSyncCount: Int,
    realtimeSyncActive: Boolean,
    auditLogs: List<AuditLogEntity>
) {
    val filters = listOf("બધા", "લોગિન / સુરક્ષા", "ઉમેરાયેલ", "ફેરફાર", "બેકઅપ / સિંક")
    var selectedFilter by remember { mutableStateOf("બધા") }

    val filteredLogs = remember(auditLogs, selectedFilter) {
        when (selectedFilter) {
            "લોગિન / સુરક્ષા" -> auditLogs.filter { l ->
                val t = "${l.action} ${l.module} ${l.summary}".lowercase()
                t.contains("login") || t.contains("auth") || t.contains("sign") || t.contains("pin") ||
                    t.contains("role") || t.contains("લોગિન") || t.contains("સુરક્ષા") || t.contains("ભૂમિકા")
            }
            "ઉમેરાયેલ" -> auditLogs.filter { l ->
                val t = "${l.action} ${l.summary}".lowercase()
                t.contains("create") || t.contains("add") || t.contains("insert") ||
                    t.contains("save") || t.contains("ઉમેર") || t.contains("નવું")
            }
            "ફેરફાર" -> auditLogs.filter { l ->
                val t = "${l.action} ${l.summary}".lowercase()
                t.contains("update") || t.contains("edit") || t.contains("delete") ||
                    t.contains("modify") || t.contains("એડિટ") || t.contains("ફેરફાર") || t.contains("ડિલીટ")
            }
            "બેકઅપ / સિંક" -> auditLogs.filter { l ->
                val t = "${l.action} ${l.module} ${l.summary}".lowercase()
                t.contains("sync") || t.contains("backup") || t.contains("restore") ||
                    t.contains("export") || t.contains("સિંક") || t.contains("બેકઅપ")
            }
            else -> auditLogs
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(HrmsExecBg),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Data Sync Status (Local DB / Firebase)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.CloudDone, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(20.dp))
                        Text(
                            text = "ડેટા સિંક અને સુરક્ષા સ્થિતિ",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = HeaderDeepGreen
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AuditStatusPill(
                            label = "Firebase",
                            value = when {
                                session.localMode -> "ઓફલાઇન મોડ"
                                realtimeSyncActive -> "લાઇવ કનેક્ટેડ"
                                syncState == SyncState.SYNC_FAILED -> "સિંક નિષ્ફળ"
                                syncState == SyncState.SYNC_PENDING -> "સિંક બાકી"
                                else -> syncState.gujaratiLabel
                            },
                            color = when {
                                !session.localMode && realtimeSyncActive -> StatusPresentGreen
                                syncState == SyncState.SYNC_FAILED -> SosEmergencyRed
                                else -> StatusWarningAmber
                            },
                            modifier = Modifier.weight(1f)
                        )
                        AuditStatusPill(
                            label = "લોકલ DB (Room)",
                            value = "સુરક્ષિત",
                            color = HeaderDeepGreen,
                            modifier = Modifier.weight(1f)
                        )
                        AuditStatusPill(
                            label = "પેન્ડિંગ સિંક",
                            value = pendingSyncCount.toString(),
                            color = if (pendingSyncCount == 0) StatusPresentGreen else SosEmergencyRed,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. Role Permissions Matrix (વનપાલ / વનરક્ષક / નાકા ગાર્ડ)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = HeaderRoyalGold, modifier = Modifier.size(20.dp))
                        Column {
                            Text(
                                text = "યુઝર રોલ પરવાનગીઓ",
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = HeaderDeepGreen
                            )
                            Text(
                                text = "હાલનું એકાઉન્ટ: ${session.displayName.ifBlank { "સ્ટાફ" }} • ${session.role.gujaratiTitle}",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                color = Color(0xFF475569)
                            )
                        }
                    }
                    HorizontalDivider(color = Color(0xFFF1F5F9))
                    RolePermissionRow("વનપાલ (Forester)", "તમામ બીટ મેનેજમેન્ટ, હાજરી, મંજૂરી, બેકઅપ અને ઓડિટ")
                    RolePermissionRow("વનરક્ષક (Beat Guard)", "પેટ્રોલિંગ, વોટર પોઈન્ટ, ડાયરી, સિંહ/PBR નોંધ")
                    RolePermissionRow("નાકા ગાર્ડ (Naka Guard)", "નાકા વાહન નોંધ, મુલાકાતી એન્ટ્રી અને SOS એલર્ટ")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF8FAFC))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "4-અંક PIN લોક સુરક્ષા",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HeaderDeepGreen
                        )
                        val hasPin = session.foresterPinHash.isNotBlank() ||
                            session.beatGuardPinHash.isNotBlank() ||
                            session.localLoginPinHash.isNotBlank()
                        Text(
                            text = if (hasPin) "સક્રિય" else "સેટ નથી",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (hasPin) StatusPresentGreen else StatusWarningAmber
                        )
                    }
                }
            }
        }

        // 3. Audit Log Header + Filters
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ઓડિટ લોગ અને એક્સેસ હિસ્ટ્રી (${filteredLogs.size})",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = HeaderDeepGreen
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filters.forEach { label ->
                        val selected = selectedFilter == label
                        FilterChip(
                            selected = selected,
                            onClick = { selectedFilter = label },
                            label = {
                                Text(
                                    text = label,
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HeaderDeepGreen,
                                selectedLabelColor = Color.White,
                                containerColor = Color.White,
                                labelColor = HeaderDeepGreen
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = Color(0xFFCBD5E1),
                                selectedBorderColor = HeaderRoyalGold
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        if (filteredLogs.isEmpty()) {
            item {
                EmptyFieldState(
                    icon = Icons.Filled.Security,
                    title = "કોઈ ઓડિટ લોગ નથી",
                    subtitle = "લોગિન, રેકોર્ડ ઉમેરાવવા, એડિટ અથવા બેકઅપ/સિંકની નોંધ અહીં આપમેળે સંગ્રહિત થશે."
                )
            }
        } else {
            items(filteredLogs, key = { it.id }) { log ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${log.module} • ${log.action}",
                                fontFamily = GujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = HeaderDeepGreen,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = log.dateTime,
                                style = AuditTabularStyle,
                                fontSize = 10.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                        if (log.summary.isNotBlank()) {
                            Text(
                                text = log.summary,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.sp,
                                color = Color(0xFF334155)
                            )
                        }
                        Text(
                            text = "${log.actorName} (${log.actorRole})",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HeaderRoyalGold
                        )
                    }
                }
            }
        }

        // Safe-area bottom spacing so content clears Android navigation bar
        item { Spacer(Modifier.height(80.dp + navBottom)) }
    }
}

@Composable
private fun AuditStatusPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.09f))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            fontFamily = GujaratiFontFamily,
            fontSize = 10.sp,
            color = Color(0xFF475569),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = AuditTabularStyle,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RolePermissionRow(roleTitle: String, summary: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = roleTitle,
            fontFamily = GujaratiFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = HeaderDeepGreen
        )
        Text(
            text = summary,
            fontFamily = GujaratiFontFamily,
            fontSize = 11.sp,
            color = Color(0xFF475569)
        )
    }
}
