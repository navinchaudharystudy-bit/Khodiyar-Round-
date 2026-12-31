package com.example.ui.staff

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AttendanceEntity
import com.example.data.local.EmployeeEntity
import com.example.data.preferences.OfficerSession
import com.example.ui.theme.NotoSansGujaratiFontFamily
import com.example.util.DateTimeHelper
import com.example.util.LocationHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

private enum class AttendanceViewTab { MY_ATTENDANCE, ADMIN_LIVE }

/**
 * Official Gujarat Forest Department • Karmyogi HRMS Attendance ('હાજરી પત્રક') screen.
 * Includes:
 *  - Unified HowToReg checkmark badge in header, bottom nav, and main card (bell icon removed)
 *  - Detailed Staff Profile sheet (name, designation, HRMS ID, mobile, posting, cadre, gender)
 *  - Unlimited Daily Multi Punch In / Out with live active hours & movement timeline
 *  - Real-time Firestore Live Admin tracking tab for Admin / Super Admin / Officer
 *  - Editable Leave Balance strip & GCS Leave Rules, 2002 monthly calendar
 */
@Composable
fun KarmyogiAttendanceScreen(
    session: OfficerSession,
    currentUserId: String,
    canViewLiveAdmin: Boolean,
    employees: List<EmployeeEntity>,
    attendance: List<AttendanceEntity>,
    onBack: () -> Unit,
    onMarkAttendance: (EmployeeEntity, String, String, String, String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userKey = remember(currentUserId, session.displayName) {
        (currentUserId.ifBlank { session.displayName.ifBlank { session.role.name } })
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]"), "_")
            .take(36)
    }
    val store = remember(context, userKey) { KarmyogiHrmsStore(context, userKey) }
    val todayIso = remember { DateTimeHelper.todayIso() }

    var profile by remember { mutableStateOf(store.loadProfile(session.displayName, session.assignedBeat)) }
    var balance by remember { mutableStateOf(store.loadBalance()) }
    var localEntries by remember { mutableStateOf(store.loadDayEntries()) }
    var todayPunches by remember { mutableStateOf(store.loadPunchesForDate(todayIso)) }

    var activeViewTab by remember { mutableStateOf(AttendanceViewTab.MY_ATTENDANCE) }
    var showProfileSheet by remember { mutableStateOf(false) }
    var showBalanceDialog by remember { mutableStateOf(false) }
    var pendingPunchType by remember { mutableStateOf<String?>(null) } // "IN" or "OUT"
    var leavePickerDateIso by remember { mutableStateOf<String?>(null) }
    var dayDetailDateIso by remember { mutableStateOf<String?>(null) }

    val todayCalendar = remember { Calendar.getInstance() }
    var displayedYear by remember { mutableIntStateOf(todayCalendar.get(Calendar.YEAR)) }
    var displayedMonth by remember { mutableIntStateOf(todayCalendar.get(Calendar.MONTH)) }

    // Ticker for live elapsed active hours while staff is punched IN
    var liveNowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lastPunch = todayPunches.maxByOrNull { it.timestampMillis }
    val todayEntry = localEntries[todayIso]
    val liveStatus: String = when {
        lastPunch != null -> lastPunch.type
        todayEntry?.statusCode == "WO" -> "WO"
        todayEntry != null && todayEntry.statusCode != "P" && todayEntry.statusCode != "OD" -> "LEAVE"
        else -> "OUT"
    }

    LaunchedEffect(liveStatus) {
        if (liveStatus == "IN") {
            while (true) {
                liveNowMillis = System.currentTimeMillis()
                delay(30_000L)
            }
        }
    }

    val totalActiveMinutes = remember(todayPunches, liveNowMillis, liveStatus) {
        computeTotalActiveMinutes(todayPunches, nowMillis = liveNowMillis, includeOpenSession = (liveStatus == "IN"))
    }

    // Match signed-in officer's EmployeeEntity to keep legacy Room/Firestore attendance synced
    val matchedEmployee = remember(employees, profile.fullName, session.displayName) {
        val cleanName = (profile.fullName.ifBlank { session.displayName }).trim().lowercase(Locale.ROOT)
        employees.firstOrNull { emp ->
            cleanName.isNotBlank() && emp.name.trim().lowercase(Locale.ROOT).contains(cleanName.take(6))
        } ?: employees.firstOrNull { it.status == "ACTIVE" }
    }

    val mergedEntries = remember(attendance, localEntries, matchedEmployee) {
        val map = mutableMapOf<String, KarmyogiDayEntry>()
        val empId = matchedEmployee?.id
        attendance
            .filter { empId == null || it.employeeId == empId }
            .sortedBy { it.updatedAtMillis }
            .forEach { rec ->
                val code = rec.status.uppercase(Locale.ROOT)
                map[rec.date] = KarmyogiDayEntry(
                    dateIso = rec.date,
                    statusCode = code,
                    labelGu = statusDisplayLabelGu(code),
                    notes = rec.notes
                )
            }
        localEntries.forEach { (d, e) -> map[d] = e }
        map
    }

    fun syncLiveToCloud(
        status: String,
        leaveLabel: String = "",
        punches: List<KarmyogiPunchEvent> = todayPunches,
        prof: KarmyogiProfile = profile
    ) {
        KarmyogiLiveSyncRepository.pushTodayStatus(
            context = context,
            ownerUid = currentUserId,
            dateIso = todayIso,
            profile = prof,
            currentStatus = status,
            leaveLabel = leaveLabel,
            punches = punches
        )
    }

    fun refundIfNeeded(previous: KarmyogiDayEntry?) {
        if (previous == null || previous.deductedAmount <= 0 || previous.deductedBucket.isBlank()) return
        val updated = when (previous.deductedBucket) {
            "CL" -> balance.copy(cl = balance.cl + previous.deductedAmount)
            "RH" -> balance.copy(rh = balance.rh + previous.deductedAmount)
            "EL" -> balance.copy(el = balance.el + previous.deductedAmount)
            "HPL" -> balance.copy(hpl = balance.hpl + previous.deductedAmount)
            else -> balance
        }
        balance = updated
        store.saveBalance(updated)
    }

    fun recordPunch(punchType: String, reason: String) {
        val nowMillis = System.currentTimeMillis()
        val timeNow = DateTimeHelper.currentTime()
        val defaultGps = if (LocationHelper.hasLocationPermission(context)) "GPS ચકાસણી થઈ રહી છે..." else "લોકેશન પરવાનગી વગર"
        val newEvent = KarmyogiPunchEvent(
            type = punchType,
            timestampMillis = nowMillis,
            timeDisplay = timeNow,
            gpsSummary = defaultGps,
            reason = reason
        )
        val updatedPunches = todayPunches + newEvent
        todayPunches = updatedPunches
        store.savePunchesForDate(todayIso, updatedPunches)
        liveNowMillis = nowMillis

        // Ensure today's calendar entry reflects Present (P)
        val prev = localEntries[todayIso]
        if (prev != null && prev.statusCode != "P") {
            refundIfNeeded(prev)
        }
        val dayEntry = KarmyogiDayEntry(
            dateIso = todayIso,
            statusCode = "P",
            labelGu = "હાજર (Present)",
            timestampDisplay = timeNow,
            notes = reason,
            gpsSummary = defaultGps
        )
        val nextMap = localEntries.toMutableMap().apply { put(todayIso, dayEntry) }
        localEntries = nextMap
        store.saveDayEntries(nextMap)

        matchedEmployee?.let { emp ->
            onMarkAttendance(
                emp,
                todayIso,
                "P",
                emp.assignedDuty.ifBlank { "બીટ ફરજ" },
                "${if (punchType == "IN") "Punch IN" else "Punch OUT"} ($timeNow)${if (reason.isNotBlank()) " • $reason" else ""}"
            )
        }
        syncLiveToCloud(status = punchType, punches = updatedPunches)
        onShowMessage(
            if (punchType == "IN") "પ્રવેશ (IN) નોંધાયો • $timeNow"
            else "નિર્ગમન (OUT) નોંધાયું • $timeNow"
        )

        // Non-blocking real GPS attachment & cloud re-sync
        if (LocationHelper.hasLocationPermission(context)) {
            scope.launch {
                val coord = LocationHelper.getCurrentLocation(context)
                if (coord != null) {
                    val latStr = String.format(Locale.US, "%.4f", coord.latitude)
                    val lngStr = String.format(Locale.US, "%.4f", coord.longitude)
                    val gpsStr = "GPS: $latStr, $lngStr"
                    val enrichedList = todayPunches.map { ev ->
                        if (ev.id == newEvent.id) ev.copy(latitude = coord.latitude, longitude = coord.longitude, gpsSummary = gpsStr)
                        else ev
                    }
                    todayPunches = enrichedList
                    store.savePunchesForDate(todayIso, enrichedList)
                    localEntries[todayIso]?.let { curr ->
                        if (curr.statusCode == "P") {
                            val nextEntries = localEntries.toMutableMap().apply { put(todayIso, curr.copy(gpsSummary = gpsStr)) }
                            localEntries = nextEntries
                            store.saveDayEntries(nextEntries)
                        }
                    }
                    syncLiveToCloud(status = punchType, punches = enrichedList)
                }
            }
        }
    }

    fun applyPresentCalendar(targetDateIso: String) {
        if (targetDateIso == todayIso) {
            recordPunch("IN", "દૈનિક હાજરી")
            return
        }
        val prev = localEntries[targetDateIso]
        refundIfNeeded(prev)
        val entry = KarmyogiDayEntry(
            dateIso = targetDateIso,
            statusCode = "P",
            labelGu = "હાજર (Present)",
            timestampDisplay = DateTimeHelper.currentTime(),
            notes = "કર્મયોગી HRMS હાજરી"
        )
        val next = localEntries.toMutableMap().apply { put(targetDateIso, entry) }
        localEntries = next
        store.saveDayEntries(next)
        matchedEmployee?.let { emp ->
            onMarkAttendance(emp, targetDateIso, "P", emp.assignedDuty.ifBlank { "બીટ ફરજ" }, "હાજર")
        }
        onShowMessage("હાજરી નોંધાઈ ગઈ.")
    }

    fun applyLeave(targetDateIso: String, option: KarmyogiLeaveOption, notes: String) {
        val prev = localEntries[targetDateIso]
        refundIfNeeded(prev)

        var bucketName = ""
        var deductedUnits = 0
        if (option.balanceBucket != KarmyogiBalanceBucket.NONE) {
            deductedUnits = option.deductUnits
            val updatedBal = when (option.balanceBucket) {
                KarmyogiBalanceBucket.CL -> { bucketName = "CL"; balance.copy(cl = (balance.cl - deductedUnits).coerceAtLeast(0)) }
                KarmyogiBalanceBucket.RH -> { bucketName = "RH"; balance.copy(rh = (balance.rh - deductedUnits).coerceAtLeast(0)) }
                KarmyogiBalanceBucket.EL -> { bucketName = "EL"; balance.copy(el = (balance.el - deductedUnits).coerceAtLeast(0)) }
                KarmyogiBalanceBucket.HPL -> { bucketName = "HPL"; balance.copy(hpl = (balance.hpl - deductedUnits).coerceAtLeast(0)) }
                KarmyogiBalanceBucket.NONE -> balance
            }
            balance = updatedBal
            store.saveBalance(updatedBal)
        }

        val timeNow = DateTimeHelper.currentTime()
        val entry = KarmyogiDayEntry(
            dateIso = targetDateIso,
            statusCode = option.shortCode,
            labelGu = option.titleGu,
            timestampDisplay = timeNow,
            notes = notes,
            deductedBucket = bucketName,
            deductedAmount = deductedUnits
        )
        val next = localEntries.toMutableMap().apply { put(targetDateIso, entry) }
        localEntries = next
        store.saveDayEntries(next)

        if (targetDateIso == todayIso) {
            syncLiveToCloud(status = "LEAVE", leaveLabel = option.shortCode)
        }
        matchedEmployee?.let { emp ->
            val backendCode = if (option.code == "OD") "OD" else "L"
            onMarkAttendance(emp, targetDateIso, backendCode, emp.assignedDuty, "${option.titleGu}${if (notes.isNotBlank()) " — $notes" else ""}")
        }
        onShowMessage(
            if (option.deductUnits == 2 && bucketName == "HPL") "${option.shortCode} નોંધાઈ ગઈ (2× HPL આપમેળે કપાયા)."
            else "${option.shortCode} રજા નોંધાઈ ગઈ."
        )
    }

    fun applyWeeklyOff(targetDateIso: String) {
        val prev = localEntries[targetDateIso]
        refundIfNeeded(prev)
        val entry = KarmyogiDayEntry(
            dateIso = targetDateIso,
            statusCode = "WO",
            labelGu = "સાપ્તાહિક રજા (WO)",
            timestampDisplay = DateTimeHelper.currentTime()
        )
        val next = localEntries.toMutableMap().apply { put(targetDateIso, entry) }
        localEntries = next
        store.saveDayEntries(next)
        if (targetDateIso == todayIso) {
            syncLiveToCloud(status = "WO", leaveLabel = "WO")
        }
        matchedEmployee?.let { emp ->
            onMarkAttendance(emp, targetDateIso, "WO", emp.assignedDuty, "સાપ્તાહિક રજા (WO)")
        }
        onShowMessage("સાપ્તાહિક રજા (WO) નોંધાઈ ગઈ.")
    }

    fun clearDayEntry(targetDateIso: String) {
        val prev = localEntries[targetDateIso]
        refundIfNeeded(prev)
        val next = localEntries.toMutableMap().apply { remove(targetDateIso) }
        localEntries = next
        store.saveDayEntries(next)
        if (targetDateIso == todayIso) {
            todayPunches = emptyList()
            store.savePunchesForDate(todayIso, emptyList())
        }
        onShowMessage("આ દિવસની સ્થાનિક નોંધ હટાવી દેવામાં આવી.")
    }

    // Bottom Sheets & Dialogs
    if (showProfileSheet) {
        KarmyogiProfileSheet(
            currentProfile = profile,
            onSave = { updated ->
                profile = updated
                store.saveProfile(updated)
                showProfileSheet = false
                if (todayPunches.isNotEmpty() || todayEntry != null) {
                    syncLiveToCloud(
                        status = liveStatus,
                        leaveLabel = if (liveStatus == "LEAVE") todayEntry?.statusCode.orEmpty() else "",
                        prof = updated
                    )
                }
                onShowMessage("પ્રોફાઈલ સેવ થઈ ગઈ.")
            },
            onDismiss = { showProfileSheet = false }
        )
    }

    pendingPunchType?.let { pType ->
        KarmyogiPunchNoteSheet(
            punchType = pType,
            onConfirm = { reason ->
                pendingPunchType = null
                recordPunch(pType, reason)
            },
            onDismiss = { pendingPunchType = null }
        )
    }

    if (showBalanceDialog) {
        KarmyogiLeaveBalanceEditDialog(
            balance = balance,
            onSave = { updated ->
                balance = updated
                store.saveBalance(updated)
                showBalanceDialog = false
                onShowMessage("રજા ખાતું અપડેટ થઈ ગયું.")
            },
            onDismiss = { showBalanceDialog = false }
        )
    }

    leavePickerDateIso?.let { dateIso ->
        KarmyogiLeaveBottomSheet(
            dateIso = dateIso,
            profile = profile,
            balance = balance,
            allEntries = mergedEntries,
            onConfirmLeave = { opt, note ->
                leavePickerDateIso = null
                applyLeave(dateIso, opt, note)
            },
            onOpenProfile = {
                leavePickerDateIso = null
                showProfileSheet = true
            },
            onDismiss = { leavePickerDateIso = null }
        )
    }

    dayDetailDateIso?.let { dateIso ->
        KarmyogiDayDetailSheet(
            dateIso = dateIso,
            existingEntry = mergedEntries[dateIso],
            onMarkPresent = {
                dayDetailDateIso = null
                applyPresentCalendar(dateIso)
            },
            onOpenLeavePicker = {
                dayDetailDateIso = null
                leavePickerDateIso = dateIso
            },
            onMarkWeeklyOff = {
                dayDetailDateIso = null
                applyWeeklyOff(dateIso)
            },
            onClearDay = {
                dayDetailDateIso = null
                clearDayEntry(dateIso)
            },
            onDismiss = { dayDetailDateIso = null }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KarmyogiWarmIvory)
    ) {
        // ─── 1. Compact Official Header (Unified HowToReg icon, NO Bell) ────
        Surface(
            color = KarmyogiCardWhite,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 2.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("karmyogi_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "પાછા જાઓ",
                            tint = KarmyogiForestGreen
                        )
                    }

                    // Unified person-with-checkmark icon (matches bottom nav bar)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(KarmyogiForestGreen)
                            .border(1.5.dp, KarmyogiHeritageGold, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.HowToReg,
                            contentDescription = "હાજરી પત્રક",
                            tint = KarmyogiHeritageGold,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.width(9.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "હાજરી પત્રક",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.5.sp,
                            color = KarmyogiForestGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "ગુજરાત વન વિભાગ • કર્મયોગી HRMS",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 10.5.sp,
                            color = KarmyogiTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // ONLY ⚙️ પ્રોફાઈલ button on the right (Notification bell removed)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showProfileSheet = true }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("karmyogi_profile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "પ્રોફાઈલ",
                            tint = KarmyogiForestGreen,
                            modifier = Modifier.size(21.dp)
                        )
                        Text(
                            text = "પ્રોફાઈલ",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KarmyogiForestGreen,
                            maxLines = 1
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.8.dp)
                        .background(KarmyogiHeritageGold)
                )
            }
        }

        // ─── 2. Role-Gated Switch (ONLY Admin / Super Admin / Officer) ──────
        if (canViewLiveAdmin) {
            Surface(color = KarmyogiCardWhite, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val myActive = activeViewTab == AttendanceViewTab.MY_ATTENDANCE
                    val liveActive = activeViewTab == AttendanceViewTab.ADMIN_LIVE

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (myActive) KarmyogiForestGreen else KarmyogiWarmIvory,
                        border = BorderStroke(1.dp, if (myActive) KarmyogiForestGreen else KarmyogiBorder),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { activeViewTab = AttendanceViewTab.MY_ATTENDANCE }
                            .testTag("karmyogi_tab_my_attendance")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(
                                text = "મારી હાજરી",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (myActive) Color.White else KarmyogiForestGreen
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (liveActive) KarmyogiForestGreen else KarmyogiWarmIvory,
                        border = BorderStroke(1.dp, if (liveActive) KarmyogiForestGreen else KarmyogiHeritageGold),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { activeViewTab = AttendanceViewTab.ADMIN_LIVE }
                            .testTag("karmyogi_tab_admin_live")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(
                                text = "સ્ટાફ લાઈવ (Admin)",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = if (liveActive) Color.White else KarmyogiForestGreen
                            )
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 0.8.dp, color = KarmyogiBorder)
        }

        // ─── 3. Main Content: My Attendance OR Admin Live Tracking ───────────
        if (activeViewTab == AttendanceViewTab.ADMIN_LIVE && canViewLiveAdmin) {
            KarmyogiAdminLiveView(todayIso = todayIso, modifier = Modifier.weight(1f))
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Date & Live Status Banner
                val (bannerLabel, bannerBg, bannerColor) = when (liveStatus) {
                    "IN" -> Triple("ફરજ પર (IN)", KarmyogiStatusGreenBg, KarmyogiStatusGreen)
                    "LEAVE" -> Triple("રજા પર", Color(0xFFFFF8E6), KarmyogiHeritageGold)
                    "WO" -> Triple("સાપ્તાહિક રજા", KarmyogiWarmIvory, KarmyogiTextMuted)
                    else -> Triple("બહાર (OUT)", KarmyogiRustRedBg, KarmyogiRustRed)
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = KarmyogiCardWhite,
                    border = BorderStroke(1.dp, KarmyogiBorder),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.CalendarToday, contentDescription = null, tint = KarmyogiHeritageGold, modifier = Modifier.size(17.dp))
                            Text(
                                text = formatGujaratiFullDate(todayIso),
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = KarmyogiTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(shape = RoundedCornerShape(50), color = bannerBg) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(bannerColor))
                                Text(
                                    text = bannerLabel,
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = bannerColor
                                )
                            }
                        }
                    }
                }

                // Prominent Multi Punch In / Out Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = KarmyogiCardWhite,
                    border = BorderStroke(1.dp, KarmyogiBorder),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(modifier = Modifier.fillMaxWidth().height(3.5.dp).background(KarmyogiHeritageGold))
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.HowToReg,
                                        contentDescription = null,
                                        tint = KarmyogiForestGreen,
                                        modifier = Modifier.size(21.dp)
                                    )
                                    Text(
                                        text = "આજની દૈનિક હાજરી",
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = KarmyogiForestGreen
                                    )
                                }
                                Text(
                                    text = "${profile.cadre.labelGu} • ${profile.gender.labelGu}",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontSize = 11.sp,
                                    color = KarmyogiTextMuted
                                )
                            }

                            // Live Status & Total Active Hours Bar
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = KarmyogiWarmIvory,
                                border = BorderStroke(0.8.dp, KarmyogiBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(
                                            text = "હાલનું સ્ટેટસ",
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontSize = 10.5.sp,
                                            color = KarmyogiTextMuted
                                        )
                                        Text(
                                            text = bannerLabel,
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = bannerColor
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "કુલ કામના કલાકો",
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontSize = 10.5.sp,
                                            color = KarmyogiTextMuted
                                        )
                                        Text(
                                            text = formatDurationGu(totalActiveMinutes),
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = KarmyogiForestGreen
                                        )
                                    }
                                }
                            }

                            // Two large Punch In / Punch Out Buttons (Unlimited daily)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // 1. ✓ પ્રવેશ નોંધો (Punch In) — Forest Green (#1B4332)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = KarmyogiForestGreen,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 66.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { pendingPunchType = "IN" }
                                        .testTag("karmyogi_punch_in_btn")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Filled.Check, contentDescription = "Punch In", tint = Color.White, modifier = Modifier.size(20.dp))
                                        Text(
                                            text = "✓ પ્રવેશ નોંધો",
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = Color.White,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "(Punch In)",
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontSize = 10.5.sp,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                    }
                                }

                                // 2. → નિર્ગમન નોંધો (Punch Out) — Official Dark Rust/Red (#8C2D19)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = KarmyogiRustRed,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 66.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { pendingPunchType = "OUT" }
                                        .testTag("karmyogi_punch_out_btn")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Punch Out", tint = Color.White, modifier = Modifier.size(20.dp))
                                        Text(
                                            text = "→ નિર્ગમન નોંધો",
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            color = Color.White,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "(Punch Out)",
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontSize = 10.5.sp,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }

                            // Compact Leave Option Button
                            OutlinedButton(
                                onClick = { leavePickerDateIso = todayIso },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.2.dp, KarmyogiHeritageGold),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 46.dp)
                                    .testTag("karmyogi_leave_btn")
                            ) {
                                Icon(Icons.Outlined.DateRange, contentDescription = null, tint = KarmyogiHeritageGold, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "રજા પર છું (Leave) • GCS Rules 2002",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = KarmyogiForestGreen
                                )
                            }
                        }
                    }
                }

                // Daily Movement Log (Chronological Timeline)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = KarmyogiCardWhite,
                    border = BorderStroke(1.dp, KarmyogiBorder),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.HowToReg, contentDescription = null, tint = KarmyogiForestGreen, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "આજનો આવ-જાવ લોગ (${todayPunches.size})",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = KarmyogiForestGreen
                                )
                            }
                            if (todayPunches.isNotEmpty()) {
                                Text(
                                    text = formatDurationGu(totalActiveMinutes),
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.5.sp,
                                    color = KarmyogiHeritageGold
                                )
                            }
                        }

                        if (todayPunches.isEmpty()) {
                            Text(
                                text = "દિવસમાં ગમે તેટલી વાર પ્રવેશ (In) / નિર્ગમન (Out) નોંધો — દરેક સમય અને GPS અહીં દેખાશે.",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 12.sp,
                                color = KarmyogiTextMuted
                            )
                        } else {
                            todayPunches.forEach { ev ->
                                KarmyogiMovementTimelineRow(ev)
                            }
                        }
                    }
                }

                // Compact Leave Balance Strip
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = KarmyogiCardWhite,
                    border = BorderStroke(1.dp, KarmyogiBorder),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "રજા ખાતું (Leave Balance)",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = KarmyogiForestGreen
                            )
                            Text(
                                text = "સુધારો",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp,
                                color = KarmyogiHeritageGold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showBalanceDialog = true }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LeaveBalanceMiniBox("CL", balance.cl, KarmyogiHeritageGold, Modifier.weight(1f)) { showBalanceDialog = true }
                            LeaveBalanceMiniBox("RH", balance.rh, KarmyogiAmber, Modifier.weight(1f)) { showBalanceDialog = true }
                            LeaveBalanceMiniBox("EL", balance.el, KarmyogiBlue, Modifier.weight(1f)) { showBalanceDialog = true }
                            LeaveBalanceMiniBox("HPL", balance.hpl, KarmyogiTeal, Modifier.weight(1f)) { showBalanceDialog = true }
                        }
                    }
                }

                // Monthly Calendar Card
                KarmyogiMonthlyCalendarCard(
                    year = displayedYear,
                    monthZeroBased = displayedMonth,
                    todayIso = todayIso,
                    entries = mergedEntries,
                    onPrevMonth = {
                        if (displayedMonth == 0) { displayedMonth = 11; displayedYear -= 1 } else displayedMonth -= 1
                    },
                    onNextMonth = {
                        if (displayedMonth == 11) { displayedMonth = 0; displayedYear += 1 } else displayedMonth += 1
                    },
                    onDateClick = { dayDetailDateIso = it }
                )

                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
fun KarmyogiMovementTimelineRow(event: KarmyogiPunchEvent) {
    val isIn = event.type.equals("IN", ignoreCase = true)
    val accent = if (isIn) KarmyogiStatusGreen else KarmyogiRustRed
    val bg = if (isIn) KarmyogiStatusGreenBg else KarmyogiRustRedBg

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = KarmyogiWarmIvory,
        border = BorderStroke(0.8.dp, KarmyogiBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier.size(28.dp).clip(CircleShape).background(bg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isIn) Icons.Filled.Check else Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = if (isIn) "IN" else "OUT",
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isIn) "પ્રવેશ (IN)" else "નિર્ગમન (OUT)",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = accent
                    )
                    if (event.reason.isNotBlank()) {
                        Text(
                            text = "• ${event.reason}",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 11.5.sp,
                            color = KarmyogiTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (event.gpsSummary.isNotBlank()) {
                    Text(
                        text = event.gpsSummary,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 10.5.sp,
                        color = KarmyogiTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = event.timeDisplay,
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = KarmyogiForestGreen
            )
        }
    }
}

@Composable
private fun LeaveBalanceMiniBox(
    label: String,
    value: Int,
    dotColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = KarmyogiWarmIvory,
        border = BorderStroke(0.8.dp, KarmyogiBorder),
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("karmyogi_bal_${label.lowercase()}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                Text(text = label, fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = KarmyogiTextMuted)
            }
            Text(text = value.toString(), fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = KarmyogiTextPrimary)
        }
    }
}

@Composable
private fun KarmyogiMonthlyCalendarCard(
    year: Int,
    monthZeroBased: Int,
    todayIso: String,
    entries: Map<String, KarmyogiDayEntry>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDateClick: (String) -> Unit
) {
    val weekdaysGu = listOf("સોમ", "મંગળ", "બુધ", "ગુરુ", "શુક્ર", "શનિ", "રવિ")
    val cal = remember(year, monthZeroBased) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year); set(Calendar.MONTH, monthZeroBased); set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDayOffset = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
    val weeksCount = (firstDayOffset + daysInMonth + 6) / 7

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = KarmyogiCardWhite,
        border = BorderStroke(1.dp, KarmyogiBorder),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(onClick = onPrevMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "ગયા મહિને", tint = KarmyogiForestGreen)
                }
                Text(text = "${gujaratiMonthName(monthZeroBased)} $year", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = KarmyogiForestGreen)
                IconButton(onClick = onNextMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "આગળના મહિને", tint = KarmyogiForestGreen)
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdaysGu.forEachIndexed { idx, wd ->
                    Text(
                        text = wd,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (idx == 6) KarmyogiRed.copy(alpha = 0.85f) else KarmyogiTextMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (week in 0 until weeksCount) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (dow in 0 until 7) {
                            val dayNum = (week * 7 + dow) - firstDayOffset + 1
                            if (dayNum < 1 || dayNum > daysInMonth) {
                                Spacer(modifier = Modifier.weight(1f).height(44.dp))
                            } else {
                                val iso = String.format(Locale.US, "%04d-%02d-%02d", year, monthZeroBased + 1, dayNum)
                                val isToday = iso == todayIso
                                val entry = entries[iso]
                                Box(
                                    modifier = Modifier.weight(1f).height(44.dp).clip(CircleShape).clickable { onDateClick(iso) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier.size(36.dp).clip(CircleShape)
                                            .then(if (isToday) Modifier.border(1.8.dp, KarmyogiForestGreen, CircleShape) else Modifier),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                            Text(
                                                text = dayNum.toString(),
                                                fontFamily = NotoSansGujaratiFontFamily,
                                                fontSize = 12.5.sp,
                                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                                color = when {
                                                    isToday -> KarmyogiForestGreen
                                                    dow == 6 -> KarmyogiRed.copy(alpha = 0.85f)
                                                    else -> KarmyogiTextPrimary
                                                }
                                            )
                                            if (entry != null) {
                                                Box(modifier = Modifier.padding(top = 2.dp).size(5.5.dp).clip(CircleShape).background(statusDotColor(entry.statusCode)))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 0.8.dp, color = KarmyogiBorder)
            Row(modifier = Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                CalendarLegendItem("P (હાજર)", KarmyogiStatusGreen)
                CalendarLegendItem("CL", KarmyogiHeritageGold)
                CalendarLegendItem("RH", KarmyogiAmber)
                CalendarLegendItem("EL", KarmyogiBlue)
                CalendarLegendItem("LWP", KarmyogiRustRed)
            }
        }
    }
}

@Composable
private fun CalendarLegendItem(label: String, dotColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
        Text(text = label, fontFamily = NotoSansGujaratiFontFamily, fontSize = 10.5.sp, color = KarmyogiTextMuted)
    }
}
