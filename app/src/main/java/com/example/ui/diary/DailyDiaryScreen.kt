package com.example.ui.diary

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.model.DiaryWorkflowStatus
import com.example.data.preferences.OfficerSession
import com.example.ui.components.EmptyFieldState
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.map.PatrolTrackReplayDialog
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.LegalReportFormatter
import com.example.util.ReportAndExportEngine
import com.example.util.SmartPatrolEngine
import com.example.util.SmartPatrolRecord
import java.util.Locale

@Composable
fun DailyDiaryScreen(
    session: OfficerSession,
    diaries: List<DailyDiaryEntity>,
    attendance: List<AttendanceEntity>,
    wildlife: List<WildlifeSightingEntity>,
    waterPoints: List<WaterPointEntity>,
    nakaRecords: List<NakaRecordEntity>,
    sosAlerts: List<SosAlertEntity>,
    onSaveDiary: (DailyDiaryEntity) -> Unit,
    onDeleteDiary: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    patrols: List<PatrolSessionEntity> = emptyList(),
    beatBoundaries: List<BeatBoundaryEntity> = emptyList(),
    accessLevel: com.example.data.model.AccessLevel = com.example.data.model.AccessLevel.ADMIN,
    currentUserId: String = "",
    onOpenDigitalFootprint: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val rbacPerms = remember(accessLevel) { com.example.data.model.RbacPolicy.permissionsFor(accessLevel) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var editingDiary by remember { mutableStateOf<DailyDiaryEntity?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var deleteConfirmId by remember { mutableStateOf<String?>(null) }
    var replayRecord by remember { mutableStateOf<SmartPatrolRecord?>(null) }

    val decodedPatrolsById = remember(patrols) {
        buildMap<String, SmartPatrolRecord> {
            patrols.forEach { p ->
                val decoded = runCatching { SmartPatrolEngine.decodePatrolEntity(p) }.getOrNull()
                if (decoded != null && p.id.isNotBlank()) put(p.id, decoded)
            }
        }
    }
    val unifiedAuditItems = remember(diaries, decodedPatrolsById) {
        runCatching { buildUnifiedAuditItems(diaries, decodedPatrolsById) }.getOrDefault(emptyList())
    }

    // Official report state
    var reportDate by remember { mutableStateOf(DateTimeHelper.todayIso()) }
    var reportText by remember { mutableStateOf("") }
    var isEditingReport by remember { mutableStateOf(false) }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null && reportText.isNotBlank()) {
            val cleanText = ReportAndExportEngine.stripMarkdownFormatting(reportText)
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    LegalReportFormatter.writeRawTextA4LegalPdf(
                        context = context,
                        outputStream = out,
                        subjectTitle = "તારીખ ${DateTimeHelper.formatDisplayDate(reportDate)} નો દૈનિક સત્તાવાર ફિલ્ડ અહેવાલ",
                        bodyText = cleanText,
                        officerName = session.displayName.ifBlank { LegalReportFormatter.DEFAULT_OFFICER_NAME },
                        beatName = session.assignedBeat.ifBlank { LegalReportFormatter.DEFAULT_BEAT },
                        dateTimeText = "${DateTimeHelper.formatDisplayDate(reportDate)} | ${DateTimeHelper.currentTime()}"
                    )
                }
                onShowMessage("A4 કાયદાકીય PDF રિપોર્ટ સફળતાપૂર્વક સેવ થયો.")
            } catch (_: Exception) {
                onShowMessage("PDF એક્સપોર્ટમાં ભૂલ આવી.")
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Official Forest Green & Gold Header Bar
        Surface(color = HrmsOfficialGreen, modifier = Modifier.fillMaxWidth()) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "દૈનિક ડાયરી, રિપોર્ટ અને ઓડિટ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "ગુજરાત વન વિભાગ • ખોડિયાર રાઉન્ડ, ગિરનાર",
                            style = MaterialTheme.typography.labelSmall,
                            color = HrmsOfficialGold
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onOpenDigitalFootprint != null) {
                            Surface(
                                color = Color(0xFFD4AF37),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { onOpenDigitalFootprint() }
                                    .testTag("diary_open_digital_footprint_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Fingerprint,
                                        contentDescription = "ડિજિટલ ફૂટપ્રિન્ટ",
                                        tint = Color(0xFF0B3624),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "ફૂટપ્રિન્ટ",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0B3624),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Surface(
                            color = HrmsOfficialGoldSoft,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            val totalKm = remember(unifiedAuditItems) { unifiedAuditItems.sumOf { it.distanceKm } }
                            Text(
                                text = "${ReportAndExportEngine.formatDistanceKm(totalKm)} km",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = HrmsOfficialGreen,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 2.dp, color = HrmsOfficialGold)
            }
        }

        // 3 Existing Sub-Tabs inside દૈનિક ડાયરી
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("ડાયરી (${diaries.size})", maxLines = 1, fontWeight = FontWeight.SemiBold) },
                icon = { Icon(Icons.Filled.MenuBook, contentDescription = null) },
                modifier = Modifier.testTag("diary_tab_entries")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("રિપોર્ટ", maxLines = 1, fontWeight = FontWeight.SemiBold) },
                icon = { Icon(Icons.Filled.Description, contentDescription = null) },
                modifier = Modifier.testTag("diary_tab_report")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("ઓડિટ (${unifiedAuditItems.size})", maxLines = 1, fontWeight = FontWeight.SemiBold) },
                icon = { Icon(Icons.Filled.AdminPanelSettings, contentDescription = null) },
                modifier = Modifier.testTag("diary_tab_audit")
            )
        }

        when (selectedTab) {
            // === TAB 0: DAILY DIARY ENTRIES ===
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (rbacPerms.canCreate) {
                        item {
                            Button(
                                onClick = {
                                    editingDiary = null
                                    showFormDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("add_diary_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = HrmsOfficialGold)
                                Spacer(Modifier.width(8.dp))
                                Text("નવી દૈનિક ડાયરી નોંધો", fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = HeroPillGoldBg.copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, HrmsOfficialGold),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.Visibility, contentDescription = null, tint = HrmsOfficialGreen)
                                    Text(
                                        text = "ફક્ત વાચન મોડ: તમે મંજૂર થયેલી દૈનિક ડાયરીઓ જોઈ શકો છો.",
                                        fontFamily = GujaratiFontFamily,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = HrmsOfficialGreen
                                    )
                                }
                            }
                        }
                    }

                    if (diaries.isEmpty()) {
                        item {
                            EmptyFieldState(
                                icon = Icons.Filled.MenuBook,
                                title = "કોઈ દૈનિક ડાયરી નોંધ નથી",
                                subtitle = "પેટ્રોલિંગ રૂટ, GPS, વન્યજીવ અવલોકન અને દિવસની કામગીરી નોંધવા ઉપરનું બટન દબાવો."
                            )
                        }
                    } else {
                        items(diaries, key = { it.id.ifBlank { "${it.date}_${it.hashCode()}" } }) { diary ->
                            val linkedPatrol = remember(diary, decodedPatrolsById) {
                                runCatching {
                                    SmartPatrolEngine.extractPatrolIdFromDiary(diary)?.let { pid ->
                                        decodedPatrolsById[pid]
                                    }
                                }.getOrNull()
                            }
                            val canEditThis = com.example.data.model.RbacPolicy.canEditRecord(
                                level = accessLevel,
                                currentUid = currentUserId,
                                recordOwnerUid = diary.ownerUid,
                                matchesOwnName = session.displayName.isNotBlank() &&
                                    diary.employeeName.equals(session.displayName, ignoreCase = true)
                            )
                            DiaryEntryCard(
                                diary = diary,
                                linkedPatrol = linkedPatrol,
                                canApprove = rbacPerms.canApprove,
                                canEdit = canEditThis,
                                canDelete = rbacPerms.canDelete,
                                onViewTrackMap = { rec -> replayRecord = rec },
                                onEdit = {
                                    editingDiary = diary
                                    showFormDialog = true
                                },
                                onDelete = { deleteConfirmId = diary.id },
                                onShareWhatsApp = {
                                    runCatching {
                                        val msg = ReportAndExportEngine.generateSingleDiaryWhatsAppMessage(diary)
                                        ReportAndExportEngine.openWhatsAppShare(context, msg)
                                    }
                                    onShowMessage("WhatsApp શેર ખોલ્યું છે.")
                                },
                                onWorkflowChange = { newStatus ->
                                    onSaveDiary(
                                        diary.copy(
                                            workflowStatus = newStatus.name,
                                            reviewedBy = if (newStatus == DiaryWorkflowStatus.REVIEWED || newStatus == DiaryWorkflowStatus.APPROVED) {
                                                session.displayName.ifBlank { session.role.badgeTitle }
                                            } else diary.reviewedBy
                                        )
                                    )
                                }
                            )
                        }
                    }
                    item { Spacer(Modifier.height(20.dp)) }
                }
            }

            // === TAB 1: CLEAN OFFICIAL REPORT GENERATOR (ZERO STARS) ===
            1 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, HrmsOfficialGreen.copy(alpha = 0.25f)),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "ગુજરાતી અધિકૃત રિપોર્ટ જનરેટર",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = HrmsOfficialGreen
                            )
                            Text(
                                text = "હાજરી, પેટ્રોલિંગ ડાયરી, અંતર (km), વન્યજીવ અવલોકન, પાણીના કુંડ અને નાકા નોંધો આપમેળે જોડીને સ્વચ્છ સત્તાવાર રિપોર્ટ બનાવે છે.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = reportDate,
                                onValueChange = { reportDate = it },
                                label = { Text("રિપોર્ટ તારીખ (YYYY-MM-DD)") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            Button(
                                onClick = {
                                    reportText = ReportAndExportEngine.generateOfficialGujaratiReport(
                                        date = reportDate,
                                        officerName = session.displayName.ifBlank { "વન કર્મચારી" },
                                        roleLabel = session.role.badgeTitle,
                                        diaries = diaries,
                                        attendance = attendance,
                                        wildlife = wildlife,
                                        waterPoints = waterPoints,
                                        nakaRecords = nakaRecords,
                                        sosAlerts = sosAlerts,
                                        beatLabel = session.assignedBeat
                                    )
                                    isEditingReport = false
                                    onShowMessage("અધિકૃત ગુજરાતી રિપોર્ટ તૈયાર થઈ ગયો.")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("generate_report_button")
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = HrmsOfficialGold)
                                Spacer(Modifier.width(8.dp))
                                Text("રિપોર્ટ તૈયાર કરો", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (reportText.isNotBlank()) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, HrmsOfficialGold.copy(alpha = 0.65f)),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (isEditingReport) {
                                    OutlinedTextField(
                                        value = reportText,
                                        onValueChange = { reportText = ReportAndExportEngine.stripMarkdownFormatting(it) },
                                        label = { Text("રિપોર્ટ સંપાદિત કરો") },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 240.dp)
                                    )
                                } else {
                                    Text(
                                        text = ReportAndExportEngine.stripMarkdownFormatting(reportText),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }

                                HorizontalDivider(color = HrmsOfficialGold.copy(alpha = 0.45f))

                                // Uniform 2×2 Action Grid (No numbering prefixes)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            ReportAndExportEngine.copyToClipboard(context, "Khodiyar Report", reportText)
                                            onShowMessage("રિપોર્ટ ક્લિપબોર્ડમાં કોપી થયો.")
                                        },
                                        border = BorderStroke(1.dp, HrmsOfficialGreen),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("copy_report_button")
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp), tint = HrmsOfficialGreen)
                                        Spacer(Modifier.width(6.dp))
                                        Text("નકલ (Copy)", color = HrmsOfficialGreen, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    Button(
                                        onClick = {
                                            ReportAndExportEngine.copyToClipboard(context, "Khodiyar Report", reportText)
                                            ReportAndExportEngine.openWhatsAppShare(context, reportText)
                                            onShowMessage("રિપોર્ટ કોપી થયો છે અને WhatsApp શેર ખોલ્યું છે.")
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E8E4B)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("whatsapp_report_button")
                                    ) {
                                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("WhatsApp શેર", fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { pdfExportLauncher.launch("Khodiyar_Report_$reportDate.pdf") },
                                        border = BorderStroke(1.dp, HrmsOfficialGreen),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("pdf_report_button")
                                    ) {
                                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp), tint = HrmsOfficialGreen)
                                        Spacer(Modifier.width(6.dp))
                                        Text("A4 PDF", color = HrmsOfficialGreen, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { isEditingReport = !isEditingReport },
                                        border = BorderStroke(1.dp, HrmsOfficialGold),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("edit_report_button")
                                    ) {
                                        Icon(
                                            if (isEditingReport) Icons.Filled.Check else Icons.Filled.Edit,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = HrmsOfficialGreen
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (isEditingReport) "પૂર્ણ" else "Edit Report",
                                            color = HrmsOfficialGreen,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }

                                if (rbacPerms.canCreate) {
                                    Button(
                                        onClick = {
                                            val cleanReport = ReportAndExportEngine.stripMarkdownFormatting(reportText)
                                            onSaveDiary(
                                                DailyDiaryEntity(
                                                    id = "",
                                                    ownerUid = currentUserId,
                                                    date = reportDate,
                                                    post = session.assignedBeat,
                                                    employeeName = session.displayName.ifBlank { session.role.badgeTitle },
                                                    dayWork = cleanReport.take(1950),
                                                    patrolDistanceKm = diaries.filter { it.date == reportDate }.sumOf { it.patrolDistanceKm },
                                                    workflowStatus = DiaryWorkflowStatus.SUBMITTED.name
                                                )
                                            )
                                            onShowMessage("અધિકૃત રિપોર્ટ સબમિટ કરીને ડાયરીમાં સાચવ્યો છે.")
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("submit_report_button")
                                    ) {
                                        Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp), tint = HrmsOfficialGold)
                                        Spacer(Modifier.width(6.dp))
                                        Text("રિપોર્ટ સબમિટ કરો", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }

            // === TAB 2: UNIFIED AUDIT (ALL DIARIES + STANDALONE PATROLS — ZERO MISMATCH) ===
            2 -> {
                UnifiedDiaryAuditSection(
                    auditItems = unifiedAuditItems,
                    canApprove = rbacPerms.canApprove,
                    onEditDiary = { target ->
                        if (com.example.data.model.RbacPolicy.canEditRecord(
                                level = accessLevel,
                                currentUid = currentUserId,
                                recordOwnerUid = target.ownerUid,
                                matchesOwnName = session.displayName.isNotBlank() &&
                                    target.employeeName.equals(session.displayName, ignoreCase = true)
                            )
                        ) {
                            editingDiary = target
                            showFormDialog = true
                        } else {
                            onShowMessage("તમને ફક્ત પોતાના રેકોર્ડ એડિટ કરવાની મંજૂરી છે.")
                        }
                    },
                    onDeleteDiary = { id ->
                        if (rbacPerms.canDelete) deleteConfirmId = id
                        else onShowMessage("ડિલીટ કરવાના અધિકાર ફક્ત એડમિન / સુપર એડમિન પાસે છે.")
                    },
                    onApproveDiary = { target ->
                        if (rbacPerms.canApprove) {
                            onSaveDiary(
                                target.copy(
                                    workflowStatus = DiaryWorkflowStatus.APPROVED.name,
                                    reviewedBy = session.displayName.ifBlank { session.role.badgeTitle }
                                )
                            )
                        } else {
                            onShowMessage("મંજૂર કરવાના અધિકાર ફક્ત વનપાલ / સુપર એડમિન પાસે છે.")
                        }
                    },
                    onViewTrackMap = { rec -> replayRecord = rec },
                    onShowMessage = onShowMessage
                )
            }
        }
    }

    if (showFormDialog) {
        DiaryFormDialog(
            initial = editingDiary,
            session = session,
            onShowMessage = onShowMessage,
            onDismiss = { showFormDialog = false },
            onSave = { entity ->
                onSaveDiary(entity)
                showFormDialog = false
            }
        )
    }

    if (deleteConfirmId != null) {
        AlertDialog(
            onDismissRequest = { deleteConfirmId = null },
            shape = RoundedCornerShape(16.dp),
            icon = { Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = AttAbsentRed) },
            title = {
                Text("ડાયરી કાઢી નાખવાની પુષ્ટિ", fontWeight = FontWeight.Bold, color = HrmsOfficialGreen)
            },
            text = {
                Text("શું તમે ખરેખર આ ડાયરી કાઢી નાખવા માંગો છો? આ ક્રિયા પાછી ખેંચી શકાશે નહીં અને લોકલ તથા ક્લાઉડ બંનેમાંથી દૂર થશે.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteConfirmId?.let(onDeleteDiary)
                        deleteConfirmId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AttAbsentRed),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_delete_diary_button")
                ) {
                    Text("હા, કાઢી નાખો", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteConfirmId = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("રદ કરો")
                }
            }
        )
    }

    replayRecord?.let { rec ->
        PatrolTrackReplayDialog(
            record = rec,
            beatBoundaries = beatBoundaries,
            onDismiss = { replayRecord = null },
            onShowMessage = onShowMessage
        )
    }
}

@Composable
private fun DiaryEntryCard(
    diary: DailyDiaryEntity,
    linkedPatrol: SmartPatrolRecord? = null,
    canApprove: Boolean,
    canEdit: Boolean = true,
    canDelete: Boolean = true,
    onViewTrackMap: (SmartPatrolRecord) -> Unit = {},
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onWorkflowChange: (DiaryWorkflowStatus) -> Unit
) {
    val status = remember(diary.workflowStatus) {
        runCatching { DiaryWorkflowStatus.safeValueOf(diary.workflowStatus) }.getOrDefault(DiaryWorkflowStatus.DRAFT)
    }
    val badgeColor = when (status) {
        DiaryWorkflowStatus.DRAFT -> EarthBarkBrown
        DiaryWorkflowStatus.SUBMITTED -> AttLeaveAmber
        DiaryWorkflowStatus.REVIEWED -> AttLeaveBlue
        DiaryWorkflowStatus.APPROVED -> HrmsOfficialGreen
    }
    val timeRange = remember(diary.patrolStartTime, diary.patrolEndTime, diary.dutyTime) {
        runCatching {
            ReportAndExportEngine.formatDiaryTimeRange(
                diary.patrolStartTime,
                diary.patrolEndTime,
                diary.dutyTime
            )
        }.getOrDefault("")
    }
    val displayDateSafe = remember(diary.date) {
        runCatching { DateTimeHelper.formatDisplayDate(diary.date) }.getOrDefault(diary.date.ifBlank { "-" })
    }
    val displayKm = if (diary.patrolDistanceKm > 0.0) diary.patrolDistanceKm else (linkedPatrol?.totalDistanceKm ?: 0.0)

    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, HrmsOfficialGreen.copy(alpha = 0.22f)),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth().testTag("diary_card_${diary.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1. Official Register Top Header Strip (bg-[#0B3624]/6)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HrmsOfficialGreen.copy(alpha = 0.06f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MenuBook,
                        contentDescription = null,
                        tint = HrmsOfficialGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "$displayDateSafe • ${diary.post.substringBefore(" (")}",
                        fontFamily = GujaratiFontFamily,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = HrmsOfficialGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = badgeColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.9.dp, badgeColor.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = status.gujaratiLabel,
                        fontFamily = GujaratiFontFamily,
                        color = badgeColor,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
            HorizontalDivider(color = HrmsOfficialGreen.copy(alpha = 0.12f))

            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 2. Staff, Time & Golden Distance Pill Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Filled.Person, contentDescription = null, tint = HrmsOfficialGreen, modifier = Modifier.size(15.dp))
                            Text(
                                text = diary.employeeName.ifBlank { "વન કર્મચારી" },
                                fontFamily = GujaratiFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = HrmsExecSlateDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (timeRange.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Filled.Schedule, contentDescription = null, tint = Color(0xFF475569), modifier = Modifier.size(14.dp))
                                Text(
                                    text = timeRange,
                                    fontFamily = HeaderEnglishSansFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF475569),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = HeroPillGoldBg.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, HrmsOfficialGold.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = "અંતર: ${ReportAndExportEngine.formatDistanceKm(displayKm)} km",
                            fontFamily = HeaderEnglishSansFamily,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = HrmsOfficialGreen,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }

                // 3. Structured Official Register Rows
                val hasStructuredRows = diary.patrolRoute.isNotBlank() ||
                    diary.dayWork.isNotBlank() ||
                    diary.wildlifeObservation.isNotBlank() ||
                    diary.waterPointStatus.isNotBlank() ||
                    diary.fireLineWork.isNotBlank() ||
                    diary.otherNotes.isNotBlank()
                if (hasStructuredRows) {
                    Surface(
                        color = HrmsExecBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.8.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (diary.patrolRoute.isNotBlank()) {
                                DiaryRegisterRow(label = "રૂટ", value = diary.patrolRoute)
                            }
                            if (diary.dayWork.isNotBlank()) {
                                DiaryRegisterRow(
                                    label = "કામગીરી",
                                    value = ReportAndExportEngine.stripMarkdownFormatting(diary.dayWork),
                                    maxLines = 4
                                )
                            }
                            if (diary.wildlifeObservation.isNotBlank()) {
                                DiaryRegisterRow(
                                    label = "વન્યજીવ",
                                    value = diary.wildlifeObservation,
                                    valueColor = Color(0xFFB45309)
                                )
                            }
                            if (diary.waterPointStatus.isNotBlank()) {
                                DiaryRegisterRow(
                                    label = "પાણીના કુંડ",
                                    value = diary.waterPointStatus,
                                    valueColor = Color(0xFF0369A1)
                                )
                            }
                            if (diary.fireLineWork.isNotBlank()) {
                                DiaryRegisterRow(
                                    label = "ફાયર લાઈન",
                                    value = diary.fireLineWork,
                                    valueColor = Color(0xFFB91C1C)
                                )
                            }
                            if (diary.otherNotes.isNotBlank()) {
                                DiaryRegisterRow(label = "અન્ય નોંધ", value = diary.otherNotes)
                            }
                        }
                    }
                }

                if (diary.photoPath.isNotBlank()) {
                    PhotoPreviewThumb(diary.photoPath, "ડાયરી ફોટો")
                }

                if (linkedPatrol != null) {
                    Surface(
                        color = ForestSageTint.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val entry = linkedPatrol.segments.firstOrNull()?.entryTime.orEmpty().ifBlank { diary.patrolStartTime.ifBlank { "-" } }
                            val exit = linkedPatrol.segments.lastOrNull()?.exitTime.orEmpty().ifBlank { diary.patrolEndTime.ifBlank { "-" } }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("GPS $entry–$exit", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = HrmsOfficialGreen)
                                Text("• ${String.format(Locale.US, "%.2f", linkedPatrol.totalDistanceKm)} km", style = MaterialTheme.typography.labelSmall, color = HrmsOfficialGreen)
                                Text("• ${linkedPatrol.totalDurationMinutes} મિ.", style = MaterialTheme.typography.labelSmall, color = HrmsOfficialGreen)
                                if (linkedPatrol.coveragePercent > 0.0) {
                                    Text("• ગ્રીડ ${String.format(Locale.US, "%.0f", linkedPatrol.coveragePercent)}%", style = MaterialTheme.typography.labelSmall, color = HrmsOfficialGreen)
                                }
                                if (linkedPatrol.integrityFlag) {
                                    Text("• Flag", style = MaterialTheme.typography.labelSmall, color = AttAbsentRed, fontWeight = FontWeight.Bold)
                                }
                            }
                            Button(
                                onClick = { onViewTrackMap(linkedPatrol) },
                                colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("diary_view_track_map_${linkedPatrol.patrolId}")
                            ) {
                                Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp), tint = HrmsOfficialGold)
                                Spacer(Modifier.width(6.dp))
                                Text("નકશો જુઓ (View Track Map)", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // 4. Uniform Official Bottom Action Bar
            HorizontalDivider(color = Color(0xFFE2E8F0))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFF8FAFC))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canEdit) {
                    TextButton(
                        onClick = onEdit,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("edit_diary_${diary.id}")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "ફેરફાર", modifier = Modifier.size(16.dp), tint = HrmsOfficialGreen)
                        Spacer(Modifier.width(4.dp))
                        Text("ફેરફાર", fontFamily = GujaratiFontFamily, color = HrmsOfficialGreen, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                if (canDelete) {
                    TextButton(
                        onClick = onDelete,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("delete_diary_${diary.id}")
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "કાઢો", tint = HeaderSosRed, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("કાઢો", fontFamily = GujaratiFontFamily, color = HeaderSosRed, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                IconButton(onClick = onShareWhatsApp) {
                    Icon(Icons.Filled.Share, contentDescription = "WhatsApp શેર", tint = Color(0xFF1E8E4B))
                }
                Spacer(Modifier.weight(1f))
                if (status == DiaryWorkflowStatus.DRAFT && canEdit) {
                    OutlinedButton(
                        onClick = { onWorkflowChange(DiaryWorkflowStatus.SUBMITTED) },
                        border = BorderStroke(1.dp, HrmsOfficialGreen),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(40.dp).minimumInteractiveComponentSize()
                    ) {
                        Text("સબમિટ", fontFamily = GujaratiFontFamily, color = HrmsOfficialGreen, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                } else if (canApprove && status != DiaryWorkflowStatus.APPROVED) {
                    Button(
                        onClick = { onWorkflowChange(DiaryWorkflowStatus.APPROVED) },
                        colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(40.dp).minimumInteractiveComponentSize()
                    ) {
                        Text("મંજૂર", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
internal fun DiaryRegisterRow(
    label: String,
    value: String,
    valueColor: Color = HrmsExecSlateDark,
    highlight: Boolean = false,
    maxLines: Int = 3
) {
    val rowBg = if (highlight) HeroPillGoldBg.copy(alpha = 0.25f) else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg, RoundedCornerShape(6.dp))
            .padding(horizontal = if (highlight) 6.dp else 0.dp, vertical = if (highlight) 3.dp else 1.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "$label:",
            fontFamily = GujaratiFontFamily,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = HrmsOfficialGreen,
            modifier = Modifier.widthIn(min = 68.dp)
        )
        Text(
            text = value,
            fontFamily = GujaratiFontFamily,
            style = MaterialTheme.typography.bodySmall,
            color = valueColor,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
