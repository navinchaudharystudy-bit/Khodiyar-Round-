package com.example.ui.diary

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.DailyDiaryEntity
import com.example.data.model.DiaryWorkflowStatus
import com.example.data.model.ForestCatalogs
import com.example.data.preferences.OfficerSession
import com.example.ui.components.EmptyFieldState
import com.example.ui.components.GeoTaggedPhotoPickerRow
import com.example.ui.components.SafeModalDialogProperties
import com.example.ui.components.safeModalFooterPadding
import com.example.ui.components.GujaratiDropdown
import com.example.ui.components.GujaratiVoiceTextField
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.LocationHelper
import com.example.util.ReportAndExportEngine
import com.example.util.SmartPatrolEngine
import com.example.util.SmartPatrolExportEngine
import com.example.util.SmartPatrolRecord
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

internal data class UnifiedAuditItem(
    val id: String,
    val date: String,
    val employeeName: String,
    val beat: String,
    val timeRange: String,
    val route: String,
    val distanceKm: Double,
    val dayWork: String,
    val workflowStatus: DiaryWorkflowStatus,
    val diary: DailyDiaryEntity?,
    val patrol: SmartPatrolRecord?
)

internal fun buildUnifiedAuditItems(
    diaries: List<DailyDiaryEntity>,
    decodedPatrolsById: Map<String, SmartPatrolRecord>
): List<UnifiedAuditItem> {
    val linkedPatrolIds = mutableSetOf<String>()
    val fromDiaries = diaries.map { d ->
        val patrolId = SmartPatrolEngine.extractPatrolIdFromDiary(d)
        val patrol = patrolId?.let { decodedPatrolsById[it] }
        if (patrolId != null && patrol != null) linkedPatrolIds.add(patrolId)
        val effectiveDist = if (d.patrolDistanceKm > 0.0) d.patrolDistanceKm else (patrol?.totalDistanceKm ?: 0.0)
        val entryFallback = patrol?.segments?.firstOrNull()?.entryTime.orEmpty()
        val exitFallback = patrol?.segments?.lastOrNull()?.exitTime.orEmpty()
        val timeText = ReportAndExportEngine.formatDiaryTimeRange(
            d.patrolStartTime.ifBlank { entryFallback },
            d.patrolEndTime.ifBlank { exitFallback },
            d.dutyTime
        )
        UnifiedAuditItem(
            id = "diary_${d.id}",
            date = d.date,
            employeeName = d.employeeName,
            beat = d.post.substringBefore(" ("),
            timeRange = timeText,
            route = d.patrolRoute,
            distanceKm = effectiveDist,
            dayWork = d.dayWork,
            workflowStatus = DiaryWorkflowStatus.safeValueOf(d.workflowStatus),
            diary = d,
            patrol = patrol
        )
    }

    return fromDiaries.sortedWith(
        compareByDescending<UnifiedAuditItem> { it.date }.thenByDescending { it.diary?.updatedAtMillis ?: 0L }
    )
}

internal fun parseGpsPair(raw: String): Pair<Double, Double>? {
    val parts = raw.split(",").map { it.trim() }
    if (parts.size < 2) return null
    val lat = parts[0].toDoubleOrNull() ?: return null
    val lng = parts[1].toDoubleOrNull() ?: return null
    if (lat == 0.0 && lng == 0.0) return null
    if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
    return lat to lng
}

internal fun computeHaversineKm(startGps: String, endGps: String): Double? {
    val p1 = parseGpsPair(startGps) ?: return null
    val p2 = parseGpsPair(endGps) ?: return null
    val meters = SmartPatrolEngine.haversineMeters(p1.first, p1.second, p2.first, p2.second)
    return (meters / 1000.0).takeIf { it.isFinite() && it >= 0.0 }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DiaryFormDialog(
    initial: DailyDiaryEntity?,
    session: OfficerSession,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (DailyDiaryEntity) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var date by remember(initial) { mutableStateOf(initial?.date ?: DateTimeHelper.todayIso()) }
    var post by remember(initial) { mutableStateOf(initial?.post ?: session.assignedBeat) }
    var employeeName by remember(initial) { mutableStateOf(initial?.employeeName ?: session.displayName) }
    var patrolRoute by remember(initial) { mutableStateOf(initial?.patrolRoute ?: "") }
    var patrolStartTime by remember(initial) { mutableStateOf(initial?.patrolStartTime ?: DateTimeHelper.currentTime()) }
    var patrolEndTime by remember(initial) { mutableStateOf(initial?.patrolEndTime ?: "") }
    var startGps by remember(initial) { mutableStateOf(initial?.startGps ?: "") }
    var endGps by remember(initial) { mutableStateOf(initial?.endGps ?: "") }
    var distanceText by remember(initial) {
        mutableStateOf(
            if ((initial?.patrolDistanceKm ?: 0.0) > 0.0) {
                ReportAndExportEngine.formatDistanceKm(initial!!.patrolDistanceKm)
            } else ""
        )
    }
    var userEditedDistance by remember(initial) { mutableStateOf((initial?.patrolDistanceKm ?: 0.0) > 0.0) }
    var dayWork by remember(initial) { mutableStateOf(initial?.dayWork ?: "") }
    var wildlifeObs by remember(initial) { mutableStateOf(initial?.wildlifeObservation ?: "") }
    var waterStatus by remember(initial) { mutableStateOf(initial?.waterPointStatus ?: "") }
    var fireLineWork by remember(initial) { mutableStateOf(initial?.fireLineWork ?: "") }
    var otherNotes by remember(initial) { mutableStateOf(initial?.otherNotes ?: "") }
    var photoPath by remember(initial) { mutableStateOf(initial?.photoPath ?: "") }

    var showDatePicker by remember { mutableStateOf(false) }
    var timePickerTarget by remember { mutableStateOf<String?>(null) } // "START" or "END"
    var pendingGpsTarget by remember { mutableStateOf<String?>(null) }
    var nameError by remember { mutableStateOf(false) }
    val formScrollState = rememberScrollState()

    val haversineKm = remember(startGps, endGps) {
        computeHaversineKm(startGps, endGps)
    }

    // Automatically fill distance when BOTH GPS coordinates are valid and user hasn't overridden manually
    LaunchedEffect(haversineKm) {
        if (haversineKm != null && haversineKm > 0.0 && !userEditedDistance) {
            distanceText = String.format(Locale.US, "%.2f", haversineKm)
        }
    }

    val parsedPhotoCoord = remember(startGps, endGps) {
        parseGpsPair(startGps) ?: parseGpsPair(endGps) ?: (0.0 to 0.0)
    }

    val gpsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it }
        if (granted) {
            scope.launch {
                val coord = LocationHelper.getCurrentLocation(context)
                val formatted = coord?.formatText() ?: ""
                if (formatted.isNotBlank()) {
                    if (pendingGpsTarget == "START") startGps = formatted else endGps = formatted
                    userEditedDistance = false
                } else {
                    onShowMessage("GPS લોકેશન મેળવી શકાયું નથી.")
                }
            }
        }
    }

    fun captureGps(target: String) {
        pendingGpsTarget = target
        if (LocationHelper.hasLocationPermission(context)) {
            scope.launch {
                val coord = LocationHelper.getCurrentLocation(context)
                val formatted = coord?.formatText() ?: ""
                if (formatted.isNotBlank()) {
                    if (target == "START") startGps = formatted else endGps = formatted
                    userEditedDistance = false
                } else {
                    onShowMessage("GPS લોકેશન મેળવી શકાયું નથી.")
                }
            }
        } else {
            gpsPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    fun buildEntity(targetStatus: DiaryWorkflowStatus): DailyDiaryEntity {
        val autoDutyTime = ReportAndExportEngine.formatDiaryTimeRange(patrolStartTime, patrolEndTime)
        val parsedDist = distanceText.trim().replace(",", ".").toDoubleOrNull()
            ?.coerceAtLeast(0.0)
            ?: (haversineKm ?: 0.0)
        return DailyDiaryEntity(
            id = initial?.id.orEmpty(),
            ownerUid = initial?.ownerUid.orEmpty(),
            date = date,
            post = post,
            employeeName = employeeName.trim(),
            dutyTime = autoDutyTime,
            patrolRoute = patrolRoute.trim(),
            patrolStartTime = patrolStartTime.trim(),
            patrolEndTime = patrolEndTime.trim(),
            startGps = startGps.trim(),
            endGps = endGps.trim(),
            patrolDistanceKm = parsedDist,
            dayWork = dayWork.trim(),
            wildlifeObservation = wildlifeObs.trim(),
            waterPointStatus = waterStatus.trim(),
            fireLineWork = fireLineWork.trim(),
            otherNotes = otherNotes.trim(),
            photoPath = photoPath,
            workflowStatus = targetStatus.name,
            reviewedBy = initial?.reviewedBy.orEmpty(),
            createdAtMillis = initial?.createdAtMillis ?: System.currentTimeMillis()
        )
    }

    val diaryFieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Color.White,
        unfocusedContainerColor = Color.White,
        errorContainerColor = Color.White,
        focusedBorderColor = HrmsOfficialGreen,
        unfocusedBorderColor = Color(0xFFCBD5E1),
        errorBorderColor = HeaderSosRed,
        focusedLabelColor = HrmsOfficialGreen,
        errorLabelColor = HeaderSosRed
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = com.example.ui.components.SafeModalDialogProperties
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.50f))
                .padding(horizontal = 10.dp)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(top = 12.dp, bottom = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxModalHeight = (maxHeight * 0.82f).coerceAtLeast(320.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 512.dp)
                    .heightIn(max = maxModalHeight),
                shape = RoundedCornerShape(16.dp),
                color = HrmsExecBg,
                border = BorderStroke(1.dp, HrmsOfficialGold.copy(alpha = 0.45f)),
                shadowElevation = 16.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // 1. Fixed Header (shrink-0)
                    Surface(color = HrmsOfficialGreen) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (initial == null) "નવી દૈનિક ફિલ્ડ ડાયરી" else "દૈનિક ડાયરી સુધારો",
                                        fontFamily = GujaratiFontFamily,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "ગુજરાત વન વિભાગ • ખોડિયાર રાઉન્ડ",
                                        fontFamily = GujaratiFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HrmsOfficialGold
                                    )
                                }
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.testTag("diary_close_btn")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                                }
                            }
                            HorizontalDivider(thickness = 2.dp, color = HrmsOfficialGold)
                        }
                    }

                    // 2. Scrollable Middle Body (flex-1 min-h-0 overflow-y-auto)
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .verticalScroll(formScrollState)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Date Picker Field (tap anywhere)
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = DateTimeHelper.formatDisplayDate(date),
                                onValueChange = {},
                                readOnly = true,
                                singleLine = true,
                                label = { Text("તારીખ", fontFamily = GujaratiFontFamily) },
                                trailingIcon = {
                                    IconButton(onClick = { showDatePicker = true }) {
                                        Icon(Icons.Filled.CalendarMonth, contentDescription = "તારીખ પસંદ કરો", tint = HrmsOfficialGreen)
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = diaryFieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("diary_date_picker_field")
                            )
                            Box(modifier = Modifier.matchParentSize().clickable { showDatePicker = true })
                        }

                        GujaratiDropdown(
                            label = "પોસ્ટ / બીટ",
                            selectedValue = post,
                            options = ForestCatalogs.beats,
                            onSelected = { post = it }
                        )

                        OutlinedTextField(
                            value = employeeName,
                            onValueChange = {
                                employeeName = it
                                if (nameError && it.isNotBlank()) nameError = false
                            },
                            label = { Text("કર્મચારીનું નામ *", fontFamily = GujaratiFontFamily) },
                            isError = nameError,
                            supportingText = if (nameError) {
                                { Text("કર્મચારીનું નામ ફરજિયાત છે", fontFamily = GujaratiFontFamily, color = HeaderSosRed) }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = diaryFieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("diary_employee_name_input")
                        )

                        // Time Pickers (tap anywhere)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedTextField(
                                    value = patrolStartTime.ifBlank { "--:--" },
                                    onValueChange = {},
                                    readOnly = true,
                                    singleLine = true,
                                    label = { Text("શરૂ સમય", fontFamily = GujaratiFontFamily) },
                                    trailingIcon = {
                                        IconButton(onClick = { timePickerTarget = "START" }) {
                                            Icon(Icons.Filled.Schedule, contentDescription = "શરૂ સમય પસંદ કરો", tint = HrmsOfficialGreen)
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = diaryFieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("diary_start_time_picker")
                                )
                                Box(modifier = Modifier.matchParentSize().clickable { timePickerTarget = "START" })
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedTextField(
                                    value = patrolEndTime.ifBlank { "--:--" },
                                    onValueChange = {},
                                    readOnly = true,
                                    singleLine = true,
                                    label = { Text("પૂર્ણ સમય", fontFamily = GujaratiFontFamily) },
                                    trailingIcon = {
                                        IconButton(onClick = { timePickerTarget = "END" }) {
                                            Icon(Icons.Filled.Schedule, contentDescription = "પૂર્ણ સમય પસંદ કરો", tint = HrmsOfficialGreen)
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = diaryFieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("diary_end_time_picker")
                                )
                                Box(modifier = Modifier.matchParentSize().clickable { timePickerTarget = "END" })
                            }
                        }

                        val autoRange = ReportAndExportEngine.formatDiaryTimeRange(patrolStartTime, patrolEndTime)
                        if (autoRange.isNotBlank()) {
                            Surface(
                                color = HeroPillGoldBg.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.8.dp, HrmsOfficialGold.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "ફરજ સમય: $autoRange",
                                    fontFamily = GujaratiFontFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = HrmsOfficialGreen,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        GujaratiVoiceTextField(
                            value = patrolRoute,
                            onValueChange = { patrolRoute = it },
                            label = "પેટ્રોલિંગ રૂટ",
                            testTagName = "diary_patrol_route_input",
                            onVoiceError = onShowMessage,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = startGps,
                                onValueChange = { startGps = it },
                                label = { Text("શરૂઆતનું GPS", fontFamily = GujaratiFontFamily) },
                                placeholder = { Text("21.4820, 70.5140", fontFamily = HeaderEnglishSansFamily) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = diaryFieldColors,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                color = HrmsOfficialGreen.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, HrmsOfficialGreen.copy(alpha = 0.3f))
                            ) {
                                IconButton(onClick = { captureGps("START") }) {
                                    Icon(Icons.Filled.MyLocation, contentDescription = "શરૂઆત GPS લો", tint = HrmsOfficialGreen)
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = endGps,
                                onValueChange = { endGps = it },
                                label = { Text("અંતિમ GPS", fontFamily = GujaratiFontFamily) },
                                placeholder = { Text("21.5010, 70.5290", fontFamily = HeaderEnglishSansFamily) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = diaryFieldColors,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                color = HrmsOfficialGreen.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, HrmsOfficialGreen.copy(alpha = 0.3f))
                            ) {
                                IconButton(onClick = { captureGps("END") }) {
                                    Icon(Icons.Filled.LocationOn, contentDescription = "અંતિમ GPS લો", tint = HrmsOfficialGreen)
                                }
                            }
                        }

                        // Manual + Auto Haversine Distance (km)
                        OutlinedTextField(
                            value = distanceText,
                            onValueChange = { raw ->
                                distanceText = raw.filter { it.isDigit() || it == '.' }
                                userEditedDistance = true
                            },
                            label = { Text("પેટ્રોલિંગ અંતર (km)", fontFamily = GujaratiFontFamily) },
                            placeholder = { Text("દા.ત. 4.5 અથવા 12.0", fontFamily = GujaratiFontFamily) },
                            leadingIcon = { Icon(Icons.Filled.Straighten, contentDescription = null, tint = HrmsOfficialGreen) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = diaryFieldColors,
                            modifier = Modifier.fillMaxWidth().testTag("diary_distance_km_input")
                        )

                        if (haversineKm != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "GPS થી ગણેલ અંતર: ${String.format(Locale.US, "%.2f", haversineKm)} km",
                                    fontFamily = GujaratiFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = HrmsOfficialGreen
                                )
                                TextButton(
                                    onClick = {
                                        distanceText = String.format(Locale.US, "%.2f", haversineKm)
                                        userEditedDistance = false
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("GPS અંતર મૂકો", fontFamily = GujaratiFontFamily, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = HrmsOfficialGreen)
                                }
                            }
                        }

                        GujaratiVoiceTextField(
                            value = dayWork,
                            onValueChange = { dayWork = it },
                            label = "દિવસની કામગીરી",
                            minLines = 2,
                            testTagName = "diary_day_work_input",
                            onVoiceError = onShowMessage,
                            modifier = Modifier.fillMaxWidth()
                        )
                        GujaratiVoiceTextField(
                            value = wildlifeObs,
                            onValueChange = { wildlifeObs = it },
                            label = "વન્યજીવ અવલોકન",
                            testTagName = "diary_wildlife_input",
                            onVoiceError = onShowMessage,
                            modifier = Modifier.fillMaxWidth()
                        )
                        GujaratiVoiceTextField(
                            value = waterStatus,
                            onValueChange = { waterStatus = it },
                            label = "પાણીના કુંડની સ્થિતિ",
                            onVoiceError = onShowMessage,
                            modifier = Modifier.fillMaxWidth()
                        )
                        GujaratiVoiceTextField(
                            value = fireLineWork,
                            onValueChange = { fireLineWork = it },
                            label = "ફાયર લાઈન કામગીરી",
                            onVoiceError = onShowMessage,
                            modifier = Modifier.fillMaxWidth()
                        )
                        GujaratiVoiceTextField(
                            value = otherNotes,
                            onValueChange = { otherNotes = it },
                            label = "અન્ય નોંધ",
                            onVoiceError = onShowMessage,
                            modifier = Modifier.fillMaxWidth()
                        )

                        GeoTaggedPhotoPickerRow(
                            photoPath = photoPath,
                            latitude = parsedPhotoCoord.first,
                            longitude = parsedPhotoCoord.second,
                            beatName = post,
                            staffName = employeeName.ifBlank { session.displayName },
                            onPhotoReady = { photoPath = it },
                            onMessage = onShowMessage
                        )
                    }

                    // 3. Fixed Bottom Footer (shrink-0, always visible above Android nav bar & keyboard)
                    Surface(
                        color = Color.White,
                        shadowElevation = 8.dp
                    ) {
                        Column {
                            HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 1.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = onDismiss,
                                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = Color.White,
                                        contentColor = Color(0xFF334155)
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("diary_cancel_button")
                                ) {
                                    Text("રદ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                                if (initial == null) {
                                    OutlinedButton(
                                        onClick = {
                                            if (employeeName.isBlank()) {
                                                nameError = true
                                                Toast.makeText(context, "કર્મચારીનું નામ ફરજિયાત છે", Toast.LENGTH_LONG).show()
                                                scope.launch { formScrollState.animateScrollTo(0) }
                                                return@OutlinedButton
                                            }
                                            onSave(buildEntity(DiaryWorkflowStatus.DRAFT))
                                        },
                                        border = BorderStroke(1.2.dp, HrmsOfficialGreen),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = Color.White,
                                            contentColor = HrmsOfficialGreen
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp),
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("diary_save_draft_button")
                                    ) {
                                        Text("ડ્રાફ્ટ", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    Button(
                                        onClick = {
                                            if (employeeName.isBlank()) {
                                                nameError = true
                                                Toast.makeText(context, "કર્મચારીનું નામ ફરજિયાત છે", Toast.LENGTH_LONG).show()
                                                scope.launch { formScrollState.animateScrollTo(0) }
                                                return@Button
                                            }
                                            onSave(buildEntity(DiaryWorkflowStatus.SUBMITTED))
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp),
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("diary_save_submit_button")
                                    ) {
                                        Text("સબમિટ", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            if (employeeName.isBlank()) {
                                                nameError = true
                                                Toast.makeText(context, "કર્મચારીનું નામ ફરજિયાત છે", Toast.LENGTH_LONG).show()
                                                scope.launch { formScrollState.animateScrollTo(0) }
                                                return@Button
                                            }
                                            val keepStatus = DiaryWorkflowStatus.safeValueOf(initial.workflowStatus)
                                            onSave(buildEntity(keepStatus))
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1.2f).height(48.dp).testTag("diary_save_edit_button")
                                    ) {
                                        Icon(Icons.Filled.Save, contentDescription = null, tint = HrmsOfficialGold, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("ફેરફાર સાચવો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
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
        val initialMillis = remember(date) {
            val parts = date.split("-")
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
                    state.selectedDateMillis?.let { date = DateTimeHelper.formatMillisToIso(it) }
                    showDatePicker = false
                }) { Text("પસંદ કરો") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("રદ કરો") }
            }
        ) {
            DatePicker(state = state)
        }
    }

    timePickerTarget?.let { target ->
        val raw = if (target == "START") patrolStartTime else patrolEndTime
        val parsed = raw.split(":")
        val initHour = parsed.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val initMin = parsed.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: Calendar.getInstance().get(Calendar.MINUTE)
        val timeState = rememberTimePickerState(initialHour = initHour, initialMinute = initMin, is24Hour = true)

        AlertDialog(
            onDismissRequest = { timePickerTarget = null },
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    text = if (target == "START") "શરૂ સમય પસંદ કરો" else "પૂર્ણ સમય પસંદ કરો",
                    fontWeight = FontWeight.Bold,
                    color = HrmsOfficialGreen
                )
            },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = timeState)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val formatted = String.format(Locale.US, "%02d:%02d", timeState.hour, timeState.minute)
                        if (target == "START") patrolStartTime = formatted else patrolEndTime = formatted
                        timePickerTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen)
                ) {
                    Text("પસંદ કરો")
                }
            },
            dismissButton = {
                TextButton(onClick = { timePickerTarget = null }) { Text("રદ કરો") }
            }
        )
    }
}

@Composable
internal fun UnifiedDiaryAuditSection(
    auditItems: List<UnifiedAuditItem>,
    canApprove: Boolean,
    onEditDiary: (DailyDiaryEntity) -> Unit,
    onDeleteDiary: (String) -> Unit,
    onApproveDiary: (DailyDiaryEntity) -> Unit,
    onViewTrackMap: (SmartPatrolRecord) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var filter by remember { mutableStateOf("બધા") }

    val totalKm = remember(auditItems) { auditItems.sumOf { it.distanceKm } }
    val approvedCount = remember(auditItems) { auditItems.count { it.workflowStatus == DiaryWorkflowStatus.APPROVED } }
    val pendingCount = remember(auditItems) { auditItems.count { it.workflowStatus != DiaryWorkflowStatus.APPROVED } }

    val filtered = remember(auditItems, filter) {
        when (filter) {
            "મંજૂર" -> auditItems.filter { it.workflowStatus == DiaryWorkflowStatus.APPROVED }
            "બાકી" -> auditItems.filter { it.workflowStatus != DiaryWorkflowStatus.APPROVED }
            "GPS ટ્રેક" -> auditItems.filter { it.patrol != null }
            else -> auditItems
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Official Forest Green & Gold Summary Banner (Zero-Mismatch Live Totals)
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = HrmsOfficialGreen),
            border = BorderStroke(1.2.dp, HrmsOfficialGold),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ઓડિટ સારાંશ (લાઇવ સિંક)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Surface(color = HrmsOfficialGoldSoft, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = "કુલ ${auditItems.size}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = HrmsOfficialGreen,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AuditMetricBox("કુલ રાઉન્ડ", auditItems.size.toString(), Color.White, Modifier.weight(1f))
                    AuditMetricBox("કુલ km", ReportAndExportEngine.formatDistanceKm(totalKm), HrmsOfficialGold, Modifier.weight(1f))
                    AuditMetricBox("મંજૂર", approvedCount.toString(), Color(0xFF86EFAC), Modifier.weight(1f))
                    AuditMetricBox("બાકી", pendingCount.toString(), Color(0xFFFDE68A), Modifier.weight(1f))
                }
            }
        }

        // Filter Chips
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("બધા", "મંજૂર", "બાકી", "GPS ટ્રેક").forEach { label ->
                FilterChip(
                    selected = filter == label,
                    onClick = { filter = label },
                    label = { Text(label, fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = HrmsOfficialGreen,
                        selectedLabelColor = Color.White
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        if (filtered.isEmpty()) {
            EmptyFieldState(
                icon = Icons.Filled.AdminPanelSettings,
                title = "કોઈ ઓડિટ રેકોર્ડ મળ્યો નથી",
                subtitle = "ડાયરી અથવા પેટ્રોલિંગ ઉમેરતાં તરત અહીં દેખાશે."
            )
        } else {
            filtered.forEach { item ->
                val statusColor = when (item.workflowStatus) {
                    DiaryWorkflowStatus.DRAFT -> EarthBarkBrown
                    DiaryWorkflowStatus.SUBMITTED -> AttLeaveAmber
                    DiaryWorkflowStatus.REVIEWED -> AttLeaveBlue
                    DiaryWorkflowStatus.APPROVED -> HrmsOfficialGreen
                }

                Card(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth().testTag("audit_card_${item.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${DateTimeHelper.formatDisplayDate(item.date)} • ${item.beat}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = HrmsOfficialGreen
                                )
                                Text(
                                    text = buildString {
                                        append(item.employeeName)
                                        if (item.timeRange.isNotBlank()) append(" | ${item.timeRange}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = statusColor.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.8.dp, statusColor.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = item.workflowStatus.gujaratiLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Distance & Route chip row
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(color = HrmsOfficialGoldSoft, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = "અંતર: ${ReportAndExportEngine.formatDistanceKm(item.distanceKm)} km",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = HrmsOfficialGreen,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            if (item.patrol != null) {
                                Surface(color = ForestSageTint, shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        text = "GPS ટ્રેક",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = HrmsOfficialGreen,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        if (item.route.isNotBlank() || item.dayWork.isNotBlank()) {
                            Surface(
                                color = HrmsExecBg,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(0.8.dp, Color(0xFFE2E8F0)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (item.route.isNotBlank()) {
                                        DiaryRegisterRow(label = "રૂટ", value = item.route)
                                    }
                                    if (item.dayWork.isNotBlank()) {
                                        DiaryRegisterRow(label = "કામગીરી", value = item.dayWork, maxLines = 2)
                                    }
                                }
                            }
                        }

                        if (item.patrol != null) {
                            OutlinedButton(
                                onClick = { onViewTrackMap(item.patrol) },
                                border = BorderStroke(1.dp, HrmsOfficialGreen),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(16.dp), tint = HrmsOfficialGreen)
                                Spacer(Modifier.width(6.dp))
                                Text("નકશો જુઓ", color = HrmsOfficialGreen, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Action Buttons: Edit | Delete | Approve | WhatsApp
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (item.diary != null) {
                                TextButton(
                                    onClick = { onEditDiary(item.diary) },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = "ફેરફાર", modifier = Modifier.size(16.dp), tint = HrmsOfficialGreen)
                                    Spacer(Modifier.width(3.dp))
                                    Text("ફેરફાર", color = HrmsOfficialGreen, style = MaterialTheme.typography.labelMedium)
                                }
                                TextButton(
                                    onClick = { onDeleteDiary(item.diary.id) },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "કાઢો", modifier = Modifier.size(16.dp), tint = AttAbsentRed)
                                    Spacer(Modifier.width(3.dp))
                                    Text("કાઢો", color = AttAbsentRed, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            IconButton(
                                onClick = {
                                    val msg = if (item.diary != null) {
                                        ReportAndExportEngine.generateSingleDiaryWhatsAppMessage(item.diary)
                                    } else if (item.patrol != null) {
                                        SmartPatrolExportEngine.buildPatrolWhatsAppSummary(item.patrol)
                                    } else ""
                                    if (msg.isNotBlank()) {
                                        ReportAndExportEngine.openWhatsAppShare(context, msg)
                                        onShowMessage("WhatsApp શેર ખોલ્યું છે.")
                                    }
                                }
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "WhatsApp શેર", tint = Color(0xFF1E8E4B))
                            }
                            if (canApprove && item.diary != null && item.workflowStatus != DiaryWorkflowStatus.APPROVED) {
                                Button(
                                    onClick = { onApproveDiary(item.diary) },
                                    colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("મંજૂર", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun AuditMetricBox(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = Color.White.copy(alpha = 0.12f),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = valueColor, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.9f), maxLines = 1)
        }
    }
}
