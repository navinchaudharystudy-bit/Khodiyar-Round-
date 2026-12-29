package com.example.ui.staff

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AttendanceEntity
import com.example.data.local.EmployeeEntity
import com.example.data.model.AttendanceStatus
import com.example.data.model.StaffType
import com.example.data.preferences.OfficerSession
import com.example.ui.components.EmptyFieldState
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.ReportAndExportEngine
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffAttendanceScreen(
    session: OfficerSession,
    employees: List<EmployeeEntity>,
    attendance: List<AttendanceEntity>,
    onSaveEmployee: (EmployeeEntity) -> Unit,
    onToggleEmployeeActive: (EmployeeEntity) -> Unit,
    onDeleteEmployee: (EmployeeEntity) -> Unit = {},
    onMarkAttendance: (EmployeeEntity, String, String, String, String) -> Unit,
    onMarkAllPresent: (List<EmployeeEntity>, String) -> Unit = { _, _ -> },
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedDate by remember { mutableStateOf(DateTimeHelper.todayIso()) }
    var selectedMonth by remember { mutableStateOf(DateTimeHelper.currentYearMonth()) }
    var beatFilter by remember { mutableStateOf("બધા") }
    var staffSearchQuery by remember { mutableStateOf("") }
    var showInactive by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    var showAddStaffDialog by remember { mutableStateOf(false) }
    var editingEmployee by remember { mutableStateOf<EmployeeEntity?>(null) }
    var historyEmployee by remember { mutableStateOf<EmployeeEntity?>(null) }
    var deletingEmployee by remember { mutableStateOf<EmployeeEntity?>(null) }

    // Back-date confirmation state (message, action)
    var pendingBackDateAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    // Direct Monthly Muster cell edit state (employee, isoDate, existingRecord)
    var musterCellEdit by remember { mutableStateOf<Triple<EmployeeEntity, String, AttendanceEntity?>?>(null) }

    val todayIso = DateTimeHelper.todayIso()

    val runWithBackDateGuard: (String, String, () -> Unit) -> Unit = { targetIso, description, action ->
        if (targetIso < todayIso) {
            pendingBackDateAction = description to action
        } else {
            action()
        }
    }

    val activeEmployees = remember(employees) { employees.filter { it.status == "ACTIVE" } }
    val filteredDailyStaff = remember(activeEmployees, beatFilter) {
        if (beatFilter == "બધા") {
            activeEmployees
        } else if (beatFilter == "નાકા પોસ્ટ") {
            activeEmployees.filter {
                val b = it.effectiveBeat().lowercase()
                b.contains("નાકા") || b.contains("પોસ્ટ") || b.contains("checkpost")
            }
        } else {
            activeEmployees.filter { it.effectiveBeat().contains(beatFilter, ignoreCase = true) }
        }
    }
    val todayAttendanceMap = remember(attendance, selectedDate) {
        attendance.filter { it.date == selectedDate }.associateBy { it.employeeId }
    }
    val presentCount = activeEmployees.count { AttendanceStatus.isPresentCode(todayAttendanceMap[it.id]?.status) }
    val absentCount = activeEmployees.count { todayAttendanceMap[it.id]?.status == "A" }
    val leaveCount = activeEmployees.count { AttendanceStatus.isLeaveCode(todayAttendanceMap[it.id]?.status) }
    val woCount = activeEmployees.count { todayAttendanceMap[it.id]?.status == "WO" }

    // Official Excel (.xlsx) Muster Roll Export with official header, totals & signature block
    val excelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            try {
                val (headers, rows) = ReportAndExportEngine.buildMonthlyMusterRollTable(
                    employees = employees,
                    attendance = attendance,
                    yearMonth = selectedMonth
                )
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    ReportAndExportEngine.writeOfficialMusterRollXlsx(
                        outputStream = out,
                        sheetName = "MusterRoll_$selectedMonth",
                        yearMonth = selectedMonth,
                        officerName = session.displayName.ifBlank { session.role.gujaratiTitle },
                        headers = headers,
                        rows = rows
                    )
                }
                onShowMessage("માસિક મસ્ટર રોલ Excel (.xlsx) સેવ થઈ ગઈ.")
            } catch (_: Exception) {
                onShowMessage("Excel એક્સપોર્ટમાં ભૂલ આવી.")
            }
        }
    }

    // Official Landscape A4 PDF Muster Roll Export
    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    ReportAndExportEngine.writeMonthlyMusterRollPdf(
                        context = context,
                        outputStream = out,
                        yearMonth = selectedMonth,
                        officerName = session.displayName.ifBlank { session.role.gujaratiTitle },
                        employees = employees,
                        attendance = attendance
                    )
                }
                onShowMessage("માસિક મસ્ટર રોલ PDF (Landscape A4) સેવ થઈ ગઈ.")
            } catch (_: Exception) {
                onShowMessage("PDF એક્સપોર્ટમાં ભૂલ આવી.")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HrmsExecBg)
    ) {
        // Executive Sober Header Banner (#14452F + subtle gold accent)
        Surface(color = HrmsExecPrimary, modifier = Modifier.fillMaxWidth()) {
            Column {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "હાજરી અને સ્ટાફ સિસ્ટમ (HRMS)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "ગુજરાત વન વિભાગ • ખોડિયાર રાઉન્ડ, ગિરનાર",
                                style = MaterialTheme.typography.labelSmall,
                                color = HrmsExecGold
                            )
                        }
                        // Hide circular header '+' on Tab 2 ('સર્વિસ બુક') to avoid duplicate Add Staff button
                        if (session.role.canManageStaff && selectedTab != 2) {
                            IconButton(
                                onClick = { showAddStaffDialog = true },
                                modifier = Modifier.testTag("header_add_staff_button")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .border(1.dp, HrmsExecGold.copy(alpha = 0.7f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.PersonAdd,
                                        contentDescription = "નવો સ્ટાફ ઉમેરો",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SummaryMetricPill("કુલ", activeEmployees.size.toString(), Color.White, Modifier.weight(1f))
                        SummaryMetricPill("હાજર", presentCount.toString(), Color.White, Modifier.weight(1f))
                        SummaryMetricPill("ગેર.", absentCount.toString(), Color(0xFFFECACA), Modifier.weight(1f))
                        SummaryMetricPill("રજા", leaveCount.toString(), HrmsExecBorder, Modifier.weight(1f))
                        SummaryMetricPill("WO", woCount.toString(), HrmsExecBorder, Modifier.weight(1f))
                    }
                }
                HorizontalDivider(thickness = 1.5.dp, color = HrmsExecGold)
            }
        }

        // Sober Minimalist Tabs
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = HrmsExecSurface,
            contentColor = HrmsExecPrimary,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    height = 2.5.dp,
                    color = HrmsExecPrimary
                )
            },
            divider = { HorizontalDivider(color = HrmsExecBorder) }
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                selectedContentColor = HrmsExecPrimary,
                unselectedContentColor = HrmsExecSlate,
                text = { Text("આજની હાજરી", maxLines = 1, fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium) },
                modifier = Modifier.testTag("hrms_tab_daily")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                selectedContentColor = HrmsExecPrimary,
                unselectedContentColor = HrmsExecSlate,
                text = { Text("માસિક મસ્ટર", maxLines = 1, fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium) },
                modifier = Modifier.testTag("hrms_tab_muster")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                selectedContentColor = HrmsExecPrimary,
                unselectedContentColor = HrmsExecSlate,
                text = { Text("સર્વિસ બુક", maxLines = 1, fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Medium) },
                modifier = Modifier.testTag("hrms_tab_directory")
            )
        }

        when (selectedTab) {
            // === TAB 0: DAILY ATTENDANCE ===
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HrmsExecBorder),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            colors = CardDefaults.cardColors(containerColor = HrmsExecSurface)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                IconButton(onClick = { selectedDate = shiftDateByDays(selectedDate, -1) }) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = "પાછલો દિવસ",
                                        tint = HrmsExecSlate
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .clickable { showDatePicker = true }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.CalendarToday,
                                        contentDescription = null,
                                        tint = HrmsExecPrimary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Text(
                                        text = DateTimeHelper.formatDisplayDate(selectedDate),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = HrmsExecSlateDark
                                    )
                                }
                                IconButton(onClick = { selectedDate = shiftDateByDays(selectedDate, 1) }) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "આગળનો દિવસ",
                                        tint = HrmsExecSlate
                                    )
                                }
                            }
                        }
                    }

                    // 1-Tap Morning Actions: Mark All Present + WhatsApp Daily Report
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    runWithBackDateGuard(
                                        selectedDate,
                                        "તારીખ ${DateTimeHelper.formatDisplayDate(selectedDate)} (જૂની તારીખ) ના તમામ સક્રિય સ્ટાફને 'હાજર (P)' કરવા માંગો છો?"
                                    ) {
                                        onMarkAllPresent(activeEmployees, selectedDate)
                                    }
                                },
                                enabled = activeEmployees.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HrmsExecPrimary,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("mark_all_present_button")
                            ) {
                                Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("તમામ હાજર કરો", maxLines = 1, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = {
                                    val report = ReportAndExportEngine.generateDailyAttendanceWhatsAppReport(
                                        date = selectedDate,
                                        officerName = session.displayName.ifBlank { session.role.gujaratiTitle },
                                        employees = employees,
                                        attendance = attendance
                                    )
                                    ReportAndExportEngine.openWhatsAppShare(context, report)
                                },
                                border = BorderStroke(1.dp, HrmsExecPrimary),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = HrmsExecSurface,
                                    contentColor = HrmsExecPrimary
                                ),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("whatsapp_daily_attendance_report_button")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("WhatsApp રિપોર્ટ", maxLines = 1, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    // Beat Filter Chips
                    item {
                        val beats = listOf("બધા", "દુબડી બીટ", "સામુદ્રી બીટ", "વિછૂડા બીટ", "નાકા પોસ્ટ")
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            beats.forEach { b ->
                                val isSel = beatFilter == b
                                FilterChip(
                                    selected = isSel,
                                    onClick = { beatFilter = b },
                                    label = { Text(b, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = HrmsExecSurface,
                                        labelColor = HrmsExecSlate,
                                        selectedContainerColor = HrmsExecPrimary,
                                        selectedLabelColor = Color.White
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSel,
                                        borderColor = HrmsExecBorder,
                                        selectedBorderColor = HrmsExecPrimary
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }

                    if (filteredDailyStaff.isEmpty()) {
                        item {
                            EmptyFieldState(
                                icon = Icons.Filled.Groups,
                                title = "કોઈ સક્રિય સ્ટાફ મળ્યો નથી",
                                subtitle = "નવો સ્ટાફ ઉમેરવા ઉપરના '+' બટન પર ક્લિક કરો."
                            )
                        }
                    } else {
                        items(filteredDailyStaff, key = { it.id }) { emp ->
                            HrmsAttendanceCard(
                                employee = emp,
                                existingRecord = todayAttendanceMap[emp.id],
                                allAttendance = attendance,
                                selectedDate = selectedDate,
                                selectedMonth = selectedDate.take(7),
                                onMarkAttendance = { targetEmp, date, status, duty, notes ->
                                    runWithBackDateGuard(
                                        date,
                                        "${targetEmp.name} ની જૂની તારીખ (${DateTimeHelper.formatDisplayDate(date)}) ની હાજરી બદલીને '${AttendanceStatus.displayHistoryLabel(status)}' કરવા માંગો છો?"
                                    ) {
                                        onMarkAttendance(targetEmp, date, status, duty, notes)
                                    }
                                },
                                onOpenServiceBook = { historyEmployee = it }
                            )
                        }
                    }
                }
            }

            // === TAB 1: MONTHLY MUSTER ROLL ===
            1 -> {
                val maxDay = remember(selectedMonth) { DateTimeHelper.daysInMonth(selectedMonth).size }
                val sortedStaff = remember(employees) {
                    employees.sortedWith(compareBy({ it.status != "ACTIVE" }, { it.staffType }, { it.name }))
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HrmsExecBorder),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            colors = CardDefaults.cardColors(containerColor = HrmsExecSurface)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { selectedMonth = DateTimeHelper.shiftMonth(selectedMonth, -1) }) {
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "પાછલો મહિનો", tint = HrmsExecSlate)
                                    }
                                    Text(
                                        text = DateTimeHelper.gujaratiMonthLabel(selectedMonth),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = HrmsExecSlateDark
                                    )
                                    IconButton(onClick = { selectedMonth = DateTimeHelper.shiftMonth(selectedMonth, 1) }) {
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "આગળનો મહિનો", tint = HrmsExecSlate)
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { excelLauncher.launch("MusterRoll_$selectedMonth.xlsx") },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = HrmsExecPrimary,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_muster_excel_button")
                                    ) {
                                        Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Excel (.xlsx)", maxLines = 1, fontWeight = FontWeight.SemiBold)
                                    }
                                    OutlinedButton(
                                        onClick = { pdfLauncher.launch("MusterRoll_$selectedMonth.pdf") },
                                        border = BorderStroke(1.dp, HrmsExecPrimary),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = HrmsExecSurface,
                                            contentColor = HrmsExecPrimary
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_muster_pdf_button")
                                    ) {
                                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("PDF (A4)", maxLines = 1, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }

                    // Sober Legend Strip
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AttendanceStatus.entries.forEach { st ->
                                AttendanceStatusBadge(statusCode = st.code)
                            }
                        }
                    }

                    if (sortedStaff.isEmpty()) {
                        item {
                            EmptyFieldState(
                                icon = Icons.Filled.TableView,
                                title = "મસ્ટર રોલ માટે કોઈ સ્ટાફ નથી",
                                subtitle = "પહેલા સ્ટાફ સર્વિસ બુકમાં કર્મચારી ઉમેરો."
                            )
                        }
                    } else {
                        item {
                            val hScroll = rememberScrollState()
                            val headerH = 44.dp
                            val rowH = 52.dp
                            val nameColW = 136.dp
                            val dayCellW = 48.dp

                            Text(
                                text = "કોઈ પણ તારીખના બોક્સ પર ટેપ કરીને સીધી હાજરી બદલી શકાશે.",
                                style = MaterialTheme.typography.labelSmall,
                                color = HrmsExecSlate,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            )

                            Card(
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, HrmsExecBorder),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                colors = CardDefaults.cardColors(containerColor = HrmsExecSurface)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    // Sticky Left Employee Name Column
                                    Column(
                                        modifier = Modifier
                                            .width(nameColW)
                                            .background(HrmsExecSurface)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(headerH)
                                                .background(HrmsExecPrimary)
                                                .padding(horizontal = 8.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Text(
                                                text = "કર્મચારી\n(પોસ્ટ/બીટ)",
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                lineHeight = MaterialTheme.typography.labelSmall.lineHeight
                                            )
                                        }
                                        sortedStaff.forEachIndexed { idx, emp ->
                                            val rowBg = if (idx % 2 == 0) HrmsExecSurface else HrmsExecBg
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(rowH)
                                                    .background(rowBg)
                                                    .clickable { historyEmployee = emp }
                                                    .padding(horizontal = 8.dp),
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = emp.name,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = HrmsExecSlateDark,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${emp.effectiveDesignation().substringBefore(" (")} • ${emp.effectiveBeat().substringBefore(" (")}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = HrmsExecSlate,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            HorizontalDivider(color = HrmsExecBorder)
                                        }
                                    }

                                    // Thin sober gold vertical divider
                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(headerH + ((rowH + 1.dp) * sortedStaff.size))
                                            .background(HrmsExecGold.copy(alpha = 0.7f))
                                    )

                                    // Horizontally Scrollable 1..31 + Total + Bill
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .horizontalScroll(hScroll)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .height(headerH)
                                                .background(HrmsExecPrimary),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            for (d in 1..31) {
                                                MusterCell(d.toString(), dayCellW, Color.White, bold = true)
                                            }
                                            MusterCell("કુલ\n(P | A | રજા | WO)", 122.dp, Color.White, bold = true)
                                            MusterCell("બિલ (₹)", 76.dp, HrmsExecGoldSoft, bold = true)
                                        }

                                        sortedStaff.forEachIndexed { idx, emp ->
                                            val rowBg = if (idx % 2 == 0) HrmsExecSurface else HrmsExecBg
                                            val empMonthMap = attendance
                                                .filter { it.employeeId == emp.id && it.date.startsWith(selectedMonth) }
                                                .associateBy { it.date }
                                            val stats = DateTimeHelper.calculateMonthlyAttendance(attendance, emp.id, selectedMonth)

                                            Row(
                                                modifier = Modifier
                                                    .height(rowH)
                                                    .background(rowBg),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                for (d in 1..31) {
                                                    if (d <= maxDay) {
                                                        val iso = String.format(Locale.US, "%s-%02d", selectedMonth, d)
                                                        val existingRec = empMonthMap[iso]
                                                        val code = existingRec?.status.orEmpty()
                                                        val hasCode = code.isNotBlank()
                                                        val (cellBg, cellFg, cellBorder) = hrmsAttendanceColors(code, selected = hasCode)
                                                        Box(
                                                            modifier = Modifier
                                                                .minimumInteractiveComponentSize()
                                                                .width(dayCellW)
                                                                .height(rowH)
                                                                .clickable {
                                                                    musterCellEdit = Triple(emp, iso, existingRec)
                                                                }
                                                                .padding(horizontal = 3.dp, vertical = 10.dp)
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(if (hasCode) cellBg else Color.Transparent)
                                                                .border(
                                                                    width = if (hasCode) 1.dp else 0.6.dp,
                                                                    color = if (hasCode) cellBorder else HrmsExecBorder,
                                                                    shape = RoundedCornerShape(6.dp)
                                                                ),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = code,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.Bold,
                                                                color = cellFg,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    } else {
                                                        MusterCell("-", dayCellW, HrmsExecSlate.copy(alpha = 0.45f))
                                                    }
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .width(122.dp)
                                                        .height(rowH)
                                                        .padding(horizontal = 4.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "P:${stats.presentDays} | A:${stats.absentDays}\nર:${stats.leaveDays} | WO:${stats.woDays}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = HrmsExecSlateDark,
                                                        textAlign = TextAlign.Center,
                                                        maxLines = 2
                                                    )
                                                }
                                                val billText = if (emp.staffType == StaffType.TEMPORARY.name && emp.dailyWageRate > 0.0) {
                                                    "₹${String.format(Locale.US, "%.0f", stats.estimatedWage(emp.dailyWageRate))}"
                                                } else "-"
                                                MusterCell(billText, 76.dp, HrmsExecPrimary, bold = true)
                                            }
                                            HorizontalDivider(color = HrmsExecBorder)
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Text(
                                text = "સત્તાવાર Excel અને Landscape A4 PDF એક્સપોર્ટમાં ગુજરાત વન વિભાગ હેડર, કુલ સરવાળો અને 'વનપાલશ્રીની સહી' બ્લોક સામેલ રહેશે.",
                                style = MaterialTheme.typography.bodySmall,
                                color = HrmsExecSlate,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                }
            }

            // === TAB 2: STAFF SERVICE BOOK DIRECTORY (FULL CRUD) ===
            2 -> {
                val filteredDir = remember(employees, staffSearchQuery, showInactive) {
                    employees.filter { emp ->
                        val matchesStatus = if (showInactive) true else emp.status == "ACTIVE"
                        val q = staffSearchQuery.trim().lowercase()
                        val matchesQuery = q.isBlank() ||
                            emp.name.lowercase().contains(q) ||
                            emp.effectiveDesignation().lowercase().contains(q) ||
                            emp.effectiveBeat().lowercase().contains(q) ||
                            emp.employeeCode.lowercase().contains(q) ||
                            emp.mobileNumber.contains(q)
                        matchesStatus && matchesQuery
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        OutlinedTextField(
                            value = staffSearchQuery,
                            onValueChange = { staffSearchQuery = it },
                            label = { Text("નામ, પોસ્ટ, બીટ કે બકલ ID થી શોધો") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = HrmsExecSlate) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = HrmsExecSurface,
                                unfocusedContainerColor = HrmsExecSurface,
                                focusedBorderColor = HrmsExecPrimary,
                                unfocusedBorderColor = HrmsExecBorder,
                                focusedLabelColor = HrmsExecPrimary,
                                unfocusedLabelColor = HrmsExecSlate
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("staff_search_input")
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = showInactive,
                                onClick = { showInactive = !showInactive },
                                label = { Text("નિષ્ક્રિય સ્ટાફ પણ બતાવો", fontWeight = FontWeight.Medium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = HrmsExecSurface,
                                    labelColor = HrmsExecSlate,
                                    selectedContainerColor = HrmsExecBorder,
                                    selectedLabelColor = HrmsExecSlateDark
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = showInactive,
                                    borderColor = HrmsExecBorder,
                                    selectedBorderColor = HrmsExecSlate.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            if (session.role.canManageStaff) {
                                Button(
                                    onClick = { showAddStaffDialog = true },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = HrmsExecPrimary,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("add_staff_directory_button")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("નવો સ્ટાફ", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    if (filteredDir.isEmpty()) {
                        item {
                            EmptyFieldState(
                                icon = Icons.Filled.Badge,
                                title = "કોઈ કર્મચારી રેકોર્ડ મળ્યો નથી",
                                subtitle = "નવો સ્ટાફ ઉમેરો અથવા શોધ ફિલ્ટર બદલો."
                            )
                        }
                    } else {
                        items(filteredDir, key = { it.id }) { emp ->
                            val isInactive = emp.status != "ACTIVE"
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, HrmsExecBorder),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isInactive) HrmsExecMetaBg else HrmsExecSurface
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { historyEmployee = emp }
                                    .testTag("staff_directory_card_${emp.id}")
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        StaffInitialsAvatar(employee = emp, size = 46.dp)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = emp.name + if (isInactive) " (નિષ્ક્રિય)" else "",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = HrmsExecSlateDark,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            PostBeatBadges(
                                                designation = emp.effectiveDesignation(),
                                                assignedBeat = emp.effectiveBeat(),
                                                staffType = emp.staffType
                                            )
                                        }
                                        DirectContactButtons(mobileNumber = emp.mobileNumber, compact = true)
                                    }

                                    // Clean single-line service dates preview (NO duty chips on main card)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(HrmsExecBg)
                                            .border(0.6.dp, HrmsExecBorder, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "જોડાયા: ${DateTimeHelper.displayDateOrDash(emp.joinDate)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HrmsExecSlate
                                        )
                                        Text(
                                            text = "નિવૃત્તિ: ${DateTimeHelper.displayDateOrDash(emp.retirementDate)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HrmsExecSlate
                                        )
                                    }

                                    // Uniform 3-Column Action Buttons: સર્વિસ બુક | ફેરફાર | કાઢો
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { historyEmployee = emp },
                                            border = BorderStroke(1.dp, HrmsExecBorder),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = HrmsExecSurface,
                                                contentColor = HrmsExecPrimary
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("સર્વિસ બુક", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                        }
                                        if (session.role.canManageStaff) {
                                            OutlinedButton(
                                                onClick = { editingEmployee = emp },
                                                border = BorderStroke(1.dp, HrmsExecBorder),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    containerColor = HrmsExecSurface,
                                                    contentColor = HrmsExecSlateDark
                                                ),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("ફેરફાર", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                            }
                                            OutlinedButton(
                                                onClick = { deletingEmployee = emp },
                                                border = BorderStroke(1.dp, HrmsExecRoseText.copy(alpha = 0.28f)),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    containerColor = HrmsExecRoseBg.copy(alpha = 0.45f),
                                                    contentColor = HrmsExecRoseText
                                                ),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("delete_staff_button_${emp.id}")
                                            ) {
                                                Icon(Icons.Filled.DeleteOutline, contentDescription = "કાઢો", modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("કાઢો", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = remember(selectedDate) {
            val parts = selectedDate.split("-")
            if (parts.size == 3) {
                Calendar.getInstance().apply {
                    clear()
                    set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt(), 12, 0, 0)
                }.timeInMillis
            } else System.currentTimeMillis()
        }
        val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        selectedDate = DateTimeHelper.formatMillisToIso(it)
                    }
                    showDatePicker = false
                }) { Text("પસંદ કરો", color = HrmsExecPrimary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("રદ કરો", color = HrmsExecSlate) }
            }
        ) {
            DatePicker(state = state)
        }
    }

    if (showAddStaffDialog) {
        EmployeeFormDialog(
            ownerUid = "",
            existing = null,
            onDismiss = { showAddStaffDialog = false },
            onSave = {
                onSaveEmployee(it)
                showAddStaffDialog = false
            }
        )
    }

    editingEmployee?.let { target ->
        EmployeeFormDialog(
            ownerUid = target.ownerUid,
            existing = target,
            onDismiss = { editingEmployee = null },
            onSave = {
                onSaveEmployee(it)
                editingEmployee = null
            }
        )
    }

    historyEmployee?.let { target ->
        val freshTarget = employees.firstOrNull { it.id == target.id } ?: target
        EmployeeServiceBookDialog(
            employee = freshTarget,
            attendance = attendance,
            selectedMonth = selectedMonth,
            canManageStaff = session.role.canManageStaff,
            officerName = session.displayName.ifBlank { session.role.gujaratiTitle },
            onShowMessage = onShowMessage,
            onEdit = {
                historyEmployee = null
                editingEmployee = freshTarget
            },
            onDismiss = { historyEmployee = null }
        )
    }

    // Safe Delete Confirmation Dialog
    deletingEmployee?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingEmployee = null },
            containerColor = HrmsExecSurface,
            shape = RoundedCornerShape(16.dp),
            icon = {
                Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = HrmsExecRoseText)
            },
            title = {
                Text(
                    text = "કર્મચારી કાઢી નાખો",
                    fontWeight = FontWeight.Bold,
                    color = HrmsExecSlateDark
                )
            },
            text = {
                Text(
                    text = "શું તમે ખરેખર આ કર્મચારીને કાઢી નાખવા માંગો છો?\n(${target.name})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = HrmsExecSlate
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        deletingEmployee = null
                        onDeleteEmployee(target)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HrmsExecRoseText,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_delete_staff_button")
                ) {
                    Text("હા, કાઢી નાખો", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deletingEmployee = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("રદ કરો", color = HrmsExecSlate)
                }
            }
        )
    }

    // Monthly Muster Roll Direct Cell Edit Dialog (Exact same 3×2 rule)
    musterCellEdit?.let { (emp, isoDate, existingRec) ->
        val currentCode = existingRec?.status.orEmpty()
        AlertDialog(
            onDismissRequest = { musterCellEdit = null },
            containerColor = HrmsExecSurface,
            shape = RoundedCornerShape(16.dp),
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = emp.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = HrmsExecSlateDark
                    )
                    Text(
                        text = "તારીખ: ${DateTimeHelper.formatDisplayDate(isoDate)} — હાજરી પસંદ કરો",
                        style = MaterialTheme.typography.labelMedium,
                        color = HrmsExecSlate
                    )
                }
            },
            text = {
                val rowsOfStatuses = listOf(
                    listOf(AttendanceStatus.P, AttendanceStatus.A, AttendanceStatus.CL),
                    listOf(AttendanceStatus.EL, AttendanceStatus.ML, AttendanceStatus.WO)
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowsOfStatuses.forEach { rowStatuses ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowStatuses.forEach { st ->
                                val isSel = currentCode == st.code
                                val (bg, fg, border) = hrmsAttendanceColors(st.code, isSel)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = bg,
                                    border = BorderStroke(
                                        width = if (isSel) 1.2.dp else 1.dp,
                                        color = border
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            val dutyToKeep = existingRec?.dutyAllocation?.ifBlank { emp.assignedDuty } ?: emp.assignedDuty
                                            val notesToKeep = existingRec?.notes.orEmpty()
                                            musterCellEdit = null
                                            runWithBackDateGuard(
                                                isoDate,
                                                "${emp.name} ની જૂની તારીખ (${DateTimeHelper.formatDisplayDate(isoDate)}) ની હાજરી '${st.gujaratiLabel}' કરવા માંગો છો?"
                                            ) {
                                                onMarkAttendance(emp, isoDate, st.code, dutyToKeep, notesToKeep)
                                            }
                                        }
                                        .testTag("muster_edit_${st.code}")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = st.chipLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            color = fg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { musterCellEdit = null }) {
                    Text("બંધ કરો", color = HrmsExecSlate)
                }
            }
        )
    }

    // Back-Date Confirmation Lock Dialog
    pendingBackDateAction?.let { (message, action) ->
        AlertDialog(
            onDismissRequest = { pendingBackDateAction = null },
            containerColor = HrmsExecSurface,
            shape = RoundedCornerShape(16.dp),
            icon = {
                Icon(Icons.Filled.LockClock, contentDescription = null, tint = HrmsExecGold)
            },
            title = {
                Text(
                    text = "જૂની તારીખમાં ફેરફાર",
                    fontWeight = FontWeight.Bold,
                    color = HrmsExecSlateDark
                )
            },
            text = {
                Text(text = message, style = MaterialTheme.typography.bodyMedium, color = HrmsExecSlate)
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingBackDateAction = null
                        action()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HrmsExecPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_backdate_button")
                ) {
                    Text("હા, ફેરફાર કરો", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingBackDateAction = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("રદ કરો", color = HrmsExecSlate)
                }
            }
        )
    }
}

@Composable
private fun SummaryMetricPill(label: String, count: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.10f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.18f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(count, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = accent)
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
        }
    }
}

@Composable
private fun MusterCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    color: Color,
    bold: Boolean = false,
    left: Boolean = false
) {
    Box(
        modifier = Modifier.width(width).padding(horizontal = if (left) 8.dp else 2.dp),
        contentAlignment = if (left) Alignment.CenterStart else Alignment.Center
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            textAlign = if (left) TextAlign.Start else TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun shiftDateByDays(isoDate: String, deltaDays: Int): String {
    return try {
        val parts = isoDate.split("-")
        val cal = Calendar.getInstance().apply {
            clear()
            set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt(), 12, 0, 0)
            add(Calendar.DAY_OF_MONTH, deltaDays)
        }
        DateTimeHelper.formatMillisToIso(cal.timeInMillis)
    } catch (_: Exception) {
        DateTimeHelper.todayIso()
    }
}
