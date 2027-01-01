package com.example.ui.tasks

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AttendanceEntity
import com.example.data.preferences.OfficerSession
import com.example.data.remote.GeminiNightDutyParser
import com.example.data.task.IndianDateUtil
import com.example.data.task.NightDutyScheduleEntry
import com.example.data.task.NightDutyScheduleStore
import com.example.service.NightDutyAlarmScheduler
import com.example.ui.eaglecall.EagleCallReminderCard
import com.example.ui.theme.NotoSansGujaratiFontFamily
import kotlinx.coroutines.launch

/**
 * Dedicated screen housing both:
 *  1. Daily 5:30 PM Eagle Call Reminder (editable phone number, direct dial, live staff report)
 *  2. Monthly Night Duty Patrak (PDF / Photo AI OCR parser + 09:00 AM / 06:00 PM ringing alarms)
 */
@Composable
fun NightDutyAndEagleScreen(
    session: OfficerSession,
    attendance: List<AttendanceEntity>,
    currentUserId: String,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var nightDuties by remember { mutableStateOf(NightDutyScheduleStore.loadAll(context)) }
    var isParsingNightDuty by remember { mutableStateOf(false) }

    var showNightDutyDialog by remember { mutableStateOf(false) }
    var editingNightDuty by remember { mutableStateOf<NightDutyScheduleEntry?>(null) }
    var nightDutyPendingDelete by remember { mutableStateOf<NightDutyScheduleEntry?>(null) }

    val activeStaffName = remember(session) { session.displayName.trim() }

    LaunchedEffect(Unit) {
        if (nightDuties.isNotEmpty()) {
            NightDutyAlarmScheduler.rescheduleForStaff(context, nightDuties, activeStaffName)
        }
    }

    fun persistNightDuties(next: List<NightDutyScheduleEntry>, toast: String? = null) {
        nightDuties = next
        NightDutyScheduleStore.saveAllLocal(context, next, activeStaffName)
        val count = NightDutyAlarmScheduler.rescheduleForStaff(context, next, activeStaffName)
        if (!toast.isNullOrBlank()) {
            onShowMessage(if (count > 0) "$toast ($count એલાર્મ સેટ)" else toast)
        }
    }

    val nightDutyUploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isParsingNightDuty = true
        scope.launch {
            val result = GeminiNightDutyParser.parseUri(context, uri, "ખોડિયાર રાઉન્ડ")
            isParsingNightDuty = false
            result.onSuccess { parsed ->
                if (parsed.entries.isNotEmpty()) {
                    val merged = (nightDuties + parsed.entries)
                        .distinctBy { "${it.staffName.lowercase()}_${it.monthYear}_${it.dutyDatesIso.joinToString(",")}" }
                    persistNightDuties(merged, parsed.message)
                    parsed.entries.forEach { entry ->
                        NightDutyScheduleStore.syncEntryToFirestoreAsync(context, entry)
                    }
                } else {
                    onShowMessage(parsed.message)
                }
            }.onFailure { err ->
                onShowMessage("પત્રક વાંચી શકાયું નથી: ${err.message.orEmpty()}")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TaskWarmAlabaster)
    ) {
        // Minimal clean white sub-page header matching વધુ / ટાસ્ક મેનેજમેન્ટ
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("night_duty_eagle_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "પાછા જાઓ",
                        tint = TaskDeepGreen
                    )
                }
                Text(
                    text = "નાઈટ ડ્યુટી & ઇગલ",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TaskDeepGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider(thickness = 1.dp, color = Color(0xFFE8E5DC))
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Daily 5:30 PM Eagle Call Reminder Card (Editable Phone & Direct Call)
            item(key = "eagle_call_card") {
                EagleCallReminderCard(
                    ownerUid = currentUserId,
                    userDisplayName = session.displayName,
                    userRole = session.role,
                    attendance = attendance,
                    onShowMessage = onShowMessage
                )
            }

            // 2. Night Duty Patrak (PDF / Photo) Auto-Parser Card
            item(key = "night_duty_patrak_card") {
                NightDutyPatrakCard(
                    entries = nightDuties,
                    activeStaffName = activeStaffName,
                    isParsing = isParsingNightDuty,
                    onUpload = { nightDutyUploadLauncher.launch(arrayOf("application/pdf", "image/*")) },
                    onManualAdd = {
                        editingNightDuty = null
                        showNightDutyDialog = true
                    },
                    onEditEntry = { entry ->
                        editingNightDuty = entry
                        showNightDutyDialog = true
                    },
                    onDeleteEntry = { entry -> nightDutyPendingDelete = entry }
                )
            }

            item(key = "bottom_spacer") { Spacer(Modifier.height(24.dp)) }
        }
    }

    // Add / Edit Night Duty Dialog
    if (showNightDutyDialog) {
        NightDutyEditDialog(
            editing = editingNightDuty,
            defaultStaffName = activeStaffName,
            onDismiss = {
                showNightDutyDialog = false
                editingNightDuty = null
            },
            onSave = { updated ->
                val next = if (nightDuties.any { it.id == updated.id }) {
                    nightDuties.map { if (it.id == updated.id) updated else it }
                } else {
                    listOf(updated) + nightDuties
                }
                persistNightDuties(next, "✓ નાઈટ ડ્યુટી શેડ્યૂલ સાચવવામાં આવ્યું.")
                NightDutyScheduleStore.syncEntryToFirestoreAsync(context, updated)
                showNightDutyDialog = false
                editingNightDuty = null
            }
        )
    }

    // Confirm Night Duty Delete Dialog
    nightDutyPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { nightDutyPendingDelete = null },
            title = { Text("નાઈટ ડ્યુટી ડિલીટ કરવી?", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "\"${target.staffName}\" ની ${target.dutyDatesIso.size} તારીખો દૂર થઈ જશે.",
                    fontFamily = NotoSansGujaratiFontFamily
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val next = nightDuties.filterNot { it.id == target.id }
                        persistNightDuties(next, "નાઈટ ડ્યુટી ડિલીટ થઈ.")
                        NightDutyScheduleStore.deleteEntryFromFirestoreAsync(context, target)
                        nightDutyPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TaskDangerRed)
                ) {
                    Text("ડિલીટ", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { nightDutyPendingDelete = null }) {
                    Text("રદ કરો", fontFamily = NotoSansGujaratiFontFamily, color = TaskDeepGreen)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NightDutyPatrakCard(
    entries: List<NightDutyScheduleEntry>,
    activeStaffName: String,
    isParsing: Boolean,
    onUpload: () -> Unit,
    onManualAdd: () -> Unit,
    onEditEntry: (NightDutyScheduleEntry) -> Unit,
    onDeleteEntry: (NightDutyScheduleEntry) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, TaskCardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("night_duty_patrak_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(TaskDeepGreen.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.NightsStay,
                        contentDescription = null,
                        tint = TaskDeepGreen,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "નાઈટ ડ્યુટી પત્રક (PDF / ફોટો)",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = TaskDeepGreen
                    )
                    Text(
                        text = "PDF કે હાથથી લખેલા ફોટામાંથી ઓટો-એલાર્મ",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.5.sp,
                        color = TaskMutedText
                    )
                }
                FilledIconButton(
                    onClick = onUpload,
                    enabled = !isParsing,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = TaskDeepGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("night_duty_upload_btn")
                ) {
                    if (isParsing) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Upload,
                            contentDescription = "નાઈટ ડ્યુટી પત્રક અપલોડ કરો"
                        )
                    }
                }
            }

            // Crisp Amber Indicator Strip
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = TaskAmberBg,
                border = BorderStroke(1.dp, TaskAmberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "⏰ સવારે 09:00 AM અને સાંજે 06:00 PM રિંગ એલાર્મ સક્રિય",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TaskAmberText,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            if (isParsing) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 6.dp)
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = TaskLightGreen, modifier = Modifier.size(18.dp))
                    Text(
                        text = "AI દ્વારા પત્રક વાંચવામાં આવી રહ્યું છે...",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 12.5.sp,
                        color = TaskLightGreen,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (entries.isEmpty()) {
                Text(
                    text = "હજુ કોઈ નાઈટ ડ્યુટી પત્રક અપલોડ થયું નથી. ઉપરના ↑ બટનથી PDF/ફોટો અપલોડ કરો અથવા જાતે ઉમેરો.",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 12.sp,
                    color = TaskMutedText
                )
            } else {
                entries.forEach { entry ->
                    val isMine = NightDutyScheduleStore.matchesLoggedInStaff(entry, activeStaffName)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TaskWarmAlabaster,
                        border = BorderStroke(1.dp, if (isMine) TaskLightGreen.copy(alpha = 0.55f) else TaskCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.staffName,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TaskDeepGreen
                                    )
                                    val sub = buildString {
                                        if (entry.designation.isNotBlank()) append("${entry.designation} • ")
                                        append(entry.dutyTiming)
                                    }
                                    Text(
                                        text = sub,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontSize = 11.5.sp,
                                        color = TaskMutedText
                                    )
                                }
                                if (isMine) {
                                    SmallMetaChip(
                                        label = "તમારી ડ્યુટી",
                                        bg = TaskLightGreen.copy(alpha = 0.16f),
                                        fg = TaskDeepGreen
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                entry.dutyDatesIso.forEach { iso ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.White,
                                        border = BorderStroke(1.dp, TaskDeepGreen.copy(alpha = 0.25f))
                                    ) {
                                        Text(
                                            text = IndianDateUtil.formatIsoToShortChip(iso),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TaskDeepGreen,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = { onEditEntry(entry) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = null, tint = TaskLightGreen, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("એડિટ", fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.5.sp, color = TaskLightGreen)
                                }
                                TextButton(
                                    onClick = { onDeleteEntry(entry) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Outlined.Delete, contentDescription = null, tint = TaskDangerRed, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("ડિલીટ", fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.5.sp, color = TaskDangerRed)
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onManualAdd,
                border = BorderStroke(1.dp, TaskDeepGreen.copy(alpha = 0.35f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TaskDeepGreen),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("night_duty_manual_add_btn")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("જાતે નાઈટ ડ્યુટી તારીખ ઉમેરો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
