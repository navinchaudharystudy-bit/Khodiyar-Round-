package com.example.ui.tasks

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.TaskAlt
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
import com.example.data.local.EmployeeEntity
import com.example.data.local.ForestTaskEntity
import com.example.data.model.AccessLevel
import com.example.data.preferences.OfficerSession
import com.example.data.task.IndianDateUtil
import com.example.data.task.TaskExtraMeta
import com.example.data.task.TaskMetaStore
import com.example.ui.theme.NotoSansGujaratiFontFamily
import java.io.File

@Composable
fun TaskManagementScreen(
    session: OfficerSession,
    tasks: List<ForestTaskEntity>,
    employees: List<EmployeeEntity>,
    accessLevel: AccessLevel,
    currentUserId: String,
    onBack: () -> Unit,
    onSaveTask: (ForestTaskEntity) -> Unit,
    onDeleteTask: (ForestTaskEntity) -> Unit,
    onOpenGpsCamera: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current

    var metaMap by remember { mutableStateOf(TaskMetaStore.loadAll(context)) }
    var showTaskDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<ForestTaskEntity?>(null) }
    var taskPendingDelete by remember { mutableStateOf<ForestTaskEntity?>(null) }
    var statusFilter by remember { mutableStateOf("ALL") }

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
        // Original minimal white sticky header matching વધુ sub-pages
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
                    modifier = Modifier.testTag("task_mgmt_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "પાછા જાઓ",
                        tint = TaskDeepGreen
                    )
                }
                Text(
                    text = "ટાસ્ક મેનેજમેન્ટ",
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

        // Main Scrollable Body (Single-purpose Task Management)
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

            if (task.description.isNotBlank()) {
                Text(
                    text = task.description,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 12.5.sp,
                    color = TaskMutedText
                )
            }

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
internal fun SmallMetaChip(label: String, bg: Color, fg: Color) {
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
