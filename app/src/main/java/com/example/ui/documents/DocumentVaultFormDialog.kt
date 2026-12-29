package com.example.ui.documents

import android.app.DatePickerDialog
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.ForestDocumentEntity
import com.example.data.local.VaultFolderEntity
import com.example.data.model.ForestCatalogs
import com.example.data.preferences.OfficerSession
import com.example.data.remote.VaultCategoryItem
import com.example.data.remote.VaultCategoryManager
import com.example.data.remote.VaultStorageUploader
import com.example.ui.components.GujaratiDropdown
import com.example.ui.components.GujaratiVoiceTextField
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.components.SafeModalDialogProperties
import com.example.ui.components.safeModalBackdropPadding
import com.example.ui.components.safeCenteredModalFooterPadding
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.DocumentAssetSummary
import com.example.util.DocumentVaultHelper
import com.example.util.PhotoAssetMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.UUID

@Composable
fun DocumentVaultFormDialog(
    session: OfficerSession,
    editingDoc: ForestDocumentEntity?,
    vaultFolders: List<VaultFolderEntity> = emptyList(),
    defaultFolderId: String? = null,
    onDismiss: () -> Unit,
    onSave: (ForestDocumentEntity) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEdit = editingDoc != null

    // Dynamic offline-first + Firestore (/vault_categories) categories
    var dynamicCategories by remember { mutableStateOf(VaultCategoryManager.loadCategories(context)) }
    var showManageCategoriesDialog by remember { mutableStateOf(false) }
    var isSavingNewCategory by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        dynamicCategories = VaultCategoryManager.syncFromCloud(context)
    }

    val categoryDropdownOptions = remember(dynamicCategories) {
        VaultCategoryManager.dropdownOptions(dynamicCategories)
    }

    val initialCategory = remember(editingDoc) {
        val cat = editingDoc?.category.orEmpty()
        val custom = editingDoc?.customCategory.orEmpty()
        val currentNames = dynamicCategories.map { it.name }
        when {
            custom.isNotBlank() && custom in currentNames -> custom
            cat in currentNames -> cat
            custom.isNotBlank() -> VaultCategoryManager.ADD_NEW_SENTINEL
            cat == DocumentVaultHelper.LEGACY_OTHER_CATEGORY || cat == DocumentVaultHelper.OTHER_CATEGORY -> VaultCategoryManager.ADD_NEW_SENTINEL
            cat.isNotBlank() -> VaultCategoryManager.ADD_NEW_SENTINEL
            else -> currentNames.firstOrNull() ?: VaultCategoryManager.ADD_NEW_SENTINEL
        }
    }
    val initialCustomCategory = remember(editingDoc) {
        val existingCustom = editingDoc?.customCategory.orEmpty()
        val existingCat = editingDoc?.category.orEmpty()
        val currentNames = dynamicCategories.map { it.name }
        if (existingCustom.isNotBlank() && existingCustom !in currentNames) existingCustom
        else if (existingCat.isNotBlank() &&
            existingCat != DocumentVaultHelper.LEGACY_OTHER_CATEGORY &&
            existingCat != DocumentVaultHelper.OTHER_CATEGORY &&
            existingCat !in currentNames
        ) existingCat
        else ""
    }
    val defaultBeat = remember(editingDoc, session.assignedBeat) {
        val existingBeat = editingDoc?.beat.orEmpty()
        if (existingBeat in DocumentVaultHelper.vaultBeats) existingBeat
        else if (session.assignedBeat.contains("દુબડી")) "દુબડી બીટ"
        else if (session.assignedBeat.contains("સામુદ્રી")) "સામુદ્રી બીટ"
        else if (session.assignedBeat.contains("વિછૂડા")) "વિછૂડા બીટ"
        else if (session.assignedBeat.contains("નાકા")) "નાકા પોસ્ટ"
        else "ખોડિયાર રાઉન્ડ"
    }

    var title by remember(editingDoc) { mutableStateOf(editingDoc?.title.orEmpty()) }
    var category by remember(editingDoc) { mutableStateOf(initialCategory) }
    var customCategory by remember(editingDoc) { mutableStateOf(initialCustomCategory) }
    var dateIso by remember(editingDoc) { mutableStateOf(editingDoc?.date?.ifBlank { DateTimeHelper.todayIso() } ?: DateTimeHelper.todayIso()) }
    var beat by remember(editingDoc) { mutableStateOf(defaultBeat) }
    var docNumber by remember(editingDoc) { mutableStateOf(editingDoc?.docNumber.orEmpty()) }
    var notes by remember(editingDoc) { mutableStateOf(editingDoc?.notes.orEmpty()) }
    var isPinned by remember(editingDoc) { mutableStateOf(editingDoc?.isPinned ?: false) }
    val folderOptions = remember(vaultFolders) {
        DocumentVaultHelper.sortedFolderOptions(vaultFolders)
    }
    var selectedFolderId by remember(editingDoc, defaultFolderId, vaultFolders) {
        val candidate = if (editingDoc != null) editingDoc.folderId else defaultFolderId
        val valid = candidate?.takeIf { id -> vaultFolders.any { it.id == id } }
        mutableStateOf<String?>(valid)
    }
    var folderMenuExpanded by remember { mutableStateOf(false) }

    // PDF attachment state
    var pdfPath by remember(editingDoc) {
        mutableStateOf(
            editingDoc?.filePath?.takeIf { it.endsWith(".pdf", ignoreCase = true) }.orEmpty()
        )
    }
    var pdfName by remember(editingDoc) { mutableStateOf(editingDoc?.pdfName.orEmpty()) }
    var pdfSizeBytes by remember(editingDoc) { mutableLongStateOf(editingDoc?.pdfSizeBytes ?: 0L) }

    // Multi-photo attachment state
    var photoPaths by remember(editingDoc) {
        mutableStateOf(
            buildList {
                if (editingDoc != null) {
                    addAll(DocumentVaultHelper.parsePhotoPaths(editingDoc.photoPathsJson))
                    if (isEmpty() && editingDoc.filePath.isNotBlank() && !editingDoc.filePath.endsWith(".pdf", ignoreCase = true)) {
                        add(editingDoc.filePath)
                    }
                }
            }.distinct()
        )
    }

    var isProcessingAttachment by remember { mutableStateOf(false) }
    var uploadProgressPercent by remember { mutableIntStateOf(0) }
    var uploadStatusLabel by remember { mutableStateOf("") }
    var isSavingAndUploading by remember { mutableStateOf(false) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var titleError by remember { mutableStateOf(false) }
    var customCategoryError by remember { mutableStateOf(false) }
    val formScrollState = rememberScrollState()

    // Zero-permission SAF PDF picker — NO size limit (streams directly to app storage with 0%-100% progress)
    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isProcessingAttachment = true
            uploadProgressPercent = 0
            uploadStatusLabel = "PDF ફાઇલ લોડ થઈ રહી છે..."
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    DocumentVaultHelper.importPdfFromUri(context, uri) { pct ->
                        scope.launch(Dispatchers.Main) {
                            uploadProgressPercent = pct
                        }
                    }
                }
                isProcessingAttachment = false
                uploadProgressPercent = 0
                uploadStatusLabel = ""
                if (imported != null) {
                    pdfPath = imported.localPath
                    pdfName = imported.displayName
                    pdfSizeBytes = imported.sizeBytes
                    onShowMessage("PDF ફાઇલ જોડાઈ ગઈ: ${imported.displayName} (${DocumentVaultHelper.formatFileSize(imported.sizeBytes)})")
                } else {
                    onShowMessage("PDF ફાઇલ વાંચવામાં ભૂલ આવી.")
                }
            }
        }
    }

    // Zero-permission UNLIMITED multi-image picker (no 10-photo cap, no size cap)
    val multiPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            isProcessingAttachment = true
            uploadProgressPercent = 0
            uploadStatusLabel = "ફોટા ઉમેરાઈ રહ્યા છે (0/${uris.size})..."
            scope.launch {
                val total = uris.size
                val savedPaths = mutableListOf<String>()
                withContext(Dispatchers.IO) {
                    uris.forEachIndexed { idx, uri ->
                        val saved = DocumentVaultHelper.importPhotoOriginalFromUri(context, uri) { filePct ->
                            val overall = (((idx * 100) + filePct) / total).coerceIn(0, 100)
                            scope.launch(Dispatchers.Main) {
                                uploadProgressPercent = overall
                                uploadStatusLabel = "ફોટા ઉમેરાઈ રહ્યા છે (${idx + 1}/$total)..."
                            }
                        } ?: DocumentVaultHelper.compressAndSavePhotoFromUri(context, uri)
                        if (!saved.isNullOrBlank()) savedPaths.add(saved)
                        val donePct = (((idx + 1) * 100) / total).coerceIn(0, 100)
                        withContext(Dispatchers.Main) {
                            uploadProgressPercent = donePct
                            uploadStatusLabel = "ફોટા ઉમેરાઈ રહ્યા છે (${idx + 1}/$total)..."
                        }
                    }
                }
                isProcessingAttachment = false
                uploadProgressPercent = 0
                uploadStatusLabel = ""
                if (savedPaths.isNotEmpty()) {
                    photoPaths = (photoPaths + savedPaths).distinct()
                    onShowMessage("${savedPaths.size} ફોટા અનલિમિટેડ સાઈઝમાં જોડવામાં આવ્યા.")
                } else {
                    onShowMessage("ફોટા ઉમેરવામાં ભૂલ આવી.")
                }
            }
        }
    }

    // Camera capture launcher
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val rawFile = pendingCameraFile
        if (ok && rawFile != null && rawFile.exists()) {
            isProcessingAttachment = true
            scope.launch {
                val compressedPath = withContext(Dispatchers.IO) {
                    val bmp = BitmapFactory.decodeFile(rawFile.absolutePath)
                    val out = bmp?.let { DocumentVaultHelper.compressAndSaveBitmap(context, it) }
                    bmp?.recycle()
                    runCatching { rawFile.delete() }
                    out
                }
                isProcessingAttachment = false
                if (!compressedPath.isNullOrBlank()) {
                    photoPaths = (photoPaths + compressedPath).distinct()
                    onShowMessage("કેમેરા ફોટો કમ્પ્રેસ કરીને જોડવામાં આવ્યો.")
                } else {
                    onShowMessage("ફોટો સાચવવામાં ભૂલ આવી.")
                }
            }
        }
    }

    fun openDatePicker() {
        val parts = dateIso.split("-")
        val cal = Calendar.getInstance()
        val year = parts.getOrNull(0)?.toIntOrNull() ?: cal.get(Calendar.YEAR)
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: (cal.get(Calendar.MONTH) + 1)) - 1
        val day = parts.getOrNull(2)?.toIntOrNull() ?: cal.get(Calendar.DAY_OF_MONTH)
        DatePickerDialog(context, { _, y, m, d ->
            dateIso = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
        }, year, month, day).show()
    }

    val uniformFieldColors = OutlinedTextFieldDefaults.colors(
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
        properties = SafeModalDialogProperties
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.50f))
                .clickable(enabled = false) {}
                .safeModalBackdropPadding(horizontal = 12.dp, minTop = 16.dp, minBottom = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxModalHeight = (maxHeight * 0.82f).coerceAtLeast(320.dp)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = HrmsExecBg,
                border = BorderStroke(1.dp, HrmsOfficialGold.copy(alpha = 0.40f)),
                shadowElevation = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 512.dp)
                    .heightIn(max = maxModalHeight)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // 1. Fixed Top Header (shrink-0)
                    Surface(color = HrmsOfficialGreen) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (isEdit) Icons.Filled.EditNote else Icons.Filled.UploadFile,
                                        contentDescription = null,
                                        tint = HrmsOfficialGold
                                    )
                                    Column {
                                        Text(
                                            text = if (isEdit) "દસ્તાવેજમાં ફેરફાર કરો" else "નવો દસ્તાવેજ ઉમેરો",
                                            fontFamily = GujaratiFontFamily,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "PDF, ફોટા અને લખાણ (3-in-1)",
                                            fontFamily = GujaratiFontFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HrmsOfficialGold
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.testTag("vault_form_close_btn")
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                                }
                            }
                            HorizontalDivider(thickness = 2.dp, color = HrmsOfficialGold)
                        }
                    }

                    // 2. Middle Scrollable Form (flex-1 min-h-0 overflow-y-auto)
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .verticalScroll(formScrollState)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                    // Metadata Card
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, HrmsOfficialGreen.copy(alpha = 0.14f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "દસ્તાવેજની મૂળભૂત વિગતો",
                                fontFamily = GujaratiFontFamily,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = HrmsOfficialGreen
                            )

                            OutlinedTextField(
                                value = title,
                                onValueChange = {
                                    title = it
                                    if (titleError && it.isNotBlank()) titleError = false
                                },
                                label = { Text("દસ્તાવેજનું નામ (જરૂરી)", fontFamily = GujaratiFontFamily) },
                                placeholder = { Text("દા.ત. માફીનામું, ફાયર લાઇન પરિપત્ર 2026", fontFamily = GujaratiFontFamily) },
                                isError = titleError,
                                supportingText = if (titleError) {
                                    {
                                        Text(
                                            text = "કૃપા કરીને દસ્તાવેજનું નામ લખો",
                                            fontFamily = GujaratiFontFamily,
                                            color = HeaderSosRed
                                        )
                                    }
                                } else null,
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = uniformFieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("vault_form_title_input")
                            )

                            // Label Row: શ્રેણી + ⚙️ વ્યવસ્થાપન (Edit/Delete)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "શ્રેણી (Category)",
                                    fontFamily = GujaratiFontFamily,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = HrmsOfficialGreen
                                )
                                Surface(
                                    onClick = { showManageCategoriesDialog = true },
                                    color = HrmsOfficialGoldSoft,
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, HrmsOfficialGold.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .testTag("vault_manage_categories_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Settings,
                                            contentDescription = "શ્રેણી વ્યવસ્થાપન",
                                            tint = HrmsOfficialGreen,
                                            modifier = Modifier.requiredSize(15.dp)
                                        )
                                        Text(
                                            text = "વ્યવસ્થાપન",
                                            fontFamily = GujaratiFontFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = HrmsOfficialGreen
                                        )
                                    }
                                }
                            }

                            // Single Dynamic Category Dropdown (with "+ અન્ય (નવી શ્રેણી ઉમેરો)" at bottom)
                            GujaratiDropdown(
                                label = "શ્રેણી પસંદ કરો",
                                selectedValue = category,
                                options = categoryDropdownOptions,
                                onSelected = { chosen ->
                                    category = chosen
                                    if (chosen != VaultCategoryManager.ADD_NEW_SENTINEL) {
                                        customCategory = ""
                                        customCategoryError = false
                                    }
                                }
                            )

                            // Extra input box ONLY shown when "+ અન્ય (નવી શ્રેણી ઉમેરો)" is selected
                            if (category == VaultCategoryManager.ADD_NEW_SENTINEL) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = customCategory,
                                        onValueChange = {
                                            customCategory = it
                                            if (customCategoryError && it.isNotBlank()) customCategoryError = false
                                        },
                                        label = {
                                            Text(
                                                text = "નવી શ્રેણીનું નામ",
                                                fontFamily = GujaratiFontFamily
                                            )
                                        },
                                        placeholder = {
                                            Text(
                                                text = "નવી શ્રેણીનું નામ લખો...",
                                                fontFamily = GujaratiFontFamily
                                            )
                                        },
                                        isError = customCategoryError,
                                        supportingText = if (customCategoryError) {
                                            {
                                                Text(
                                                    text = "કૃપા કરીને નવી શ્રેણીનું નામ લખો",
                                                    fontFamily = GujaratiFontFamily,
                                                    color = HeaderSosRed
                                                )
                                            }
                                        } else null,
                                        singleLine = true,
                                        leadingIcon = {
                                            Icon(Icons.Filled.Category, contentDescription = null, tint = HrmsOfficialGreen)
                                        },
                                        colors = uniformFieldColors,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("vault_form_custom_category_input")
                                    )
                                    Button(
                                        onClick = {
                                            val clean = DocumentVaultHelper.cleanPlainText(customCategory)
                                            if (clean.isBlank()) {
                                                customCategoryError = true
                                                return@Button
                                            }
                                            isSavingNewCategory = true
                                            scope.launch {
                                                val (updatedList, added) = VaultCategoryManager.addCategory(context, clean)
                                                dynamicCategories = updatedList
                                                if (added != null) {
                                                    category = added.name
                                                    customCategory = ""
                                                    customCategoryError = false
                                                    onShowMessage("નવી શ્રેણી '${added.name}' ઉમેરાઈ અને સિલેક્ટ થઈ.")
                                                }
                                                isSavingNewCategory = false
                                            }
                                        },
                                        enabled = !isSavingNewCategory,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = HrmsOfficialGreen,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .padding(top = 6.dp)
                                            .heightIn(min = 50.dp)
                                            .testTag("vault_form_add_category_btn")
                                    ) {
                                        if (isSavingNewCategory) {
                                            CircularProgressIndicator(color = HrmsOfficialGold, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                        } else {
                                            Icon(Icons.Filled.Add, contentDescription = "ઉમેરો", tint = HrmsOfficialGold, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("ઉમેરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    OutlinedTextField(
                                        value = dateIso,
                                        onValueChange = {},
                                        readOnly = true,
                                        singleLine = true,
                                        label = { Text("તારીખ", fontFamily = GujaratiFontFamily) },
                                        trailingIcon = {
                                            IconButton(onClick = { openDatePicker() }) {
                                                Icon(Icons.Filled.CalendarMonth, contentDescription = "તારીખ પસંદ કરો", tint = HrmsOfficialGreen)
                                            }
                                        },
                                        colors = uniformFieldColors,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("vault_form_date_input")
                                    )
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .clickable { openDatePicker() }
                                    )
                                }
                                Box(modifier = Modifier.weight(1.1f)) {
                                    GujaratiDropdown(
                                        label = "બીટ / વિસ્તાર",
                                        selectedValue = beat,
                                        options = DocumentVaultHelper.vaultBeats,
                                        onSelected = { beat = it }
                                    )
                                }
                            }

                            // Nested Folder Selector Dropdown (placed directly below Beat / Date)
                            Box(modifier = Modifier.fillMaxWidth()) {
                                val currentFolderLabel = remember(selectedFolderId, folderOptions) {
                                    folderOptions.firstOrNull { it.first == selectedFolderId }?.second
                                        ?: DocumentVaultHelper.ROOT_DROPDOWN_LABEL
                                }
                                OutlinedTextField(
                                    value = currentFolderLabel,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("ફોલ્ડર", fontFamily = GujaratiFontFamily) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Folder,
                                            contentDescription = null,
                                            tint = HrmsOfficialGold
                                        )
                                    },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { folderMenuExpanded = true },
                                            modifier = Modifier.testTag("vault_form_folder_dropdown_btn")
                                        ) {
                                            Icon(
                                                imageVector = if (folderMenuExpanded) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown,
                                                contentDescription = "ફોલ્ડર પસંદ કરો",
                                                tint = HrmsOfficialGreen
                                            )
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = uniformFieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("vault_form_folder_input")
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .clickable { folderMenuExpanded = true }
                                )
                                DropdownMenu(
                                    expanded = folderMenuExpanded,
                                    onDismissRequest = { folderMenuExpanded = false },
                                    modifier = Modifier
                                        .fillMaxWidth(0.84f)
                                        .background(Color.White)
                                ) {
                                    folderOptions.forEach { (id, label) ->
                                        val isCurrent = id == selectedFolderId
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = label,
                                                    fontFamily = GujaratiFontFamily,
                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isCurrent) HrmsOfficialGreen else HrmsExecSlateDark,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (id == null) Icons.Filled.Home else Icons.Filled.Folder,
                                                    contentDescription = null,
                                                    tint = if (isCurrent) HrmsOfficialGold else HrmsOfficialGreen
                                                )
                                            },
                                            trailingIcon = if (isCurrent) {
                                                {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = "પસંદ કરેલ",
                                                        tint = HrmsOfficialGreen
                                                    )
                                                }
                                            } else null,
                                            onClick = {
                                                selectedFolderId = id
                                                folderMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = docNumber,
                                onValueChange = { docNumber = it },
                                label = { Text("પરિપત્ર / ફાઈલ / POR નંબર", fontFamily = GujaratiFontFamily) },
                                placeholder = { Text("વૈકલ્પિક", fontFamily = GujaratiFontFamily) },
                                singleLine = true,
                                colors = uniformFieldColors,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("vault_form_doc_number_input")
                            )

                            Surface(
                                color = if (isPinned) HrmsOfficialGoldSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PushPin,
                                            contentDescription = null,
                                            tint = if (isPinned) HrmsOfficialGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Column {
                                            Text(
                                                text = "મહત્વનું (Pin to Top)",
                                                fontFamily = GujaratiFontFamily,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = HrmsOfficialGreen
                                            )
                                            Text(
                                                text = "આ દસ્તાવેજ લિસ્ટમાં સૌથી ઉપર રહેશે",
                                                fontFamily = GujaratiFontFamily,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = isPinned,
                                        onCheckedChange = { isPinned = it },
                                        modifier = Modifier.testTag("vault_form_pin_switch")
                                    )
                                }
                            }
                        }
                    }

                    // 3-in-1 Attachments Card
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, HrmsOfficialGold.copy(alpha = 0.55f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "3-in-1 અપલોડ (PDF, ફોટા અને લખાણ)",
                                fontFamily = GujaratiFontFamily,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = HrmsOfficialGreen
                            )

                            if (isProcessingAttachment || isSavingAndUploading) {
                                Surface(
                                    color = HrmsOfficialGreen.copy(alpha = 0.06f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, HrmsOfficialGreen.copy(alpha = 0.25f)),
                                    modifier = Modifier.fillMaxWidth().testTag("vault_upload_progress_box")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = uploadStatusLabel.ifBlank { "ફાઇલ અપલોડ થઈ રહી છે..." },
                                                fontFamily = GujaratiFontFamily,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = HrmsOfficialGreen,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = "$uploadProgressPercent%",
                                                fontFamily = HeaderEnglishSansFamily,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = HrmsOfficialGreen
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { (uploadProgressPercent / 100f).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                            color = HrmsOfficialGreen,
                                            trackColor = HrmsOfficialGold.copy(alpha = 0.28f)
                                        )
                                    }
                                }
                            }

                            // Option 1: PDF Upload
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { pdfLauncher.launch(arrayOf("application/pdf")) },
                                    border = BorderStroke(1.2.dp, HeaderSosRed),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("vault_form_pick_pdf_btn")
                                ) {
                                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = HeaderSosRed)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (pdfName.isBlank()) "PDF ફાઇલ અપલોડ કરો" else "PDF ફાઇલ બદલો",
                                        fontFamily = GujaratiFontFamily,
                                        color = HeaderSosRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                if (pdfName.isNotBlank() || pdfPath.isNotBlank()) {
                                    Surface(
                                        color = Color(0xFFFFEBEE),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = Color(0xFFB71C1C))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = pdfName.ifBlank { File(pdfPath).name },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = DocumentVaultHelper.formatFileSize(pdfSizeBytes),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    pdfPath = ""
                                                    pdfName = ""
                                                    pdfSizeBytes = 0L
                                                }
                                            ) {
                                                Icon(Icons.Filled.Close, contentDescription = "PDF દૂર કરો", tint = SosEmergencyRed)
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = HrmsOfficialGreen.copy(alpha = 0.1f))

                            // Option 2: Multi-Photo Upload (Camera + Gallery)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "અમર્યાદિત ફોટા (એકસાથે ગમે તેટલા પસંદ કરો — કોઈ સાઈઝ લિમિટ નથી)",
                                    fontFamily = GujaratiFontFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = HrmsOfficialGreen
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                val tmpFile = File(DocumentVaultHelper.vaultDir(context), "cam_raw_${UUID.randomUUID().toString().take(8)}.jpg")
                                                val uri = DocumentVaultHelper.fileUriForProvider(context, tmpFile)
                                                if (uri != null) {
                                                    pendingCameraFile = tmpFile
                                                    cameraLauncher.launch(uri)
                                                }
                                            }.onFailure {
                                                onShowMessage("કેમેરા ખોલવામાં ભૂલ આવી.")
                                            }
                                        },
                                        border = BorderStroke(1.2.dp, HrmsOfficialGreen),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = Color.White,
                                            contentColor = HrmsOfficialGreen
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("vault_form_camera_btn")
                                    ) {
                                        Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = HrmsOfficialGreen, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("કેમેરા", fontFamily = GujaratiFontFamily, color = HrmsOfficialGreen, fontWeight = FontWeight.Bold)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            multiPhotoLauncher.launch(arrayOf("image/*"))
                                        },
                                        border = BorderStroke(1.2.dp, HrmsOfficialGreen),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = Color.White,
                                            contentColor = HrmsOfficialGreen
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("vault_form_gallery_btn")
                                    ) {
                                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, tint = HrmsOfficialGreen, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("ગેલેરી (અનલિમિટેડ)", fontFamily = GujaratiFontFamily, color = HrmsOfficialGreen, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }

                                if (photoPaths.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        photoPaths.forEachIndexed { idx, path ->
                                            Box(modifier = Modifier.size(84.dp)) {
                                                PhotoPreviewThumb(
                                                    photoPath = path,
                                                    contentDescription = "જોડેલો ફોટો ${idx + 1}",
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(RoundedCornerShape(12.dp))
                                                )
                                                IconButton(
                                                    onClick = { photoPaths = photoPaths.filterNot { it == path } },
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .size(48.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(22.dp)
                                                            .clip(CircleShape)
                                                            .background(SosEmergencyRed),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Close,
                                                            contentDescription = "ફોટો હટાવો",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = HrmsOfficialGreen.copy(alpha = 0.1f))

                            // Option 3: Gujarati Voice-Enabled Text Note
                            GujaratiVoiceTextField(
                                value = notes,
                                onValueChange = { notes = it },
                                label = "લખાણ / વિગત (ગુજરાતી માઈક સાથે)",
                                singleLine = false,
                                minLines = 3,
                                testTagName = "vault_form_notes_input",
                                onVoiceError = onShowMessage,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 96.dp)
                            )
                        }
                    }
                }

                // 3. Fixed Bottom Footer (shrink-0, always visible above safe area / keyboard)
                Surface(
                    color = Color.White,
                    shadowElevation = 8.dp
                ) {
                    Column {
                        HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 1.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .safeCenteredModalFooterPadding(horizontal = 14.dp, top = 10.dp, bottom = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color.White,
                                    contentColor = Color(0xFF334155)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("vault_form_cancel_btn")
                            ) {
                                Text(
                                    text = "રદ કરો",
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                            Button(
                                onClick = {
                                    val cleanTitle = DocumentVaultHelper.cleanPlainText(title)
                                    if (cleanTitle.isBlank()) {
                                        titleError = true
                                        val msg = "કૃપા કરીને દસ્તાવેજનું નામ લખો"
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        onShowMessage(msg)
                                        scope.launch { formScrollState.animateScrollTo(0) }
                                        return@Button
                                    }
                                    val cleanCustomCat = DocumentVaultHelper.cleanPlainText(customCategory)
                                    if (category == VaultCategoryManager.ADD_NEW_SENTINEL && cleanCustomCat.isBlank()) {
                                        customCategoryError = true
                                        val msg = "કૃપા કરીને નવી શ્રેણીનું નામ લખો"
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        onShowMessage(msg)
                                        scope.launch { formScrollState.animateScrollTo(0) }
                                        return@Button
                                    }
                                    val primaryFilePath = when {
                                        pdfPath.isNotBlank() -> pdfPath
                                        photoPaths.isNotEmpty() -> photoPaths.first()
                                        else -> ""
                                    }
                                    val finalCategory = if (category == VaultCategoryManager.ADD_NEW_SENTINEL) {
                                        scope.launch { VaultCategoryManager.addCategory(context, cleanCustomCat) }
                                        cleanCustomCat
                                    } else category
                                    val docId = editingDoc?.id?.ifBlank { "doc_${UUID.randomUUID().toString().replace("-", "").take(16)}" }
                                        ?: "doc_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                                    val baseSummary = DocumentVaultHelper.parseAssetSummary(editingDoc?.assetSummaryJson.orEmpty())
                                    val pdfFileObj = pdfPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                                    val photoFileObjs = photoPaths.map { File(it) }.filter { it.exists() && it.length() > 0L }
                                    val hasNewAssetsToUpload = (pdfFileObj != null && (baseSummary.pdfDownloadUrl.isBlank() || baseSummary.pdfSizeBytes != pdfFileObj.length())) ||
                                        photoFileObjs.any { f -> baseSummary.photoAssets.none { it.fileName == f.name && it.downloadUrl.isNotBlank() } }

                                    if (hasNewAssetsToUpload && VaultStorageUploader.isCloudUploadAvailable()) {
                                        isSavingAndUploading = true
                                        uploadProgressPercent = 0
                                        uploadStatusLabel = "ક્લાઉડ અપલોડ શરૂ થઈ રહ્યું છે..."
                                        scope.launch {
                                            var pdfUrl = baseSummary.pdfDownloadUrl
                                            var pdfStPath = baseSummary.pdfStoragePath
                                            var pdfAssetId = baseSummary.pdfAssetId
                                            var pdfChunks = baseSummary.pdfChunks
                                            var pdfNameFinal = if (pdfPath.isNotBlank()) pdfName else ""
                                            var pdfSizeFinal = if (pdfPath.isNotBlank()) pdfSizeBytes else 0L

                                            val totalTasks = (if (pdfFileObj != null) 1 else 0) + photoFileObjs.size
                                            var completedTasks = 0

                                            if (pdfFileObj != null && (pdfUrl.isBlank() || baseSummary.pdfSizeBytes != pdfFileObj.length())) {
                                                uploadStatusLabel = "PDF અપલોડ: ${pdfName.ifBlank { pdfFileObj.name }}"
                                                val uploaded = VaultStorageUploader.uploadFile(
                                                    localFile = pdfFileObj,
                                                    docId = docId,
                                                    displayName = pdfName.ifBlank { pdfFileObj.name },
                                                    mimeType = "application/pdf",
                                                    assetKind = "PDF",
                                                    ownerUid = editingDoc?.ownerUid.orEmpty()
                                                ) { pct ->
                                                    val overall = if (totalTasks > 0) ((completedTasks * 100 + pct) / totalTasks).coerceIn(0, 100) else pct
                                                    uploadProgressPercent = overall
                                                }
                                                if (uploaded != null) {
                                                    pdfUrl = uploaded.downloadUrl
                                                    pdfStPath = uploaded.storagePath
                                                    pdfAssetId = "${docId}_pdf"
                                                    pdfChunks = 0
                                                    pdfNameFinal = uploaded.fileName
                                                    pdfSizeFinal = uploaded.sizeBytes
                                                }
                                                completedTasks++
                                                if (totalTasks > 0) uploadProgressPercent = ((completedTasks * 100) / totalTasks).coerceIn(0, 100)
                                            }

                                            val existingByName = baseSummary.photoAssets.associateBy { it.fileName }
                                            val uploadedPhotos = mutableListOf<PhotoAssetMeta>()
                                            photoFileObjs.forEachIndexed { idx, file ->
                                                val prior = existingByName[file.name]
                                                if (prior != null && prior.downloadUrl.isNotBlank()) {
                                                    uploadedPhotos.add(prior)
                                                } else {
                                                    uploadStatusLabel = "ફોટો અપલોડ (${idx + 1}/${photoFileObjs.size})"
                                                    val ext = file.extension.lowercase(Locale.US)
                                                    val mime = when (ext) {
                                                        "png" -> "image/png"
                                                        "webp" -> "image/webp"
                                                        "gif" -> "image/gif"
                                                        "heic", "heif" -> "image/heic"
                                                        else -> "image/jpeg"
                                                    }
                                                    val uploaded = VaultStorageUploader.uploadFile(
                                                        localFile = file,
                                                        docId = docId,
                                                        displayName = file.name,
                                                        mimeType = mime,
                                                        assetKind = "PHOTO",
                                                        ownerUid = editingDoc?.ownerUid.orEmpty()
                                                    ) { pct ->
                                                        val overall = if (totalTasks > 0) ((completedTasks * 100 + pct) / totalTasks).coerceIn(0, 100) else pct
                                                        uploadProgressPercent = overall
                                                    }
                                                    if (uploaded != null) {
                                                        uploadedPhotos.add(
                                                            PhotoAssetMeta(
                                                                assetId = "${docId}_p$idx",
                                                                fileName = uploaded.fileName,
                                                                chunks = 0,
                                                                downloadUrl = uploaded.downloadUrl,
                                                                storagePath = uploaded.storagePath,
                                                                sizeBytes = uploaded.sizeBytes
                                                            )
                                                        )
                                                    } else if (prior != null) {
                                                        uploadedPhotos.add(prior)
                                                    }
                                                }
                                                completedTasks++
                                                if (totalTasks > 0) uploadProgressPercent = ((completedTasks * 100) / totalTasks).coerceIn(0, 100)
                                            }

                                            uploadProgressPercent = 100
                                            val updatedSummary = DocumentAssetSummary(
                                                pdfAssetId = if (pdfPath.isNotBlank()) pdfAssetId else "",
                                                pdfChunks = if (pdfPath.isNotBlank()) pdfChunks else 0,
                                                pdfName = pdfNameFinal,
                                                pdfSizeBytes = pdfSizeFinal,
                                                pdfDownloadUrl = if (pdfPath.isNotBlank()) pdfUrl else "",
                                                pdfStoragePath = if (pdfPath.isNotBlank()) pdfStPath else "",
                                                photoAssets = uploadedPhotos
                                            )
                                            val entity = ForestDocumentEntity(
                                                id = docId,
                                                ownerUid = editingDoc?.ownerUid.orEmpty(),
                                                title = cleanTitle,
                                                category = finalCategory,
                                                docNumber = DocumentVaultHelper.cleanPlainText(docNumber),
                                                date = dateIso,
                                                filePath = primaryFilePath,
                                                notes = DocumentVaultHelper.cleanPlainText(notes),
                                                customCategory = if (category == VaultCategoryManager.ADD_NEW_SENTINEL) cleanCustomCat else "",
                                                beat = beat,
                                                isPinned = isPinned,
                                                pdfName = pdfNameFinal,
                                                pdfSizeBytes = pdfSizeFinal,
                                                photoPathsJson = DocumentVaultHelper.encodePhotoPaths(photoPaths),
                                                assetSummaryJson = DocumentVaultHelper.encodeAssetSummary(updatedSummary),
                                                folderId = selectedFolderId,
                                                createdAtMillis = editingDoc?.createdAtMillis ?: System.currentTimeMillis(),
                                                updatedAtMillis = System.currentTimeMillis()
                                            )
                                            isSavingAndUploading = false
                                            uploadProgressPercent = 0
                                            uploadStatusLabel = ""
                                            onSave(entity)
                                        }
                                    } else {
                                        val entity = ForestDocumentEntity(
                                            id = docId,
                                            ownerUid = editingDoc?.ownerUid.orEmpty(),
                                            title = cleanTitle,
                                            category = finalCategory,
                                            docNumber = DocumentVaultHelper.cleanPlainText(docNumber),
                                            date = dateIso,
                                            filePath = primaryFilePath,
                                            notes = DocumentVaultHelper.cleanPlainText(notes),
                                            customCategory = if (category == VaultCategoryManager.ADD_NEW_SENTINEL) cleanCustomCat else "",
                                            beat = beat,
                                            isPinned = isPinned,
                                            pdfName = if (pdfPath.isNotBlank()) pdfName else "",
                                            pdfSizeBytes = if (pdfPath.isNotBlank()) pdfSizeBytes else 0L,
                                            photoPathsJson = DocumentVaultHelper.encodePhotoPaths(photoPaths),
                                            assetSummaryJson = editingDoc?.assetSummaryJson.orEmpty(),
                                            folderId = selectedFolderId,
                                            createdAtMillis = editingDoc?.createdAtMillis ?: System.currentTimeMillis(),
                                            updatedAtMillis = System.currentTimeMillis()
                                        )
                                        onSave(entity)
                                    }
                                },
                                enabled = !isProcessingAttachment && !isSavingAndUploading,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HrmsOfficialGreen,
                                    contentColor = Color.White
                                ),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("vault_form_save_btn")
                            ) {
                                if (isSavingAndUploading) {
                                    CircularProgressIndicator(
                                        color = HrmsOfficialGold,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "$uploadProgressPercent%",
                                        fontFamily = HeaderEnglishSansFamily,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                } else {
                                    Icon(Icons.Filled.Save, contentDescription = null, tint = HrmsOfficialGold, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isEdit) "અપડેટ કરો" else "સાચવો",
                                        fontFamily = GujaratiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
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

    if (showManageCategoriesDialog) {
        ManageVaultCategoriesDialog(
            categories = dynamicCategories,
            onAddCategory = { newName ->
                scope.launch {
                    val (updated, added) = VaultCategoryManager.addCategory(context, newName)
                    dynamicCategories = updated
                    if (added != null) {
                        category = added.name
                        customCategory = ""
                        onShowMessage("શ્રેણી '${added.name}' ઉમેરાઈ ગઈ.")
                    }
                }
            },
            onRenameCategory = { id, newName ->
                val oldName = dynamicCategories.firstOrNull { it.id == id }?.name
                scope.launch {
                    val updated = VaultCategoryManager.renameCategory(context, id, newName)
                    dynamicCategories = updated
                    if (oldName != null && category == oldName) category = newName
                    onShowMessage("શ્રેણીનું નામ બદલાઈને '$newName' થયું.")
                }
            },
            onDeleteCategory = { item ->
                scope.launch {
                    val updated = VaultCategoryManager.deleteCategory(context, item.id)
                    dynamicCategories = updated
                    if (category == item.name) {
                        category = updated.firstOrNull()?.name ?: VaultCategoryManager.ADD_NEW_SENTINEL
                    }
                    onShowMessage("શ્રેણી '${item.name}' કાઢી નાખવામાં આવી.")
                }
            },
            onDismiss = { showManageCategoriesDialog = false }
        )
    }
}
