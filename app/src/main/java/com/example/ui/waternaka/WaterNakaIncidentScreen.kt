package com.example.ui.waternaka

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.*
import com.example.data.model.WaterLevel
import com.example.data.preferences.OfficerSession
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import com.example.ui.components.ChartBarItem
import com.example.ui.components.ForestBarChartCard
import com.example.ui.components.LegalReportPreviewDialog
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.LegalReportDocument
import com.example.util.LegalReportFormatter
import java.util.Locale

private val OfficialInactiveTabColor = Color(0xFF64748B)
private val OfficialNoticeBg = Color(0xFFFFFBEB)
private val OfficialNoticeIconAmber = Color(0xFFB45309)
private val OfficialBodySlate = Color(0xFF475569)
private val OfficialAlertRoseBg = Color(0xFFFEF2F2)

@Composable
fun WaterPointsScreen(
    session: OfficerSession,
    waterPoints: List<WaterPointEntity>,
    waterInspections: List<WaterInspectionEntity>,
    onSaveWaterPoint: (WaterPointEntity) -> Unit,
    onAddToDailyDiary: ((beat: String, dayWork: String, waterStatus: String, otherNotes: String, photoPath: String) -> Unit)? = null,
    onShowMessage: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val showMsg: (String) -> Unit = { msg ->
        if (onShowMessage != null) onShowMessage(msg)
        else Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }
    var showWaterDialog by remember { mutableStateOf(false) }
    var editingWaterPoint by remember { mutableStateOf<WaterPointEntity?>(null) }
    var historyWaterPoint by remember { mutableStateOf<WaterPointEntity?>(null) }
    var waterLegalDoc by remember { mutableStateOf<LegalReportDocument?>(null) }
    var waterQuery by remember { mutableStateOf("") }

    val bottomNavInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listContentPadding = PaddingValues(
        start = 12.dp,
        end = 12.dp,
        top = 12.dp,
        bottom = 88.dp + bottomNavInset
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HrmsExecBg)
    ) {
        WaterPointsContent(
            waterPoints = waterPoints,
            waterInspections = waterInspections,
            waterQuery = waterQuery,
            onQueryChange = { waterQuery = it },
            listContentPadding = listContentPadding,
            onAddWaterPoint = { editingWaterPoint = null; showWaterDialog = true },
            onUpdateWaterPoint = { wp -> editingWaterPoint = wp; showWaterDialog = true },
            onShowHistory = { wp -> historyWaterPoint = wp },
            onOpenLegalReport = {
                waterLegalDoc = LegalReportFormatter.buildWaterPointReport(
                    waterPoints = waterPoints,
                    officerName = session.displayName.ifBlank { LegalReportFormatter.DEFAULT_OFFICER_NAME },
                    beatLabel = session.assignedBeat.ifBlank { LegalReportFormatter.DEFAULT_BEAT }
                )
            }
        )
    }

    if (showWaterDialog) {
        WaterPointFormDialog(
            initial = editingWaterPoint,
            session = session,
            onDismiss = { showWaterDialog = false },
            onSave = {
                onSaveWaterPoint(it)
                showWaterDialog = false
            },
            onAddToDailyDiary = onAddToDailyDiary?.let { cb ->
                { beat, waterStatus, otherNotes, photoPath ->
                    cb(beat, "", waterStatus, otherNotes, photoPath)
                }
            }
        )
    }

    if (historyWaterPoint != null) {
        val wp = historyWaterPoint!!
        val logs = waterInspections.filter { it.waterPointId == wp.id }
        WaterPointHistoryDialog(
            waterPoint = wp,
            logs = logs,
            onDismiss = { historyWaterPoint = null }
        )
    }

    waterLegalDoc?.let { doc ->
        LegalReportPreviewDialog(
            document = doc,
            onDismiss = { waterLegalDoc = null },
            onSaveToDiary = onAddToDailyDiary?.let { cb ->
                { text -> cb(session.assignedBeat, "", text.take(1800), "", "") }
            },
            onShowMessage = showMsg
        )
    }
}

@Composable
fun NakaRegisterScreen(
    session: OfficerSession,
    nakaRecords: List<NakaRecordEntity>,
    onSaveNakaRecord: (NakaRecordEntity) -> Unit,
    onAddToDailyDiary: ((beat: String, dayWork: String, waterStatus: String, otherNotes: String, photoPath: String) -> Unit)? = null
) {
    var showNakaDialog by remember { mutableStateOf(false) }
    var nakaQuery by remember { mutableStateOf("") }

    val bottomNavInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listContentPadding = PaddingValues(
        start = 12.dp,
        end = 12.dp,
        top = 12.dp,
        bottom = 88.dp + bottomNavInset
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HrmsExecBg)
    ) {
        NakaRegisterContent(
            session = session,
            nakaRecords = nakaRecords,
            nakaQuery = nakaQuery,
            onQueryChange = { nakaQuery = it },
            listContentPadding = listContentPadding,
            onAddNaka = { showNakaDialog = true },
            onMarkExit = { rec ->
                onSaveNakaRecord(rec.copy(exitTime = DateTimeHelper.currentTime()))
            }
        )
    }

    if (showNakaDialog) {
        NakaFormDialog(
            session = session,
            onDismiss = { showNakaDialog = false },
            onSave = {
                onSaveNakaRecord(it)
                showNakaDialog = false
            },
            onAddToDailyDiary = onAddToDailyDiary?.let { cb ->
                { beat, dayWork, otherNotes, photoPath ->
                    cb(beat, dayWork, "", otherNotes, photoPath)
                }
            }
        )
    }
}

@Composable
fun IncidentPorScreen(
    session: OfficerSession,
    incidents: List<IncidentEntity>,
    onSaveIncident: (IncidentEntity) -> Unit,
    onAddToDailyDiary: ((beat: String, dayWork: String, waterStatus: String, otherNotes: String, photoPath: String) -> Unit)? = null,
    onShowMessage: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val showMsg: (String) -> Unit = { msg ->
        if (onShowMessage != null) onShowMessage(msg)
        else Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }
    var showIncidentDialog by remember { mutableStateOf(false) }
    var incidentCategoryFilter by remember { mutableStateOf("PRELIMINARY") }
    var incidentQuery by remember { mutableStateOf("") }
    var legalDocPreview by remember { mutableStateOf<LegalReportDocument?>(null) }

    val bottomNavInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listContentPadding = PaddingValues(
        start = 12.dp,
        end = 12.dp,
        top = 12.dp,
        bottom = 88.dp + bottomNavInset
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HrmsExecBg)
    ) {
        IncidentPorContent(
            session = session,
            incidents = incidents,
            incidentCategoryFilter = incidentCategoryFilter,
            onCategoryChange = { incidentCategoryFilter = it },
            incidentQuery = incidentQuery,
            onQueryChange = { incidentQuery = it },
            listContentPadding = listContentPadding,
            onAddIncident = { showIncidentDialog = true },
            onPromoteToPor = { inc ->
                val autoPor = "POR-${DateTimeHelper.todayIso().replace("-", "")}-${inc.id.takeLast(4).uppercase()}"
                onSaveIncident(inc.copy(recordCategory = "OFFICIAL_POR", porNumber = autoPor))
            },
            onOpenLegalDoc = { doc -> legalDocPreview = doc }
        )
    }

    if (showIncidentDialog) {
        IncidentFormDialog(
            session = session,
            onDismiss = { showIncidentDialog = false },
            onSave = {
                onSaveIncident(it)
                showIncidentDialog = false
            }
        )
    }

    legalDocPreview?.let { doc ->
        LegalReportPreviewDialog(
            document = doc,
            onDismiss = { legalDocPreview = null },
            onSaveToDiary = onAddToDailyDiary?.let { cb ->
                { text -> cb(session.assignedBeat, text.take(1800), "", "", "") }
            },
            onShowMessage = showMsg
        )
    }
}

@Composable
private fun WaterPointsContent(
    waterPoints: List<WaterPointEntity>,
    waterInspections: List<WaterInspectionEntity>,
    waterQuery: String,
    onQueryChange: (String) -> Unit,
    listContentPadding: PaddingValues,
    onAddWaterPoint: () -> Unit,
    onUpdateWaterPoint: (WaterPointEntity) -> Unit,
    onShowHistory: (WaterPointEntity) -> Unit,
    onOpenLegalReport: () -> Unit
) {
    val lowOrEmpty = remember(waterPoints) {
        waterPoints.filter { it.waterLevel == "LOW" || it.waterLevel == "EMPTY" }
    }
    val filteredWaterPoints = remember(waterPoints, waterQuery) {
        val q = waterQuery.trim()
        if (q.isEmpty()) waterPoints
        else waterPoints.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.beat.contains(q, ignoreCase = true) ||
                it.inspectorName.contains(q, ignoreCase = true)
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = listContentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (lowOrEmpty.isNotEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = OfficialAlertRoseBg,
                    border = BorderStroke(1.dp, SosEmergencyRed.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WaterDrop,
                            contentDescription = null,
                            tint = SosEmergencyRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "ચેતવણી: ${lowOrEmpty.size} પાણીના કુંડ ખાલી અથવા ઓછા પાણીવાળા છે!",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SosEmergencyRed
                        )
                    }
                }
            }
        }

        item {
            ForestBarChartCard(
                title = "પાણીના કુંડની સ્થિતિ ચાર્ટ",
                items = listOf(
                    ChartBarItem("ભરેલું", waterPoints.count { it.waterLevel == "FULL" }, StatusWaterBlue),
                    ChartBarItem("અડધું", waterPoints.count { it.waterLevel == "HALF" }, ForestLeafGreen),
                    ChartBarItem("ઓછું", waterPoints.count { it.waterLevel == "LOW" }, StatusWarningAmber),
                    ChartBarItem("ખાલી", waterPoints.count { it.waterLevel == "EMPTY" }, SosEmergencyRed)
                )
            )
        }
        item {
            OutlinedButton(
                onClick = onOpenLegalReport,
                border = BorderStroke(1.dp, HeaderRoyalGold),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("water_legal_report_button")
            ) {
                Icon(Icons.Filled.Gavel, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "કાયદાકીય અહેવાલ (A4 PDF)",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen
                )
            }
        }

        if (waterPoints.isEmpty()) {
            item {
                OfficialEmptyStateCard(
                    icon = Icons.Filled.WaterDrop,
                    title = "કોઈ વોટર પોઈન્ટ નોંધાયેલ નથી",
                    subtitle = "ખોડિયાર રાઉન્ડના તમામ કુંડ ઉમેરીને નિયમિત પાણીના સ્તરની તપાસ નોંધો.",
                    ctaLabel = "નવો વોટર પોઈન્ટ ઉમેરો",
                    ctaTestTag = "add_water_point_button",
                    onCtaClick = onAddWaterPoint
                )
            }
        } else {
            item {
                OfficialPrimaryActionButton(
                    label = "નવો વોટર પોઈન્ટ ઉમેરો (અમર્યાદિત)",
                    icon = Icons.Filled.Add,
                    testTag = "add_water_point_button",
                    onClick = onAddWaterPoint
                )
            }
            item {
                OfficialSearchBar(
                    query = waterQuery,
                    onQueryChange = onQueryChange,
                    placeholder = "કુંડનું નામ કે બીટથી શોધો...",
                    testTag = "water_search_input"
                )
            }
            if (filteredWaterPoints.isEmpty()) {
                item {
                    OfficialNoSearchMatchCard("શોધ મુજબ કોઈ વોટર પોઈન્ટ મળ્યો નથી.")
                }
            } else {
                items(filteredWaterPoints, key = { it.id }) { wp ->
                    val level = WaterLevel.safeValueOf(wp.waterLevel)
                    val levelColor = waterLevelColor(level)
                    val historyCount = waterInspections.count { it.waterPointId == wp.id }
                    WaterPointOfficialCard(
                        wp = wp,
                        level = level,
                        levelColor = levelColor,
                        historyCount = historyCount,
                        onUpdateClick = { onUpdateWaterPoint(wp) },
                        onHistoryClick = { onShowHistory(wp) }
                    )
                }
            }
        }
    }
}

@Composable
private fun NakaRegisterContent(
    session: OfficerSession,
    nakaRecords: List<NakaRecordEntity>,
    nakaQuery: String,
    onQueryChange: (String) -> Unit,
    listContentPadding: PaddingValues,
    onAddNaka: () -> Unit,
    onMarkExit: (NakaRecordEntity) -> Unit
) {
    val filteredNaka = remember(nakaRecords, nakaQuery) {
        val q = nakaQuery.trim()
        if (q.isEmpty()) nakaRecords
        else nakaRecords.filter {
            it.vehicleNumber.contains(q, ignoreCase = true) ||
                it.vehicleType.contains(q, ignoreCase = true) ||
                it.visitPurpose.contains(q, ignoreCase = true) ||
                it.notes.contains(q, ignoreCase = true)
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = listContentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!session.role.canAccessNaka) {
            item {
                OfficialPermissionNoticeBanner(
                    text = "નાકા રજીસ્ટરમાં નવી નોંધ ફક્ત વનપાલ અને નાકા ગાર્ડ કરી શકે છે."
                )
            }
        } else if (nakaRecords.isNotEmpty()) {
            item {
                OfficialPrimaryActionButton(
                    label = "નવી નાકા નોંધ ઉમેરો",
                    icon = Icons.Filled.Add,
                    testTag = "add_naka_entry_button",
                    onClick = onAddNaka
                )
            }
        }

        if (nakaRecords.isEmpty()) {
            item {
                OfficialEmptyStateCard(
                    icon = Icons.Filled.DirectionsCar,
                    title = "નાકા રજીસ્ટર ખાલી છે",
                    subtitle = "વાહન નંબર, મુલાકાતી સંખ્યા, પ્રવેશ/બહાર સમય અને શંકાસ્પદ પ્રવૃત્તિ નોંધો.",
                    ctaLabel = if (session.role.canAccessNaka) "નવી નાકા નોંધ ઉમેરો" else null,
                    ctaTestTag = "add_naka_entry_button",
                    onCtaClick = onAddNaka
                )
            }
        } else {
            item {
                OfficialSearchBar(
                    query = nakaQuery,
                    onQueryChange = onQueryChange,
                    placeholder = "વાહન નંબર કે નામથી શોધો...",
                    testTag = "naka_search_input"
                )
            }
            if (filteredNaka.isEmpty()) {
                item {
                    OfficialNoSearchMatchCard("શોધ મુજબ કોઈ નાકા નોંધ મળી નથી.")
                }
            } else {
                items(filteredNaka, key = { it.id }) { rec ->
                    NakaOfficialCard(
                        rec = rec,
                        canEdit = session.role.canAccessNaka,
                        onMarkExit = { onMarkExit(rec) }
                    )
                }
            }
        }
    }
}

@Composable
private fun IncidentPorContent(
    session: OfficerSession,
    incidents: List<IncidentEntity>,
    incidentCategoryFilter: String,
    onCategoryChange: (String) -> Unit,
    incidentQuery: String,
    onQueryChange: (String) -> Unit,
    listContentPadding: PaddingValues,
    onAddIncident: () -> Unit,
    onPromoteToPor: (IncidentEntity) -> Unit,
    onOpenLegalDoc: (LegalReportDocument) -> Unit
) {
    val categoryIncidents = remember(incidents, incidentCategoryFilter) {
        incidents.filter { it.recordCategory == incidentCategoryFilter }
    }
    val filteredIncidents = remember(categoryIncidents, incidentQuery) {
        val q = incidentQuery.trim()
        if (q.isEmpty()) categoryIncidents
        else categoryIncidents.filter {
            it.incidentType.contains(q, ignoreCase = true) ||
                it.location.contains(q, ignoreCase = true) ||
                it.porNumber.contains(q, ignoreCase = true) ||
                it.reportingStaff.contains(q, ignoreCase = true) ||
                it.details.contains(q, ignoreCase = true)
        }
    }
    val prelimCount = incidents.count { it.recordCategory == "PRELIMINARY" }
    val officialPorCount = incidents.count { it.recordCategory == "OFFICIAL_POR" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = listContentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = Color.White,
                border = BorderStroke(1.dp, HrmsExecBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SegmentedFilterPill(
                        label = "પ્રાથમિક ઘટના",
                        count = prelimCount,
                        selected = incidentCategoryFilter == "PRELIMINARY",
                        testTag = "filter_preliminary_incidents",
                        onClick = { onCategoryChange("PRELIMINARY") },
                        modifier = Modifier.weight(1f)
                    )
                    SegmentedFilterPill(
                        label = "અધિકૃત POR",
                        count = officialPorCount,
                        selected = incidentCategoryFilter == "OFFICIAL_POR",
                        testTag = "filter_official_por",
                        onClick = { onCategoryChange("OFFICIAL_POR") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (categoryIncidents.isEmpty()) {
            item {
                OfficialEmptyStateCard(
                    icon = Icons.Filled.Gavel,
                    title = if (incidentCategoryFilter == "PRELIMINARY") {
                        "કોઈ પ્રાથમિક ઘટના નથી"
                    } else {
                        "કોઈ અધિકૃત POR નથી"
                    },
                    subtitle = "પ્રાથમિક ઘટના રિપોર્ટ અને અધિકૃત નોંધાયેલ POR રેકોર્ડ અલગ સુરક્ષિત રાખવામાં આવે છે.",
                    ctaLabel = if (incidentCategoryFilter == "PRELIMINARY") {
                        "નવી પ્રાથમિક ઘટના નોંધો"
                    } else {
                        null
                    },
                    ctaTestTag = "add_incident_button",
                    onCtaClick = onAddIncident
                )
            }
        } else {
            item {
                OfficialPrimaryActionButton(
                    label = "નવી પ્રાથમિક ઘટના નોંધો",
                    icon = Icons.Filled.Add,
                    testTag = "add_incident_button",
                    onClick = onAddIncident
                )
            }
            item {
                OfficialSearchBar(
                    query = incidentQuery,
                    onQueryChange = onQueryChange,
                    placeholder = "ઘટના, સ્થળ કે POR નંબર શોધો...",
                    testTag = "incident_search_input"
                )
            }
            if (filteredIncidents.isEmpty()) {
                item {
                    OfficialNoSearchMatchCard("શોધ મુજબ કોઈ ઘટના કે POR મળ્યું નથી.")
                }
            } else {
                items(filteredIncidents, key = { it.id }) { inc ->
                    IncidentOfficialCard(
                        inc = inc,
                        officerName = session.displayName.ifBlank { LegalReportFormatter.DEFAULT_OFFICER_NAME },
                        beatLabel = session.assignedBeat.ifBlank { LegalReportFormatter.DEFAULT_BEAT },
                        canPromoteToPor = inc.recordCategory == "PRELIMINARY" && session.role.canManagePorOfficial,
                        onPromoteToPor = { onPromoteToPor(inc) },
                        onOpenLegalDoc = onOpenLegalDoc
                    )
                }
            }
        }
    }
}

@Composable
private fun OfficialTabItem(
    label: String,
    count: Int,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentColor = if (selected) HeaderDeepGreen else OfficialInactiveTabColor
    Column(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = label,
                    fontFamily = GujaratiFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = "($count)",
                    fontFamily = HeaderEnglishSansFamily,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = contentColor,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(if (selected) HeaderDeepGreen else Color.Transparent)
        )
    }
}

@Composable
private fun OfficialPermissionNoticeBanner(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = OfficialNoticeBg.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = OfficialNoticeIconAmber,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                fontFamily = GujaratiFontFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = HeaderDeepGreen,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun OfficialEmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    ctaLabel: String? = null,
    ctaTestTag: String? = null,
    onCtaClick: (() -> Unit)? = null
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, HrmsExecBorder),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(HeaderDeepGreen.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = HeaderDeepGreen,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = title,
                fontFamily = GujaratiFontFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = HeaderDeepGreen,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                fontFamily = GujaratiFontFamily,
                fontSize = 13.sp,
                color = OfficialBodySlate,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 260.dp)
            )
            if (!ctaLabel.isNullOrBlank() && onCtaClick != null) {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onCtaClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HeaderDeepGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .then(if (ctaTestTag != null) Modifier.testTag(ctaTestTag) else Modifier)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = ctaLabel,
                        fontFamily = GujaratiFontFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun OfficialPrimaryActionButton(
    label: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = HeaderDeepGreen,
            contentColor = Color.White
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .testTag(testTag)
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            fontFamily = GujaratiFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun OfficialSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    testTag: String
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                text = placeholder,
                fontFamily = GujaratiFontFamily,
                fontSize = 13.sp,
                color = OfficialInactiveTabColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = "શોધો",
                tint = OfficialInactiveTabColor,
                modifier = Modifier.size(20.dp)
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "સાફ કરો",
                        tint = OfficialInactiveTabColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White,
            focusedBorderColor = HeaderDeepGreen,
            unfocusedBorderColor = HrmsExecBorder,
            cursorColor = HeaderDeepGreen
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}

@Composable
private fun OfficialNoSearchMatchCard(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, HrmsExecBorder)
    ) {
        Text(
            text = message,
            fontFamily = GujaratiFontFamily,
            fontSize = 13.sp,
            color = OfficialBodySlate,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 22.dp, horizontal = 16.dp)
        )
    }
}

@Composable
private fun SegmentedFilterPill(
    label: String,
    count: Int,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(9.dp),
        color = if (selected) HeaderDeepGreen else Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontFamily = GujaratiFontFamily,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else OfficialBodySlate,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "($count)",
                fontFamily = HeaderEnglishSansFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) HeroPillGoldBg else OfficialInactiveTabColor,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
    }
}

@Composable
private fun WaterPointOfficialCard(
    wp: WaterPointEntity,
    level: WaterLevel,
    levelColor: Color,
    historyCount: Int,
    onUpdateClick: () -> Unit,
    onHistoryClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, HrmsExecBorder),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(HeaderDeepGreen.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WaterDrop,
                            contentDescription = null,
                            tint = HeaderDeepGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = wp.name,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen
                        )
                        Text(
                            text = "${wp.beat} • તપાસ: ${DateTimeHelper.formatDisplayDate(wp.inspectionDate)}",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            color = OfficialBodySlate
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = levelColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, levelColor.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = level.gujaratiLabel,
                        fontFamily = GujaratiFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = levelColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            if (wp.latitude != 0.0 || wp.longitude != 0.0) {
                Text(
                    text = "GPS: ${String.format(Locale.US, "%.5f, %.5f", wp.latitude, wp.longitude)}",
                    fontFamily = HeaderEnglishSansFamily,
                    fontSize = 11.5.sp,
                    color = StatusWaterBlue,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
            }
            Text(
                text = "તપાસ કરનાર: ${wp.inspectorName.ifBlank { "-" }}",
                fontFamily = GujaratiFontFamily,
                fontSize = 12.5.sp,
                color = OfficialBodySlate
            )
            if (wp.notes.isNotBlank()) {
                Text(
                    text = "નોંધ: ${wp.notes}",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 12.5.sp,
                    color = HrmsExecSlateDark
                )
            }
            if (wp.photoPath.isNotBlank()) PhotoPreviewThumb(wp.photoPath, wp.name)
            Spacer(Modifier.height(2.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onUpdateClick,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HeaderDeepGreen.copy(alpha = 0.45f)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "નવી તપાસ અપડેટ",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HeaderDeepGreen
                    )
                }
                TextButton(
                    onClick = onHistoryClick,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "ઇતિહાસ ($historyCount)",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OfficialBodySlate,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
    }
}

@Composable
private fun NakaOfficialCard(
    rec: NakaRecordEntity,
    canEdit: Boolean,
    onMarkExit: () -> Unit
) {
    val isSuspicious = rec.suspiciousActivity
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (isSuspicious) OfficialAlertRoseBg else Color.White,
        border = BorderStroke(
            1.dp,
            if (isSuspicious) SosEmergencyRed.copy(alpha = 0.45f) else HrmsExecBorder
        ),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rec.vehicleNumber,
                        fontFamily = HeaderEnglishSansFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSuspicious) SosEmergencyRed else HeaderDeepGreen,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = rec.vehicleType,
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.sp,
                        color = OfficialBodySlate
                    )
                }
                Surface(
                    color = HrmsExecBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, HrmsExecBorder)
                ) {
                    Text(
                        text = "${DateTimeHelper.formatDisplayDate(rec.date)} ${rec.time}",
                        fontFamily = HeaderEnglishSansFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = OfficialBodySlate,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                text = "મુલાકાતીઓ: ${rec.visitorCount} • હેતુ: ${rec.visitPurpose.ifBlank { "-" }}",
                fontFamily = GujaratiFontFamily,
                fontSize = 12.5.sp,
                color = HrmsExecSlateDark
            )
            Text(
                text = "પ્રવેશ: ${rec.entryTime.ifBlank { "-" }} | બહાર: ${rec.exitTime.ifBlank { "અંદર છે" }}",
                fontFamily = GujaratiFontFamily,
                fontSize = 12.5.sp,
                color = OfficialBodySlate
            )
            if (isSuspicious) {
                Surface(
                    color = SosEmergencyRed.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = SosEmergencyRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "શંકાસ્પદ પ્રવૃત્તિ નોંધાયેલ છે!",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = SosEmergencyRed
                        )
                    }
                }
            }
            if (rec.photoPath.isNotBlank()) PhotoPreviewThumb(rec.photoPath, rec.vehicleNumber)
            if (rec.exitTime.isBlank() && canEdit) {
                Spacer(Modifier.height(2.dp))
                OutlinedButton(
                    onClick = onMarkExit,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HeaderDeepGreen.copy(alpha = 0.45f)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "બહાર નીકળવાનો સમય નોંધો",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HeaderDeepGreen
                    )
                }
            }
        }
    }
}

@Composable
private fun IncidentOfficialCard(
    inc: IncidentEntity,
    officerName: String,
    beatLabel: String,
    canPromoteToPor: Boolean,
    onPromoteToPor: () -> Unit,
    onOpenLegalDoc: (LegalReportDocument) -> Unit
) {
    val isOfficialPor = inc.recordCategory == "OFFICIAL_POR"
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(
            1.dp,
            if (isOfficialPor) SosEmergencyRed.copy(alpha = 0.35f) else HrmsExecBorder
        ),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = inc.incidentType,
                    fontFamily = GujaratiFontFamily,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = if (isOfficialPor) SosEmergencyRed.copy(alpha = 0.12f) else OfficialNoticeBg,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(
                        1.dp,
                        if (isOfficialPor) SosEmergencyRed.copy(alpha = 0.35f) else HeaderRoyalGold.copy(alpha = 0.5f)
                    )
                ) {
                    Text(
                        text = if (isOfficialPor) "POR ${inc.porNumber}" else "પ્રાથમિક રિપોર્ટ",
                        fontFamily = if (isOfficialPor) HeaderEnglishSansFamily else GujaratiFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isOfficialPor) SosEmergencyRed else OfficialNoticeIconAmber,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                text = "સમય: ${inc.dateTime} | સ્થળ: ${inc.location}",
                fontFamily = GujaratiFontFamily,
                fontSize = 12.5.sp,
                color = OfficialBodySlate
            )
            Text(
                text = "રિપોર્ટિંગ કર્મચારી: ${inc.reportingStaff}",
                fontFamily = GujaratiFontFamily,
                fontSize = 12.5.sp,
                color = OfficialBodySlate
            )
            if (inc.details.isNotBlank()) {
                Text(
                    text = "વિગત: ${inc.details}",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 12.5.sp,
                    color = HrmsExecSlateDark
                )
            }
            if (inc.preliminaryAction.isNotBlank()) {
                Text(
                    text = "પ્રાથમિક કાર્યવાહી: ${inc.preliminaryAction}",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 12.5.sp,
                    color = HrmsExecSlateDark
                )
            }
            if (inc.photoPath.isNotBlank()) PhotoPreviewThumb(inc.photoPath, inc.incidentType)
            HorizontalDivider(color = HrmsExecBorder.copy(alpha = 0.7f))
            Text(
                text = "કોર્ટ-રેડી કાયદાકીય દસ્તાવેજ (A4):",
                fontFamily = GujaratiFontFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = HeaderDeepGreen
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "POR" to { LegalReportFormatter.buildPorReport(inc, officerName, beatLabel) },
                    "પંચનામું" to { LegalReportFormatter.buildPanchnamaReport(inc, officerName, beatLabel) },
                    "જપ્તી મેમો" to { LegalReportFormatter.buildSeizureMemoReport(inc, officerName, beatLabel) },
                    "નિવેદન" to { LegalReportFormatter.buildStatementReport(inc, officerName, beatLabel) }
                ).forEach { (label, builder) ->
                    OutlinedButton(
                        onClick = { onOpenLegalDoc(builder()) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, HeaderDeepGreen.copy(alpha = 0.4f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Description,
                            contentDescription = null,
                            tint = HeaderDeepGreen,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = label,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen,
                            maxLines = 1
                        )
                    }
                }
            }
            if (canPromoteToPor) {
                Spacer(Modifier.height(2.dp))
                OutlinedButton(
                    onClick = onPromoteToPor,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "અધિકૃત POR માં નોંધણી કરો (વનપાલ)",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HeaderDeepGreen
                    )
                }
            }
        }
    }
}
