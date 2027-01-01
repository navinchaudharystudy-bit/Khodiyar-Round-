package com.example.ui.eaglecall

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.eaglecall.*
import com.example.data.local.AttendanceEntity
import com.example.data.model.UserRole
import com.example.service.ActiveEagleCallAlarmUi
import com.example.service.EagleCallAlarmScheduler
import com.example.service.EagleCallAudioPlayer
import com.example.ui.staff.KarmyogiLiveStaffRecord
import com.example.ui.staff.KarmyogiLiveSyncRepository
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.NotoSansGujaratiFontFamily
import com.example.util.DateTimeHelper
import java.util.Locale

// Exact Theme Palette requested for Khodiyar Round Eagle Call module
private val EagleDeepGreen = Color(0xFF143627)
private val EagleLightGreen = Color(0xFF3E7A5D)
private val EagleGold = Color(0xFFB58D31)
private val EagleAlabaster = Color(0xFFF5F3EC)
private val EagleCardBorder = Color(0xFFE6EAE2)
private val EagleMutedText = Color(0xFF56665B)
private val EagleSwitchOff = Color(0xFFD6DDD7)

/**
 * Sleek per-user Eagle Call Reminder settings card placed inside Attendance, Settings modal, and Task Management.
 * Automatically persists offline in SharedPreferences and syncs to Firestore `users/{uid}/preferences/eagleCall`.
 */
@Composable
fun EagleCallReminderCard(
    ownerUid: String,
    userDisplayName: String,
    userRole: UserRole,
    attendance: List<AttendanceEntity>,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    defaultOpenSummary: Boolean = false
) {
    val context = LocalContext.current
    val userKey = remember(ownerUid, userDisplayName, userRole) {
        EagleCallStore.sanitizeUserKey(ownerUid, userDisplayName.ifBlank { userRole.name })
    }
    var settings by remember(userKey) {
        mutableStateOf(EagleCallStore.loadLocal(context, userKey, userRole))
    }
    var showTimeDialog by remember { mutableStateOf(false) }
    var showSummaryDialog by remember { mutableStateOf(defaultOpenSummary) }
    val isPreviewPlaying by EagleCallAudioPlayer.isPreviewPlaying.collectAsStateWithLifecycle()

    LaunchedEffect(ownerUid, userKey) {
        EagleCallStore.cacheActiveLocalOnly(context, userKey, settings)
        if (settings.enabled) {
            EagleCallAlarmScheduler.rescheduleDaily(context, settings)
        }
        EagleCallStore.fetchFromFirestoreIfNewer(
            context = context,
            ownerUid = ownerUid,
            userKey = userKey,
            localCurrent = settings
        ) { remote ->
            settings = remote
            if (remote.enabled) {
                EagleCallAlarmScheduler.rescheduleDaily(context, remote)
            } else {
                EagleCallAlarmScheduler.cancelDaily(context)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (EagleCallAudioPlayer.isPreviewPlaying.value) {
                EagleCallAudioPlayer.stop()
            }
        }
    }

    fun applySettings(next: EagleCallSettings, showToast: Boolean = true) {
        settings = next
        EagleCallStore.saveLocalAndSync(context, ownerUid, userKey, next)
        if (next.enabled) {
            EagleCallAlarmScheduler.rescheduleDaily(context, next)
            if (showToast) {
                onShowMessage("✓ ઇગલ કોલ રિમાઈન્ડર ${next.formattedTime12()} માટે સક્રિય થયું.")
            }
        } else {
            EagleCallAlarmScheduler.cancelDaily(context)
            if (showToast) {
                onShowMessage("ઇગલ કોલ રિમાઈન્ડર બંધ કરવામાં આવ્યું.")
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        applySettings(settings.copy(enabled = true), showToast = true)
        if (!granted) {
            onShowMessage("નોટિફિકેશન પરવાનગી આપશો તો સાંજે 5:25 PM એલાર્મ સમયસર દેખાશે.")
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, EagleCardBorder),
        shadowElevation = 1.5.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Per-user ON/OFF Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(EagleGold.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Campaign,
                        contentDescription = "ઇગલ કોલ રિમાઈન્ડર",
                        tint = EagleDeepGreen,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "ઇગલ કોલ રિમાઈન્ડર (5:30 PM)",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = EagleDeepGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (settings.enabled) Color(0xFFE5F2E8) else Color(0xFFF1F1EE)
                        ) {
                            Text(
                                text = if (settings.enabled) "ચાલુ" else "બંધ",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp,
                                color = if (settings.enabled) EagleLightGreen else EagleMutedText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "નાઈટ ડ્યુટી & સ્ટાફ ટાઈમ રિપોર્ટ • ${settings.formattedTime12()}",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.5.sp,
                        color = EagleMutedText
                    )
                }
                Switch(
                    checked = settings.enabled,
                    onCheckedChange = { enable ->
                        if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                return@Switch
                            }
                        }
                        applySettings(settings.copy(enabled = enable))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = EagleLightGreen,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = EagleSwitchOff,
                        uncheckedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier.testTag("eagle_call_enabled_switch")
                )
            }

            HorizontalDivider(thickness = 0.8.dp, color = EagleCardBorder)

            // Time & Ringtone Controls Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EagleAlabaster,
                    border = BorderStroke(1.dp, EagleGold.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showTimeDialog = true }
                        .testTag("eagle_call_time_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Alarm,
                            contentDescription = "સમય બદલો",
                            tint = EagleDeepGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "રિમાઈન્ડર સમય",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 10.sp,
                                color = EagleMutedText
                            )
                            Text(
                                text = settings.formattedTime12(),
                                fontFamily = HeaderEnglishSansFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = EagleDeepGreen
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (settings.ringEnabled) Color(0xFFE7F2EA) else Color(0xFFF3F3F0),
                    border = BorderStroke(
                        1.dp,
                        if (settings.ringEnabled) EagleLightGreen.copy(alpha = 0.55f) else EagleCardBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            applySettings(settings.copy(ringEnabled = !settings.ringEnabled), showToast = false)
                            onShowMessage(
                                if (!settings.ringEnabled) "✓ રિંગટોન એલાર્મ ચાલુ." else "ફક્ત સાયલન્ટ નોટિફિકેશન."
                            )
                        }
                        .testTag("eagle_call_ring_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (settings.ringEnabled) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeOff,
                            contentDescription = "રિંગટોન ચાલુ/બંધ",
                            tint = if (settings.ringEnabled) EagleDeepGreen else EagleMutedText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (settings.ringEnabled) "રિંગ ચાલુ" else "સાયલન્ટ",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = if (settings.ringEnabled) EagleDeepGreen else EagleMutedText
                        )
                    }
                }
            }

            // Snooze chips + Ring Test
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "સ્નૂઝ:",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EagleMutedText
                    )
                    listOf(5, 10, 15).forEach { mins ->
                        val selected = settings.snoozeMinutes == mins
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (selected) EagleDeepGreen else EagleAlabaster,
                            border = BorderStroke(1.dp, if (selected) EagleDeepGreen else EagleCardBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    applySettings(settings.copy(snoozeMinutes = mins), showToast = false)
                                }
                                .testTag("eagle_call_snooze_${mins}")
                        ) {
                            Text(
                                text = "$mins મિ.",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else EagleDeepGreen,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                TextButton(
                    onClick = { EagleCallAudioPlayer.startPreview(context) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("eagle_call_test_ring_btn")
                ) {
                    Icon(
                        imageVector = if (isPreviewPlaying) Icons.Filled.Stop else Icons.Outlined.MusicNote,
                        contentDescription = "રિંગ ટેસ્ટ",
                        tint = if (isPreviewPlaying) Color(0xFFDC2626) else EagleGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = if (isPreviewPlaying) "બંધ" else "ટેસ્ટ",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = if (isPreviewPlaying) Color(0xFFDC2626) else EagleDeepGreen
                    )
                }
            }

            // Controls Row 2: Editable Eagle Call Phone Number + Direct Dial Button
            var phoneDraft by remember(settings.phoneNumber) { mutableStateOf(settings.phoneNumber) }
            var isEditingPhone by remember { mutableStateOf(settings.phoneNumber.isBlank()) }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = phoneDraft,
                        onValueChange = { phoneDraft = it.filter { ch -> ch.isDigit() || ch == '+' || ch == '-' || ch == ' ' }.take(18) },
                        enabled = isEditingPhone,
                        label = {
                            Text(
                                text = "ઇગલ કોલ નંબર:",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 11.5.sp
                            )
                        },
                        placeholder = {
                            Text(
                                text = "દા.ત. 9876543210",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 12.sp
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    if (isEditingPhone) {
                                        val cleaned = phoneDraft.trim()
                                        applySettings(settings.copy(phoneNumber = cleaned), showToast = false)
                                        isEditingPhone = false
                                        onShowMessage(
                                            if (cleaned.isNotBlank()) "✓ ઇગલ કોલ નંબર સેવ થયો."
                                            else "ઇગલ કોલ નંબર સાફ કર્યો."
                                        )
                                    } else {
                                        isEditingPhone = true
                                    }
                                },
                                modifier = Modifier.testTag("eagle_call_phone_edit_save_btn")
                            ) {
                                Icon(
                                    imageVector = if (isEditingPhone) Icons.Filled.CheckCircle else Icons.Outlined.Edit,
                                    contentDescription = if (isEditingPhone) "નંબર સેવ કરો" else "નંબર બદલો",
                                    tint = if (isEditingPhone) EagleLightGreen else EagleDeepGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EagleDeepGreen,
                            unfocusedBorderColor = EagleCardBorder,
                            disabledBorderColor = EagleCardBorder,
                            disabledTextColor = EagleDeepGreen,
                            disabledLabelColor = EagleMutedText
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("eagle_call_phone_input")
                    )

                    Button(
                        onClick = {
                            val activeNumber = (if (isEditingPhone) phoneDraft else settings.phoneNumber)
                                .trim()
                                .filter { it.isDigit() || it == '+' }
                            if (activeNumber.isBlank()) {
                                isEditingPhone = true
                                onShowMessage("પહેલા ઇગલ કોલ નંબર દાખલ કરીને સેવ કરો.")
                                return@Button
                            }
                            if (isEditingPhone && phoneDraft.trim() != settings.phoneNumber.trim()) {
                                applySettings(settings.copy(phoneNumber = phoneDraft.trim()), showToast = false)
                                isEditingPhone = false
                            }
                            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$activeNumber"))
                            runCatching { context.startActivity(dialIntent) }
                                .onFailure { onShowMessage("ફોન ડાયલર ખોલી શકાયું નથી.") }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EagleLightGreen,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("eagle_call_direct_dial_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Call,
                            contentDescription = "સીધો કોલ કરો",
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "સીધો કોલ કરો",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            // Live Staff Timing Summary Action Button (Outlined Forest Heritage)
            OutlinedButton(
                onClick = { showSummaryDialog = true },
                border = BorderStroke(1.2.dp, EagleDeepGreen),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = EagleDeepGreen),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("eagle_call_open_summary_btn")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Assessment,
                    contentDescription = null,
                    tint = EagleGold,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "આજનો સ્ટાફ ટાઈમ રિપોર્ટ જુઓ (5:30 PM)",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (showTimeDialog) {
        EagleCallTimePickerDialog(
            initialHour = settings.hour24,
            initialMinute = settings.minute,
            onDismiss = { showTimeDialog = false },
            onSave = { h, m ->
                showTimeDialog = false
                val formatted = String.format(Locale.US, "%02d:%02d", h, m)
                applySettings(settings.copy(reminderTime = formatted))
            }
        )
    }

    if (showSummaryDialog) {
        EagleCallLiveSummaryDialog(
            attendance = attendance,
            onDismiss = { showSummaryDialog = false },
            onShowMessage = onShowMessage
        )
    }
}

@Composable
fun EagleCallSettingsModalDialog(
    ownerUid: String,
    userDisplayName: String,
    userRole: UserRole,
    attendance: List<AttendanceEntity>,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EagleAlabaster,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Campaign,
                    contentDescription = null,
                    tint = EagleDeepGreen,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "ઇગલ કોલ રિમાઈન્ડર",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = EagleDeepGreen
                )
            }
        },
        text = {
            EagleCallReminderCard(
                ownerUid = ownerUid,
                userDisplayName = userDisplayName,
                userRole = userRole,
                attendance = attendance,
                onShowMessage = onShowMessage
            )
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("પૂર્ણ", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold, color = EagleDeepGreen)
            }
        }
    )
}

@Composable
fun EagleCallLiveSummaryDialog(
    attendance: List<AttendanceEntity>,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val todayIso = remember { DateTimeHelper.todayIso() }
    var liveRecords by remember { mutableStateOf<List<KarmyogiLiveStaffRecord>>(emptyList()) }
    var tonightDuties by remember { mutableStateOf<List<EagleCallTonightDuty>>(emptyList()) }
    var isOfflineCache by remember { mutableStateOf(false) }

    DisposableEffect(todayIso) {
        val reg = KarmyogiLiveSyncRepository.listenTodayAllStaff(
            context = context,
            dateIso = todayIso,
            onResult = { list ->
                liveRecords = list
                isOfflineCache = false
            },
            onError = {
                isOfflineCache = true
            }
        )
        EagleCallStore.loadTonightDuties(context, todayIso) { list ->
            tonightDuties = list
        }
        onDispose { reg?.remove() }
    }

    val rows = remember(todayIso, liveRecords, attendance, isOfflineCache) {
        val merged = EagleCallStore.buildStaffTimingRows(todayIso, liveRecords, attendance)
        if (merged.isNotEmpty()) {
            EagleCallStore.cacheSummaryRows(context, todayIso, merged)
            merged
        } else {
            EagleCallStore.loadCachedSummaryRows(context, todayIso)
        }
    }

    val activeInCount = remember(rows) { rows.count { it.statusCode == "IN" || it.statusCode == "P" || it.statusCode == "OD" } }
    val outCount = remember(rows) { rows.count { it.statusCode == "OUT" } }
    val leaveCount = remember(rows) { rows.count { it.statusCode == "LEAVE" || it.statusCode == "L" || it.statusCode == "WO" || it.statusCode == "HD" } }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EagleAlabaster,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "લાઈવ સ્ટાફ ટાઈમિંગ રિપોર્ટ",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.5.sp,
                    color = EagleDeepGreen
                )
                Text(
                    text = "$todayIso • 5:30 PM ઇગલ કોલ${if (isOfflineCache) " (ઓફલાઈન કેશ)" else " (લાઈવ)"}",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 11.5.sp,
                    color = EagleLightGreen,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val arrivedCount = remember(rows) { rows.count { it.firstInTime.isNotBlank() || it.statusCode == "IN" || it.statusCode == "P" || it.statusCode == "OD" } }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SummaryStatPill("આવ્યા", arrivedCount, Color(0xFF1E6B43), Modifier.weight(1f))
                    SummaryStatPill("ગયા", outCount, EagleDeepGreen, Modifier.weight(1f))
                    SummaryStatPill("● ફરજ પર", activeInCount, Color(0xFF0F766E), Modifier.weight(1f))
                    SummaryStatPill("રજા/WO", leaveCount, EagleGold, Modifier.weight(1f))
                }

                // Tonight's Duty from patrol_schedules
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, EagleGold.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NightlightRound,
                                contentDescription = null,
                                tint = EagleGold,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "આજની રાત્રિની પેટ્રોલિંગ ફરજ",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = EagleDeepGreen
                            )
                        }
                        if (tonightDuties.isEmpty()) {
                            Text(
                                text = "આજે રાત્રિ પેટ્રોલિંગ શેડ્યૂલ (patrol_schedules) માં કોઈ ફરજ નોંધાયેલ નથી.",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 11.5.sp,
                                color = EagleMutedText
                            )
                        } else {
                            tonightDuties.forEach { d ->
                                Text(
                                    text = "${d.roundName}${if (d.teamCode.isNotBlank()) " • ટીમ ${d.teamCode}" else ""} (${d.patrolTypeLabel})",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = EagleDeepGreen
                                )
                                if (d.beats.isNotEmpty()) {
                                    Text(
                                        text = "બીટ: ${d.beats.joinToString(" • ")}",
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontSize = 11.5.sp,
                                        color = EagleLightGreen
                                    )
                                }
                                if (d.staffNames.isNotEmpty()) {
                                    Text(
                                        text = "સ્ટાફ: ${d.staffNames.joinToString(", ")}",
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontSize = 11.5.sp,
                                        color = EagleDeepGreen
                                    )
                                }
                                if (d.timeWindow.isNotBlank() || d.startEndLocation.isNotBlank()) {
                                    Text(
                                        text = listOf(d.timeWindow, d.startEndLocation).filter { it.isNotBlank() }.joinToString(" • "),
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontSize = 11.sp,
                                        color = EagleMutedText
                                    )
                                }
                            }
                        }
                    }
                }

                // Live Staff Timings List
                Text(
                    text = "સ્ટાફ હાજરી અને ટાઈમિંગ",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = EagleDeepGreen
                )

                if (rows.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, EagleCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "આજે હજી કોઈ હાજરી (IN/OUT) રેકોર્ડ મળ્યો નથી.",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 12.sp,
                            color = EagleMutedText,
                            modifier = Modifier.padding(14.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    rows.forEach { row ->
                        val (chipBg, chipFg) = when (row.statusCode) {
                            "IN", "P", "OD" -> Color(0xFFE5F2E8) to Color(0xFF14532D)
                            "A" -> Color(0xFFFEE2E2) to Color(0xFF991B1B)
                            "LEAVE", "L", "WO", "HD" -> Color(0xFFFFF8E6) to Color(0xFF8A5A00)
                            else -> Color(0xFFF0F2EE) to EagleDeepGreen
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, EagleCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = row.staffName,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = EagleDeepGreen,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Surface(shape = RoundedCornerShape(50), color = chipBg) {
                                        Text(
                                            text = row.statusLabelGu,
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            color = chipFg,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (row.beatOrRound.isNotBlank()) {
                                    Text(
                                        text = row.beatOrRound,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontSize = 11.sp,
                                        color = EagleMutedText
                                    )
                                }
                                if (row.firstInTime.isNotBlank() || row.lastOutOrPunchTime.isNotBlank() || row.activeDurationLabel.isNotBlank()) {
                                    val timeLine = buildList {
                                        if (row.firstInTime.isNotBlank()) add("IN: ${row.firstInTime}")
                                        if (row.lastOutOrPunchTime.isNotBlank() && row.lastOutOrPunchTime != row.firstInTime) {
                                            add("OUT: ${row.lastOutOrPunchTime}")
                                        }
                                        if (row.activeDurationLabel.isNotBlank()) add("કુલ: ${row.activeDurationLabel}")
                                    }.joinToString(" • ")
                                    Text(
                                        text = timeLine,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = EagleLightGreen
                                    )
                                }
                                if (row.note.isNotBlank()) {
                                    Text(
                                        text = row.note,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontSize = 10.5.sp,
                                        color = EagleMutedText,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    val text = EagleCallStore.formatShareableSummary(todayIso, rows, tonightDuties)
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cb?.setPrimaryClip(ClipData.newPlainText("EagleCallReport", text))
                    onShowMessage("✓ ઇગલ કોલ રિપોર્ટ કોપી થઈ ગયો.")
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("eagle_call_copy_report_btn")
            ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = EagleDeepGreen, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("કોપી", fontFamily = NotoSansGujaratiFontFamily, color = EagleDeepGreen, fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(
                    onClick = {
                        val text = EagleCallStore.formatShareableSummary(todayIso, rows, tonightDuties)
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(sendIntent, "ઇગલ કોલ રિપોર્ટ શેર કરો"))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EagleDeepGreen),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("eagle_call_share_report_btn")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("શેર", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("બંધ", fontFamily = NotoSansGujaratiFontFamily, color = EagleMutedText)
                }
            }
        }
    )
}

@Composable
private fun SummaryStatPill(label: String, value: Int, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value.toString(),
                fontFamily = HeaderEnglishSansFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = accent
            )
            Text(
                text = label,
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 9.5.sp,
                color = EagleMutedText,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EagleCallTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onSave: (hour24: Int, minute: Int) -> Unit
) {
    var hour by remember { mutableIntStateOf(initialHour) }
    var minute by remember { mutableIntStateOf(initialMinute) }

    val preview = remember(hour, minute) {
        EagleCallSettings(reminderTime = String.format(Locale.US, "%02d:%02d", hour, minute)).formattedTime12()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Text(
                text = "ઇગલ કોલ રિમાઈન્ડર સમય",
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.5.sp,
                color = EagleDeepGreen
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EagleAlabaster,
                    border = BorderStroke(1.dp, EagleGold.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = preview,
                        fontFamily = HeaderEnglishSansFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = EagleDeepGreen,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TimeStepper("કલાક", hour, { hour = if (hour <= 0) 23 else hour - 1 }, { hour = if (hour >= 23) 0 else hour + 1 })
                    Text(":", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = EagleDeepGreen)
                    TimeStepper("મિનિટ", minute, { minute = if (minute <= 0) 59 else minute - 1 }, { minute = if (minute >= 59) 0 else minute + 1 })
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Triple(17, 20, "5:20"),
                        Triple(17, 25, "5:25"),
                        Triple(17, 30, "5:30")
                    ).forEach { (ph, pm, label) ->
                        val active = hour == ph && minute == pm
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (active) EagleDeepGreen else EagleAlabaster,
                            border = BorderStroke(1.dp, if (active) EagleDeepGreen else EagleCardBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    hour = ph
                                    minute = pm
                                }
                        ) {
                            Text(
                                text = "$label PM",
                                fontFamily = HeaderEnglishSansFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                color = if (active) Color.White else EagleDeepGreen,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(hour, minute) },
                colors = ButtonDefaults.buttonColors(containerColor = EagleDeepGreen),
                shape = RoundedCornerShape(50),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("સેટ કરો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("રદ", fontFamily = NotoSansGujaratiFontFamily, color = EagleMutedText)
            }
        }
    )
}

@Composable
private fun TimeStepper(label: String, value: Int, onDec: () -> Unit, onInc: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, fontFamily = NotoSansGujaratiFontFamily, fontSize = 11.sp, color = EagleMutedText)
        IconButton(onClick = onInc) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "$label વધારો", tint = EagleDeepGreen)
        }
        Text(
            text = String.format(Locale.US, "%02d", value),
            fontFamily = HeaderEnglishSansFamily,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = EagleDeepGreen
        )
        IconButton(onClick = onDec) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "$label ઘટાડો", tint = EagleDeepGreen)
        }
    }
}

@Composable
fun ActiveEagleCallAlarmDialog(
    alarm: ActiveEagleCallAlarmUi,
    onSnooze: () -> Unit,
    onOpenSummary: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        icon = {
            Icon(
                imageVector = Icons.Filled.NotificationsActive,
                contentDescription = null,
                tint = EagleGold,
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Text(
                text = alarm.title,
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = EagleDeepGreen,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = alarm.body,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                    color = EagleMutedText,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onOpenSummary,
                    colors = ButtonDefaults.buttonColors(containerColor = EagleDeepGreen),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("લાઈવ સ્ટાફ ટાઈમિંગ રિપોર્ટ જુઓ", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            OutlinedButton(
                onClick = onSnooze,
                border = BorderStroke(1.dp, EagleGold),
                shape = RoundedCornerShape(50),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("સ્નૂઝ (${alarm.snoozeMinutes} મિ.)", fontFamily = NotoSansGujaratiFontFamily, color = EagleDeepGreen, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, Color(0xFFDC2626)),
                shape = RoundedCornerShape(50),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("બંધ કરો", fontFamily = NotoSansGujaratiFontFamily, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
            }
        }
    )
}
