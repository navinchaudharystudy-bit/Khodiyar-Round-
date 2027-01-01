package com.example.ui.patrol

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.patrol.*
import com.example.data.remote.GeminiPatrolScheduleParser
import com.example.service.PatrolAlarmAudioPlayer
import com.example.service.PatrolAlarmScheduler
import com.example.ui.theme.NotoSansGujaratiFontFamily
import kotlinx.coroutines.launch
import java.util.UUID

private enum class PatrolScheduleTab {
    PDF_UPLOAD,
    MANUAL_DATE
}

/**
 * Monthly Patrol Schedule & Ringing Alarm Reminder screen for Khodiyar Round.
 * - Offline-first persistence via PatrolScheduleStore (SharedPreferences JSON) + Firestore `patrol_schedules` mirror.
 * - Multi-PDF & Single-PDF SAF picker (`OpenMultipleDocuments`) with Gemini AI + offline fallback.
 * - Smart Deduplication & Merge Engine respecting `manuallyEdited` entries (with explicit Re-sync option).
 * - Full Edit, Delete, Manual Entry, Delete Month confirmation, and native 09:00 AM / 08:00 PM alarms.
 */
@Composable
fun PatrolScheduleScreen(
    profileBeatOrRound: String = DEFAULT_PATROL_ROUND,
    userName: String = "",
    onBack: () -> Unit,
    onOpenGpsTracking: () -> Unit = {},
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var scheduleState by remember {
        mutableStateOf(PatrolScheduleStore.load(context, profileBeatOrRound))
    }
    var activeTab by remember { mutableStateOf(PatrolScheduleTab.PDF_UPLOAD) }
    var isParsingFile by remember { mutableStateOf(false) }
    var showRoundMenu by remember { mutableStateOf(false) }
    var showAddDateDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<PatrolScheduleEntry?>(null) }
    var showDeleteMonthDialog by remember { mutableStateOf(false) }
    var lastParsedIncoming by remember { mutableStateOf<List<PatrolScheduleEntry>>(emptyList()) }

    val isPreviewPlaying by PatrolAlarmAudioPlayer.isPreviewPlaying.collectAsStateWithLifecycle()
    val activeAlarm by PatrolAlarmAudioPlayer.activeAlarm.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        onDispose {
            if (PatrolAlarmAudioPlayer.isPreviewPlaying.value) {
                PatrolAlarmAudioPlayer.stop()
            }
        }
    }

    fun persistAndSync(
        updated: PatrolScheduleState,
        entriesToMirror: List<PatrolScheduleEntry> = emptyList(),
        rescheduleAlarmsIfActive: Boolean = false
    ) {
        scheduleState = updated
        PatrolScheduleStore.save(context, updated)
        if (rescheduleAlarmsIfActive && updated.settings.alarmsActive) {
            PatrolAlarmScheduler.rescheduleAll(context, updated)
        }
        if (entriesToMirror.isNotEmpty()) {
            PatrolScheduleStore.syncEntriesToFirestoreAsync(
                context = context,
                entries = entriesToMirror,
                uploadedFiles = updated.uploadedFiles
            )
        }
    }

    fun activateAndSaveSchedule(currentState: PatrolScheduleState) {
        val updated = currentState.copy(
            settings = currentState.settings.copy(alarmsActive = true)
        )
        scheduleState = updated
        PatrolScheduleStore.save(context, updated)
        PatrolScheduleStore.syncEntriesToFirestoreAsync(
            context = context,
            entries = updated.entries,
            uploadedFiles = updated.uploadedFiles
        )
        val count = PatrolAlarmScheduler.rescheduleAll(context, updated)
        val countGu = PatrolDateFormatterGu.toGujaratiDigits(count)
        if (count > 0) {
            onShowMessage("✓ શેડ્યૂલ સાચવ્યું! $countGu આગામી એલાર્મ (09:00 AM / 08:00 PM) સક્રિય થયા.")
        } else {
            onShowMessage("✓ શેડ્યૂલ ઓફલાઈન સાચવ્યું. (આગામી તારીખો માટે એલાર્મ સક્રિય રહેશે)")
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        activateAndSaveSchedule(scheduleState)
        if (!granted) {
            onShowMessage("નોટિફિકેશન પરવાનગી આપશો તો એલાર્મ સમયસર દેખાશે.")
        }
    }

    fun applyIncomingMerge(
        incoming: List<PatrolScheduleEntry>,
        detectedMonthYear: String,
        fileNames: List<String>,
        totalSizeLabel: String,
        statusMessage: String,
        forceOverwriteManual: Boolean
    ) {
        // When importing a real PDF over initial DEFAULT demo rows of another month, drop ONLY untouched DEFAULT rows
        // so future months start cleanly while keeping any real/manual/previously uploaded entries.
        val baseExisting = if (incoming.isNotEmpty()) {
            scheduleState.entries.filterNot { it.source == "DEFAULT" && !it.manuallyEdited }
        } else {
            scheduleState.entries
        }

        val mergeResult = PatrolScheduleMergeEngine.mergeEntries(
            existing = baseExisting,
            incoming = incoming,
            forceOverwriteManual = forceOverwriteManual
        )

        val resolvedMonthYear = detectedMonthYear.ifBlank {
            mergeResult.mergedEntries.firstOrNull()?.let {
                PatrolDateFormatterGu.monthYearFromIso(it.dateIso)
            }.orEmpty().ifBlank { scheduleState.monthYear }
        }
        val resolvedMonthLabel = if (resolvedMonthYear.isNotBlank()) {
            PatrolDateFormatterGu.formatMonthLabelFromMonthYear(resolvedMonthYear)
        } else {
            scheduleState.monthLabel
        }
        val allFiles = (scheduleState.uploadedFiles + fileNames).distinct()

        val updated = scheduleState.copy(
            monthYear = resolvedMonthYear,
            monthLabel = resolvedMonthLabel,
            uploadedFileName = fileNames.firstOrNull().orEmpty().ifBlank { scheduleState.uploadedFileName },
            uploadedFileSizeLabel = totalSizeLabel.ifBlank { scheduleState.uploadedFileSizeLabel },
            uploadedFiles = if (fileNames.isNotEmpty()) allFiles else scheduleState.uploadedFiles,
            uploadSuccess = true,
            entries = mergeResult.mergedEntries,
            hasSkippedManualEdits = mergeResult.skippedManualCount > 0 && !forceOverwriteManual
        )

        persistAndSync(
            updated = updated,
            entriesToMirror = mergeResult.mergedEntries,
            rescheduleAlarmsIfActive = true
        )

        val summary = buildString {
            append(statusMessage)
            if (mergeResult.addedCount > 0 || mergeResult.mergedCount > 0) {
                append(" (નવી: ${PatrolDateFormatterGu.toGujaratiDigits(mergeResult.addedCount)}, મર્જ: ${PatrolDateFormatterGu.toGujaratiDigits(mergeResult.mergedCount)})")
            }
            if (mergeResult.skippedManualCount > 0 && !forceOverwriteManual) {
                append(" • ${PatrolDateFormatterGu.toGujaratiDigits(mergeResult.skippedManualCount)} એડિટેડ તારીખ સુરક્ષિત.")
            }
        }
        onShowMessage(summary)
    }

    val multiFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        isParsingFile = true
        scope.launch {
            val result = GeminiPatrolScheduleParser.parseMultipleUris(
                context = context,
                uris = uris,
                targetRound = scheduleState.selectedRound,
                fallbackUserName = userName
            )
            isParsingFile = false
            result.onSuccess { parsed ->
                lastParsedIncoming = parsed.extractedEntries
                applyIncomingMerge(
                    incoming = parsed.extractedEntries,
                    detectedMonthYear = parsed.detectedMonthYear,
                    fileNames = parsed.fileNames,
                    totalSizeLabel = parsed.totalSizeLabel,
                    statusMessage = parsed.statusMessage,
                    forceOverwriteManual = false
                )
            }.onFailure { err ->
                onShowMessage("ફાઈલ વાંચવામાં ભૂલ: ${err.localizedMessage ?: "અમાન્ય ફાઈલ"}")
            }
        }
    }

    fun requestSaveAndActivate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        activateAndSaveSchedule(scheduleState)
    }

    val alarmSummary = remember(scheduleState.settings) {
        PatrolDateFormatterGu.formatAlarmTimeSummary(scheduleState.settings)
    }
    val dayCountGu = remember(scheduleState.entries.size) {
        PatrolDateFormatterGu.toGujaratiDigits(scheduleState.entries.size)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PatrolSoftAlabaster)
    ) {
        // 1. Official Deep Forest Green Top Header Bar (#0D4325)
        PatrolOfficialHeaderBar(
            selectedRound = scheduleState.selectedRound,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 2. Dual-Tab Navigation (PDF Upload vs Manual Date Setup)
            item(key = "dual_tab_nav") {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White,
                    border = BorderStroke(1.dp, PatrolToggleBorder),
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val pdfActive = activeTab == PatrolScheduleTab.PDF_UPLOAD
                        val manualActive = activeTab == PatrolScheduleTab.MANUAL_DATE

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (pdfActive) PatrolDeepGreen else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable { activeTab = PatrolScheduleTab.PDF_UPLOAD }
                                .testTag("patrol_tab_pdf")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = if (pdfActive) Color.White else PatrolDeepGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "PDF અપલોડ કરો",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp,
                                    color = if (pdfActive) Color.White else PatrolDeepGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (manualActive) PatrolDeepGreen else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable { activeTab = PatrolScheduleTab.MANUAL_DATE }
                                .testTag("patrol_tab_manual")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarMonth,
                                    contentDescription = null,
                                    tint = if (manualActive) Color.White else PatrolDeepGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "તારીખ સેટ કરો (મેન્યુઅલ)",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = if (manualActive) Color.White else PatrolDeepGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 3. Top Card based on Active Tab
            if (activeTab == PatrolScheduleTab.PDF_UPLOAD) {
                item(key = "pdf_upload_card") {
                    PatrolRangePdfUploadCard(
                        state = scheduleState,
                        isParsingFile = isParsingFile,
                        showRoundMenu = showRoundMenu,
                        onPickFileClick = {
                            multiFilePickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "text/csv",
                                    "text/plain"
                                )
                            )
                        },
                        onToggleRoundMenu = { showRoundMenu = !showRoundMenu },
                        onSelectRound = { newRound ->
                            showRoundMenu = false
                            val updatedEntries = scheduleState.entries.map { it.copy(roundName = newRound) }
                            val updated = scheduleState.copy(
                                selectedRound = newRound,
                                entries = updatedEntries
                            )
                            persistAndSync(updated, rescheduleAlarmsIfActive = true)
                            onShowMessage("ફિલ્ટર રાઉન્ડ બદલીને '$newRound' કર્યો.")
                        },
                        onResyncClick = {
                            if (lastParsedIncoming.isNotEmpty()) {
                                applyIncomingMerge(
                                    incoming = lastParsedIncoming,
                                    detectedMonthYear = scheduleState.monthYear,
                                    fileNames = emptyList(),
                                    totalSizeLabel = "",
                                    statusMessage = "✓ PDF મુજબ ફરીથી અપડેટ (Re-sync) થયું.",
                                    forceOverwriteManual = true
                                )
                            } else {
                                onShowMessage("ફરીથી અપડેટ કરવા માટે PDF ફરી પસંદ કરો.")
                            }
                        }
                    )
                }
            } else {
                item(key = "manual_add_card") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, PatrolCardBorder),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "મેન્યુઅલ પેટ્રોલિંગ તારીખ ઉમેરો",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = PatrolDeepGreen
                            )
                            Text(
                                text = "PDF ઉપલબ્ધ ન હોય ત્યારે ${scheduleState.selectedRound} ની તારીખ, ટીમ, બીટ, સ્ટાફ અને સમય સીધો ઉમેરી શકો છો.",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 12.5.sp,
                                color = PatrolMutedText
                            )
                            Button(
                                onClick = { showAddDateDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = PatrolLightGreen),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("patrol_manual_add_btn")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "નવી તારીખ ઉમેરો",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }

            // 4. Patrol Alarm & Ringtone Settings Card
            item(key = "alarm_settings_card") {
                PatrolAlarmSettingsCard(
                    settings = scheduleState.settings,
                    isPreviewPlaying = isPreviewPlaying,
                    onMorningToggle = { enabled ->
                        val updated = scheduleState.copy(
                            settings = scheduleState.settings.copy(morningEnabled = enabled)
                        )
                        persistAndSync(updated, rescheduleAlarmsIfActive = true)
                    },
                    onEveningToggle = { enabled ->
                        val updated = scheduleState.copy(
                            settings = scheduleState.settings.copy(eveningEnabled = enabled)
                        )
                        persistAndSync(updated, rescheduleAlarmsIfActive = true)
                    },
                    onTestRingtone = {
                        PatrolAlarmAudioPlayer.startPreview(
                            context = context,
                            volumePercent = scheduleState.settings.volumePercent
                        )
                    },
                    onVolumeChange = { vol ->
                        val updated = scheduleState.copy(
                            settings = scheduleState.settings.copy(volumePercent = vol)
                        )
                        persistAndSync(updated)
                    },
                    onRingOnPatrolDaysToggle = { enabled ->
                        val updated = scheduleState.copy(
                            settings = scheduleState.settings.copy(ringOnPatrolDays = enabled)
                        )
                        persistAndSync(updated, rescheduleAlarmsIfActive = true)
                    }
                )
            }

            // 5. Extracted Dates List Header + Delete All for Month button
            item(key = "dates_list_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DateRange,
                        contentDescription = null,
                        tint = PatrolDeepGreen,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = "${scheduleState.selectedRound} • ${scheduleState.monthLabel} ($dayCountGu દિવસ)",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = PatrolDeepGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (scheduleState.entries.isNotEmpty()) {
                        TextButton(
                            onClick = { showDeleteMonthDialog = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("patrol_delete_month_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = "આ મહિનાનું તમામ ડિલીટ કરો",
                                tint = Color(0xFFB91C1C),
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "બધું ડિલીટ",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFB91C1C)
                            )
                        }
                    }
                }
            }

            if (scheduleState.entries.isEmpty()) {
                item(key = "empty_dates") {
                    Text(
                        text = "કોઈ પેટ્રોલિંગ તારીખ ઉમેરાયેલ નથી. 1 અથવા વધુ PDF અપલોડ કરો અથવા નીચેથી નવી તારીખ ઉમેરો.",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 13.sp,
                        color = PatrolMutedText,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(scheduleState.entries, key = { it.id }) { entry ->
                    PatrolScheduleEntryCard(
                        entry = entry,
                        alarmSummary = alarmSummary,
                        alarmsEnabled = scheduleState.settings.morningEnabled || scheduleState.settings.eveningEnabled,
                        onEdit = { editingEntry = entry },
                        onDelete = {
                            val updated = scheduleState.copy(
                                entries = scheduleState.entries.filterNot { it.id == entry.id }
                            )
                            persistAndSync(updated, rescheduleAlarmsIfActive = true)
                            PatrolScheduleStore.deleteEntryFromFirestoreAsync(context, entry)
                            onShowMessage("✓ તારીખ અને તેના એલાર્મ દૂર કરવામાં આવ્યા.")
                        }
                    )
                }
            }

            // Floating "+ નવી તારીખ ઉમેરો" Link
            item(key = "add_manual_date_link") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    TextButton(
                        onClick = { showAddDateDialog = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("patrol_add_manual_date_link")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddCircleOutline,
                            contentDescription = null,
                            tint = PatrolLightGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "+ નવી તારીખ ઉમેરો",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = PatrolLightGreen
                        )
                    }
                }
            }
        }

        // 6. Sticky Bottom Primary Action Button
        Surface(
            color = PatrolSoftAlabaster,
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = { requestSaveAndActivate() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = PatrolDeepGreen,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(50),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .heightIn(min = 50.dp)
                    .testTag("patrol_save_activate_btn")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Save,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "શેડ્યૂલ સાચવો અને એલાર્મ સક્રિય કરો",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (showAddDateDialog) {
        PatrolDateEditorDialog(
            selectedRound = scheduleState.selectedRound,
            defaultMonthYear = scheduleState.monthYear,
            initialEntry = null,
            onDismiss = { showAddDateDialog = false },
            onSave = { dateIso, patrolType, isNight, teamCode, beats, staffNames, timeWindow, startEndLocation, specialNotes ->
                showAddDateDialog = false
                val (displayGu, dowGu) = PatrolDateFormatterGu.formatDateParts(dateIso)
                val newEntry = PatrolScheduleEntry(
                    id = UUID.randomUUID().toString(),
                    dateIso = dateIso,
                    displayDateGu = displayGu,
                    dayOfWeekGu = dowGu,
                    patrolTypeLabel = patrolType,
                    isNight = isNight,
                    roundName = scheduleState.selectedRound,
                    source = "MANUAL",
                    teamCode = teamCode,
                    beats = beats,
                    staffNames = staffNames,
                    timeWindow = timeWindow,
                    startEndLocation = startEndLocation,
                    specialNotes = specialNotes,
                    manuallyEdited = true
                )
                val merge = PatrolScheduleMergeEngine.mergeEntries(
                    existing = scheduleState.entries,
                    incoming = listOf(newEntry),
                    forceOverwriteManual = true
                )
                val newMonthYear = PatrolDateFormatterGu.monthYearFromIso(dateIso)
                val updated = scheduleState.copy(
                    monthYear = newMonthYear.ifBlank { scheduleState.monthYear },
                    monthLabel = PatrolDateFormatterGu.formatMonthLabel(dateIso),
                    entries = merge.mergedEntries
                )
                persistAndSync(
                    updated = updated,
                    entriesToMirror = listOf(newEntry),
                    rescheduleAlarmsIfActive = true
                )
                onShowMessage("✓ $displayGu ($dowGu) ઉમેરાઈ ગઈ.")
            }
        )
    }

    editingEntry?.let { current ->
        PatrolDateEditorDialog(
            selectedRound = current.roundName,
            defaultMonthYear = scheduleState.monthYear,
            initialEntry = current,
            onDismiss = { editingEntry = null },
            onSave = { dateIso, patrolType, isNight, teamCode, beats, staffNames, timeWindow, startEndLocation, specialNotes ->
                editingEntry = null
                val (displayGu, dowGu) = PatrolDateFormatterGu.formatDateParts(dateIso)
                val edited = current.copy(
                    dateIso = dateIso,
                    displayDateGu = displayGu,
                    dayOfWeekGu = dowGu,
                    patrolTypeLabel = patrolType,
                    isNight = isNight,
                    teamCode = teamCode,
                    beats = beats,
                    staffNames = staffNames,
                    timeWindow = timeWindow,
                    startEndLocation = startEndLocation,
                    specialNotes = specialNotes,
                    manuallyEdited = true
                )
                val remaining = scheduleState.entries.filterNot { it.id == current.id }
                val updated = scheduleState.copy(
                    monthYear = PatrolDateFormatterGu.monthYearFromIso(dateIso).ifBlank { scheduleState.monthYear },
                    monthLabel = PatrolDateFormatterGu.formatMonthLabel(dateIso),
                    entries = (remaining + edited).sortedBy { it.dateIso }
                )
                if (current.dateIso != dateIso) {
                    PatrolScheduleStore.deleteEntryFromFirestoreAsync(context, current)
                }
                persistAndSync(
                    updated = updated,
                    entriesToMirror = listOf(edited),
                    rescheduleAlarmsIfActive = true
                )
                onShowMessage("✓ $displayGu ની વિગતો અપડેટ થઈ.")
            }
        )
    }

    if (showDeleteMonthDialog) {
        ConfirmDeleteMonthDialog(
            monthLabel = scheduleState.monthLabel,
            count = scheduleState.entries.size,
            onDismiss = { showDeleteMonthDialog = false },
            onConfirm = {
                showDeleteMonthDialog = false
                val removed = scheduleState.entries
                removed.forEach { entry ->
                    PatrolScheduleStore.deleteEntryFromFirestoreAsync(context, entry)
                }
                PatrolAlarmScheduler.cancelAll(context)
                val updated = scheduleState.copy(
                    entries = emptyList(),
                    uploadedFiles = emptyList(),
                    uploadedFileName = "",
                    uploadedFileSizeLabel = "",
                    uploadSuccess = false,
                    hasSkippedManualEdits = false
                )
                lastParsedIncoming = emptyList()
                persistAndSync(updated, rescheduleAlarmsIfActive = false)
                onShowMessage("✓ ${scheduleState.monthLabel} ની તમામ તારીખો અને એલાર્મ ડિલીટ થઈ ગયા.")
            }
        )
    }

    activeAlarm?.let { alarm ->
        ActivePatrolAlarmDialog(
            alarm = alarm,
            onDismissAlarm = { PatrolAlarmScheduler.dismissActiveNotification(context) },
            onStartGpsTracking = {
                PatrolAlarmScheduler.dismissActiveNotification(context)
                onOpenGpsTracking()
            }
        )
    }
}
