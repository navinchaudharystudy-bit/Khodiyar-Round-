package com.example.ui.staff

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.AttendanceEntity
import com.example.data.local.EmployeeEntity
import com.example.data.model.AttendanceStatus
import com.example.data.model.ForestCatalogs
import com.example.data.model.StaffType
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.ReportAndExportEngine
import com.example.util.StaffServiceBookPdfExporter
import java.text.BreakIterator
import java.util.Calendar
import java.util.Locale

/**
 * Executive 4-Color Styling for HRMS Attendance Buttons, Badges & Muster Cells.
 * Returns Triple(containerColor, contentColor, borderColor).
 */
fun hrmsAttendanceColors(statusCode: String, selected: Boolean): Triple<Color, Color, Color> {
    if (!selected) return Triple(HrmsExecSurface, HrmsExecSlate, HrmsExecBorder)
    return when (statusCode.trim().uppercase()) {
        "P", "OD", "HD" -> Triple(HrmsExecPrimary, Color.White, HrmsExecPrimary)
        "A" -> Triple(HrmsExecRoseBg, HrmsExecRoseText, HrmsExecRoseText.copy(alpha = 0.38f))
        "CL", "EL", "ML", "WO", "L" -> Triple(HrmsExecBorder, HrmsExecSlateDark, HrmsExecSlate.copy(alpha = 0.32f))
        else -> Triple(HrmsExecSurface, HrmsExecSlate, HrmsExecBorder)
    }
}

fun extractStaffInitials(fullName: String): String {
    val tokens = fullName
        .trim()
        .split(Regex("[\\s.\\-_/]+"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return "સ"
    fun firstGrapheme(word: String): String {
        val bi = BreakIterator.getCharacterInstance(Locale("gu", "IN"))
        bi.setText(word)
        val start = bi.first()
        val end = bi.next()
        return if (end != BreakIterator.DONE) word.substring(start, end) else word.take(1)
    }
    return if (tokens.size == 1) {
        firstGrapheme(tokens.first()).uppercase(Locale.getDefault())
    } else {
        val first = firstGrapheme(tokens.first()).uppercase(Locale.getDefault())
        val last = firstGrapheme(tokens.last()).uppercase(Locale.getDefault())
        "$first$last"
    }
}

@Composable
fun StaffInitialsAvatar(
    employee: EmployeeEntity,
    size: Dp = 46.dp,
    modifier: Modifier = Modifier
) {
    if (employee.photoPath.isNotBlank()) {
        PhotoPreviewThumb(
            photoPath = employee.photoPath,
            contentDescription = employee.name,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .border(1.dp, HrmsExecBorder, CircleShape)
        )
    } else {
        val initials = remember(employee.name) { extractStaffInitials(employee.name) }
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(HrmsExecPrimary)
                .border(1.dp, HrmsExecGold.copy(alpha = 0.65f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                style = if (size >= 48.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DutyTagChipRow(
    rawDuties: String,
    maxVisible: Int = 5,
    emptyPlaceholder: String = "",
    modifier: Modifier = Modifier
) {
    val duties = remember(rawDuties) { ForestCatalogs.parseDuties(rawDuties) }
    if (duties.isEmpty()) {
        if (emptyPlaceholder.isNotBlank()) {
            Text(
                text = emptyPlaceholder,
                style = MaterialTheme.typography.bodySmall,
                color = HrmsExecSlate,
                modifier = modifier
            )
        }
        return
    }
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        duties.take(maxVisible).forEach { duty ->
            Surface(
                color = HrmsExecMetaBg,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(0.8.dp, HrmsExecBorder)
            ) {
                Text(
                    text = duty,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = HrmsExecSlateDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        if (duties.size > maxVisible) {
            Surface(
                color = HrmsExecGoldSoft,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(0.8.dp, HrmsExecGold.copy(alpha = 0.45f))
            ) {
                Text(
                    text = "+${duties.size - maxVisible}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = HrmsExecPrimary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
fun AttendanceStatusBadge(
    statusCode: String?,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cleanCode = statusCode?.trim()?.uppercase().orEmpty()
    val hasStatus = cleanCode.isNotBlank()
    val (bg, fg, border) = hrmsAttendanceColors(cleanCode, selected = hasStatus)
    val label = if (compact) {
        cleanCode.ifBlank { "-" }
    } else {
        AttendanceStatus.displayHistoryLabel(cleanCode)
    }
    Surface(
        modifier = modifier,
        color = if (hasStatus) bg else HrmsExecSurface,
        shape = RoundedCornerShape(if (compact) 6.dp else 10.dp),
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = label,
            color = fg,
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(
                horizontal = if (compact) 7.dp else 10.dp,
                vertical = if (compact) 3.dp else 5.dp
            )
        )
    }
}

/**
 * Clean single-line executive metadata tag:
 * "હોદ્દો • બીટ • કાયમી/હંગામી" on light gray (#F1F5F9) surface with slate text (#475569).
 */
@Composable
fun PostBeatBadges(
    designation: String,
    assignedBeat: String,
    staffType: String,
    employeeCode: String = "",
    showCode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val parts = buildList {
        val des = designation.substringBefore(" (").trim()
        val beat = assignedBeat.substringBefore(" (").trim()
        val type = StaffType.safeValueOf(staffType).shortLabel
        if (des.isNotBlank()) add(des)
        if (beat.isNotBlank()) add(beat)
        if (type.isNotBlank()) add(type)
        if (showCode && employeeCode.isNotBlank()) add("ID: $employeeCode")
    }
    Surface(
        color = HrmsExecMetaBg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(0.6.dp, HrmsExecBorder),
        modifier = modifier
    ) {
        Text(
            text = parts.joinToString(" • "),
            style = MaterialTheme.typography.labelSmall,
            color = HrmsExecSlate,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun DirectContactButtons(
    mobileNumber: String,
    whatsappMessage: String = "",
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    if (mobileNumber.isBlank()) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (compact) {
            IconButton(
                onClick = { ReportAndExportEngine.openPhoneDialer(context, mobileNumber) },
                modifier = Modifier.testTag("call_staff_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(HrmsExecBg)
                        .border(1.dp, HrmsExecBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Call,
                        contentDescription = "કૉલ કરો",
                        tint = HrmsExecPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            IconButton(
                onClick = { ReportAndExportEngine.openWhatsAppChat(context, mobileNumber, whatsappMessage) },
                modifier = Modifier.testTag("whatsapp_staff_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(HrmsExecBg)
                        .border(1.dp, HrmsExecBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Chat,
                        contentDescription = "WhatsApp સંદેશ",
                        tint = HrmsExecPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        } else {
            OutlinedButton(
                onClick = { ReportAndExportEngine.openPhoneDialer(context, mobileNumber) },
                border = BorderStroke(1.dp, HrmsExecBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = HrmsExecSurface,
                    contentColor = HrmsExecPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("call_staff_full_button")
            ) {
                Icon(Icons.Filled.Call, contentDescription = "કૉલ કરો", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("કૉલ", fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = { ReportAndExportEngine.openWhatsAppChat(context, mobileNumber, whatsappMessage) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = HrmsExecPrimary,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("whatsapp_staff_full_button")
            ) {
                Icon(Icons.Filled.Chat, contentDescription = "WhatsApp", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("WhatsApp", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UniformDateField(
    label: String,
    isoValue: String,
    onIsoSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    var showPicker by remember { mutableStateOf(false) }
    var textInput by remember(isoValue) {
        mutableStateOf(DateTimeHelper.formatDisplayDate(isoValue))
    }

    OutlinedTextField(
        value = textInput,
        onValueChange = { raw ->
            textInput = raw
            val parsed = DateTimeHelper.parseFlexibleDateToIso(raw)
            if (parsed.isNotBlank() || raw.isBlank()) {
                onIsoSelected(parsed)
            }
        },
        label = { Text(label) },
        placeholder = { Text("DD/MM/YYYY") },
        singleLine = true,
        trailingIcon = {
            IconButton(onClick = { showPicker = true }) {
                Icon(
                    Icons.Filled.CalendarMonth,
                    contentDescription = "$label પસંદ કરો",
                    tint = HrmsExecPrimary
                )
            }
        },
        supportingText = {
            Text("ફોર્મેટ: DD/MM/YYYY", style = MaterialTheme.typography.labelSmall, color = HrmsExecSlate)
        },
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = HrmsExecPrimary,
            unfocusedBorderColor = HrmsExecBorder,
            focusedLabelColor = HrmsExecPrimary,
            unfocusedLabelColor = HrmsExecSlate
        ),
        modifier = modifier.fillMaxWidth().then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
    )

    if (showPicker) {
        val initialMillis = remember(isoValue) {
            val iso = DateTimeHelper.parseFlexibleDateToIso(isoValue)
            if (iso.isNotBlank()) {
                val p = iso.split("-")
                Calendar.getInstance().apply {
                    clear()
                    set(p[0].toInt(), p[1].toInt() - 1, p[2].toInt(), 12, 0, 0)
                }.timeInMillis
            } else {
                System.currentTimeMillis()
            }
        }
        val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            val newIso = DateTimeHelper.formatMillisToIso(millis)
                            textInput = DateTimeHelper.formatDisplayDate(newIso)
                            onIsoSelected(newIso)
                        }
                        showPicker = false
                    }
                ) { Text("પસંદ કરો", color = HrmsExecPrimary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("રદ કરો", color = HrmsExecSlate) }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiSelectDutyChips(
    selectedDuties: Set<String>,
    customDuties: List<String>,
    onSelectionChanged: (Set<String>) -> Unit,
    onAddCustomDuty: (String) -> Unit,
    title: String = "ફાળવેલ કામગીરી (એકથી વધુ પસંદ કરો)",
    modifier: Modifier = Modifier
) {
    val standardCoreDuties = remember {
        ForestCatalogs.dutyAllocations.filter { it != ForestCatalogs.OTHER_DUTY_LABEL }
    }
    val allSelectableDuties = remember(standardCoreDuties, customDuties) {
        (standardCoreDuties + customDuties).distinct()
    }
    val allSelected = allSelectableDuties.isNotEmpty() && allSelectableDuties.all { it in selectedDuties }
    var showOtherInput by remember { mutableStateOf(false) }
    var customInputText by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = HrmsExecPrimary
        )

        FilterChip(
            selected = allSelected,
            onClick = {
                if (allSelected) {
                    onSelectionChanged(emptySet())
                } else {
                    onSelectionChanged(allSelectableDuties.toSet())
                }
            },
            leadingIcon = {
                Icon(
                    if (allSelected) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            label = {
                Text(
                    if (allSelected) "✓ ${ForestCatalogs.ALL_DUTIES_LABEL}" else ForestCatalogs.ALL_DUTIES_LABEL,
                    fontWeight = FontWeight.SemiBold
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                containerColor = HrmsExecSurface,
                labelColor = HrmsExecSlate,
                selectedContainerColor = HrmsExecPrimary,
                selectedLabelColor = Color.White,
                selectedLeadingIconColor = Color.White
            ),
            border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = allSelected,
                borderColor = HrmsExecBorder,
                selectedBorderColor = HrmsExecPrimary
            ),
            modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_all_duties_chip")
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            allSelectableDuties.forEach { duty ->
                val isSelected = duty in selectedDuties
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        val next = if (isSelected) selectedDuties - duty else selectedDuties + duty
                        onSelectionChanged(next)
                    },
                    leadingIcon = if (isSelected) {
                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    label = {
                        Text(duty, style = MaterialTheme.typography.labelMedium)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = HrmsExecSurface,
                        labelColor = HrmsExecSlate,
                        selectedContainerColor = HrmsExecMetaBg,
                        selectedLabelColor = HrmsExecSlateDark,
                        selectedLeadingIconColor = HrmsExecPrimary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = HrmsExecBorder,
                        selectedBorderColor = HrmsExecPrimary.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.heightIn(min = 40.dp)
                )
            }

            FilterChip(
                selected = showOtherInput,
                onClick = { showOtherInput = !showOtherInput },
                leadingIcon = {
                    Icon(
                        if (showOtherInput) Icons.Filled.Close else Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text(ForestCatalogs.OTHER_DUTY_LABEL, fontWeight = FontWeight.Medium) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = HrmsExecSurface,
                    labelColor = HrmsExecSlate,
                    selectedContainerColor = HrmsExecMetaBg,
                    selectedLabelColor = HrmsExecSlateDark
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = showOtherInput,
                    borderColor = HrmsExecBorder,
                    selectedBorderColor = HrmsExecPrimary
                ),
                modifier = Modifier.heightIn(min = 40.dp).testTag("other_duty_chip")
            )
        }

        AnimatedVisibility(visible = showOtherInput) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customInputText,
                    onValueChange = { customInputText = it },
                    label = { Text("નવી કામગીરી લખો") },
                    placeholder = { Text("દા.ત. બોરવેલ સમારકામ") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).testTag("custom_duty_input")
                )
                Button(
                    onClick = {
                        val trimmed = customInputText.trim()
                        if (trimmed.isNotBlank()) {
                            onAddCustomDuty(trimmed)
                            onSelectionChanged(selectedDuties + trimmed)
                            customInputText = ""
                            showOtherInput = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HrmsExecPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("add_custom_duty_button")
                ) {
                    Text("ઉમેરો")
                }
            }
        }
    }
}

/**
 * Executive Minimalist Daily Attendance Card:
 * - Clean white card (#FFFFFF), subtle border (#E2E8F0), soft elevation (1.dp)
 * - Top: Initials Avatar (#14452F/white) + Bold Name + single-line gray tag (હોદ્દો • બીટ • કાયમી/હંગામી) + circular Call/WhatsApp
 * - NO colorful 'ફાળવેલ કામગીરી' chips
 * - Uniform 3×2 Attendance button grid strictly adhering to the 4-color palette
 */
@Composable
fun HrmsAttendanceCard(
    employee: EmployeeEntity,
    existingRecord: AttendanceEntity?,
    allAttendance: List<AttendanceEntity>,
    selectedDate: String,
    selectedMonth: String,
    onMarkAttendance: (EmployeeEntity, String, String, String, String) -> Unit,
    onUpdateEmployeeDuties: (EmployeeEntity, String, String) -> Unit = { _, _, _ -> },
    onOpenServiceBook: (EmployeeEntity) -> Unit
) {
    val currentStatus = existingRecord?.status.orEmpty()
    val dutyToPreserve = existingRecord?.dutyAllocation?.ifBlank { employee.assignedDuty } ?: employee.assignedDuty
    val year = selectedDate.take(4).ifBlank { DateTimeHelper.currentYear() }
    val isPermanent = employee.staffType == StaffType.PERMANENT.name
    val yearlyLeaves = remember(allAttendance, employee.id, year) {
        DateTimeHelper.calculateYearlyLeaveBalance(allAttendance, employee.id, year)
    }
    val monthStats = remember(allAttendance, employee.id, selectedMonth) {
        DateTimeHelper.calculateMonthlyAttendance(allAttendance, employee.id, selectedMonth)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, HrmsExecBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors(containerColor = HrmsExecSurface),
        modifier = Modifier.fillMaxWidth().testTag("hrms_attendance_card_${employee.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StaffInitialsAvatar(employee = employee, size = 46.dp)
                Column(modifier = Modifier.weight(1f).clickable { onOpenServiceBook(employee) }) {
                    Text(
                        text = employee.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = HrmsExecSlateDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    PostBeatBadges(
                        designation = employee.effectiveDesignation(),
                        assignedBeat = employee.effectiveBeat(),
                        staffType = employee.staffType
                    )
                }
                DirectContactButtons(mobileNumber = employee.mobileNumber, compact = true)
            }

            // Minimal single-line leave balance / muster summary strip
            Surface(
                color = HrmsExecBg,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(0.8.dp, HrmsExecBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isPermanent) {
                        val clRem = (StaffServiceBookPdfExporter.ANNUAL_CL_LIMIT - yearlyLeaves.clDays).coerceAtLeast(0)
                        val elRem = (StaffServiceBookPdfExporter.ANNUAL_EL_LIMIT - yearlyLeaves.elDays).coerceAtLeast(0)
                        val mlRem = (StaffServiceBookPdfExporter.ANNUAL_ML_LIMIT - yearlyLeaves.mlDays).coerceAtLeast(0)
                        Text(
                            text = "$year બાકી રજા: CL $clRem/${StaffServiceBookPdfExporter.ANNUAL_CL_LIMIT} • EL $elRem/${StaffServiceBookPdfExporter.ANNUAL_EL_LIMIT} • ML $mlRem/${StaffServiceBookPdfExporter.ANNUAL_ML_LIMIT}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = HrmsExecSlate,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        val daysTxt = monthStats.effectiveMusterDays.let {
                            if (it % 1.0 == 0.0) it.toInt().toString() else String.format(Locale.US, "%.1f", it)
                        }
                        val wageTxt = if (employee.dailyWageRate > 0.0) {
                            " • ₹${String.format(Locale.US, "%.0f", monthStats.estimatedWage(employee.dailyWageRate))}"
                        } else ""
                        Text(
                            text = "મસ્ટર રોલ: $daysTxt દિવસ હાજર$wageTxt",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = HrmsExecSlate,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (currentStatus.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        AttendanceStatusBadge(statusCode = currentStatus, compact = true)
                    }
                }
            }

            // Equal-sized 3×2 Attendance Button Grid (P, A, CL / EL, ML, WO)
            val rowsOfStatuses = remember {
                listOf(
                    listOf(AttendanceStatus.P, AttendanceStatus.A, AttendanceStatus.CL),
                    listOf(AttendanceStatus.EL, AttendanceStatus.ML, AttendanceStatus.WO)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rowsOfStatuses.forEach { rowStatuses ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowStatuses.forEach { st ->
                            val isSelected = currentStatus == st.code
                            val (bg, fg, border) = hrmsAttendanceColors(st.code, isSelected)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = bg,
                                border = BorderStroke(
                                    width = if (isSelected) 1.2.dp else 1.dp,
                                    color = border
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        onMarkAttendance(
                                            employee,
                                            selectedDate,
                                            st.code,
                                            dutyToPreserve,
                                            existingRecord?.notes.orEmpty()
                                        )
                                    }
                                    .testTag("att_chip_${st.code}_${employee.id}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = st.chipLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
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
        }
    }
}
