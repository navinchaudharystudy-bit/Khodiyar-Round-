package com.example.ui.waternaka

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.local.IncidentEntity
import com.example.data.local.NakaRecordEntity
import com.example.data.local.WaterInspectionEntity
import com.example.data.local.WaterPointEntity
import com.example.data.model.ForestCatalogs
import com.example.data.model.WaterLevel
import com.example.data.preferences.OfficerSession
import com.example.ui.components.AddToDailyDiaryToggle
import com.example.ui.components.GeoTaggedPhotoPickerRow
import com.example.ui.components.GujaratiDropdown
import com.example.ui.components.GujaratiVoiceTextField
import com.example.ui.components.SafeModalDialogProperties
import com.example.ui.components.safeCenteredModalFooterPadding
import com.example.ui.components.safeModalBackdropPadding
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.LocationHelper
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
internal fun OfficialFormModalShell(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    confirmLabel: String = "સાચવો",
    confirmEnabled: Boolean = true,
    onConfirm: (() -> Unit)? = null,
    dismissLabel: String = "રદ કરો",
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = SafeModalDialogProperties
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .safeModalBackdropPadding(horizontal = 14.dp, minTop = 16.dp, minBottom = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = 680.dp),
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.40f)),
                shadowElevation = 8.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(HeaderDeepGreen)
                            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle,
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 11.5.sp,
                                    color = HeroPillGoldBg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("modal_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "બંધ કરો",
                                tint = Color.White
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(HeaderRoyalGold)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        content = content
                    )

                    HorizontalDivider(thickness = 1.dp, color = HrmsExecBorder)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(HrmsExecBg)
                            .safeCenteredModalFooterPadding(horizontal = 14.dp, top = 10.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onConfirm != null) {
                            OutlinedButton(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, HrmsExecBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color.White,
                                    contentColor = HrmsExecSlateDark
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("modal_cancel_button")
                            ) {
                                Text(
                                    text = dismissLabel,
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Button(
                                onClick = onConfirm,
                                enabled = confirmEnabled,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HeaderDeepGreen,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("modal_save_button")
                            ) {
                                Text(
                                    text = confirmLabel,
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Button(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HeaderDeepGreen,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("modal_close_confirm_button")
                            ) {
                                Text(
                                    text = dismissLabel,
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun WaterPointHistoryDialog(
    waterPoint: WaterPointEntity,
    logs: List<WaterInspectionEntity>,
    onDismiss: () -> Unit
) {
    OfficialFormModalShell(
        title = "${waterPoint.name} — તપાસ ઇતિહાસ",
        subtitle = waterPoint.beat,
        onDismiss = onDismiss,
        dismissLabel = "બંધ કરો"
    ) {
        if (logs.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = HrmsExecBg,
                border = BorderStroke(1.dp, HrmsExecBorder)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        tint = HrmsExecSlate
                    )
                    Text(
                        text = "કોઈ જૂનો ઇતિહાસ ઉપલબ્ધ નથી.",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 13.sp,
                        color = HrmsExecSlate
                    )
                }
            }
        } else {
            logs.forEach { log ->
                val level = WaterLevel.safeValueOf(log.waterLevel)
                val levelColor = waterLevelColor(level)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = HrmsExecBg,
                    border = BorderStroke(1.dp, HrmsExecBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = DateTimeHelper.formatDisplayDate(log.inspectionDate),
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HeaderDeepGreen,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                            Surface(
                                color = levelColor.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = level.gujaratiLabel,
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = levelColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = "તપાસ કરનાર: ${log.inspectorName.ifBlank { "-" }}",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            color = HrmsExecSlate
                        )
                        if (log.notes.isNotBlank()) {
                            Text(
                                text = log.notes,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.5.sp,
                                color = HrmsExecSlateDark
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun WaterPointFormDialog(
    initial: WaterPointEntity?,
    session: OfficerSession,
    onDismiss: () -> Unit,
    onSave: (WaterPointEntity) -> Unit,
    onAddToDailyDiary: ((beat: String, waterStatus: String, otherNotes: String, photoPath: String) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var beat by remember { mutableStateOf(initial?.beat ?: session.assignedBeat) }
    var waterLevel by remember { mutableStateOf(WaterLevel.safeValueOf(initial?.waterLevel)) }
    var inspectionDate by remember { mutableStateOf(DateTimeHelper.todayIso()) }
    var inspectorName by remember { mutableStateOf(session.displayName) }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var lat by remember { mutableDoubleStateOf(initial?.latitude ?: 0.0) }
    var lng by remember { mutableDoubleStateOf(initial?.longitude ?: 0.0) }
    var photoPath by remember { mutableStateOf(initial?.photoPath ?: "") }
    var addToDailyDiary by remember { mutableStateOf(false) }

    val gpsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) {
            scope.launch { LocationHelper.getCurrentLocation(context)?.let { lat = it.latitude; lng = it.longitude } }
        }
    }

    OfficialFormModalShell(
        title = if (initial == null) "નવો વોટર પોઈન્ટ" else "કુંડની તપાસ અપડેટ",
        subtitle = beat.ifBlank { null },
        onDismiss = onDismiss,
        confirmEnabled = name.isNotBlank(),
        onConfirm = {
            if (name.isNotBlank()) {
                onSave(
                    WaterPointEntity(
                        id = initial?.id.orEmpty(),
                        ownerUid = initial?.ownerUid.orEmpty(),
                        name = name.trim(),
                        beat = beat,
                        latitude = lat,
                        longitude = lng,
                        waterLevel = waterLevel.name,
                        inspectionDate = inspectionDate,
                        inspectorName = inspectorName.trim(),
                        photoPath = photoPath,
                        notes = notes
                    )
                )
                if (addToDailyDiary) {
                    onAddToDailyDiary?.invoke(
                        beat,
                        "${name.trim()} — ${waterLevel.gujaratiLabel}",
                        notes.trim(),
                        photoPath
                    )
                }
            }
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("કુંડનું નામ *", fontFamily = GujaratiFontFamily) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("water_point_name_input")
        )
        GujaratiDropdown(
            label = "બીટ",
            selectedValue = beat,
            options = ForestCatalogs.beats,
            onSelected = { beat = it }
        )
        Text(
            text = "પાણીનું સ્તર:",
            fontFamily = GujaratiFontFamily,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = HeaderDeepGreen
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            WaterLevel.entries.forEach { lvl ->
                val selected = waterLevel == lvl
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { waterLevel = lvl },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) HeaderDeepGreen.copy(alpha = 0.08f) else Color.Transparent,
                    border = BorderStroke(
                        1.dp,
                        if (selected) HeaderDeepGreen.copy(alpha = 0.35f) else Color.Transparent
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { waterLevel = lvl },
                            colors = RadioButtonDefaults.colors(selectedColor = HeaderDeepGreen)
                        )
                        Text(
                            text = lvl.gujaratiLabel,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 13.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) HeaderDeepGreen else HrmsExecSlateDark
                        )
                    }
                }
            }
        }
        OutlinedTextField(
            value = inspectionDate,
            onValueChange = { inspectionDate = it },
            label = { Text("તપાસ તારીખ", fontFamily = GujaratiFontFamily) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = inspectorName,
            onValueChange = { inspectorName = it },
            label = { Text("તપાસ કરનાર", fontFamily = GujaratiFontFamily) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(
            onClick = {
                if (LocationHelper.hasLocationPermission(context)) {
                    scope.launch { LocationHelper.getCurrentLocation(context)?.let { lat = it.latitude; lng = it.longitude } }
                } else {
                    gpsLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
            },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, HeaderDeepGreen.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.MyLocation,
                contentDescription = null,
                tint = HeaderDeepGreen,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (lat != 0.0) {
                    "GPS: ${String.format(Locale.US, "%.5f, %.5f", lat, lng)}"
                } else {
                    "GPS લોકેશન કેપ્ચર કરો"
                },
                fontFamily = if (lat != 0.0) HeaderEnglishSansFamily else GujaratiFontFamily,
                fontSize = 13.sp,
                color = HeaderDeepGreen,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
        GujaratiVoiceTextField(
            value = notes,
            onValueChange = { notes = it },
            label = "નોંધ",
            modifier = Modifier.fillMaxWidth()
        )
        GeoTaggedPhotoPickerRow(
            photoPath = photoPath,
            latitude = lat,
            longitude = lng,
            beatName = beat,
            staffName = inspectorName.ifBlank { session.displayName },
            onPhotoReady = { photoPath = it }
        )
        if (onAddToDailyDiary != null) {
            AddToDailyDiaryToggle(
                checked = addToDailyDiary,
                onCheckedChange = { addToDailyDiary = it },
                testTag = "water_point_add_to_diary_checkbox"
            )
        }
    }
}

@Composable
internal fun NakaFormDialog(
    session: OfficerSession,
    onDismiss: () -> Unit,
    onSave: (NakaRecordEntity) -> Unit,
    onAddToDailyDiary: ((beat: String, dayWork: String, otherNotes: String, photoPath: String) -> Unit)? = null
) {
    var vehicleNumber by remember { mutableStateOf("") }
    var vehicleType by remember { mutableStateOf(ForestCatalogs.vehicleTypes.first()) }
    var visitorCount by remember { mutableStateOf("1") }
    var visitPurpose by remember { mutableStateOf("") }
    var entryTime by remember { mutableStateOf(DateTimeHelper.currentTime()) }
    var exitTime by remember { mutableStateOf("") }
    var suspicious by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var photoPath by remember { mutableStateOf("") }
    var addToDailyDiary by remember { mutableStateOf(false) }

    OfficialFormModalShell(
        title = "નવી નાકા રજીસ્ટર નોંધ",
        subtitle = "વાહન પ્રવેશ / બહાર વિગત",
        onDismiss = onDismiss,
        confirmEnabled = vehicleNumber.isNotBlank(),
        onConfirm = {
            if (vehicleNumber.isNotBlank()) {
                onSave(
                    NakaRecordEntity(
                        id = "",
                        ownerUid = "",
                        date = DateTimeHelper.todayIso(),
                        time = DateTimeHelper.currentTime(),
                        vehicleNumber = vehicleNumber.trim(),
                        vehicleType = vehicleType,
                        visitorCount = visitorCount.toIntOrNull() ?: 1,
                        visitPurpose = visitPurpose,
                        entryTime = entryTime,
                        exitTime = exitTime,
                        suspiciousActivity = suspicious,
                        photoPath = photoPath,
                        notes = notes
                    )
                )
                if (addToDailyDiary) {
                    val summary = "નાકા નોંધ: ${vehicleNumber.trim()} ($vehicleType) • મુલાકાતી: ${visitorCount.toIntOrNull() ?: 1}" +
                        if (visitPurpose.isNotBlank()) " • $visitPurpose" else ""
                    onAddToDailyDiary?.invoke(
                        session.assignedBeat,
                        summary,
                        notes.trim(),
                        photoPath
                    )
                }
            }
        }
    ) {
        OutlinedTextField(
            value = vehicleNumber,
            onValueChange = { vehicleNumber = it.uppercase() },
            label = { Text("વાહન નંબર * (જેમ કે GJ-11-XX-0000)", fontFamily = GujaratiFontFamily) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("naka_vehicle_number_input")
        )
        GujaratiDropdown(
            label = "વાહન પ્રકાર",
            selectedValue = vehicleType,
            options = ForestCatalogs.vehicleTypes,
            onSelected = { vehicleType = it }
        )
        OutlinedTextField(
            value = visitorCount,
            onValueChange = { visitorCount = it.filter(Char::isDigit) },
            label = { Text("મુલાકાતીઓની સંખ્યા", fontFamily = GujaratiFontFamily) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        GujaratiVoiceTextField(
            value = visitPurpose,
            onValueChange = { visitPurpose = it },
            label = "મુલાકાતનો હેતુ",
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = entryTime,
                onValueChange = { entryTime = it },
                label = { Text("પ્રવેશ સમય", fontFamily = GujaratiFontFamily) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = exitTime,
                onValueChange = { exitTime = it },
                label = { Text("બહાર સમય", fontFamily = GujaratiFontFamily) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { suspicious = !suspicious },
            shape = RoundedCornerShape(10.dp),
            color = if (suspicious) Color(0xFFFEF2F2) else HrmsExecBg,
            border = BorderStroke(1.dp, if (suspicious) SosEmergencyRed.copy(alpha = 0.4f) else HrmsExecBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = suspicious,
                    onCheckedChange = { suspicious = it },
                    colors = CheckboxDefaults.colors(checkedColor = SosEmergencyRed)
                )
                Text(
                    text = "શંકાસ્પદ પ્રવૃત્તિ જણાઈ છે",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 13.sp,
                    fontWeight = if (suspicious) FontWeight.SemiBold else FontWeight.Normal,
                    color = SosEmergencyRed
                )
            }
        }
        GujaratiVoiceTextField(
            value = notes,
            onValueChange = { notes = it },
            label = "નોંધ",
            modifier = Modifier.fillMaxWidth()
        )
        GeoTaggedPhotoPickerRow(
            photoPath = photoPath,
            latitude = 0.0,
            longitude = 0.0,
            beatName = "ખોડિયાર નાકા",
            staffName = session.displayName.ifBlank { session.role.badgeTitle },
            onPhotoReady = { photoPath = it }
        )
        if (onAddToDailyDiary != null) {
            AddToDailyDiaryToggle(
                checked = addToDailyDiary,
                onCheckedChange = { addToDailyDiary = it },
                testTag = "naka_add_to_diary_checkbox"
            )
        }
    }
}

@Composable
internal fun IncidentFormDialog(
    session: OfficerSession,
    onDismiss: () -> Unit,
    onSave: (IncidentEntity) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var incidentType by remember { mutableStateOf(ForestCatalogs.incidentTypes.first()) }
    var location by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var vehiclePerson by remember { mutableStateOf("") }
    var prelimAction by remember { mutableStateOf("") }
    var lat by remember { mutableDoubleStateOf(0.0) }
    var lng by remember { mutableDoubleStateOf(0.0) }
    var photoPath by remember { mutableStateOf("") }

    val gpsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) {
            scope.launch { LocationHelper.getCurrentLocation(context)?.let { lat = it.latitude; lng = it.longitude } }
        }
    }

    OfficialFormModalShell(
        title = "પ્રાથમિક ઘટના રિપોર્ટ",
        subtitle = "POR / Preliminary Report",
        onDismiss = onDismiss,
        confirmEnabled = location.isNotBlank(),
        onConfirm = {
            if (location.isNotBlank()) {
                onSave(
                    IncidentEntity(
                        id = "",
                        ownerUid = "",
                        incidentType = incidentType,
                        dateTime = DateTimeHelper.nowDateTime(),
                        location = location.trim(),
                        latitude = lat,
                        longitude = lng,
                        details = details,
                        vehiclePersonDetails = vehiclePerson,
                        photoPath = photoPath,
                        preliminaryAction = prelimAction,
                        reportingStaff = session.displayName.ifBlank { session.role.badgeTitle },
                        recordCategory = "PRELIMINARY"
                    )
                )
            }
        }
    ) {
        GujaratiDropdown(
            label = "ઘટનાનો પ્રકાર",
            selectedValue = incidentType,
            options = ForestCatalogs.incidentTypes,
            onSelected = { incidentType = it }
        )
        GujaratiVoiceTextField(
            value = location,
            onValueChange = { location = it },
            label = "સ્થળ *",
            singleLine = true,
            testTagName = "incident_location_input",
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedButton(
            onClick = {
                if (LocationHelper.hasLocationPermission(context)) {
                    scope.launch { LocationHelper.getCurrentLocation(context)?.let { lat = it.latitude; lng = it.longitude } }
                } else {
                    gpsLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
            },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, HeaderDeepGreen.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.MyLocation,
                contentDescription = null,
                tint = HeaderDeepGreen,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (lat != 0.0) {
                    "GPS: ${String.format(Locale.US, "%.5f, %.5f", lat, lng)}"
                } else {
                    "GPS લોકેશન કેપ્ચર કરો"
                },
                fontFamily = if (lat != 0.0) HeaderEnglishSansFamily else GujaratiFontFamily,
                fontSize = 13.sp,
                color = HeaderDeepGreen,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
        }
        GujaratiVoiceTextField(
            value = details,
            onValueChange = { details = it },
            label = "ઘટનાની વિગત",
            minLines = 2,
            testTagName = "incident_details_input",
            modifier = Modifier.fillMaxWidth()
        )
        GujaratiVoiceTextField(
            value = vehiclePerson,
            onValueChange = { vehiclePerson = it },
            label = "વાહન / વ્યક્તિની ઉપલબ્ધ વિગતો",
            modifier = Modifier.fillMaxWidth()
        )
        GujaratiVoiceTextField(
            value = prelimAction,
            onValueChange = { prelimAction = it },
            label = "પ્રાથમિક કાર્યવાહી",
            testTagName = "incident_action_input",
            modifier = Modifier.fillMaxWidth()
        )
        GeoTaggedPhotoPickerRow(
            photoPath = photoPath,
            latitude = lat,
            longitude = lng,
            beatName = session.assignedBeat,
            staffName = session.displayName.ifBlank { session.role.badgeTitle },
            onPhotoReady = { photoPath = it }
        )
    }
}

internal fun waterLevelColor(level: WaterLevel): Color = when (level) {
    WaterLevel.FULL -> StatusWaterBlue
    WaterLevel.HALF -> ForestLeafGreen
    WaterLevel.LOW -> StatusWarningAmber
    WaterLevel.EMPTY -> SosEmergencyRed
}
