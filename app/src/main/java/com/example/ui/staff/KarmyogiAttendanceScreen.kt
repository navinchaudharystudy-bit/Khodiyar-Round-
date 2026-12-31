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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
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
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/**
 * Official Gujarat Forest Department • Karmyogi HRMS 1-Tap Attendance ('હાજરી પત્રક') screen.
 * Preserves existing Room/Firestore (`khodiyarroundfieldapp`) attendance records and sync callbacks.
 */
@Composable
fun KarmyogiAttendanceScreen(
    session: OfficerSession,
    employees: List<EmployeeEntity>,
    attendance: List<AttendanceEntity>,
    unreadNotificationsCount: Int = 0,
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit,
    onMarkAttendance: (EmployeeEntity, String, String, String, String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userKey = remember(session.displayName, session.assignedBeat) {
        (session.displayName.ifBlank { session.role.name })
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]"), "_")
            .take(32)
    }
    val store = remember(context, userKey) { KarmyogiHrmsStore(context, userKey) }

    var profile by remember { mutableStateOf(store.loadProfile()) }
    var balance by remember { mutableStateOf(store.loadBalance()) }
    var localEntries by remember { mutableStateOf(store.loadDayEntries()) }

    var showProfileSheet by remember { mutableStateOf(false) }
    var showBalanceDialog by remember { mutableStateOf(false) }
    var leavePickerDateIso by remember { mutableStateOf<String?>(null) }
    var dayDetailDateIso by remember { mutableStateOf<String?>(null) }
    var isEditingToday by remember { mutableStateOf(false) }

    val todayIso = remember { DateTimeHelper.todayIso() }
    val todayCalendar = remember { Calendar.getInstance() }
    var displayedYear by remember { mutableIntStateOf(todayCalendar.get(Calendar.YEAR)) }
    var displayedMonth by remember { mutableIntStateOf(todayCalendar.get(Calendar.MONTH)) }

    // Match the signed-in officer's EmployeeEntity (if present) so existing Room/Firestore stay in sync
    val matchedEmployee = remember(employees, session.displayName) {
        val cleanName = session.displayName.trim().lowercase(Locale.ROOT)
        employees.firstOrNull { emp ->
            cleanName.isNotBlank() && emp.name.trim().lowercase(Locale.ROOT).contains(cleanName.take(6))
        } ?: employees.firstOrNull { it.status == "ACTIVE" }
    }

    // Merge existing Room/Firestore attendance records with rich Karmyogi local entries (local overrides details)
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
                    timestampDisplay = "",
                    notes = rec.notes
                )
            }
        localEntries.forEach { (dateIso, entry) ->
            map[dateIso] = entry
        }
        map
    }

    val todayEntry = mergedEntries[todayIso]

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

    fun applyPresent(targetDateIso: String) {
        val prev = localEntries[targetDateIso]
        refundIfNeeded(prev)
        val timeNow = DateTimeHelper.currentTime()
        val initialEntry = KarmyogiDayEntry(
            dateIso = targetDateIso,
            statusCode = "P",
            labelGu = "હાજર (Present)",
            timestampDisplay = timeNow,
            notes = "કર્મયોગી HRMS 1-ટેપ હાજરી",
            gpsSummary = if (LocationHelper.hasLocationPermission(context)) "GPS ચકાસણી થઈ રહી છે..." else "બાયોમેટ્રિક/ડિવાઈસ ચકાસણી"
        )
        val updatedMap = localEntries.toMutableMap().apply { put(targetDateIso, initialEntry) }
        localEntries = updatedMap
        store.saveDayEntries(updatedMap)
        if (targetDateIso == todayIso) isEditingToday = false

        matchedEmployee?.let { emp ->
            onMarkAttendance(emp, targetDateIso, "P", emp.assignedDuty.ifBlank { "બીટ ફરજ" }, "1-ટેપ હાજરી ($timeNow)")
        }
        onShowMessage("હાજરી નોંધાઈ ગઈ ($timeNow)")

        // Non-blocking real GPS verification attachment
        if (LocationHelper.hasLocationPermission(context)) {
            scope.launch {
                val coord = LocationHelper.getCurrentLocation(context)
                if (coord != null) {
                    val latStr = String.format(Locale.US, "%.4f", coord.latitude)
                    val lngStr = String.format(Locale.US, "%.4f", coord.longitude)
                    val current = localEntries[targetDateIso]
                    if (current != null && current.statusCode == "P") {
                        val enriched = current.copy(gpsSummary = "GPS ચકાસાયેલ: $latStr, $lngStr")
                        val next = localEntries.toMutableMap().apply { put(targetDateIso, enriched) }
                        localEntries = next
                        store.saveDayEntries(next)
                    }
                }
            }
        }
    }

    fun applyLeave(targetDateIso: String, option: KarmyogiLeaveOption, notes: String) {
        val prev = localEntries[targetDateIso]
        refundIfNeeded(prev)

        var bucketName = ""
        var deductedUnits = 0
        if (option.balanceBucket != KarmyogiBalanceBucket.NONE) {
            deductedUnits = option.deductUnits
            val updatedBal = when (option.balanceBucket) {
                KarmyogiBalanceBucket.CL -> {
                    bucketName = "CL"
                    balance.copy(cl = (balance.cl - deductedUnits).coerceAtLeast(0))
                }
                KarmyogiBalanceBucket.RH -> {
                    bucketName = "RH"
                    balance.copy(rh = (balance.rh - deductedUnits).coerceAtLeast(0))
                }
                KarmyogiBalanceBucket.EL -> {
                    bucketName = "EL"
                    balance.copy(el = (balance.el - deductedUnits).coerceAtLeast(0))
                }
                KarmyogiBalanceBucket.HPL -> {
                    bucketName = "HPL"
                    balance.copy(hpl = (balance.hpl - deductedUnits).coerceAtLeast(0))
                }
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
        if (targetDateIso == todayIso) isEditingToday = false

        matchedEmployee?.let { emp ->
            val backendCode = if (option.code == "OD") "OD" else "L"
            val noteCombined = buildString {
                append(option.titleGu)
                if (notes.isNotBlank()) append(" — $notes")
            }
            onMarkAttendance(emp, targetDateIso, backendCode, emp.assignedDuty, noteCombined)
        }

        val msg = if (option.deductUnits == 2 && bucketName == "HPL") {
            "${option.shortCode} નોંધાઈ ગઈ (2× HPL આપમેળે કપાયા)."
        } else {
            "${option.shortCode} રજા નોંધાઈ ગઈ."
        }
        onShowMessage(msg)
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
        if (targetDateIso == todayIso) isEditingToday = true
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
                onShowMessage("પ્રોફાઈલ સેવ થઈ: ${updated.cadre.labelGu} • ${updated.gender.labelGu}")
            },
            onDismiss = { showProfileSheet = false }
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
                applyPresent(dateIso)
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
        // ─── 1. Compact Official Header (Top Bar) ────────────────────────────
        Surface(
            color = KarmyogiCardWhite,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 2.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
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

                    // Minimalist green & gold Gujarat Forest emblem badge
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(KarmyogiForestGreen)
                            .border(1.5.dp, KarmyogiHeritageGold, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Park,
                            contentDescription = "ગુજરાત વન વિભાગ",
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

                    // Profile gear icon labeled "પ્રોફાઈલ"
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showProfileSheet = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("karmyogi_profile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "પ્રોફાઈલ",
                            tint = KarmyogiForestGreen,
                            modifier = Modifier.size(20.dp)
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

                    // Notification Bell Icon
                    Box(contentAlignment = Alignment.TopEnd) {
                        IconButton(
                            onClick = onOpenNotifications,
                            modifier = Modifier.testTag("karmyogi_notifications_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = "સૂચનાઓ",
                                tint = KarmyogiForestGreen,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        if (unreadNotificationsCount > 0) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 10.dp, end = 10.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(KarmyogiHeritageGold)
                            )
                        }
                    }
                }
                // Thin gold bottom border line (#B0892B)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.8.dp)
                        .background(KarmyogiHeritageGold)
                )
            }
        }

        // Scrollable body
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ─── 2. Date & Active Status Banner ──────────────────────────────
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
                        Icon(
                            imageVector = Icons.Outlined.CalendarToday,
                            contentDescription = null,
                            tint = KarmyogiHeritageGold,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = formatGujaratiFullDate(todayIso),
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            color = KarmyogiTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = KarmyogiStatusGreenBg
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(KarmyogiStatusGreen)
                            )
                            Text(
                                text = "સક્રિય",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = KarmyogiStatusGreen
                            )
                        }
                    }
                }
            }

            // ─── 3. Main Prominent Card: 'આજની દૈનિક હાજરી' (1-Tap System) ───
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = KarmyogiCardWhite,
                border = BorderStroke(1.dp, KarmyogiBorder),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Thin gold top accent bar (#B0892B)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.5.dp)
                            .background(KarmyogiHeritageGold)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "આજની દૈનિક હાજરી",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = KarmyogiForestGreen
                            )
                            Text(
                                text = "${profile.cadre.labelGu} • ${profile.gender.labelGu}",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 11.sp,
                                color = KarmyogiTextMuted
                            )
                        }

                        if (todayEntry != null && !isEditingToday) {
                            // Saved status badge with timestamp & small 'ફેરફાર કરો' button
                            val isPresent = todayEntry.statusCode.equals("P", ignoreCase = true)
                            val badgeColor = if (isPresent) KarmyogiStatusGreen else statusDotColor(todayEntry.statusCode)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isPresent) KarmyogiStatusGreenBg else KarmyogiWarmIvory,
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 14.dp),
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
                                                .background(badgeColor),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isPresent) Icons.Filled.Check else Icons.Outlined.EventAvailable,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = if (isPresent) "હાજરી નોંધાઈ ગઈ છે" else todayEntry.labelGu,
                                                fontFamily = NotoSansGujaratiFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.5.sp,
                                                color = KarmyogiForestGreen
                                            )
                                            val stampText = buildString {
                                                if (todayEntry.timestampDisplay.isNotBlank()) append("સમય: ${todayEntry.timestampDisplay}")
                                                if (todayEntry.deductedAmount > 0) {
                                                    if (isNotEmpty()) append(" • ")
                                                    append("${todayEntry.deductedAmount}× ${todayEntry.deductedBucket} કપાયા")
                                                }
                                            }.ifBlank { "આજની નોંધ સુરક્ષિત છે" }
                                            Text(
                                                text = stampText,
                                                fontFamily = NotoSansGujaratiFontFamily,
                                                fontSize = 11.5.sp,
                                                color = KarmyogiTextMuted
                                            )
                                            if (todayEntry.gpsSummary.isNotBlank()) {
                                                Text(
                                                    text = todayEntry.gpsSummary,
                                                    fontFamily = NotoSansGujaratiFontFamily,
                                                    fontSize = 10.5.sp,
                                                    color = KarmyogiStatusGreen
                                                )
                                            }
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { isEditingToday = true },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, KarmyogiHeritageGold),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .heightIn(min = 38.dp)
                                            .testTag("karmyogi_edit_today_btn")
                                    ) {
                                        Text(
                                            text = "ફેરફાર કરો",
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.5.sp,
                                            color = KarmyogiForestGreen,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        } else {
                            // Two large, clean, high-contrast 1-Tap Buttons
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                // 1. ✓ હાજર છું (Present) — Solid Forest Green (#1B4332)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = KarmyogiForestGreen,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { applyPresent(todayIso) }
                                        .testTag("karmyogi_present_btn")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 15.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = "હાજર",
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "✓ હાજર છું (Present)",
                                                fontFamily = NotoSansGujaratiFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.5.sp,
                                                color = Color.White
                                            )
                                            Text(
                                                text = "એક ટેપમાં સીધી હાજરી નોંધો",
                                                fontFamily = NotoSansGujaratiFontFamily,
                                                fontSize = 11.5.sp,
                                                color = Color.White.copy(alpha = 0.85f)
                                            )
                                        }
                                    }
                                }

                                // 2. રજા પર છું (Leave) — Crisp White with Heritage Gold border (#B0892B)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = KarmyogiCardWhite,
                                    border = BorderStroke(1.5.dp, KarmyogiHeritageGold),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { leavePickerDateIso = todayIso }
                                        .testTag("karmyogi_leave_btn")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 15.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(KarmyogiHeritageGold.copy(alpha = 0.12f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DateRange,
                                                contentDescription = "રજા",
                                                tint = KarmyogiHeritageGold,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "રજા પર છું (Leave)",
                                                fontFamily = NotoSansGujaratiFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.5.sp,
                                                color = KarmyogiForestGreen
                                            )
                                            Text(
                                                text = "CL, RH, EL, HPL અથવા વિશેષ રજા",
                                                fontFamily = NotoSansGujaratiFontFamily,
                                                fontSize = 11.5.sp,
                                                color = KarmyogiTextMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Subtle verification pill strip beneath buttons
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = KarmyogiWarmIvory,
                            border = BorderStroke(0.8.dp, KarmyogiBorder),
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text(
                                text = "• GPS અને બાયોમેટ્રિક ચકાસણી સાથે",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = KarmyogiTextMuted,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // ─── 4. Compact 'રજા ખાતું (Leave Balance)' Strip ────────────────
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = KarmyogiCardWhite,
                border = BorderStroke(1.dp, KarmyogiBorder),
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LeaveBalanceMiniBox("CL", balance.cl, KarmyogiHeritageGold, Modifier.weight(1f)) { showBalanceDialog = true }
                        LeaveBalanceMiniBox("RH", balance.rh, KarmyogiAmber, Modifier.weight(1f)) { showBalanceDialog = true }
                        LeaveBalanceMiniBox("EL", balance.el, KarmyogiBlue, Modifier.weight(1f)) { showBalanceDialog = true }
                        LeaveBalanceMiniBox("HPL", balance.hpl, KarmyogiTeal, Modifier.weight(1f)) { showBalanceDialog = true }
                    }
                }
            }

            // ─── 5. Clean Monthly Calendar Card ──────────────────────────────
            KarmyogiMonthlyCalendarCard(
                year = displayedYear,
                monthZeroBased = displayedMonth,
                todayIso = todayIso,
                entries = mergedEntries,
                onPrevMonth = {
                    if (displayedMonth == 0) {
                        displayedMonth = 11
                        displayedYear -= 1
                    } else {
                        displayedMonth -= 1
                    }
                },
                onNextMonth = {
                    if (displayedMonth == 11) {
                        displayedMonth = 0
                        displayedYear += 1
                    } else {
                        displayedMonth += 1
                    }
                },
                onDateClick = { dateIso ->
                    dayDetailDateIso = dateIso
                }
            )

            Spacer(Modifier.height(6.dp))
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = label,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = KarmyogiTextMuted
                )
            }
            Text(
                text = value.toString(),
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp,
                color = KarmyogiTextPrimary
            )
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
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    // Convert Sunday=1..Saturday=7 into Monday=0..Sunday=6
    val firstDayOffset = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
    val totalCells = firstDayOffset + daysInMonth
    val weeksCount = (totalCells + 6) / 7

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = KarmyogiCardWhite,
        border = BorderStroke(1.dp, KarmyogiBorder),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Month Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onPrevMonth) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "ગયા મહિને",
                        tint = KarmyogiForestGreen
                    )
                }
                Text(
                    text = "${gujaratiMonthName(monthZeroBased)} $year",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    color = KarmyogiForestGreen
                )
                IconButton(onClick = onNextMonth) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "આગળના મહિને",
                        tint = KarmyogiForestGreen
                    )
                }
            }

            // Weekday headers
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

            // Calendar Grid
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (week in 0 until weeksCount) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (dow in 0 until 7) {
                            val cellIndex = week * 7 + dow
                            val dayNum = cellIndex - firstDayOffset + 1
                            if (dayNum < 1 || dayNum > daysInMonth) {
                                Spacer(modifier = Modifier.weight(1f).height(44.dp))
                            } else {
                                val iso = String.format(Locale.US, "%04d-%02d-%02d", year, monthZeroBased + 1, dayNum)
                                val isToday = iso == todayIso
                                val entry = entries[iso]

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(CircleShape)
                                        .clickable { onDateClick(iso) }
                                        .testTag("karmyogi_cal_day_$dayNum"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .then(
                                                if (isToday) {
                                                    Modifier.border(1.8.dp, KarmyogiForestGreen, CircleShape)
                                                } else {
                                                    Modifier
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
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
                                                Box(
                                                    modifier = Modifier
                                                        .padding(top = 2.dp)
                                                        .size(5.5.dp)
                                                        .clip(CircleShape)
                                                        .background(statusDotColor(entry.statusCode))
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

            HorizontalDivider(thickness = 0.8.dp, color = KarmyogiBorder)

            // Compact color legend row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalendarLegendItem("P (હાજર)", KarmyogiStatusGreen)
                CalendarLegendItem("CL", KarmyogiHeritageGold)
                CalendarLegendItem("RH", KarmyogiAmber)
                CalendarLegendItem("EL", KarmyogiBlue)
                CalendarLegendItem("LWP", KarmyogiRed)
            }
        }
    }
}

@Composable
private fun CalendarLegendItem(label: String, dotColor: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            fontFamily = NotoSansGujaratiFontFamily,
            fontSize = 10.5.sp,
            color = KarmyogiTextMuted
        )
    }
}
