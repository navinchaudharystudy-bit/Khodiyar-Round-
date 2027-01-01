package com.example.ui.tasks

import android.app.DatePickerDialog
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.EmployeeEntity
import com.example.data.local.ForestTaskEntity
import com.example.data.preferences.OfficerSession
import com.example.data.task.IndianDateUtil
import com.example.data.task.NightDutyScheduleEntry
import com.example.data.task.TaskExtraMeta
import com.example.service.ActiveNightDutyAlarmUi
import com.example.ui.theme.NotoSansGujaratiFontFamily
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.UUID

internal val TaskDeepGreen = Color(0xFF143627)
internal val TaskLightGreen = Color(0xFF3E7A5D)
internal val TaskHeritageGold = Color(0xFFB58D31)
internal val TaskWarmAlabaster = Color(0xFFF5F3EC)
internal val TaskCardBorder = Color(0xFFE2DFD5)
internal val TaskMutedText = Color(0xFF56665B)
internal val TaskDangerRed = Color(0xFFB3261E)
internal val TaskAmberBg = Color(0xFFFFF4DC)
internal val TaskAmberBorder = Color(0xFFE8C87A)
internal val TaskAmberText = Color(0xFF7A4F01)

private const val CUSTOM_OPTION = "+ અન્ય (જાતે લખો)"

private val TASK_CATEGORIES = listOf(
    "પેટ્રોલિંગ",
    "વોટર પોઈન્ટ",
    "લાયન ટ્રેકિંગ",
    "નાકા કામગીરી",
    "અન્ય કામગીરી",
    CUSTOM_OPTION
)

private val TASK_AREAS = listOf(
    "દુબડી બીટ",
    "સામુદ્રી બીટ",
    "વિછુડા બીટ",
    "ખોડિયાર નાકા",
    "ખોડિયાર રાઉન્ડ",
    CUSTOM_OPTION
)

private fun copyUriToInternalTaskPhoto(context: Context, uri: Uri): String {
    return runCatching {
        val dir = File(context.filesDir, "task_photos").apply { mkdirs() }
        val file = File(dir, "task_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        if (file.exists() && file.length() > 0L) file.absolutePath else uri.toString()
    }.getOrElse { uri.toString() }
}

private fun showNativeDmyPicker(context: Context, currentDmy: String, onPicked: (String) -> Unit) {
    val cal = IndianDateUtil.parseDmyToCalendar(currentDmy)
    DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            onPicked(String.format(Locale.US, "%02d/%02d/%04d", dayOfMonth, month + 1, year))
        },
        cal.get(Calendar.YEAR),
        cal.get(Calendar.MONTH),
        cal.get(Calendar.DAY_OF_MONTH)
    ).show()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditTaskDialog(
    editingTask: ForestTaskEntity?,
    editingMeta: TaskExtraMeta?,
    session: OfficerSession,
    employees: List<EmployeeEntity>,
    currentUserId: String,
    onDismiss: () -> Unit,
    onOpenGpsCamera: () -> Unit,
    onSave: (ForestTaskEntity, TaskExtraMeta) -> Unit
) {
    val context = LocalContext.current
    val todayDmy = remember { IndianDateUtil.todayDmy() }
    val defaultAssigner = remember(session) {
        val name = session.displayName.trim()
        val role = session.role.gujaratiTitle.trim()
        when {
            name.isNotBlank() && role.isNotBlank() -> "$name ($role)"
            name.isNotBlank() -> name
            else -> role
        }
    }

    var title by remember(editingTask) { mutableStateOf(editingTask?.title.orEmpty()) }

    val initialCat = editingTask?.category?.trim().orEmpty()
    val catIsPreset = initialCat.isBlank() || initialCat in TASK_CATEGORIES.dropLast(1)
    var selectedCategory by remember(editingTask) {
        mutableStateOf(
            when {
                initialCat.isBlank() -> TASK_CATEGORIES.first()
                catIsPreset -> initialCat
                else -> CUSTOM_OPTION
            }
        )
    }
    var customCategory by remember(editingTask) {
        mutableStateOf(if (!catIsPreset) initialCat else "")
    }
    var catMenuExpanded by remember { mutableStateOf(false) }

    val initialArea = editingTask?.beat?.trim().orEmpty()
    val areaIsPreset = initialArea.isBlank() || initialArea in TASK_AREAS.dropLast(1)
    var selectedArea by remember(editingTask) {
        mutableStateOf(
            when {
                initialArea.isBlank() -> "ખોડિયાર રાઉન્ડ"
                areaIsPreset -> initialArea
                else -> CUSTOM_OPTION
            }
        )
    }
    var customArea by remember(editingTask) {
        mutableStateOf(if (!areaIsPreset) initialArea else "")
    }
    var areaMenuExpanded by remember { mutableStateOf(false) }

    var assignedBy by remember(editingTask, editingMeta) {
        mutableStateOf(editingMeta?.assignedBy?.takeIf { it.isNotBlank() } ?: defaultAssigner)
    }
    var assignedTo by remember(editingTask) { mutableStateOf(editingTask?.assignedTo.orEmpty()) }
    var empMenuExpanded by remember { mutableStateOf(false) }

    val initialEndDmy = remember(editingTask, editingMeta) {
        editingMeta?.endDateDmy?.takeIf { it.isNotBlank() }
            ?: editingTask?.dueDate?.let { IndianDateUtil.formatIsoToDmy(it) }?.takeIf { it.isNotBlank() }
            ?: todayDmy
    }
    var startDateDmy by remember(editingTask, editingMeta) {
        mutableStateOf(editingMeta?.startDateDmy?.takeIf { it.isNotBlank() } ?: todayDmy)
    }
    var endDateDmy by remember(editingTask, editingMeta) { mutableStateOf(initialEndDmy) }
    var photoPath by remember(editingTask, editingMeta) { mutableStateOf(editingMeta?.photoUri.orEmpty()) }
    var description by remember(editingTask) { mutableStateOf(editingTask?.description.orEmpty()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val activeEmployeeNames = remember(employees) {
        employees.filter { it.status != "INACTIVE" }
            .map { it.name.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            photoPath = copyUriToInternalTaskPhoto(context, uri)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp),
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, TaskCardBorder)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TaskDeepGreen)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (editingTask == null) Icons.Filled.AddTask else Icons.Filled.EditNote,
                        contentDescription = null,
                        tint = TaskHeritageGold,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (editingTask == null) "નવો ટાસ્ક ઉમેરો" else "ટાસ્ક એડિટ કરો",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("task_dialog_close_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Required title
                    OutlinedTextField(
                        value = title,
                        onValueChange = {
                            title = it
                            if (errorText != null) errorText = null
                        },
                        label = {
                            Text("ટાસ્કનું શીર્ષક *", fontFamily = NotoSansGujaratiFontFamily)
                        },
                        placeholder = {
                            Text("દા.ત. દુબડી બીટ વોટર પોઈન્ટ તપાસ", fontFamily = NotoSansGujaratiFontFamily, fontSize = 13.sp)
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_title_input"),
                        colors = taskOutlinedColors()
                    )

                    // 2. 2-Column row: શ્રેણી & વિસ્તાર
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Category Dropdown
                        ExposedDropdownMenuBox(
                            expanded = catMenuExpanded,
                            onExpandedChange = { catMenuExpanded = it },
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = selectedCategory,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("શ્રેણી", fontFamily = NotoSansGujaratiFontFamily) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catMenuExpanded) },
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontSize = 13.sp
                                ),
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                                    .testTag("task_category_dropdown"),
                                colors = taskOutlinedColors()
                            )
                            ExposedDropdownMenu(
                                expanded = catMenuExpanded,
                                onDismissRequest = { catMenuExpanded = false }
                            ) {
                                TASK_CATEGORIES.forEach { opt ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                opt,
                                                fontFamily = NotoSansGujaratiFontFamily,
                                                fontWeight = if (opt == CUSTOM_OPTION) FontWeight.Bold else FontWeight.Normal,
                                                color = if (opt == CUSTOM_OPTION) TaskLightGreen else TaskDeepGreen
                                            )
                                        },
                                        onClick = {
                                            selectedCategory = opt
                                            catMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        // Area Dropdown (renamed from બીટ -> વિસ્તાર)
                        ExposedDropdownMenuBox(
                            expanded = areaMenuExpanded,
                            onExpandedChange = { areaMenuExpanded = it },
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = selectedArea,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("વિસ્તાર", fontFamily = NotoSansGujaratiFontFamily) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = areaMenuExpanded) },
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontSize = 13.sp
                                ),
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                                    .testTag("task_area_dropdown"),
                                colors = taskOutlinedColors()
                            )
                            ExposedDropdownMenu(
                                expanded = areaMenuExpanded,
                                onDismissRequest = { areaMenuExpanded = false }
                            ) {
                                TASK_AREAS.forEach { opt ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                opt,
                                                fontFamily = NotoSansGujaratiFontFamily,
                                                fontWeight = if (opt == CUSTOM_OPTION) FontWeight.Bold else FontWeight.Normal,
                                                color = if (opt == CUSTOM_OPTION) TaskLightGreen else TaskDeepGreen
                                            )
                                        },
                                        onClick = {
                                            selectedArea = opt
                                            areaMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Custom Category / Area inputs when "+ અન્ય (જાતે લખો)" selected
                    if (selectedCategory == CUSTOM_OPTION) {
                        OutlinedTextField(
                            value = customCategory,
                            onValueChange = { customCategory = it },
                            label = { Text("અન્ય શ્રેણી લખો *", fontFamily = NotoSansGujaratiFontFamily) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("task_custom_category_input"),
                            colors = taskOutlinedColors()
                        )
                    }
                    if (selectedArea == CUSTOM_OPTION) {
                        OutlinedTextField(
                            value = customArea,
                            onValueChange = { customArea = it },
                            label = { Text("અન્ય વિસ્તાર લખો *", fontFamily = NotoSansGujaratiFontFamily) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("task_custom_area_input"),
                            colors = taskOutlinedColors()
                        )
                    }

                    // 3. Assigned By
                    OutlinedTextField(
                        value = assignedBy,
                        onValueChange = { assignedBy = it },
                        label = { Text("કામગીરી સોંપનારનું નામ", fontFamily = NotoSansGujaratiFontFamily) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_assigned_by_input"),
                        colors = taskOutlinedColors()
                    )

                    // 4. Assigned To (free text + employee dropdown)
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = assignedTo,
                            onValueChange = { assignedTo = it },
                            label = { Text("સોંપેલ કર્મચારી", fontFamily = NotoSansGujaratiFontFamily) },
                            placeholder = {
                                Text("નામ લખો અથવા સૂચિમાંથી પસંદ કરો", fontFamily = NotoSansGujaratiFontFamily, fontSize = 13.sp)
                            },
                            singleLine = true,
                            trailingIcon = {
                                if (activeEmployeeNames.isNotEmpty()) {
                                    IconButton(
                                        onClick = { empMenuExpanded = true },
                                        modifier = Modifier.testTag("task_employee_picker_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ArrowDropDown,
                                            contentDescription = "કર્મચારી પસંદ કરો",
                                            tint = TaskDeepGreen
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("task_assigned_to_input"),
                            colors = taskOutlinedColors()
                        )
                        DropdownMenu(
                            expanded = empMenuExpanded,
                            onDismissRequest = { empMenuExpanded = false }
                        ) {
                            activeEmployeeNames.forEach { empName ->
                                DropdownMenuItem(
                                    text = { Text(empName, fontFamily = NotoSansGujaratiFontFamily) },
                                    onClick = {
                                        assignedTo = empName
                                        empMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    // 5. Dual Indian Govt Date row (DD/MM/YYYY manual + calendar picker)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = startDateDmy,
                            onValueChange = {
                                startDateDmy = IndianDateUtil.maskDmyInput(it)
                                if (errorText != null) errorText = null
                            },
                            label = { Text("શરૂ કરવાની તારીખ", fontFamily = NotoSansGujaratiFontFamily, fontSize = 11.5.sp) },
                            placeholder = { Text("DD/MM/YYYY", fontSize = 12.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        showNativeDmyPicker(context, startDateDmy) { picked ->
                                            startDateDmy = picked
                                        }
                                    },
                                    modifier = Modifier.testTag("task_start_date_picker")
                                ) {
                                    Icon(Icons.Outlined.CalendarMonth, contentDescription = "તારીખ પસંદ કરો", tint = TaskLightGreen)
                                }
                            },
                            textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("task_start_date_input"),
                            colors = taskOutlinedColors()
                        )

                        OutlinedTextField(
                            value = endDateDmy,
                            onValueChange = {
                                endDateDmy = IndianDateUtil.maskDmyInput(it)
                                if (errorText != null) errorText = null
                            },
                            label = { Text("અંતિમ તારીખ", fontFamily = NotoSansGujaratiFontFamily, fontSize = 11.5.sp) },
                            placeholder = { Text("DD/MM/YYYY", fontSize = 12.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        showNativeDmyPicker(context, endDateDmy) { picked ->
                                            endDateDmy = picked
                                        }
                                    },
                                    modifier = Modifier.testTag("task_end_date_picker")
                                ) {
                                    Icon(Icons.Outlined.CalendarMonth, contentDescription = "તારીખ પસંદ કરો", tint = TaskLightGreen)
                                }
                            },
                            textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("task_end_date_input"),
                            colors = taskOutlinedColors()
                        )
                    }

                    // 6. Dashed Upload / GPS Camera Box
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "કામ પૂરું થયાનો ફોટો",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TaskDeepGreen
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(TaskWarmAlabaster)
                                .drawBehind {
                                    drawRoundRect(
                                        color = TaskLightGreen.copy(alpha = 0.65f),
                                        style = Stroke(
                                            width = 3f,
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                                        ),
                                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                                    )
                                }
                                .padding(12.dp)
                        ) {
                            if (photoPath.isNotBlank()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(150.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFFE7E4DA))
                                    ) {
                                        val model: Any = remember(photoPath) {
                                            val f = File(photoPath)
                                            if (f.exists()) f else Uri.parse(photoPath)
                                        }
                                        AsyncImage(
                                            model = model,
                                            contentDescription = "કામ પૂરું થયાનો ફોટો",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        IconButton(
                                            onClick = { photoPath = "" },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                                .testTag("task_remove_photo_btn")
                                        ) {
                                            Icon(Icons.Filled.Close, contentDescription = "ફોટો હટાવો", tint = Color.White)
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("બદલો", fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.5.sp)
                                        }
                                        Button(
                                            onClick = onOpenGpsCamera,
                                            colors = ButtonDefaults.buttonColors(containerColor = TaskLightGreen),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("GPS કેમેરો", fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.5.sp)
                                        }
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AddPhotoAlternate,
                                        contentDescription = null,
                                        tint = TaskLightGreen,
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Text(
                                        text = "ગેલેરીમાંથી પસંદ કરો અથવા GPS કેમેરો ખોલો",
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontSize = 12.sp,
                                        color = TaskMutedText,
                                        textAlign = TextAlign.Center
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            border = BorderStroke(1.dp, TaskDeepGreen.copy(alpha = 0.4f)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TaskDeepGreen),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("task_gallery_photo_btn")
                                        ) {
                                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("ગેલેરી", fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.5.sp)
                                        }
                                        Button(
                                            onClick = onOpenGpsCamera,
                                            colors = ButtonDefaults.buttonColors(containerColor = TaskLightGreen),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("task_gps_camera_btn")
                                        ) {
                                            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("GPS કેમેરો", fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.5.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 7. Multiline Notes
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("વિગત", fontFamily = NotoSansGujaratiFontFamily) },
                        placeholder = {
                            Text("કામગીરીની જરૂરી વિગત કે સૂચનાઓ લખો...", fontFamily = NotoSansGujaratiFontFamily, fontSize = 13.sp)
                        },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_notes_input"),
                        colors = taskOutlinedColors()
                    )

                    errorText?.let { msg ->
                        Text(
                            text = msg,
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 12.5.sp,
                            color = TaskDangerRed,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // 8. Right-aligned Cancel & Save
                HorizontalDivider(color = TaskCardBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, TaskCardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TaskDeepGreen),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("task_cancel_btn")
                    ) {
                        Text("રદ કરો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = {
                            val cleanTitle = title.trim()
                            val finalCategory = if (selectedCategory == CUSTOM_OPTION) customCategory.trim() else selectedCategory
                            val finalArea = if (selectedArea == CUSTOM_OPTION) customArea.trim() else selectedArea
                            when {
                                cleanTitle.isBlank() -> errorText = "કૃપા કરીને ટાસ્કનું શીર્ષક લખો."
                                finalCategory.isBlank() -> errorText = "કૃપા કરીને શ્રેણી લખો."
                                finalArea.isBlank() -> errorText = "કૃપા કરીને વિસ્તાર લખો."
                                startDateDmy.isNotBlank() && !IndianDateUtil.isValidDmy(startDateDmy) ->
                                    errorText = "શરૂ કરવાની તારીખ DD/MM/YYYY ફોર્મેટમાં લખો."
                                endDateDmy.isNotBlank() && !IndianDateUtil.isValidDmy(endDateDmy) ->
                                    errorText = "અંતિમ તારીખ DD/MM/YYYY ફોર્મેટમાં લખો."
                                else -> {
                                    val id = editingTask?.id ?: UUID.randomUUID().toString()
                                    val now = System.currentTimeMillis()
                                    val dueIso = IndianDateUtil.formatDmyToIso(endDateDmy).ifBlank {
                                        editingTask?.dueDate.orEmpty()
                                    }
                                    val entity = ForestTaskEntity(
                                        id = id,
                                        ownerUid = editingTask?.ownerUid?.ifBlank { currentUserId } ?: currentUserId,
                                        title = cleanTitle,
                                        description = description.trim(),
                                        category = finalCategory,
                                        assignedTo = assignedTo.trim(),
                                        beat = finalArea,
                                        dueDate = dueIso,
                                        priority = editingTask?.priority ?: "MEDIUM",
                                        status = editingTask?.status ?: "PENDING",
                                        createdAtMillis = editingTask?.createdAtMillis ?: now,
                                        updatedAtMillis = now
                                    )
                                    val meta = TaskExtraMeta(
                                        taskId = id,
                                        startDateDmy = startDateDmy.trim(),
                                        endDateDmy = endDateDmy.trim(),
                                        assignedBy = assignedBy.trim(),
                                        photoUri = photoPath.trim(),
                                        createdByUid = editingMeta?.createdByUid?.ifBlank { currentUserId } ?: currentUserId
                                    )
                                    onSave(entity, meta)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TaskDeepGreen),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("task_save_btn")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("સાચવો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun NightDutyEditDialog(
    editing: NightDutyScheduleEntry?,
    defaultStaffName: String,
    onDismiss: () -> Unit,
    onSave: (NightDutyScheduleEntry) -> Unit
) {
    val context = LocalContext.current
    var staffName by remember(editing) { mutableStateOf(editing?.staffName ?: defaultStaffName) }
    var designation by remember(editing) { mutableStateOf(editing?.designation.orEmpty()) }
    var dutyTiming by remember(editing) {
        mutableStateOf(editing?.dutyTiming?.ifBlank { "રાત્રે 11:00 થી 04:00" } ?: "રાત્રે 11:00 થી 04:00")
    }
    var datesIso by remember(editing) { mutableStateOf(editing?.dutyDatesIso.orEmpty().sorted()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            border = BorderStroke(1.dp, TaskCardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (editing == null) "નાઈટ ડ્યુટી ઉમેરો" else "નાઈટ ડ્યુટી એડિટ કરો",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TaskDeepGreen
                )
                OutlinedTextField(
                    value = staffName,
                    onValueChange = { staffName = it; errorMsg = null },
                    label = { Text("કર્મચારીનું નામ *", fontFamily = NotoSansGujaratiFontFamily) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = taskOutlinedColors()
                )
                OutlinedTextField(
                    value = designation,
                    onValueChange = { designation = it },
                    label = { Text("હોદ્દો (વૈકલ્પિક)", fontFamily = NotoSansGujaratiFontFamily) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = taskOutlinedColors()
                )
                OutlinedTextField(
                    value = dutyTiming,
                    onValueChange = { dutyTiming = it },
                    label = { Text("ડ્યુટી સમય", fontFamily = NotoSansGujaratiFontFamily) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = taskOutlinedColors()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "તારીખો (${datesIso.size})",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = TaskDeepGreen,
                        fontSize = 13.sp
                    )
                    TextButton(
                        onClick = {
                            showNativeDmyPicker(context, IndianDateUtil.todayDmy()) { pickedDmy ->
                                val iso = IndianDateUtil.formatDmyToIso(pickedDmy)
                                if (iso.isNotBlank() && iso !in datesIso) {
                                    datesIso = (datesIso + iso).sorted()
                                    errorMsg = null
                                }
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("તારીખ ઉમેરો", fontFamily = NotoSansGujaratiFontFamily)
                    }
                }

                if (datesIso.isEmpty()) {
                    Text(
                        text = "હજુ કોઈ તારીખ ઉમેરેલ નથી.",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 12.sp,
                        color = TaskMutedText
                    )
                } else {
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        datesIso.forEach { iso ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = TaskWarmAlabaster,
                                border = BorderStroke(1.dp, TaskLightGreen.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { datesIso = datesIso.filterNot { it == iso } }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = IndianDateUtil.formatIsoToShortChip(iso),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TaskDeepGreen
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "હટાવો",
                                        tint = TaskDangerRed,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                errorMsg?.let {
                    Text(it, fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.sp, color = TaskDangerRed)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("રદ કરો", fontFamily = NotoSansGujaratiFontFamily, color = TaskDeepGreen)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (staffName.isBlank()) {
                                errorMsg = "કર્મચારીનું નામ લખો."
                            } else if (datesIso.isEmpty()) {
                                errorMsg = "ઓછામાં ઓછી એક તારીખ ઉમેરો."
                            } else {
                                onSave(
                                    NightDutyScheduleEntry(
                                        id = editing?.id ?: UUID.randomUUID().toString(),
                                        staffName = staffName.trim(),
                                        designation = designation.trim(),
                                        monthYear = datesIso.first().take(7),
                                        dutyDatesIso = datesIso,
                                        dutyTiming = dutyTiming.trim().ifBlank { "રાત્રે 11:00 થી 04:00" },
                                        roundName = editing?.roundName?.ifBlank { "ખોડિયાર રાઉન્ડ" } ?: "ખોડિયાર રાઉન્ડ",
                                        notes = editing?.notes.orEmpty(),
                                        source = editing?.source ?: "MANUAL",
                                        updatedAtMillis = System.currentTimeMillis()
                                    )
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TaskDeepGreen),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("સાચવો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun ActiveNightDutyAlarmDialog(
    alarm: ActiveNightDutyAlarmUi,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(2.dp, TaskHeritageGold)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(TaskAmberBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = TaskAmberText,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    text = alarm.title,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TaskDeepGreen,
                    textAlign = TextAlign.Center
                )
                if (alarm.staffName.isNotBlank()) {
                    Text(
                        text = alarm.staffName,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TaskLightGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = alarm.body,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 14.sp,
                    color = TaskDeepGreen,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = TaskDeepGreen),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("night_duty_alarm_dismiss_btn")
                ) {
                    Text("એલાર્મ બંધ કરો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun taskOutlinedColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = TaskDeepGreen,
    unfocusedBorderColor = TaskCardBorder,
    focusedLabelColor = TaskDeepGreen,
    unfocusedLabelColor = TaskMutedText,
    cursorColor = TaskDeepGreen,
    focusedTextColor = TaskDeepGreen,
    unfocusedTextColor = TaskDeepGreen
)
