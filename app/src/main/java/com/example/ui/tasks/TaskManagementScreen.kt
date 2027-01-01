package com.example.ui.tasks

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.AttendanceEntity
import com.example.data.local.EmployeeEntity
import com.example.data.local.ForestTaskEntity
import com.example.data.model.AccessLevel
import com.example.data.preferences.OfficerSession
import com.example.data.remote.GeminiNightDutyParser
import com.example.data.task.IndianDateUtil
import com.example.data.task.NightDutyScheduleEntry
import com.example.data.task.NightDutyScheduleStore
import com.example.data.task.TaskExtraMeta
import com.example.data.task.TaskMetaStore
import com.example.service.NightDutyAlarmScheduler
import com.example.ui.eaglecall.EagleCallReminderCard
import com.example.ui.theme.NotoSansGujaratiFontFamily
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun TaskManagementScreen(
    session: OfficerSession,
    tasks: List<ForestTaskEntity>,
    employees: List<EmployeeEntity>,
    attendance: List<AttendanceEntity>,
    accessLevel: AccessLevel,
    currentUserId: String,
    onBack: () -> Unit,
    onSaveTask: (ForestTaskEntity) -> Unit,
    onDeleteTask: (ForestTaskEntity) -> Unit,
    onOpenGpsCamera: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var metaMap by remember { mutableStateOf(TaskMetaStore.loadAll(context)) }
    var nightDuties by remember { mutableStateOf(NightDutyScheduleStore.loadAll(context)) }
    var isParsingNightDuty by remember { mutableStateOf(false) }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showTaskDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<ForestTaskEntity?>(null) }
    var taskPendingDelete by remember { mutableStateOf<ForestTaskEntity?>(null) }

    var showNightDutyDialog by remember { mutableStateOf(false) }
    var editingNightDuty by remember { mutableStateOf<NightDutyScheduleEntry?>(null) }
    var nightDutyPendingDelete by remember { mutableStateOf<NightDutyScheduleEntry?>(null) }

    var statusFilter by remember { mutableStateOf("ALL") }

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

    val filteredTasks = remember(tasks, statusFilter) {
        when (statusFilter) {
            "PENDING" -> tasks.filter { it.status == "PENDING" }
            "IN_PROGRESS" -> tasks.filter { it.status == "IN_PROGRESS" }
            "COMPLETED" -> tasks.filter { it.status == "COMPLETED" }
            else -> tasks
        }.sortedByDescending { it.updatedAtMillis }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TaskWarmAlabaster)
    ) {
        // 1. Sticky Deep Forest Green Header (#143627) with Gold pill & 3-dot menu
        Surface(
            color = TaskDeepGreen,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("task_mgmt_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "પાછા જાઓ",
                        tint = Color.White
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "ટાસ્ક મેનેજમેન્ટ",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = TaskHeritageGold
                    ) {
                        Text(
                            text = "ખોડિયાર રાઉન્ડ • ગુજરાત વન વિભાગ",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = TaskDeepGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                        )
                    }
                }

                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.testTag("task_mgmt_more_menu_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "વધુ વિકલ્પો",
                            tint = Color.White
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false }
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Filled.AddTask, contentDescription = null, tint = TaskDeepGreen) },
                            text = { Text("નવો ટાસ્ક ઉમેરો", fontFamily = NotoSansGujaratiFontFamily) },
                            onClick = {
                                showOverflowMenu = false
                                editingTask = null
                                showTaskDialog = true
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Filled.UploadFile, contentDescription = null, tint = TaskDeepGreen) },
                            text = { Text("નાઈટ ડ્યુટી પત્રક અપલોડ", fontFamily = NotoSansGujaratiFontFamily) },
                            onClick = {
                                showOverflowMenu = false
                                nightDutyUploadLauncher.launch(arrayOf("application/pdf", "image/*"))
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Filled.EditCalendar, contentDescription = null, tint = TaskDeepGreen) },
                            text = { Text("મેન્યુઅલ નાઈટ ડ્યુટી ઉમેરો", fontFamily = NotoSansGujaratiFontFamily) },
                            onClick = {
                                showOverflowMenu = false
                                editingNightDuty = null
                                showNightDutyDialog = true
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Filled.Alarm, contentDescription = null, tint = TaskHeritageGold) },
                            text = { Text("એલાર્મ રી-શેડ્યૂલ કરો", fontFamily = NotoSansGujaratiFontFamily) },
                            onClick = {
                                showOverflowMenu = false
                                val scheduled = NightDutyAlarmScheduler.rescheduleForStaff(context, nightDuties, activeStaffName)
                                onShowMessage("✓ $scheduled નાઈટ ડ્યુટી એલાર્મ અપડેટ થયા.")
                            }
                        )
                    }
                }
            }
        }

        // Main Scrollable Body
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Full-width Primary Button: નવો ટાસ્ક ઉમેરો
            item(key = "add_task_cta") {
                Button(
                    onClick = {
                        editingTask = null
                        showTaskDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TaskDeepGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("add_new_task_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "નવો ટાસ્ક ઉમેરો",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            // 2. Eagle Call Reminder Card (Editable Phone & Direct Call)
            item(key = "eagle_call_card") {
                EagleCallReminderCard(
                    ownerUid = currentUserId,
                    userDisplayName = session.displayName,
                    userRole = session.role,
                    attendance = attendance,
                    onShowMessage = onShowMessage
                )
            }

            // Filter Strip
            item(key = "task_filters") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val chips = listOf(
                        "ALL" to "બધા (${tasks.size})",
                        "PENDING" to "બાકી",
                        "IN_PROGRESS" to "ચાલુ",
                        "COMPLETED" to "પૂર્ણ"
                    )
                    chips.forEach { (key, label) ->
                        val selected = statusFilter == key
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) TaskDeepGreen else Color.White,
                            border = BorderStroke(1.dp, if (selected) TaskDeepGreen else TaskCardBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { statusFilter = key }
                                .testTag("task_filter_${key.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else TaskDeepGreen,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // Task Cards (with Strict RBAC for Edit & Delete)
            if (filteredTasks.isEmpty()) {
                item(key = "empty_tasks") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, TaskCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.TaskAlt,
                                contentDescription = null,
                                tint = TaskLightGreen,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "હાલ કોઈ ટાસ્ક ઉપલબ્ધ નથી.",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TaskDeepGreen
                            )
                            Text(
                                text = "ઉપરના 'નવો ટાસ્ક ઉમેરો' બટનથી નવી કામગીરી ઉમેરો.",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 12.sp,
                                color = TaskMutedText
                            )
                        }
                    }
                }
            } else {
                items(filteredTasks, key = { it.id }) { task ->
                    val meta = metaMap[task.id]
                    val creatorUid = meta?.createdByUid?.ifBlank { task.ownerUid } ?: task.ownerUid
                    val canModify = accessLevel == AccessLevel.SUPER_ADMIN ||
                        accessLevel == AccessLevel.ADMIN ||
                        (currentUserId.isNotBlank() && creatorUid == currentUserId)

                    TaskHeritageCard(
                        task = task,
                        meta = meta,
                        canModify = canModify,
                        onCycleStatus = {
                            val nextStatus = when (task.status) {
                                "PENDING" -> "IN_PROGRESS"
                                "IN_PROGRESS" -> "COMPLETED"
                                else -> "PENDING"
                            }
                            onSaveTask(task.copy(status = nextStatus, updatedAtMillis = System.currentTimeMillis()))
                        },
                        onEdit = {
                            editingTask = task
                            showTaskDialog = true
                        },
                        onDelete = { taskPendingDelete = task }
                    )
                }
            }

            // 5. Night Duty Patrak (PDF / Photo) Auto-Parser Card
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

    // Add / Edit Task Modal
    if (showTaskDialog) {
        AddEditTaskDialog(
            editingTask = editingTask,
            editingMeta = editingTask?.let { metaMap[it.id] },
            session = session,
            employees = employees,
            currentUserId = currentUserId,
            onDismiss = {
                showTaskDialog = false
                editingTask = null
            },
            onOpenGpsCamera = onOpenGpsCamera,
            onSave = { entity, meta ->
                TaskMetaStore.save(context, meta)
                metaMap = TaskMetaStore.loadAll(context)
                onSaveTask(entity)
                showTaskDialog = false
                editingTask = null
                onShowMessage("✓ ટાસ્ક સફળતાપૂર્વક સાચવવામાં આવ્યો.")
            }
        )
    }

    // Confirm Task Delete Dialog
    taskPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { taskPendingDelete = null },
            title = { Text("ટાસ્ક ડિલીટ કરવો?", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "\"${target.title}\" કાયમ માટે દૂર થઈ જશે.",
                    fontFamily = NotoSansGujaratiFontFamily
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        TaskMetaStore.remove(context, target.id)
                        metaMap = TaskMetaStore.loadAll(context)
                        onDeleteTask(target)
                        taskPendingDelete = null
                        onShowMessage("ટાસ્ક ડિલીટ કરવામાં આવ્યો.")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TaskDangerRed)
                ) {
                    Text("ડિલીટ", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { taskPendingDelete = null }) {
                    Text("રદ કરો", fontFamily = NotoSansGujaratiFontFamily, color = TaskDeepGreen)
                }
            }
        )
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

@Composable
private fun TaskHeritageCard(
    task: ForestTaskEntity,
    meta: TaskExtraMeta?,
    canModify: Boolean,
    onCycleStatus: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when (task.status) {
        "COMPLETED" -> Color(0xFF1B7A43)
        "IN_PROGRESS" -> Color(0xFF9B6A00)
        else -> Color(0xFFB3261E)
    }
    val statusLabel = when (task.status) {
        "COMPLETED" -> "પૂર્ણ"
        "IN_PROGRESS" -> "ચાલુ"
        else -> "બાકી"
    }
    val startDmy = meta?.startDateDmy.orEmpty()
    val endDmy = meta?.endDateDmy?.ifBlank { IndianDateUtil.formatIsoToDmy(task.dueDate) }
        ?: IndianDateUtil.formatIsoToDmy(task.dueDate)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, TaskCardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("task_card_${task.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TaskDeepGreen
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmallMetaChip(label = task.category, bg = TaskWarmAlabaster, fg = TaskDeepGreen)
                        if (task.beat.isNotBlank()) {
                            SmallMetaChip(label = task.beat, bg = TaskLightGreen.copy(alpha = 0.12f), fg = TaskLightGreen)
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onCycleStatus)
                        .testTag("task_status_chip_${task.id}")
                ) {
                    Text(
                        text = statusLabel,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Dates (Strictly DD/MM/YYYY)
            if (startDmy.isNotBlank() || endDmy.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = TaskHeritageGold, modifier = Modifier.size(16.dp))
                    val dateText = when {
                        startDmy.isNotBlank() && endDmy.isNotBlank() -> "$startDmy થી $endDmy"
                        endDmy.isNotBlank() -> "અંતિમ: $endDmy"
                        else -> "શરૂ: $startDmy"
                    }
                    Text(
                        text = dateText,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TaskDeepGreen
                    )
                }
            }

            // Assigned By / To
            if (!meta?.assignedBy.isNullOrBlank() || task.assignedTo.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!meta?.assignedBy.isNullOrBlank()) {
                        Text(
                            text = "સોંપનાર: ${meta.assignedBy}",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 12.sp,
                            color = TaskMutedText
                        )
                    }
                    if (task.assignedTo.isNotBlank()) {
                        Text(
                            text = "સોંપેલ કર્મચારી: ${task.assignedTo}",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = TaskDeepGreen
                        )
                    }
                }
            }

            // Notes
            if (task.description.isNotBlank()) {
                Text(
                    text = task.description,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 12.5.sp,
                    color = TaskMutedText
                )
            }

            // Photo Thumbnail Preview
            val photoUri = meta?.photoUri.orEmpty()
            if (photoUri.isNotBlank()) {
                val model: Any = remember(photoUri) {
                    val f = File(photoUri)
                    if (f.exists()) f else Uri.parse(photoUri)
                }
                AsyncImage(
                    model = model,
                    contentDescription = "ટાસ્ક ફોટો",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(TaskWarmAlabaster)
                )
            }

            // Strict RBAC: Edit & Delete ONLY for SUPER_ADMIN, ADMIN, or creator
            if (canModify) {
                HorizontalDivider(color = TaskCardBorder.copy(alpha = 0.7f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("task_edit_btn_${task.id}")
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, tint = TaskLightGreen, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("એડિટ", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.SemiBold, color = TaskLightGreen)
                    }
                    Spacer(Modifier.width(4.dp))
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("task_delete_btn_${task.id}")
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = null, tint = TaskDangerRed, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ડિલીટ", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.SemiBold, color = TaskDangerRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallMetaChip(label: String, bg: Color, fg: Color) {
    Surface(shape = RoundedCornerShape(6.dp), color = bg) {
        Text(
            text = label,
            fontFamily = NotoSansGujaratiFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
            // Card Header + Upload ↑ button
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
