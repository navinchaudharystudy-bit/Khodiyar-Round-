package com.example.ui.staff

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.AttendanceEntity
import com.example.data.local.EmployeeEntity
import com.example.data.model.AttendanceStatus
import com.example.data.model.ForestCatalogs
import com.example.data.model.StaffType
import com.example.ui.components.GeoTaggedPhotoPickerRow
import com.example.ui.components.GujaratiDropdown
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.StaffServiceBookPdfExporter
import java.util.Locale

@Composable
fun EmployeeFormDialog(
    ownerUid: String,
    existing: EmployeeEntity?,
    onDismiss: () -> Unit,
    onSave: (EmployeeEntity) -> Unit
) {
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var employeeCode by remember(existing) { mutableStateOf(existing?.employeeCode.orEmpty()) }
    var mobile by remember(existing) { mutableStateOf(existing?.mobileNumber.orEmpty()) }
    var staffType by remember(existing) { mutableStateOf(StaffType.safeValueOf(existing?.staffType)) }
    var designation by remember(existing) {
        mutableStateOf(
            if (existing != null) ForestCatalogs.normalizeDesignation(existing.effectiveDesignation())
            else ForestCatalogs.designations.first()
        )
    }
    var assignedBeat by remember(existing) {
        mutableStateOf(existing?.effectiveBeat() ?: ForestCatalogs.assignedBeats.first())
    }
    var joinDateIso by remember(existing) {
        mutableStateOf(DateTimeHelper.parseFlexibleDateToIso(existing?.joinDate.orEmpty()))
    }
    var currentBeatJoinIso by remember(existing) {
        mutableStateOf(DateTimeHelper.parseFlexibleDateToIso(existing?.currentBeatJoinDate.orEmpty()))
    }
    var retirementIso by remember(existing) {
        mutableStateOf(DateTimeHelper.parseFlexibleDateToIso(existing?.retirementDate.orEmpty()))
    }
    var bloodGroup by remember(existing) {
        mutableStateOf(existing?.bloodGroup.orEmpty().ifBlank { "અજ્ઞાત" })
    }
    var emergencyName by remember(existing) { mutableStateOf(existing?.emergencyContactName.orEmpty()) }
    var emergencyPhone by remember(existing) { mutableStateOf(existing?.emergencyContactPhone.orEmpty()) }
    var dailyWageText by remember(existing) {
        mutableStateOf(
            if ((existing?.dailyWageRate ?: 0.0) > 0.0) {
                existing!!.dailyWageRate.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }
            } else ""
        )
    }
    var customDuties by remember(existing) {
        mutableStateOf(ForestCatalogs.parseDuties(existing?.customDuties.orEmpty()))
    }
    var selectedDuties by remember(existing) {
        mutableStateOf(ForestCatalogs.parseDuties(existing?.assignedDuty.orEmpty()).toSet())
    }
    var empStatus by remember(existing) { mutableStateOf(existing?.status ?: "ACTIVE") }
    var photoPath by remember(existing) { mutableStateOf(existing?.photoPath.orEmpty()) }
    var nameError by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = HrmsExecSurface,
        unfocusedContainerColor = HrmsExecSurface,
        focusedBorderColor = HrmsExecPrimary,
        unfocusedBorderColor = HrmsExecBorder,
        focusedLabelColor = HrmsExecPrimary,
        unfocusedLabelColor = HrmsExecSlate,
        cursorColor = HrmsExecPrimary,
        focusedTextColor = HrmsExecSlateDark,
        unfocusedTextColor = HrmsExecSlateDark
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = com.example.ui.components.SafeModalDialogProperties
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(vertical = 14.dp)
                .fillMaxHeight(0.82f),
            shape = RoundedCornerShape(16.dp),
            color = HrmsExecBg
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Banner
                Surface(color = HrmsExecPrimary) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (existing == null) "નવો સ્ટાફ સર્વિસ રેકોર્ડ ઉમેરો" else "સ્ટાફ સર્વિસ રેકોર્ડ ફેરફાર",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "ગુજરાત વન વિભાગ — HRMS માસ્ટર ડેટા",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HrmsExecGold
                                )
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                            }
                        }
                        HorizontalDivider(thickness = 1.5.dp, color = HrmsExecGold)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Section 1: Basic Identity
                    SectionLabel("૧. ઓળખ અને સંપર્ક વિગતો", Icons.Filled.Person)
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; nameError = false },
                        label = { Text("કર્મચારીનું પૂરું નામ (ફરજિયાત)") },
                        isError = nameError,
                        supportingText = if (nameError) { { Text("નામ ફરજિયાત છે") } } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth().testTag("staff_name_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = employeeCode,
                            onValueChange = { employeeCode = it },
                            label = { Text("કર્મચારી ID / બકલ નં.") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = fieldColors,
                            modifier = Modifier.weight(1f).testTag("staff_code_input")
                        )
                        OutlinedTextField(
                            value = mobile,
                            onValueChange = { mobile = it },
                            label = { Text("મોબાઈલ નંબર") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = fieldColors,
                            modifier = Modifier.weight(1f).testTag("staff_mobile_input")
                        )
                    }

                    // Section 2: Split Post (Designation) & Beat (Assigned Location)
                    SectionLabel("૨. પોસ્ટ (હોદ્દો), બીટ અને કેટેગરી", Icons.Filled.Badge)
                    ExecutiveFormDropdown(
                        label = "પોસ્ટ / હોદ્દો (Designation)",
                        selectedValue = designation,
                        options = ForestCatalogs.designations,
                        onSelected = { designation = it },
                        testTag = "staff_designation_dropdown"
                    )
                    ExecutiveFormDropdown(
                        label = "ફાળવેલ બીટ / સ્થળ (Assigned Beat)",
                        selectedValue = assignedBeat,
                        options = ForestCatalogs.assignedBeats,
                        onSelected = { assignedBeat = it },
                        testTag = "staff_beat_dropdown"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StaffType.entries.forEach { st ->
                            val isSelected = staffType == st
                            FilterChip(
                                selected = isSelected,
                                onClick = { staffType = st },
                                label = { Text(st.shortLabel, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = if (isSelected) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                shape = RoundedCornerShape(12.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = HrmsExecSurface,
                                    labelColor = HrmsExecSlateDark,
                                    selectedContainerColor = HrmsExecPrimary,
                                    selectedLabelColor = Color.White,
                                    selectedLeadingIconColor = Color.White
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = HrmsExecBorder,
                                    selectedBorderColor = HrmsExecPrimary
                                ),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            )
                        }
                    }

                    if (staffType == StaffType.TEMPORARY) {
                        OutlinedTextField(
                            value = dailyWageText,
                            onValueChange = { dailyWageText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("દૈનિક વેતન દર (₹ / દિવસ)") },
                            placeholder = { Text("દા.ત. 450") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            leadingIcon = { Icon(Icons.Filled.CurrencyRupee, contentDescription = null, tint = HrmsExecPrimary) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = fieldColors,
                            supportingText = { Text("માસિક મસ્ટર રોલમાં અંદાજિત બિલ આપમેળે ગણાશે.") },
                            modifier = Modifier.fillMaxWidth().testTag("staff_daily_wage_input")
                        )
                    }

                    if (existing != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val activeSel = empStatus == "ACTIVE"
                            FilterChip(
                                selected = activeSel,
                                onClick = { empStatus = "ACTIVE" },
                                label = { Text("સક્રિય (ACTIVE)", fontWeight = FontWeight.SemiBold) },
                                leadingIcon = if (activeSel) {
                                    { Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                shape = RoundedCornerShape(12.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = HrmsExecSurface,
                                    labelColor = HrmsExecSlateDark,
                                    selectedContainerColor = HrmsExecPrimary,
                                    selectedLabelColor = Color.White,
                                    selectedLeadingIconColor = Color.White
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = activeSel,
                                    borderColor = HrmsExecBorder,
                                    selectedBorderColor = HrmsExecPrimary
                                ),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            )
                            val inactiveSel = empStatus == "INACTIVE"
                            FilterChip(
                                selected = inactiveSel,
                                onClick = { empStatus = "INACTIVE" },
                                label = { Text("નિષ્ક્રિય (INACTIVE)", fontWeight = FontWeight.SemiBold) },
                                leadingIcon = if (inactiveSel) {
                                    { Icon(Icons.Filled.PersonOff, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                shape = RoundedCornerShape(12.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = HrmsExecSurface,
                                    labelColor = HrmsExecSlateDark,
                                    selectedContainerColor = HrmsExecRoseText,
                                    selectedLabelColor = Color.White,
                                    selectedLeadingIconColor = Color.White
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = inactiveSel,
                                    borderColor = HrmsExecBorder,
                                    selectedBorderColor = HrmsExecRoseText
                                ),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            )
                        }
                    }

                    // Assigned Operations Section (strictly inside this form — below Section 2, above Retirement Date)
                    Spacer(Modifier.height(4.dp))
                    SectionLabel("ફાળવેલ કામગીરી (Assigned Operations)", Icons.Filled.TaskAlt)
                    AssignedOperationsSelector(
                        selectedOperations = selectedDuties,
                        legacyCustomDuties = customDuties,
                        onSelectionChanged = { selectedDuties = it }
                    )

                    // Section 3: Service Lifecycle Dates (DD/MM/YYYY)
                    SectionLabel("૩. નોકરીની મહત્વની ૩ તારીખો (DD/MM/YYYY)", Icons.Filled.DateRange)
                    UniformDateField(
                        label = "ખાતામાં જોડાવાની તારીખ",
                        isoValue = joinDateIso,
                        onIsoSelected = { joinDateIso = it },
                        testTag = "staff_join_date_input"
                    )
                    UniformDateField(
                        label = "હાલના બીટ/રાઉન્ડમાં જોડાવાની તારીખ",
                        isoValue = currentBeatJoinIso,
                        onIsoSelected = { currentBeatJoinIso = it },
                        testTag = "staff_beat_join_date_input"
                    )
                    UniformDateField(
                        label = "નિવૃત્તિની તારીખ (Retirement Date)",
                        isoValue = retirementIso,
                        onIsoSelected = { retirementIso = it },
                        testTag = "staff_retirement_date_input"
                    )

                    if (joinDateIso.isNotBlank() || retirementIso.isNotBlank()) {
                        Surface(
                            color = HrmsExecBg,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HrmsExecBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (joinDateIso.isNotBlank()) {
                                    Text(
                                        text = "• કુલ નોકરીનો સમય: ${DateTimeHelper.calculateServiceDurationGujarati(joinDateIso)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = HrmsExecSlateDark
                                    )
                                }
                                if (retirementIso.isNotBlank()) {
                                    Text(
                                        text = "• નિવૃત્તિમાં બાકી સમય: ${DateTimeHelper.calculateRetirementRemainingGujarati(retirementIso)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = HrmsExecSlateDark
                                    )
                                }
                            }
                        }
                    }

                    // Section 4: Health & Emergency Contact
                    SectionLabel("૪. આરોગ્ય અને ઇમરજન્સી સંપર્ક", Icons.Filled.MedicalServices)
                    ExecutiveFormDropdown(
                        label = "બ્લડ ગ્રુપ (Blood Group)",
                        selectedValue = bloodGroup,
                        options = ForestCatalogs.bloodGroups,
                        onSelected = { bloodGroup = it },
                        testTag = "staff_blood_group_dropdown"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = emergencyName,
                            onValueChange = { emergencyName = it },
                            label = { Text("ઇમરજન્સી સંપર્ક નામ") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = fieldColors,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = emergencyPhone,
                            onValueChange = { emergencyPhone = it },
                            label = { Text("ઇમરજન્સી ફોન") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = fieldColors,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Photo
                    GeoTaggedPhotoPickerRow(
                        photoPath = photoPath,
                        latitude = 0.0,
                        longitude = 0.0,
                        beatName = assignedBeat,
                        staffName = name.ifBlank { "સ્ટાફ" },
                        onPhotoReady = { path -> photoPath = path }
                    )
                }

                // Bottom Action Bar — crisp white surface, balanced Cancel & Save buttons
                Surface(
                    color = HrmsExecSurface,
                    shadowElevation = 4.dp
                ) {
                    Column {
                        HorizontalDivider(thickness = 1.dp, color = HrmsExecBorder)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, HrmsExecBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = HrmsExecSurface,
                                    contentColor = HrmsExecSlateDark
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("cancel_employee_button")
                            ) {
                                Text("રદ કરો", fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = {
                                    if (name.isBlank()) {
                                        nameError = true
                                        return@Button
                                    }
                                    val wageVal = dailyWageText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                                    val packed = "$designation • $assignedBeat"
                                    val todayLabel = DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso())
                                    val autoChanges = mutableListOf<String>()
                                    if (existing != null) {
                                        val oldBeat = existing.effectiveBeat()
                                        val oldPost = ForestCatalogs.normalizeDesignation(existing.effectiveDesignation())
                                        val oldStatus = existing.status
                                        if (oldBeat != assignedBeat) {
                                            autoChanges.add("$todayLabel: બીટ ${oldBeat.substringBefore(" (")} → ${assignedBeat.substringBefore(" (")}")
                                        }
                                        if (oldPost != designation) {
                                            autoChanges.add("$todayLabel: પોસ્ટ $oldPost → $designation")
                                        }
                                        if (oldStatus != empStatus) {
                                            val oldLbl = if (oldStatus == "ACTIVE") "સક્રિય" else "નિષ્ક્રિય"
                                            val newLbl = if (empStatus == "ACTIVE") "સક્રિય" else "નિષ્ક્રિય"
                                            autoChanges.add("$todayLabel: સ્થિતિ $oldLbl → $newLbl")
                                        }
                                    }
                                    val updatedHistory = buildString {
                                        val prev = existing?.employmentHistory.orEmpty().trim()
                                        if (prev.isNotBlank()) append(prev)
                                        autoChanges.forEach { entry ->
                                            if (isNotEmpty()) append("\n")
                                            append(entry)
                                        }
                                    }.takeLast(1950)

                                    onSave(
                                        EmployeeEntity(
                                            id = existing?.id.orEmpty(),
                                            ownerUid = existing?.ownerUid ?: ownerUid,
                                            name = name.trim(),
                                            mobileNumber = mobile.trim(),
                                            staffType = staffType.name,
                                            postOrBeat = packed,
                                            designation = designation,
                                            assignedBeat = assignedBeat,
                                            employeeCode = employeeCode.trim(),
                                            assignedDuty = ForestCatalogs.encodeDuties(selectedDuties),
                                            customDuties = ForestCatalogs.encodeDuties(customDuties),
                                            joinDate = joinDateIso,
                                            currentBeatJoinDate = currentBeatJoinIso.ifBlank { joinDateIso },
                                            retirementDate = retirementIso,
                                            bloodGroup = bloodGroup,
                                            emergencyContactName = emergencyName.trim(),
                                            emergencyContactPhone = emergencyPhone.trim(),
                                            dailyWageRate = if (staffType == StaffType.TEMPORARY) wageVal else 0.0,
                                            status = empStatus,
                                            photoPath = photoPath,
                                            employmentHistory = updatedHistory,
                                            createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis()
                                        )
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HrmsExecPrimary,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("save_employee_button")
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("સાચવો", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExecutiveFormDropdown(
    label: String,
    selectedValue: String,
    options: List<String>,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selectedValue,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = HrmsExecSurface,
                unfocusedContainerColor = HrmsExecSurface,
                focusedBorderColor = HrmsExecPrimary,
                unfocusedBorderColor = HrmsExecBorder,
                focusedLabelColor = HrmsExecPrimary,
                unfocusedLabelColor = HrmsExecSlate,
                focusedTextColor = HrmsExecSlateDark,
                unfocusedTextColor = HrmsExecSlateDark,
                focusedTrailingIconColor = HrmsExecPrimary,
                unfocusedTrailingIconColor = HrmsExecSlate
            ),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier),
            singleLine = true
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = HrmsExecSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.2.dp, HrmsExecPrimary),
            shadowElevation = 6.dp
        ) {
            options.forEach { option ->
                val isSelected = option == selectedValue
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) HrmsExecPrimary else HrmsExecSlateDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = HrmsExecPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else null,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    onClick = {
                        onSelected(option)
                        expanded = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .background(if (isSelected) HrmsExecBg else HrmsExecSurface)
                )
            }
        }
    }
}

@Composable
private fun AssignedOperationsSelector(
    selectedOperations: Set<String>,
    legacyCustomDuties: List<String>,
    onSelectionChanged: (Set<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    val coreOperations = ForestCatalogs.dutyAllocations
    val allDisplayed = remember(coreOperations, legacyCustomDuties) {
        (coreOperations + legacyCustomDuties.filter { it != ForestCatalogs.OTHER_DUTY_LABEL }).distinct()
    }
    val selectedCoreCount = allDisplayed.count { it in selectedOperations }
    val allSelected = allDisplayed.isNotEmpty() && selectedCoreCount == allDisplayed.size

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = HrmsExecSurface,
        border = BorderStroke(1.dp, HrmsExecBorder),
        shadowElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$selectedCoreCount / ${allDisplayed.size} પસંદ કરેલ",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = HrmsExecSlate
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (allSelected) HrmsExecPrimary else HrmsExecBg,
                    border = BorderStroke(1.dp, if (allSelected) HrmsExecPrimary else HrmsExecBorder),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .minimumInteractiveComponentSize()
                        .clickable {
                            onSelectionChanged(if (allSelected) emptySet() else allDisplayed.toSet())
                        }
                        .testTag("toggle_all_operations_chip")
                ) {
                    Text(
                        text = if (allSelected) "બધી હટાવો" else "બધી પસંદ કરો",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (allSelected) Color.White else HrmsExecPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            allDisplayed.forEachIndexed { idx, operation ->
                val isSelected = operation in selectedOperations
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) HrmsExecPrimary else HrmsExecSurface,
                    border = BorderStroke(
                        width = if (isSelected) 1.2.dp else 1.dp,
                        color = if (isSelected) HrmsExecPrimary else HrmsExecBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            val next = if (isSelected) selectedOperations - operation else selectedOperations + operation
                            onSelectionChanged(next)
                        }
                        .testTag("operation_option_${idx + 1}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                            contentDescription = null,
                            tint = if (isSelected) Color.White else HrmsExecSlate,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "${idx + 1}. $operation",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) Color.White else HrmsExecSlateDark,
                            lineHeight = 20.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmployeeServiceBookDialog(
    employee: EmployeeEntity,
    attendance: List<AttendanceEntity>,
    selectedMonth: String,
    canManageStaff: Boolean,
    officerName: String = "",
    onShowMessage: (String) -> Unit = {},
    onEdit: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val empAttendance = remember(attendance, employee.id) {
        attendance.filter { it.employeeId == employee.id }.sortedByDescending { it.date }
    }
    val currentYear = DateTimeHelper.currentYear()
    val yearlyLeaves = remember(empAttendance, employee.id, currentYear) {
        DateTimeHelper.calculateYearlyLeaveBalance(empAttendance, employee.id, currentYear)
    }
    val monthStats = remember(empAttendance, employee.id, selectedMonth) {
        DateTimeHelper.calculateMonthlyAttendance(empAttendance, employee.id, selectedMonth)
    }
    val isPermanent = employee.staffType == StaffType.PERMANENT.name
    val transferLines = remember(employee.employmentHistory) {
        employee.employmentHistory.lines().map { it.trim() }.filter { it.isNotBlank() }.reversed()
    }

    val servicePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    StaffServiceBookPdfExporter.writeServiceBookPdf(
                        context = context,
                        outputStream = out,
                        employee = employee,
                        allAttendance = attendance,
                        selectedMonth = selectedMonth,
                        officerName = officerName
                    )
                }
                onShowMessage("${employee.name} ની સર્વિસ બુક PDF સેવ થઈ ગઈ.")
            } catch (_: Exception) {
                onShowMessage("સર્વિસ બુક PDF બનાવવામાં ભૂલ આવી.")
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = com.example.ui.components.SafeModalDialogProperties
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(vertical = 14.dp)
                .fillMaxHeight(0.82f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(color = HrmsExecPrimary) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StaffInitialsAvatar(employee = employee, size = 48.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "સર્વિસ બુક અને હાજરી ઇતિહાસ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HrmsExecGold
                                )
                                Text(
                                    text = employee.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                            }
                        }
                        HorizontalDivider(thickness = 1.5.dp, color = HrmsExecGold)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .background(HrmsExecBg)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PostBeatBadges(
                        designation = employee.effectiveDesignation(),
                        assignedBeat = employee.effectiveBeat(),
                        staffType = employee.staffType,
                        employeeCode = employee.employeeCode,
                        showCode = true
                    )

                    // 1-Click Action Row: Service Book PDF & Edit
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val safeName = employee.name.replace(Regex("[^a-zA-Z0-9\\u0A80-\\u0AFF]+"), "_").take(24)
                                servicePdfLauncher.launch("ServiceBook_${safeName}.pdf")
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HrmsExecPrimary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_service_book_pdf_button")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp), tint = HrmsExecGold)
                            Spacer(Modifier.width(6.dp))
                            Text("સર્વિસ બુક PDF", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        if (canManageStaff) {
                            OutlinedButton(
                                onClick = onEdit,
                                border = BorderStroke(1.dp, HrmsExecPrimary),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = HrmsExecSurface,
                                    contentColor = HrmsExecPrimary
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("service_book_edit_button")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = "ફેરફાર કરો", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ફેરફાર કરો", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }

                    if (employee.mobileNumber.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "📞 ${employee.mobileNumber}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = HrmsOfficialGreen
                            )
                            DirectContactButtons(mobileNumber = employee.mobileNumber)
                        }
                    }

                    // 3 Key Lifecycle Dates + Service Duration
                    ServiceSectionCard(title = "નોકરીનો સંપૂર્ણ સર્વિસ રેકોર્ડ", icon = Icons.Filled.DateRange) {
                        ServiceInfoRow("ખાતામાં જોડાયા", DateTimeHelper.displayDateOrDash(employee.joinDate))
                        ServiceInfoRow("હાલના બીટમાં જોડાયા", DateTimeHelper.displayDateOrDash(employee.currentBeatJoinDate.ifBlank { employee.joinDate }))
                        ServiceInfoRow("નિવૃત્તિની તારીખ", DateTimeHelper.displayDateOrDash(employee.retirementDate))
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        ServiceInfoRow("કુલ નોકરીનો સમય", DateTimeHelper.calculateServiceDurationGujarati(employee.joinDate), highlight = true)
                        ServiceInfoRow("નિવૃત્તિમાં બાકી સમય", DateTimeHelper.calculateRetirementRemainingGujarati(employee.retirementDate), highlight = true)
                        if (employee.bloodGroup.isNotBlank()) {
                            ServiceInfoRow("બ્લડ ગ્રુપ", employee.bloodGroup)
                        }
                        if (employee.emergencyContactName.isNotBlank() || employee.emergencyContactPhone.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("ઇમરજન્સી સંપર્ક", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = listOf(employee.emergencyContactName, employee.emergencyContactPhone).filter { it.isNotBlank() }.joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (employee.emergencyContactPhone.isNotBlank()) {
                                    DirectContactButtons(mobileNumber = employee.emergencyContactPhone, compact = true)
                                }
                            }
                        }
                    }

                    // Leave Balance (Permanent — Used & Remaining against Annual Limits) OR Muster Roll Summary (Temporary)
                    if (isPermanent) {
                        val clLimit = StaffServiceBookPdfExporter.ANNUAL_CL_LIMIT
                        val elLimit = StaffServiceBookPdfExporter.ANNUAL_EL_LIMIT
                        val mlLimit = StaffServiceBookPdfExporter.ANNUAL_ML_LIMIT
                        val clRem = (clLimit - yearlyLeaves.clDays).coerceAtLeast(0)
                        val elRem = (elLimit - yearlyLeaves.elDays).coerceAtLeast(0)
                        val mlRem = (mlLimit - yearlyLeaves.mlDays).coerceAtLeast(0)
                        ServiceSectionCard(title = "$currentYear ની રજાઓનો હિસાબ (વાર્ષિક મર્યાદા અને બાકી)", icon = Icons.Filled.EventAvailable) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LeaveBalanceBox(
                                    label = "CL પરચુરણ",
                                    used = yearlyLeaves.clDays,
                                    limit = clLimit,
                                    remaining = clRem,
                                    color = HrmsExecPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                LeaveBalanceBox(
                                    label = "EL અર્જિત",
                                    used = yearlyLeaves.elDays,
                                    limit = elLimit,
                                    remaining = elRem,
                                    color = HrmsExecSlateDark,
                                    modifier = Modifier.weight(1f)
                                )
                                LeaveBalanceBox(
                                    label = "ML મેડિકલ",
                                    used = yearlyLeaves.mlDays,
                                    limit = mlLimit,
                                    remaining = mlRem,
                                    color = HrmsExecGold,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text(
                                text = "કુલ લીધેલી રજા: ${yearlyLeaves.totalLeaves} દિવસ  •  વાર્ષિક મર્યાદા: CL $clLimit | EL $elLimit | ML $mlLimit",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = HrmsExecSlate,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    } else {
                        val daysTxt = monthStats.effectiveMusterDays.let {
                            if (it % 1.0 == 0.0) it.toInt().toString() else String.format(Locale.US, "%.1f", it)
                        }
                        ServiceSectionCard(title = "માસિક મસ્ટર રોલ (${DateTimeHelper.gujaratiMonthLabel(selectedMonth)})", icon = Icons.Filled.Payments) {
                            ServiceInfoRow("હાજર દિવસો (P)", "$daysTxt દિવસ", highlight = true)
                            ServiceInfoRow("દૈનિક વેતન દર", if (employee.dailyWageRate > 0.0) "₹${String.format(Locale.US, "%.0f", employee.dailyWageRate)} / દિવસ" else "નોંધાયેલ નથી")
                            if (employee.dailyWageRate > 0.0) {
                                ServiceInfoRow(
                                    "અંદાજિત માસિક બિલ",
                                    "₹${String.format(Locale.US, "%.0f", monthStats.estimatedWage(employee.dailyWageRate))}",
                                    highlight = true
                                )
                            }
                        }
                    }

                    // Assigned Duties as Colored Tags
                    if (employee.assignedDuty.isNotBlank()) {
                        ServiceSectionCard(title = "ફાળવેલ કામગીરી", icon = Icons.Filled.TaskAlt) {
                            DutyTagChipRow(rawDuties = employee.assignedDuty, maxVisible = 12)
                        }
                    }

                    // Transfer / Service History Timeline
                    ServiceSectionCard(title = "બદલી અને નોકરી ઇતિહાસ (Transfer History)", icon = Icons.Filled.SwapHoriz) {
                        if (transferLines.isEmpty()) {
                            Text(
                                text = "હજી કોઈ બદલી કે સ્થિતિ ફેરફારની નોંધ નથી. બીટ, પોસ્ટ કે સ્થિતિ બદલતા DD/MM/YYYY સાથે આપમેળે અહીં નોંધાશે.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            transferLines.forEach { line ->
                                Surface(
                                    color = HrmsExecBg,
                                    border = BorderStroke(0.8.dp, HrmsExecBorder),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = HrmsExecSlateDark,
                                        modifier = Modifier.padding(9.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Recent Attendance History — clean rows: date + compact duty tags + right-aligned colored status badge
                    ServiceSectionCard(title = "તાજેતરનો હાજરી ઇતિહાસ (${empAttendance.size} નોંધ)", icon = Icons.Filled.History) {
                        if (empAttendance.isEmpty()) {
                            Text("હજી કોઈ હાજરી નોંધાયેલ નથી.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            empAttendance.take(30).forEach { rec ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = DateTimeHelper.formatDisplayDate(rec.date),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = HrmsOfficialGreen
                                        )
                                        if (rec.dutyAllocation.isNotBlank()) {
                                            DutyTagChipRow(rawDuties = rec.dutyAllocation, maxVisible = 3)
                                        }
                                    }
                                    AttendanceStatusBadge(statusCode = rec.status)
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, contentDescription = null, tint = HrmsExecPrimary, modifier = Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = HrmsExecSlateDark)
    }
}

@Composable
private fun ServiceSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, HrmsExecBorder),
        colors = CardDefaults.cardColors(containerColor = HrmsExecSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionLabel(title, icon)
            content()
        }
    }
}

@Composable
private fun ServiceInfoRow(label: String, value: String, highlight: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = HrmsExecSlate)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.SemiBold,
            color = if (highlight) HrmsExecPrimary else HrmsExecSlateDark
        )
    }
}

@Composable
private fun LeaveBalanceBox(
    label: String,
    used: Int,
    limit: Int,
    remaining: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = HrmsExecBg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, HrmsExecBorder)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = HrmsExecSlate, maxLines = 1)
            Text(
                text = "બાકી: $remaining",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1
            )
            Text(
                text = "વપરાયેલ: $used/$limit",
                style = MaterialTheme.typography.labelSmall,
                color = HrmsExecSlate,
                maxLines = 1
            )
        }
    }
}
