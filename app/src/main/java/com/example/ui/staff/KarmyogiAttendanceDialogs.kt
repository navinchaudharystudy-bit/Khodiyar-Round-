package com.example.ui.staff

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.NotoSansGujaratiFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.scrollIntoViewOnFocus(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    return this
        .bringIntoViewRequester(requester)
        .onFocusEvent { state ->
            if (state.isFocused) {
                scope.launch {
                    delay(220L)
                    requester.bringIntoView()
                }
            }
        }
}

/**
 * Detailed Government Staff Profile Sheet (editable & persisted offline-first + synced on punch).
 * Uses a full-height scrollable layout with fixed header/save bar and bring-into-view focus handling
 * so mobile keyboard never covers inputs or action buttons.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KarmyogiProfileSheet(
    currentProfile: KarmyogiProfile,
    onSave: (KarmyogiProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var fullName by remember { mutableStateOf(currentProfile.fullName) }
    var designation by remember { mutableStateOf(currentProfile.designation) }
    var hrmsId by remember { mutableStateOf(currentProfile.hrmsId) }
    var mobileNumber by remember { mutableStateOf(currentProfile.mobileNumber) }
    var division by remember { mutableStateOf(currentProfile.division) }
    var rangeName by remember { mutableStateOf(currentProfile.rangeName) }
    var roundName by remember { mutableStateOf(currentProfile.roundName) }
    var beatName by remember { mutableStateOf(currentProfile.beatName) }
    var cadre by remember { mutableStateOf(currentProfile.cadre) }
    var gender by remember { mutableStateOf(currentProfile.gender) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = KarmyogiCardWhite,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .imePadding()
                .navigationBarsPadding()
        ) {
            // Fixed Top Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "કર્મચારી પ્રોફાઈલ (કર્મયોગી HRMS)",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.5.sp,
                        color = KarmyogiForestGreen,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "બંધ કરો",
                            tint = KarmyogiTextMuted
                        )
                    }
                }
                Text(
                    text = "પૂરું નામ, હોદ્દો, HRMS ID, ફરજનું સ્થળ, કેડર અને જાતિ અહીં સાચવો.",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 12.sp,
                    color = KarmyogiTextMuted
                )
            }
            HorizontalDivider(thickness = 0.8.dp, color = KarmyogiBorder)

            // Scrollable Form Area (with generous bottom padding for smooth keyboard clearance)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Personal details card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = KarmyogiWarmIvory,
                    border = BorderStroke(1.dp, KarmyogiBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "મૂળભૂત વિગતો",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = KarmyogiHeritageGold
                        )
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("કર્મચારીનું પૂરું નામ", fontFamily = NotoSansGujaratiFontFamily) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .scrollIntoViewOnFocus()
                                .testTag("profile_fullname_input")
                        )
                        OutlinedTextField(
                            value = designation,
                            onValueChange = { designation = it },
                            label = { Text("હોદ્દો (વનરક્ષક / ફોરેસ્ટર / RFO)", fontFamily = NotoSansGujaratiFontFamily) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .scrollIntoViewOnFocus()
                                .testTag("profile_designation_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = hrmsId,
                                onValueChange = { hrmsId = it },
                                label = { Text("HRMS / ID", fontFamily = NotoSansGujaratiFontFamily) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .scrollIntoViewOnFocus()
                                    .testTag("profile_hrms_input")
                            )
                            OutlinedTextField(
                                value = mobileNumber,
                                onValueChange = { mobileNumber = it.filter { c -> c.isDigit() || c == '+' }.take(13) },
                                label = { Text("મોબાઈલ નં.", fontFamily = NotoSansGujaratiFontFamily) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .scrollIntoViewOnFocus()
                                    .testTag("profile_mobile_input")
                            )
                        }
                    }
                }

                // Posting location card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = KarmyogiWarmIvory,
                    border = BorderStroke(1.dp, KarmyogiBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "ફરજનું સ્થળ",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = KarmyogiHeritageGold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = division,
                                onValueChange = { division = it },
                                label = { Text("ડિવિઝન", fontFamily = NotoSansGujaratiFontFamily) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).scrollIntoViewOnFocus()
                            )
                            OutlinedTextField(
                                value = rangeName,
                                onValueChange = { rangeName = it },
                                label = { Text("રેન્જ", fontFamily = NotoSansGujaratiFontFamily) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).scrollIntoViewOnFocus()
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = roundName,
                                onValueChange = { roundName = it },
                                label = { Text("રાઉન્ડ", fontFamily = NotoSansGujaratiFontFamily) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).scrollIntoViewOnFocus()
                            )
                            OutlinedTextField(
                                value = beatName,
                                onValueChange = { beatName = it },
                                label = { Text("બીટ / વિસ્તાર", fontFamily = NotoSansGujaratiFontFamily) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).scrollIntoViewOnFocus().testTag("profile_beat_area_input")
                            )
                        }
                    }
                }

                // Cadre Selector (3 options: Regular, Fix-Pay, Contract Based)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "કેડર (Cadre)",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = KarmyogiTextPrimary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        KarmyogiCadre.entries.forEach { option ->
                            val selected = cadre == option
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) KarmyogiForestGreen else KarmyogiWarmIvory,
                                border = BorderStroke(
                                    1.2.dp,
                                    if (selected) KarmyogiForestGreen else KarmyogiBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { cadre = option }
                                    .testTag("karmyogi_cadre_${option.code.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = option.fullLabelGu,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        color = if (selected) Color.White else KarmyogiTextPrimary
                                    )
                                    if (selected) {
                                        Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Gender Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "જાતિ (Gender) — GCS રજા નિયમો, 2002 માટે",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = KarmyogiTextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        KarmyogiGender.entries.forEach { option ->
                            val selected = gender == option
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) KarmyogiForestGreen else KarmyogiWarmIvory,
                                border = BorderStroke(
                                    1.2.dp,
                                    if (selected) KarmyogiForestGreen else KarmyogiBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { gender = option }
                                    .testTag("karmyogi_gender_${option.code.lowercase()}")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                                    Text(
                                        text = option.labelGu,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = if (selected) Color.White else KarmyogiTextPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                // Generous bottom spacer (pb-24 equivalent) for comfortable scrolling above keyboard
                Spacer(Modifier.height(72.dp))
            }

            // Fixed Bottom Save Action Bar (always visible above keyboard & nav bar)
            Surface(
                color = KarmyogiCardWhite,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(thickness = 0.8.dp, color = KarmyogiBorder)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Button(
                            onClick = {
                                onSave(
                                    KarmyogiProfile(
                                        fullName = fullName.trim(),
                                        designation = designation.trim().ifBlank { "વનરક્ષક" },
                                        hrmsId = hrmsId.trim(),
                                        mobileNumber = mobileNumber.trim(),
                                        division = division.trim().ifBlank { "જૂનાગઢ વન વિભાગ" },
                                        rangeName = rangeName.trim().ifBlank { "ડુંગર દક્ષિણ રેન્જ" },
                                        roundName = roundName.trim().ifBlank { "ખોડિયાર રાઉન્ડ" },
                                        beatName = beatName.trim().ifBlank { "દુબડી બીટ" },
                                        cadre = cadre,
                                        gender = gender,
                                        isConfigured = true
                                    )
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = KarmyogiForestGreen),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("karmyogi_profile_save_btn")
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "પ્રોફાઈલ સેવ કરો",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean Manual Time Picker Popup for Punch In / Punch Out.
 * - Reason chips & optional note input removed cleanly.
 * - Captures user-selected time (e.g., 08:30 AM); actual submit timestamp & GPS are recorded automatically.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KarmyogiPunchNoteSheet(
    punchType: String, // "IN" or "OUT"
    onConfirm: (selectedHour24: Int, selectedMinute: Int, selectedTimeDisplay: String) -> Unit,
    onDismiss: () -> Unit
) {
    val isIn = punchType == "IN"
    val accent = if (isIn) KarmyogiForestGreen else KarmyogiRustRed
    val accentBg = if (isIn) KarmyogiStatusGreenBg else KarmyogiRustRedBg

    val nowCal = remember { Calendar.getInstance() }
    var selectedHour24 by remember { mutableIntStateOf(nowCal.get(Calendar.HOUR_OF_DAY)) }
    var selectedMinute by remember { mutableIntStateOf(nowCal.get(Calendar.MINUTE)) }
    var showTimePickerDialog by remember { mutableStateOf(false) }
    var useKeyboardInput by remember { mutableStateOf(false) }

    val selectedTimeDisplay = remember(selectedHour24, selectedMinute) {
        formatHourMinuteAmPm(selectedHour24, selectedMinute)
    }

    if (showTimePickerDialog) {
        val pickerState = rememberTimePickerState(
            initialHour = selectedHour24,
            initialMinute = selectedMinute,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePickerDialog = false },
            containerColor = KarmyogiCardWhite,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "ચોક્કસ સમય પસંદ કરો",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = KarmyogiForestGreen
                    )
                    IconButton(
                        onClick = { useKeyboardInput = !useKeyboardInput },
                        modifier = Modifier.testTag("karmyogi_time_mode_toggle")
                    ) {
                        Icon(
                            imageVector = if (useKeyboardInput) Icons.Outlined.Schedule else Icons.Outlined.Keyboard,
                            contentDescription = if (useKeyboardInput) "ઘડિયાળ" else "કીબોર્ડ",
                            tint = KarmyogiHeritageGold
                        )
                    }
                }
            },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (useKeyboardInput) {
                        TimeInput(
                            state = pickerState,
                            colors = TimePickerDefaults.colors(
                                periodSelectorSelectedContainerColor = accent,
                                periodSelectorSelectedContentColor = Color.White,
                                timeSelectorSelectedContainerColor = accentBg,
                                timeSelectorSelectedContentColor = accent
                            )
                        )
                    } else {
                        TimePicker(
                            state = pickerState,
                            colors = TimePickerDefaults.colors(
                                clockDialSelectedContentColor = Color.White,
                                selectorColor = accent,
                                periodSelectorSelectedContainerColor = accent,
                                periodSelectorSelectedContentColor = Color.White,
                                timeSelectorSelectedContainerColor = accentBg,
                                timeSelectorSelectedContentColor = accent
                            )
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedHour24 = pickerState.hour
                        selectedMinute = pickerState.minute
                        showTimePickerDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Text("પસંદ કરો", fontFamily = NotoSansGujaratiFontFamily, color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePickerDialog = false }) {
                    Text("રદ કરો", fontFamily = NotoSansGujaratiFontFamily, color = KarmyogiTextMuted)
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = KarmyogiCardWhite,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isIn) Icons.Filled.Check else Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Column {
                    Text(
                        text = if (isIn) "પ્રવેશ નોંધો (Punch In)" else "નિર્ગમન નોંધો (Punch Out)",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = accent
                    )
                    Text(
                        text = "ચોક્કસ સમય પસંદ કરો • GPS અને પંચ સમય આપમેળે સેવ થશે",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.5.sp,
                        color = KarmyogiTextMuted
                    )
                }
            }

            // Prominent Manual Time Picker Input Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = KarmyogiWarmIvory,
                border = BorderStroke(1.4.dp, KarmyogiHeritageGold.copy(alpha = 0.85f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showTimePickerDialog = true }
                    .testTag("karmyogi_time_picker_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(accentBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = "સમય",
                                tint = accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (isIn) "પ્રવેશનો સમય (Time)" else "નિર્ગમનનો સમય (Time)",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 11.sp,
                                color = KarmyogiTextMuted
                            )
                            Text(
                                text = selectedTimeDisplay,
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp,
                                color = KarmyogiForestGreen
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = KarmyogiCardWhite,
                        border = BorderStroke(1.dp, KarmyogiHeritageGold)
                    ) {
                        Text(
                            text = "સમય બદલો",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = KarmyogiForestGreen,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // Clean automatic audit info strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = KarmyogiStatusGreenBg.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GpsFixed,
                        contentDescription = null,
                        tint = KarmyogiStatusGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "ઓટોમેટિક GPS લોકેશન અને સબમિટ કર્યાનો એક્ચ્યુઅલ સમય ઓડિટ લોગમાં સુરક્ષિત થશે.",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = KarmyogiForestGreen
                    )
                }
            }

            Button(
                onClick = { onConfirm(selectedHour24, selectedMinute, selectedTimeDisplay) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("karmyogi_punch_confirm_btn")
            ) {
                Icon(
                    imageVector = if (isIn) Icons.Filled.Check else Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isIn) "પ્રવેશ પાક્કો કરો" else "નિર્ગમન પાક્કું કરો",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Color.White
                )
            }
        }
    }
}

/**
 * Editable Opening Leave Balance Dialog (CL, RH, EL, HPL).
 */
@Composable
fun KarmyogiLeaveBalanceEditDialog(
    balance: KarmyogiLeaveBalance,
    onSave: (KarmyogiLeaveBalance) -> Unit,
    onDismiss: () -> Unit
) {
    var clText by remember { mutableStateOf(balance.cl.toString()) }
    var rhText by remember { mutableStateOf(balance.rh.toString()) }
    var elText by remember { mutableStateOf(balance.el.toString()) }
    var hplText by remember { mutableStateOf(balance.hpl.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KarmyogiCardWhite,
        title = {
            Text(
                text = "રજા ખાતું સુધારો",
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                color = KarmyogiForestGreen
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "ઓપનિંગ બેલેન્સ દાખલ કરો:",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 12.5.sp,
                    color = KarmyogiTextMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = clText,
                        onValueChange = { clText = it.filter(Char::isDigit).take(3) },
                        label = { Text("CL", fontFamily = NotoSansGujaratiFontFamily) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rhText,
                        onValueChange = { rhText = it.filter(Char::isDigit).take(3) },
                        label = { Text("RH", fontFamily = NotoSansGujaratiFontFamily) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = elText,
                        onValueChange = { elText = it.filter(Char::isDigit).take(4) },
                        label = { Text("EL", fontFamily = NotoSansGujaratiFontFamily) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = hplText,
                        onValueChange = { hplText = it.filter(Char::isDigit).take(4) },
                        label = { Text("HPL", fontFamily = NotoSansGujaratiFontFamily) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        KarmyogiLeaveBalance(
                            cl = clText.toIntOrNull() ?: balance.cl,
                            rh = rhText.toIntOrNull() ?: balance.rh,
                            el = elText.toIntOrNull() ?: balance.el,
                            hpl = hplText.toIntOrNull() ?: balance.hpl
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = KarmyogiForestGreen)
            ) {
                Text("સેવ કરો", fontFamily = NotoSansGujaratiFontFamily, color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("રદ કરો", fontFamily = NotoSansGujaratiFontFamily, color = KarmyogiTextMuted)
            }
        }
    )
}

/**
 * GCS Leave Rules, 2002 Bottom Sheet — auto-filtered by user Cadre & Gender.
 * Includes HL (Half Day Leave) with First Half / Second Half selector.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KarmyogiLeaveBottomSheet(
    dateIso: String,
    profile: KarmyogiProfile,
    balance: KarmyogiLeaveBalance,
    allEntries: Map<String, KarmyogiDayEntry>,
    onConfirmLeave: (KarmyogiLeaveOption, String, String) -> Unit,
    onOpenProfile: () -> Unit,
    onDismiss: () -> Unit
) {
    val options = remember(profile) { filterLeaveOptionsForProfile(profile) }
    val grouped = remember(options) { options.groupBy { it.category } }
    var selectedOption by remember { mutableStateOf<KarmyogiLeaveOption?>(options.firstOrNull()) }
    var halfDaySlot by remember { mutableStateOf("સવારનો ભાગ (First Half)") }
    var noteText by remember { mutableStateOf("") }

    val clAdjacentWarning = remember(dateIso, selectedOption, allEntries) {
        selectedOption?.code == "CL" && isClAdjacentToElOrHpl(dateIso, allEntries)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = KarmyogiCardWhite,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "રજા પસંદ કરો (GCS Rules, 2002)",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.5.sp,
                        color = KarmyogiForestGreen
                    )
                    Text(
                        text = "${formatGujaratiFullDate(dateIso)} • ${profile.cadre.labelGu} • ${profile.gender.labelGu}",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.5.sp,
                        color = KarmyogiTextMuted
                    )
                }
                TextButton(onClick = onOpenProfile) {
                    Text("બદલો", fontFamily = NotoSansGujaratiFontFamily, color = KarmyogiHeritageGold, fontWeight = FontWeight.Bold)
                }
            }

            if (clAdjacentWarning) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFFBEB),
                    border = BorderStroke(1.dp, KarmyogiAmber.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = "ચેતવણી",
                            tint = KarmyogiAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "ચેતવણી: GCS રજા નિયમો, 2002 મુજબ CL (પરચુરણ રજા) ને EL અથવા HPL ની સીધી આગળ કે પાછળ જોડી શકાતી નથી.",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = Color(0xFF92400E)
                        )
                    }
                }
            }

            grouped.forEach { (category, catOptions) ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = category.titleGu,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                        color = KarmyogiHeritageGold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    catOptions.forEach { opt ->
                        val isSelected = selectedOption?.code == opt.code
                        val balancePreview = when (opt.balanceBucket) {
                            KarmyogiBalanceBucket.CL -> "બાકી: ${balance.cl}"
                            KarmyogiBalanceBucket.RH -> "બાકી: ${balance.rh}"
                            KarmyogiBalanceBucket.EL -> "બાકી: ${balance.el}"
                            KarmyogiBalanceBucket.HPL -> "બાકી: ${balance.hpl}"
                            KarmyogiBalanceBucket.NONE -> null
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) KarmyogiStatusGreenBg else KarmyogiWarmIvory,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 0.8.dp,
                                color = if (isSelected) KarmyogiForestGreen else KarmyogiBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedOption = opt }
                                .testTag("karmyogi_leave_opt_${opt.code.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(opt.dotColor)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = opt.titleGu,
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.5.sp,
                                            color = KarmyogiTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = opt.subtitleGu,
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontSize = 11.sp,
                                            color = KarmyogiTextMuted,
                                            maxLines = 2
                                        )
                                    }
                                    if (balancePreview != null) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = KarmyogiCardWhite,
                                            border = BorderStroke(0.8.dp, KarmyogiBorder)
                                        ) {
                                            Text(
                                                text = balancePreview,
                                                fontFamily = NotoSansGujaratiFontFamily,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = KarmyogiForestGreen,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }

                                // Half Day Leave (HL) First Half / Second Half selector
                                if (opt.code == "HL" && isSelected) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf(
                                            "સવારનો ભાગ (First Half)",
                                            "બપોરનો ભાગ (Second Half)"
                                        ).forEach { slot ->
                                            val slotSelected = halfDaySlot == slot
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (slotSelected) KarmyogiForestGreen else KarmyogiCardWhite,
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (slotSelected) KarmyogiForestGreen else KarmyogiHeritageGold.copy(alpha = 0.7f)
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 40.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { halfDaySlot = slot }
                                                    .testTag(
                                                        if (slot.contains("First")) "karmyogi_hl_first_half"
                                                        else "karmyogi_hl_second_half"
                                                    )
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp)
                                                ) {
                                                    Text(
                                                        text = slot,
                                                        fontFamily = NotoSansGujaratiFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 10.8.sp,
                                                        color = if (slotSelected) Color.White else KarmyogiForestGreen,
                                                        maxLines = 2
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
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("કારણ / નોંધ (વૈકલ્પિક)", fontFamily = NotoSansGujaratiFontFamily) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    selectedOption?.let { opt ->
                        val slot = if (opt.code == "HL") halfDaySlot else ""
                        onConfirmLeave(opt, noteText.trim(), slot)
                    }
                },
                enabled = selectedOption != null,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = KarmyogiForestGreen),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("karmyogi_confirm_leave_btn")
            ) {
                Text(
                    text = selectedOption?.let {
                        when {
                            it.code == "HL" -> "HL નોંધો (${if (halfDaySlot.contains("First")) "સવારનો ભાગ" else "બપોરનો ભાગ"})"
                            it.deductUnits == 2 -> "${it.shortCode} નોંધો (2× HPL કપાશે)"
                            else -> "${it.shortCode} રજા નોંધો"
                        }
                    } ?: "રજા નોંધો",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    color = Color.White
                )
            }
        }
    }
}

/**
 * Compact view/edit bottom sheet triggered when tapping any calendar date.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KarmyogiDayDetailSheet(
    dateIso: String,
    existingEntry: KarmyogiDayEntry?,
    onMarkPresent: () -> Unit,
    onOpenLeavePicker: () -> Unit,
    onMarkWeeklyOff: () -> Unit,
    onClearDay: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = KarmyogiCardWhite,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = formatGujaratiFullDate(dateIso),
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = KarmyogiForestGreen
            )
            if (existingEntry != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = KarmyogiWarmIvory,
                    border = BorderStroke(1.dp, KarmyogiBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(statusDotColor(existingEntry.statusCode))
                            )
                            Text(
                                text = existingEntry.labelGu,
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = KarmyogiTextPrimary
                            )
                        }
                        if (existingEntry.timestampDisplay.isNotBlank()) {
                            Text(
                                text = "સમય: ${existingEntry.timestampDisplay}",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 12.sp,
                                color = KarmyogiTextMuted
                            )
                        }
                        if (existingEntry.gpsSummary.isNotBlank()) {
                            Text(
                                text = existingEntry.gpsSummary,
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 11.5.sp,
                                color = KarmyogiStatusGreen
                            )
                        }
                        if (existingEntry.notes.isNotBlank()) {
                            Text(
                                text = "નોંધ: ${existingEntry.notes}",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 12.sp,
                                color = KarmyogiTextPrimary
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "આ તારીખ માટે હજી કોઈ હાજરી/રજા નોંધાયેલ નથી.",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 13.sp,
                    color = KarmyogiTextMuted
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onMarkPresent,
                    colors = ButtonDefaults.buttonColors(containerColor = KarmyogiForestGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text("હાજર (P)", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold, color = Color.White)
                }
                OutlinedButton(
                    onClick = onOpenLeavePicker,
                    border = BorderStroke(1.2.dp, KarmyogiHeritageGold),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text("રજા પસંદ કરો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold, color = KarmyogiForestGreen)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onMarkWeeklyOff,
                    border = BorderStroke(1.dp, KarmyogiBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 46.dp)
                ) {
                    Text("સાપ્તાહિક રજા (WO)", fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.5.sp, color = KarmyogiTextPrimary)
                }
                if (existingEntry != null) {
                    TextButton(
                        onClick = onClearDay,
                        modifier = Modifier.heightIn(min = 46.dp)
                    ) {
                        Text("નોંધ હટાવો", fontFamily = NotoSansGujaratiFontFamily, color = KarmyogiRed)
                    }
                }
            }
        }
    }
}
