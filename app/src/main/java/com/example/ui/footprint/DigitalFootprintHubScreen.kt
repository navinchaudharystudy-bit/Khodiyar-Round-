package com.example.ui.footprint

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.*
import com.example.data.model.AccessLevel
import com.example.data.preferences.OfficerSession
import com.example.ui.diary.DigitalDiaryTabContent
import com.example.ui.theme.*
import com.example.util.ReportAndExportEngine

private val HubDeepGreen = Color(0xFF0B3624)
private val HubGold = Color(0xFFD4AF37)
private val HubGoldSoft = Color(0xFFEBD17E)
private val HubCreamBg = Color(0xFFF8FAF7)
private val HubTabular = TextStyle(
    fontFamily = HeaderEnglishSansFamily,
    fontFeatureSettings = "tnum"
)

@Composable
fun DigitalFootprintHubScreen(
    session: OfficerSession,
    accessLevel: AccessLevel,
    currentUserId: String,
    digitalDiaries: List<DigitalDiaryEntity>,
    dailyDiaries: List<DailyDiaryEntity>,
    attendance: List<AttendanceEntity>,
    patrols: List<PatrolSessionEntity>,
    wildlife: List<WildlifeSightingEntity>,
    waterPoints: List<WaterPointEntity>,
    nakaRecords: List<NakaRecordEntity>,
    incidents: List<IncidentEntity>,
    documents: List<ForestDocumentEntity>,
    initialSection: FootprintSection = FootprintSection.OVERVIEW,
    onRequestBackfillSync: () -> Unit = {},
    onSaveDigitalDiary: (DigitalDiaryEntity) -> Unit,
    onTogglePinDigitalDiary: (DigitalDiaryEntity) -> Unit,
    onDeleteDigitalDiary: (String) -> Unit,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var activeSection by remember(initialSection) { mutableStateOf(initialSection) }
    var dateFilter by remember { mutableStateOf(FootprintDateFilter.THIS_MONTH) }
    var staffFilterKey by remember { mutableStateOf(DigitalFootprintEngine.ALL_STAFF_KEY) }
    var showStaffMenu by remember { mutableStateOf(false) }

    // Safe idempotent backfill of legacy Daily Diary & Patrol records into Digital Diary
    LaunchedEffect(Unit) {
        onRequestBackfillSync()
    }

    val isAdminAuditView = remember(accessLevel, session.role) {
        DigitalFootprintEngine.canAuditAllStaff(accessLevel, session.role.canManageAllBeats)
    }

    // Back goes to Overview hub first, then exits screen
    BackHandler {
        if (activeSection != FootprintSection.OVERVIEW) {
            activeSection = FootprintSection.OVERVIEW
        } else {
            onBack()
        }
    }

    val dataset = remember(
        dateFilter,
        staffFilterKey,
        isAdminAuditView,
        currentUserId,
        session.displayName,
        digitalDiaries,
        dailyDiaries,
        attendance,
        patrols,
        wildlife,
        waterPoints,
        nakaRecords,
        incidents,
        documents
    ) {
        DigitalFootprintEngine.buildDataset(
            context = context,
            dateFilter = dateFilter,
            staffFilterKey = staffFilterKey,
            isAdminAuditView = isAdminAuditView,
            currentUserId = currentUserId,
            currentOfficerName = session.displayName,
            digitalDiaries = digitalDiaries,
            dailyDiaries = dailyDiaries,
            attendance = attendance,
            patrols = patrols,
            wildlife = wildlife,
            waterPoints = waterPoints,
            nakaRecords = nakaRecords,
            incidents = incidents,
            documents = documents
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HubCreamBg)
    ) {
        // Official #0B3624 Header with Gold Subtitle
        Surface(
            color = HubDeepGreen,
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (activeSection != FootprintSection.OVERVIEW) {
                                activeSection = FootprintSection.OVERVIEW
                            } else {
                                onBack()
                            }
                        },
                        modifier = Modifier.testTag("footprint_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "પાછા જાઓ",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = if (activeSection == FootprintSection.OVERVIEW) "ડિજિટલ ફૂટપ્રિન્ટ" else activeSection.titleGu,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeSection.subtitleGu,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.sp,
                            color = HubGoldSoft,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 14.sp
                        )
                    }

                    if (isAdminAuditView && dataset.availableStaff.isNotEmpty()) {
                        Box {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, HubGold.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { showStaffMenu = true }
                                    .testTag("footprint_staff_filter_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = HubGoldSoft, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = if (staffFilterKey == DigitalFootprintEngine.ALL_STAFF_KEY) "બધો સ્ટાફ" else staffFilterKey.take(10),
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showStaffMenu,
                                onDismissRequest = { showStaffMenu = false },
                                modifier = Modifier.background(HubDeepGreen)
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "સમગ્ર રાઉન્ડ સ્ટાફ (${dataset.availableStaff.size})",
                                            fontFamily = GujaratiFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = if (staffFilterKey == DigitalFootprintEngine.ALL_STAFF_KEY) HubGoldSoft else Color.White
                                        )
                                    },
                                    onClick = {
                                        staffFilterKey = DigitalFootprintEngine.ALL_STAFF_KEY
                                        showStaffMenu = false
                                    }
                                )
                                dataset.availableStaff.forEach { staffName ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                staffName,
                                                fontFamily = GujaratiFontFamily,
                                                color = if (staffFilterKey == staffName) HubGoldSoft else Color.White
                                            )
                                        },
                                        onClick = {
                                            staffFilterKey = staffName
                                            showStaffMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Date Filter Switch Row inside Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FootprintDateFilter.entries.forEach { f ->
                        val selected = dateFilter == f
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (selected) HubGold else Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, if (selected) HubGoldSoft else Color.White.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable { dateFilter = f }
                                .testTag("footprint_date_${f.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = f.labelGu,
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) HubDeepGreen else Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Sub-section Quick Tab Switcher Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FootprintSection.entries.forEach { sec ->
                        val selected = activeSection == sec
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) Color.White else Color.Transparent,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable { activeSection = sec }
                                .testTag("footprint_tab_${sec.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = sec.icon,
                                    contentDescription = null,
                                    tint = if (selected) HubDeepGreen else HubGoldSoft,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = sec.shortTabGu,
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) HubDeepGreen else Color.White.copy(alpha = 0.92f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(thickness = 2.dp, color = HubGold)
            }
        }

        // Body Content
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeSection) {
                FootprintSection.OVERVIEW -> FootprintOverviewBody(
                    dataset = dataset,
                    isAdminAuditView = isAdminAuditView,
                    onSelectSection = { activeSection = it }
                )

                FootprintSection.DIGITAL_DIARY -> DigitalDiaryTabContent(
                    session = session,
                    notes = dataset.digitalDiaries,
                    onSaveNote = onSaveDigitalDiary,
                    onTogglePin = onTogglePinDigitalDiary,
                    onDeleteNote = onDeleteDigitalDiary,
                    onShowMessage = onShowMessage
                )

                FootprintSection.TIMELINE -> ActivityTimelineSection(
                    events = dataset.timelineEvents,
                    onShowMessage = onShowMessage
                )

                FootprintSection.PATROL_HISTORY -> PatrolHistorySection(
                    patrols = dataset.patrols,
                    onShowMessage = onShowMessage
                )

                FootprintSection.EVIDENCE_VAULT -> EvidenceVaultSection(
                    items = dataset.evidenceItems,
                    onShowMessage = onShowMessage
                )

                FootprintSection.WILDLIFE_WATER -> WildlifeAndWaterLogSection(
                    dataset = dataset
                )

                FootprintSection.AUDIT_PDF -> AuditPdfReportSection(
                    session = session,
                    dataset = dataset,
                    onShowMessage = onShowMessage
                )
            }
        }
    }
}

@Composable
private fun FootprintOverviewBody(
    dataset: FootprintDataset,
    isAdminAuditView: Boolean,
    onSelectSection: (FootprintSection) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(HubCreamBg)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Privacy / Role Audit Scope Badge
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isAdminAuditView) HubGold.copy(alpha = 0.16f) else HubDeepGreen.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, if (isAdminAuditView) HubGold else HubDeepGreen.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isAdminAuditView) Icons.Filled.VerifiedUser else Icons.Filled.Lock,
                        contentDescription = null,
                        tint = HubDeepGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isAdminAuditView) {
                            "ઓડિટ મોડ: ${dataset.staffFilterLabel} • સંપૂર્ણ રાઉન્ડ વ્યૂ"
                        } else {
                            "વ્યક્તિગત સુરક્ષિત રેકોર્ડ: માત્ર ${dataset.staffFilterLabel} નો ડેટા"
                        },
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = HubDeepGreen
                    )
                }
            }
        }

        // Top Live 2x2 KPI Dashboard
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FootprintKpiCard(
                        title = "કુલ નોંધો",
                        value = dataset.kpi.totalNotesCount.toString(),
                        sub = "ડિજિટલ: ${dataset.kpi.digitalNotesCount} • દૈનિક: ${dataset.kpi.dailyNotesCount}",
                        icon = Icons.Filled.EditNote,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectSection(FootprintSection.DIGITAL_DIARY) }
                    )
                    FootprintKpiCard(
                        title = "પેટ્રોલિંગ (km)",
                        value = ReportAndExportEngine.formatDistanceKm(dataset.kpi.patrolKm),
                        sub = "${dataset.kpi.patrolCount} સેવ થયેલ રૂટ",
                        icon = Icons.Filled.Route,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectSection(FootprintSection.PATROL_HISTORY) }
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FootprintKpiCard(
                        title = "GPS પુરાવા ફોટા",
                        value = dataset.kpi.evidenceCount.toString(),
                        sub = "SHA-256 સુરક્ષિત હેશ",
                        icon = Icons.Filled.PhotoCamera,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectSection(FootprintSection.EVIDENCE_VAULT) }
                    )
                    FootprintKpiCard(
                        title = "વન્યજીવ/બીટ લોગ",
                        value = dataset.kpi.wildlifeAndBeatCount.toString(),
                        sub = "સિંહ • વોટરહોલ • નાકા",
                        icon = Icons.Filled.Pets,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectSection(FootprintSection.WILDLIFE_WATER) }
                    )
                }
            }
        }

        // Section Grid Title
        item {
            Text(
                text = "ડિજિટલ ફૂટપ્રિન્ટ વિભાગો (6 મોડ્યુલ્સ)",
                fontFamily = GujaratiFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = HubDeepGreen,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        // 6 Main Sections Clean Card Grid (3 rows x 2 cols)
        item {
            val sections = listOf(
                Triple(FootprintSection.DIGITAL_DIARY, "${dataset.kpi.digitalNotesCount} નોંધ", true),
                Triple(FootprintSection.TIMELINE, "${dataset.timelineEvents.size} ઇવેન્ટ", false),
                Triple(FootprintSection.PATROL_HISTORY, "${dataset.kpi.patrolCount} રૂટ", false),
                Triple(FootprintSection.EVIDENCE_VAULT, "${dataset.kpi.evidenceCount} પુરાવા", false),
                Triple(FootprintSection.WILDLIFE_WATER, "${dataset.kpi.wildlifeAndBeatCount} લોગ", false),
                Triple(FootprintSection.AUDIT_PDF, "A4 PDF", false)
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                sections.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { (sec, badgeText, isPrimary) ->
                            FootprintModuleGridCard(
                                section = sec,
                                badgeText = badgeText,
                                isPrimary = isPrimary,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectSection(sec) }
                            )
                        }
                    }
                }
            }
        }

        // Quick Primary CTA to jump into Digital Diary
        item {
            Button(
                onClick = { onSelectSection(FootprintSection.DIGITAL_DIARY) },
                colors = ButtonDefaults.buttonColors(containerColor = HubDeepGreen),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("footprint_open_primary_diary_btn")
            ) {
                Icon(Icons.Filled.EditNote, contentDescription = null, tint = HubGoldSoft)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "ડિજિટલ ડાયરી ખોલો (+ નવી નોંધ / ઓટો-સિંક)",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun FootprintKpiCard(
    title: String,
    value: String,
    sub: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.2.dp, HubGold.copy(alpha = 0.65f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.clickable(onClick = onClick)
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
                    text = title,
                    fontFamily = GujaratiFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF475569),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(HubDeepGreen.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = HubDeepGreen, modifier = Modifier.size(16.dp))
                }
            }
            Text(
                text = value,
                style = HubTabular.copy(fontSize = 24.sp, fontWeight = FontWeight.ExtraBold),
                color = HubDeepGreen
            )
            Text(
                text = sub,
                fontFamily = GujaratiFontFamily,
                fontSize = 10.5.sp,
                color = Color(0xFF64748B),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FootprintModuleGridCard(
    section: FootprintSection,
    badgeText: String,
    isPrimary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (isPrimary) HubDeepGreen else Color.White
    val fg = if (isPrimary) Color.White else HubDeepGreen
    val subColor = if (isPrimary) Color.White.copy(alpha = 0.85f) else Color(0xFF475569)
    val badgeBg = if (isPrimary) HubGold else HubDeepGreen.copy(alpha = 0.1f)
    val badgeFg = if (isPrimary) HubDeepGreen else HubDeepGreen

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        border = BorderStroke(if (isPrimary) 1.5.dp else 1.dp, if (isPrimary) HubGold else HubDeepGreen.copy(alpha = 0.2f)),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isPrimary) 4.dp else 1.5.dp),
        modifier = modifier
            .heightIn(min = 136.dp)
            .clickable(onClick = onClick)
            .testTag("footprint_card_${section.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isPrimary) Color.White.copy(alpha = 0.14f) else HubDeepGreen.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = section.icon,
                        contentDescription = section.titleGu,
                        tint = if (isPrimary) HubGoldSoft else HubDeepGreen,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Surface(shape = RoundedCornerShape(8.dp), color = badgeBg) {
                    Text(
                        text = badgeText,
                        style = HubTabular.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = section.titleGu,
                fontFamily = GujaratiFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp
            )
            Text(
                text = section.subtitleGu,
                fontFamily = GujaratiFontFamily,
                fontSize = 11.sp,
                color = subColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 14.sp
            )
        }
    }
}
