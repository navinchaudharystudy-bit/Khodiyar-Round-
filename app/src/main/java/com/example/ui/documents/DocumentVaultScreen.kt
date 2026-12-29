package com.example.ui.documents

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ForestDocumentEntity
import com.example.data.local.SyncStatus
import com.example.data.local.VaultFolderEntity
import com.example.data.preferences.OfficerSession
import com.example.ui.components.EmptyFieldState
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.DocumentVaultHelper
import com.example.util.KmlPillarStore
import com.example.util.VaultPrimaryType
import kotlinx.coroutines.launch

private enum class VaultFilterChip(val label: String) {
    ALL("બધા"),
    PINNED("મહત્વના"),
    PDF("PDF"),
    PHOTO("ફોટો"),
    TEXT("લખાણ"),
    CIRCULAR("પરિપત્ર"),
    POR("POR"),
    OTHER("અન્ય")
}

@Composable
fun DocumentVaultScreen(
    session: OfficerSession,
    documents: List<ForestDocumentEntity>,
    vaultFolders: List<VaultFolderEntity> = emptyList(),
    onSaveDocument: (ForestDocumentEntity) -> Unit,
    onDeleteDocument: (ForestDocumentEntity) -> Unit,
    onSaveFolder: (String, String?) -> Unit = { _, _ -> },
    onRenameFolder: (VaultFolderEntity, String) -> Unit = { _, _ -> },
    onMoveFolder: (VaultFolderEntity, String?) -> Unit = { _, _ -> },
    onDeleteFolder: (VaultFolderEntity) -> Unit = {},
    onEnsureAssetsLocal: suspend (ForestDocumentEntity, java.io.File) -> ForestDocumentEntity,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(VaultFilterChip.ALL) }
    var currentFolderId by remember { mutableStateOf<String?>(null) }

    var showFormDialog by remember { mutableStateOf(false) }
    var editingDocument by remember { mutableStateOf<ForestDocumentEntity?>(null) }
    var previewDocument by remember { mutableStateOf<ForestDocumentEntity?>(null) }
    var deletingDocument by remember { mutableStateOf<ForestDocumentEntity?>(null) }
    var isHydratingPreview by remember { mutableStateOf(false) }

    // Nested folder dialogs
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var renamingFolder by remember { mutableStateOf<VaultFolderEntity?>(null) }
    var movingFolder by remember { mutableStateOf<VaultFolderEntity?>(null) }
    var deletingFolder by remember { mutableStateOf<VaultFolderEntity?>(null) }

    // If currently opened folder was deleted/removed elsewhere, fall back cleanly to Root
    val validFolderIds = remember(vaultFolders) { vaultFolders.map { it.id }.toSet() }
    LaunchedEffect(validFolderIds) {
        if (currentFolderId != null && currentFolderId !in validFolderIds) {
            currentFolderId = null
        }
    }

    val currentFolderObj = remember(currentFolderId, vaultFolders) {
        currentFolderId?.let { id -> vaultFolders.firstOrNull { it.id == id } }
    }

    // Intercept system back button to navigate up one folder before leaving Vault
    BackHandler(enabled = currentFolderId != null) {
        currentFolderId = currentFolderObj?.parentId
    }

    val breadcrumbs = remember(currentFolderId, vaultFolders) {
        DocumentVaultHelper.buildFolderBreadcrumbs(currentFolderId, vaultFolders)
    }

    // Exclude internal KML pillar condition GPS status records stored inside /documents
    val vaultDocuments = remember(documents) {
        documents
            .filter { it.category != KmlPillarStore.PILLAR_DOC_CATEGORY }
            .sortedWith(
                compareByDescending<ForestDocumentEntity> { it.isPinned }
                    .thenByDescending { it.updatedAtMillis }
                    .thenByDescending { it.createdAtMillis }
            )
    }

    val totalCount = vaultDocuments.size
    val pdfCount = remember(vaultDocuments) { vaultDocuments.count { DocumentVaultHelper.hasPdf(it) } }
    val photoDocsCount = remember(vaultDocuments) { vaultDocuments.count { DocumentVaultHelper.hasPhotos(it) } }
    val textDocsCount = remember(vaultDocuments) { vaultDocuments.count { DocumentVaultHelper.hasText(it) } }

    val isSearching = searchQuery.isNotBlank()

    // Direct child folders (or matching folders across all levels when searching)
    val visibleFolders = remember(vaultFolders, currentFolderId, searchQuery, validFolderIds) {
        val q = searchQuery.trim().lowercase()
        val list = if (q.isEmpty()) {
            vaultFolders.filter { folder ->
                val effectiveParent = folder.parentId?.takeIf { it in validFolderIds }
                effectiveParent == currentFolderId
            }
        } else {
            vaultFolders.filter { it.name.lowercase().contains(q) }
        }
        list.sortedBy { it.name.lowercase() }
    }

    val folderRows = remember(visibleFolders) { visibleFolders.chunked(2) }

    val filteredDocuments = remember(vaultDocuments, searchQuery, selectedFilter, currentFolderId, validFolderIds) {
        val q = searchQuery.trim().lowercase()
        vaultDocuments.filter { doc ->
            // When browsing normally (no search), scope to currentFolderId (orphaned folderId -> Root)
            val effectiveFolderId = doc.folderId?.takeIf { it in validFolderIds }
            val matchesFolder = q.isNotEmpty() || selectedFilter != VaultFilterChip.ALL || effectiveFolderId == currentFolderId
            if (!matchesFolder) return@filter false

            val shownCategory = DocumentVaultHelper.displayCategory(doc)
            val matchesFilter = when (selectedFilter) {
                VaultFilterChip.ALL -> true
                VaultFilterChip.PINNED -> doc.isPinned
                VaultFilterChip.PDF -> DocumentVaultHelper.hasPdf(doc)
                VaultFilterChip.PHOTO -> DocumentVaultHelper.hasPhotos(doc)
                VaultFilterChip.TEXT -> DocumentVaultHelper.hasText(doc)
                VaultFilterChip.CIRCULAR -> doc.category.contains("પરિપત્ર") || doc.category.contains("ઓર્ડર") || shownCategory.contains("પરિપત્ર")
                VaultFilterChip.POR -> doc.category.contains("POR") || doc.category.contains("કાયદા") || shownCategory.contains("POR")
                VaultFilterChip.OTHER -> doc.customCategory.isNotBlank() ||
                    doc.category == DocumentVaultHelper.OTHER_CATEGORY ||
                    doc.category == DocumentVaultHelper.LEGACY_OTHER_CATEGORY
            }
            val matchesQuery = q.isEmpty() ||
                doc.title.lowercase().contains(q) ||
                doc.docNumber.lowercase().contains(q) ||
                doc.category.lowercase().contains(q) ||
                doc.customCategory.lowercase().contains(q) ||
                doc.beat.lowercase().contains(q) ||
                doc.notes.lowercase().contains(q) ||
                doc.pdfName.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    fun openPreview(doc: ForestDocumentEntity) {
        previewDocument = doc
        val summary = DocumentVaultHelper.parseAssetSummary(doc.assetSummaryJson)
        val cloudPdfUrl = DocumentVaultHelper.resolvePdfDownloadUrl(doc)
        val localPdfOk = doc.filePath.isNotBlank() &&
            !doc.filePath.startsWith("http", ignoreCase = true) &&
            java.io.File(doc.filePath).exists() &&
            java.io.File(doc.filePath).length() > 0L
        val needsDownload = ((cloudPdfUrl.isNotBlank() || (summary.pdfAssetId.isNotBlank() && summary.pdfChunks > 0)) && !localPdfOk) ||
            (summary.photoAssets.isNotEmpty() && DocumentVaultHelper.parsePhotoPaths(doc.photoPathsJson).count { java.io.File(it).exists() } < summary.photoAssets.size)
        if (needsDownload) {
            isHydratingPreview = true
            scope.launch {
                val hydrated = onEnsureAssetsLocal(doc, DocumentVaultHelper.vaultDir(context))
                if (previewDocument?.id == doc.id) {
                    previewDocument = hydrated
                }
                isHydratingPreview = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Official Forest Header + Summary Bar
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = HrmsOfficialGreen),
                    border = BorderStroke(1.2.dp, HrmsOfficialGold)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "દસ્તાવેજ વ્યવસ્થાપન (Vault)",
                                    fontFamily = GujaratiFontFamily,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "અમર્યાદિત ફોલ્ડર, ઓફલાઇન સંગ્રહ અને લાઇવ સિંક",
                                    fontFamily = GujaratiFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HrmsOfficialGold
                                )
                            }
                            Surface(
                                color = HrmsOfficialGold,
                                shape = CircleShape,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.FolderSpecial,
                                        contentDescription = "દસ્તાવેજ વોલ્ટ",
                                        tint = HrmsOfficialGreen,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VaultSummaryStat("કુલ દસ્તાવેજ", totalCount.toString(), Color.White, Modifier.weight(1f))
                            VaultSummaryStat("ફોલ્ડર", vaultFolders.size.toString(), HeroPillGoldBg, Modifier.weight(1f))
                            VaultSummaryStat("PDF", pdfCount.toString(), Color(0xFFFFCDD2), Modifier.weight(1f))
                            VaultSummaryStat("ફોટા", photoDocsCount.toString(), Color(0xFFBBDEFB), Modifier.weight(1f))
                        }
                    }
                }
            }

            // 2. Smart Search Bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "ફોલ્ડર, નામ, પરિપત્ર નં., બીટ કે લખાણથી શોધો...",
                            fontFamily = GujaratiFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "શોધો",
                            tint = HrmsOfficialGreen
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "શોધ સાફ કરો")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = HrmsOfficialGreen,
                        unfocusedBorderColor = HrmsOfficialGreen.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_search_input")
                )
            }

            // 2b. Clickable Breadcrumb Navigation Bar (like Google Drive)
            item {
                VaultBreadcrumbBar(
                    breadcrumbs = breadcrumbs,
                    onNavigateToFolder = { targetId ->
                        currentFolderId = targetId
                        if (selectedFilter != VaultFilterChip.ALL) {
                            selectedFilter = VaultFilterChip.ALL
                        }
                    }
                )
            }

            // 3. Horizontal Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VaultFilterChip.entries.forEach { chip ->
                        val selected = selectedFilter == chip
                        FilterChip(
                            selected = selected,
                            onClick = { selectedFilter = chip },
                            label = {
                                Text(
                                    text = chip.label,
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            leadingIcon = if (chip == VaultFilterChip.PINNED) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.PushPin,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HrmsOfficialGreen,
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = HrmsOfficialGold
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = HrmsOfficialGreen.copy(alpha = 0.3f),
                                selectedBorderColor = HrmsOfficialGold
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("vault_filter_${chip.name.lowercase()}")
                        )
                    }
                }
            }

            // 4. Primary Action Row: + નવો દસ્તાવેજ ઉમેરો & + નવું ફોલ્ડર
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showCreateFolderDialog = true },
                        border = BorderStroke(1.3.dp, HrmsOfficialGold),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color.White,
                            contentColor = HrmsOfficialGreen
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .heightIn(min = 50.dp)
                            .testTag("vault_add_folder_btn")
                    ) {
                        Icon(Icons.Filled.CreateNewFolder, contentDescription = null, tint = HrmsOfficialGold, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "+ નવું ફોલ્ડર",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = {
                            editingDocument = null
                            showFormDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HrmsOfficialGreen,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1.1f)
                            .heightIn(min = 50.dp)
                            .testTag("vault_add_document_btn")
                    ) {
                        Icon(Icons.Filled.AddCircle, contentDescription = null, tint = HrmsOfficialGold, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "નવો દસ્તાવેજ",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 5. 2-Column Nested Folder Cards Grid
            if (visibleFolders.isNotEmpty() && selectedFilter == VaultFilterChip.ALL) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isSearching) "મળેલા ફોલ્ડર (${visibleFolders.size})" else "ફોલ્ડર (${visibleFolders.size})",
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = HrmsOfficialGreen
                        )
                        if (currentFolderId != null && !isSearching) {
                            TextButton(
                                onClick = { currentFolderId = currentFolderObj?.parentId },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.ArrowUpward, contentDescription = null, tint = HrmsOfficialGreen, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ઉપર જાઓ", fontFamily = GujaratiFontFamily, color = HrmsOfficialGreen, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                items(folderRows, key = { row -> row.joinToString("_") { it.id } }) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { folder ->
                            val (subCount, fileCount) = remember(folder.id, vaultFolders, vaultDocuments) {
                                DocumentVaultHelper.countFolderContents(folder.id, vaultFolders, vaultDocuments)
                            }
                            VaultFolderGridCard(
                                folder = folder,
                                subFolderCount = subCount,
                                fileCount = fileCount,
                                parentHint = if (isSearching && folder.parentId != null) {
                                    DocumentVaultHelper.buildFolderPathLabel(folder.parentId, vaultFolders)
                                } else null,
                                onOpen = {
                                    searchQuery = ""
                                    currentFolderId = folder.id
                                },
                                onRename = { renamingFolder = folder },
                                onMove = { movingFolder = folder },
                                onDelete = { deletingFolder = folder },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // 6. Documents Section Header
            if (filteredDocuments.isNotEmpty() || visibleFolders.isNotEmpty()) {
                item {
                    val label = when {
                        isSearching -> "મળેલા દસ્તાવેજ (${filteredDocuments.size})"
                        selectedFilter != VaultFilterChip.ALL -> "${selectedFilter.label} દસ્તાવેજ (${filteredDocuments.size})"
                        else -> "આ ફોલ્ડરમાં દસ્તાવેજ (${filteredDocuments.size})"
                    }
                    Text(
                        text = label,
                        fontFamily = GujaratiFontFamily,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = HrmsOfficialGreen,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

            // 7. Document List or Empty State
            if (filteredDocuments.isEmpty() && visibleFolders.isEmpty()) {
                item {
                    EmptyFieldState(
                        icon = Icons.Filled.FolderOpen,
                        title = when {
                            isSearching || selectedFilter != VaultFilterChip.ALL -> "શોધ મુજબ કોઈ દસ્તાવેજ મળ્યો નથી"
                            currentFolderId != null -> "આ ફોલ્ડર ખાલી છે"
                            else -> "કોઈ દસ્તાવેજ નોંધાયેલ નથી"
                        },
                        subtitle = when {
                            isSearching || selectedFilter != VaultFilterChip.ALL -> "બીજું નામ, શ્રેણી અથવા ફિલ્ટર ચિપ પસંદ કરીને પ્રયાસ કરો."
                            currentFolderId != null -> "ઉપર '+ નવું ફોલ્ડર' અથવા 'નવો દસ્તાવેજ' બટન દબાવીને અહીં ફાઇલો ઉમેરો."
                            else -> "ફાયર યોજના, પરિપત્રો, POR, નકશા અને ફોટાને ફોલ્ડર મુજબ અહીં સુરક્ષિત રાખો."
                        }
                    )
                }
            } else if (filteredDocuments.isEmpty()) {
                item {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HrmsOfficialGreen.copy(alpha = 0.12f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "આ ફોલ્ડરમાં સીધા દસ્તાવેજ નથી — ઉપરના ફોલ્ડર ખોલો અથવા 'નવો દસ્તાવેજ' ઉમેરો.",
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(filteredDocuments, key = { it.id }) { doc ->
                    val folderPathHint = if (isSearching || selectedFilter != VaultFilterChip.ALL) {
                        val effectiveId = doc.folderId?.takeIf { it in validFolderIds }
                        DocumentVaultHelper.buildFolderPathLabel(effectiveId, vaultFolders)
                    } else null
                    DocumentVaultCard(
                        doc = doc,
                        folderPathHint = folderPathHint,
                        onOpenPreview = { openPreview(doc) },
                        onShareWhatsApp = {
                            scope.launch {
                                val hydrated = onEnsureAssetsLocal(doc, DocumentVaultHelper.vaultDir(context))
                                DocumentVaultHelper.shareDocumentToWhatsApp(context, hydrated)
                            }
                        },
                        onEdit = {
                            editingDocument = doc
                            showFormDialog = true
                        },
                        onDelete = { deletingDocument = doc }
                    )
                }
            }
        }
    }

    // Create New Folder Dialog
    if (showCreateFolderDialog) {
        FolderNameDialog(
            title = "નવું ફોલ્ડર બનાવો",
            subtitle = "સ્થાન: ${DocumentVaultHelper.buildFolderPathLabel(currentFolderId, vaultFolders)}",
            initialName = "",
            confirmLabel = "બનાવો",
            onDismiss = { showCreateFolderDialog = false },
            onConfirm = { newName ->
                onSaveFolder(newName, currentFolderId)
                showCreateFolderDialog = false
            }
        )
    }

    // Rename Folder Dialog
    renamingFolder?.let { target ->
        FolderNameDialog(
            title = "ફોલ્ડરનું નામ બદલો",
            subtitle = DocumentVaultHelper.buildFolderPathLabel(target.parentId, vaultFolders),
            initialName = target.name,
            confirmLabel = "સાચવો",
            onDismiss = { renamingFolder = null },
            onConfirm = { updatedName ->
                onRenameFolder(target, updatedName)
                renamingFolder = null
            }
        )
    }

    // Move Folder Dialog
    movingFolder?.let { target ->
        MoveFolderDialog(
            folder = target,
            allFolders = vaultFolders,
            onDismiss = { movingFolder = null },
            onSelectDestination = { newParentId ->
                onMoveFolder(target, newParentId)
                movingFolder = null
            }
        )
    }

    // Delete Folder Warning Dialog
    deletingFolder?.let { target ->
        val (insideSubFolders, insideDocs) = remember(target.id, vaultFolders, vaultDocuments) {
            DocumentVaultHelper.countFolderContentsRecursive(target.id, vaultFolders, vaultDocuments)
        }
        val safeDestinationLabel = DocumentVaultHelper.buildFolderPathLabel(target.parentId, vaultFolders)
        AlertDialog(
            onDismissRequest = { deletingFolder = null },
            icon = {
                Icon(Icons.Filled.FolderDelete, contentDescription = null, tint = SosEmergencyRed)
            },
            title = {
                Text(
                    text = "ફોલ્ડર કાઢવાની પુષ્ટિ",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = HrmsOfficialGreen
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "\"${DocumentVaultHelper.cleanPlainText(target.name)}\" ફોલ્ડર કાઢી નાખવું છે?",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (insideSubFolders > 0 || insideDocs > 0) {
                        Surface(
                            color = HeroPillGoldBg.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, HrmsOfficialGold)
                        ) {
                            Text(
                                text = "આ ફોલ્ડરમાં $insideSubFolders સબ-ફોલ્ડર અને $insideDocs દસ્તાવેજ છે.\n" +
                                    "કોઈ ડેટા ગુમાવશો નહીં: બધા દસ્તાવેજો સુરક્ષિત રીતે \"$safeDestinationLabel\" માં ખસેડાશે.",
                                fontFamily = GujaratiFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = HrmsOfficialGreen,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else {
                        Text(
                            text = "આ ફોલ્ડર ખાલી છે અને તે ફોન તથા ક્લાઉડ બંનેમાંથી દૂર થશે.",
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (currentFolderId == target.id) {
                            currentFolderId = target.parentId
                        }
                        onDeleteFolder(target)
                        deletingFolder = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SosEmergencyRed),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("vault_confirm_delete_folder_btn")
                ) {
                    Text("હા, કાઢી નાખો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deletingFolder = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ના, રદ કરો", fontFamily = GujaratiFontFamily)
                }
            }
        )
    }

    if (showFormDialog) {
        DocumentVaultFormDialog(
            session = session,
            editingDoc = editingDocument,
            vaultFolders = vaultFolders,
            defaultFolderId = currentFolderId,
            onDismiss = {
                showFormDialog = false
                editingDocument = null
            },
            onSave = { savedDoc ->
                onSaveDocument(savedDoc)
                showFormDialog = false
                editingDocument = null
            },
            onShowMessage = onShowMessage
        )
    }

    previewDocument?.let { activeDoc ->
        val latest = vaultDocuments.firstOrNull { it.id == activeDoc.id } ?: activeDoc
        DocumentVaultPreviewDialog(
            doc = latest,
            isDownloading = isHydratingPreview,
            onDismiss = { previewDocument = null },
            onShareWhatsApp = {
                scope.launch {
                    val hydrated = onEnsureAssetsLocal(latest, DocumentVaultHelper.vaultDir(context))
                    DocumentVaultHelper.shareDocumentToWhatsApp(context, hydrated)
                }
            },
            onEdit = {
                previewDocument = null
                editingDocument = latest
                showFormDialog = true
            },
            onDelete = {
                previewDocument = null
                deletingDocument = latest
            },
            onShowMessage = onShowMessage,
            onRetryDownload = {
                isHydratingPreview = true
                scope.launch {
                    val hydrated = onEnsureAssetsLocal(latest, DocumentVaultHelper.vaultDir(context))
                    if (previewDocument?.id == latest.id) {
                        previewDocument = hydrated
                    }
                    isHydratingPreview = false
                    val ready = hydrated.filePath.isNotBlank() &&
                        !hydrated.filePath.startsWith("http", ignoreCase = true) &&
                        java.io.File(hydrated.filePath).exists() &&
                        java.io.File(hydrated.filePath).length() > 0L
                    if (!ready) {
                        onShowMessage("ક્લાઉડમાંથી ફાઈલ ડાઉનલોડ થઈ શકી નથી. કૃપા કરીને ફરી પ્રયાસ કરો.")
                    }
                }
            }
        )
    }

    deletingDocument?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingDocument = null },
            icon = {
                Icon(Icons.Filled.DeleteForever, contentDescription = null, tint = SosEmergencyRed)
            },
            title = {
                Text(
                    text = "દસ્તાવેજ કાઢી નાખવાની પુષ્ટિ",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = HrmsOfficialGreen
                )
            },
            text = {
                Text(
                    text = "શું તમે ખરેખર \"${DocumentVaultHelper.cleanPlainText(target.title)}\" દસ્તાવેજ કાઢી નાખવા માંગો છો? તે ફોન અને ક્લાઉડ બંનેમાંથી કાયમી દૂર થશે.",
                    fontFamily = GujaratiFontFamily,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteDocument(target)
                        deletingDocument = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SosEmergencyRed),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("vault_confirm_delete_btn")
                ) {
                    Text("હા, કાઢી નાખો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deletingDocument = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ના, રદ કરો", fontFamily = GujaratiFontFamily)
                }
            }
        )
    }
}

@Composable
private fun VaultBreadcrumbBar(
    breadcrumbs: List<VaultFolderEntity>,
    onNavigateToFolder: (String?) -> Unit
) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, HrmsOfficialGreen.copy(alpha = 0.18f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val isAtRoot = breadcrumbs.isEmpty()
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onNavigateToFolder(null) }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Home,
                    contentDescription = "મુખ્ય ફોલ્ડર",
                    tint = if (isAtRoot) HrmsOfficialGold else HrmsOfficialGreen,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = DocumentVaultHelper.ROOT_FOLDER_LABEL,
                    fontFamily = GujaratiFontFamily,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isAtRoot) FontWeight.Bold else FontWeight.Medium,
                    color = HrmsOfficialGreen,
                    maxLines = 1
                )
            }

            breadcrumbs.forEachIndexed { idx, folder ->
                val isCurrent = idx == breadcrumbs.lastIndex
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = HrmsOfficialGold,
                    modifier = Modifier.size(18.dp)
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !isCurrent) { onNavigateToFolder(folder.id) }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = DocumentVaultHelper.cleanPlainText(folder.name),
                        fontFamily = GujaratiFontFamily,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                        color = if (isCurrent) HrmsOfficialGreen else HrmsOfficialGreen.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun VaultFolderGridCard(
    folder: VaultFolderEntity,
    subFolderCount: Int,
    fileCount: Int,
    parentHint: String?,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, HrmsOfficialGold.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
        modifier = modifier
            .clickable(onClick = onOpen)
            .testTag("vault_folder_card_${folder.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 2.dp, top = 8.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    color = HrmsOfficialGreen,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Folder,
                            contentDescription = "ફોલ્ડર",
                            tint = HrmsOfficialGold,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("vault_folder_menu_${folder.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "ફોલ્ડર વિકલ્પો",
                            tint = HrmsOfficialGreen
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier.background(Color.White)
                    ) {
                        DropdownMenuItem(
                            text = { Text("નામ બદલો", fontFamily = GujaratiFontFamily, color = HrmsOfficialGreen) },
                            leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null, tint = HrmsOfficialGreen) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("બીજા ફોલ્ડરમાં ખસેડો", fontFamily = GujaratiFontFamily, color = HrmsOfficialGreen) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null, tint = HrmsOfficialGold) },
                            onClick = {
                                menuExpanded = false
                                onMove()
                            }
                        )
                        HorizontalDivider(color = Color(0xFFE2E8F0))
                        DropdownMenuItem(
                            text = { Text("કાઢો", fontFamily = GujaratiFontFamily, color = HeaderSosRed, fontWeight = FontWeight.SemiBold) },
                            leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = HeaderSosRed) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = DocumentVaultHelper.cleanPlainText(folder.name),
                    fontFamily = GujaratiFontFamily,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = HrmsOfficialGreen,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val countParts = buildList {
                    if (subFolderCount > 0) add("$subFolderCount ફોલ્ડર")
                    add("$fileCount ફાઇલ")
                }.joinToString(" • ")
                Text(
                    text = countParts,
                    fontFamily = GujaratiFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!parentHint.isNullOrBlank()) {
                    Text(
                        text = parentHint,
                        fontFamily = GujaratiFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = HrmsOfficialGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderNameDialog(
    title: String,
    subtitle: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null, tint = HrmsOfficialGold) },
        title = {
            Text(
                text = title,
                fontFamily = GujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                color = HrmsOfficialGreen
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = subtitle,
                    fontFamily = GujaratiFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (showError && it.isNotBlank()) showError = false
                    },
                    label = { Text("ફોલ્ડરનું નામ", fontFamily = GujaratiFontFamily) },
                    placeholder = { Text("દા.ત. ગિરનાર, ૨૦૨૬, પરિપત્રો", fontFamily = GujaratiFontFamily) },
                    singleLine = true,
                    isError = showError,
                    supportingText = if (showError) {
                        { Text("કૃપા કરીને ફોલ્ડરનું નામ લખો.", fontFamily = GujaratiFontFamily) }
                    } else null,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_folder_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleaned = DocumentVaultHelper.cleanPlainText(name)
                    if (cleaned.isBlank()) {
                        showError = true
                    } else {
                        onConfirm(cleaned)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = HrmsOfficialGreen),
                modifier = Modifier.heightIn(min = 48.dp).testTag("vault_folder_name_confirm_btn")
            ) {
                Text(confirmLabel, fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("રદ કરો", fontFamily = GujaratiFontFamily)
            }
        }
    )
}

@Composable
private fun MoveFolderDialog(
    folder: VaultFolderEntity,
    allFolders: List<VaultFolderEntity>,
    onDismiss: () -> Unit,
    onSelectDestination: (String?) -> Unit
) {
    val excludedIds = remember(folder.id, allFolders) {
        DocumentVaultHelper.collectDescendantFolderIds(folder.id, allFolders) + folder.id
    }
    val destinations = remember(allFolders, excludedIds) {
        DocumentVaultHelper.sortedFolderOptions(allFolders, excludedIds)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null, tint = HrmsOfficialGold) },
        title = {
            Text(
                text = "ફોલ્ડર ખસેડો",
                fontFamily = GujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                color = HrmsOfficialGreen
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "\"${DocumentVaultHelper.cleanPlainText(folder.name)}\" ક્યાં ખસેડવું છે?",
                    fontFamily = GujaratiFontFamily,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(destinations, key = { it.first ?: "__ROOT__" }) { (destId, label) ->
                        val isCurrentParent = destId == folder.parentId
                        Surface(
                            color = if (isCurrentParent) HrmsOfficialGoldSoft else Color.White,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isCurrentParent) HrmsOfficialGold else HrmsOfficialGreen.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(enabled = !isCurrentParent) { onSelectDestination(destId) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (destId == null) Icons.Filled.Home else Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = if (isCurrentParent) HrmsOfficialGold else HrmsOfficialGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = label,
                                    fontFamily = GujaratiFontFamily,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isCurrentParent) FontWeight.Bold else FontWeight.Medium,
                                    color = HrmsOfficialGreen,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isCurrentParent) {
                                    Text(
                                        text = "હાલનું",
                                        fontFamily = GujaratiFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HrmsOfficialGreen
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("બંધ કરો", fontFamily = GujaratiFontFamily)
            }
        }
    )
}

@Composable
private fun VaultSummaryStat(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = valueColor
            )
            Text(
                text = label,
                fontFamily = GujaratiFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DocumentVaultCard(
    doc: ForestDocumentEntity,
    folderPathHint: String? = null,
    onOpenPreview: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val primaryType = DocumentVaultHelper.primaryType(doc)
    val badgeBg = when (primaryType) {
        VaultPrimaryType.PDF -> Color(0xFFB71C1C)
        VaultPrimaryType.PHOTO -> Color(0xFF1565C0)
        VaultPrimaryType.TEXT -> HrmsOfficialGreen
    }
    val badgeIcon = when (primaryType) {
        VaultPrimaryType.PDF -> Icons.Filled.PictureAsPdf
        VaultPrimaryType.PHOTO -> Icons.Filled.PhotoLibrary
        VaultPrimaryType.TEXT -> Icons.Filled.Description
    }
    val hasPdf = DocumentVaultHelper.hasPdf(doc)
    val photoCount = DocumentVaultHelper.photoCount(doc)
    val hasText = DocumentVaultHelper.hasText(doc)
    val categoryLabel = DocumentVaultHelper.cleanPlainText(DocumentVaultHelper.displayCategory(doc))

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (doc.isPinned) 1.5.dp else 1.dp,
            color = if (doc.isPinned) HrmsOfficialGold else HrmsOfficialGreen.copy(alpha = 0.16f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (doc.isPinned) 3.dp else 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenPreview)
            .testTag("vault_doc_card_${doc.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Content Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Colored File-Type Badge
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        color = badgeBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(width = 52.dp, height = 56.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = badgeIcon,
                                contentDescription = primaryType.labelGu,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = primaryType.labelGu,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                    if (doc.syncStatus == SyncStatus.SYNCED) {
                        Icon(
                            imageVector = Icons.Filled.CloudDone,
                            contentDescription = "ક્લાઉડમાં સિંક થયેલ",
                            tint = ForestLeafGreen,
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.CloudUpload,
                            contentDescription = "સિંક બાકી",
                            tint = Color(0xFFB26A00),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                // Details Column
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = DocumentVaultHelper.cleanPlainText(doc.title),
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = HrmsOfficialGreen,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (doc.isPinned) {
                            Surface(
                                color = HrmsOfficialGold.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PushPin,
                                        contentDescription = "મહત્વનું પિન",
                                        tint = HrmsOfficialGreen,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "પિન",
                                        fontFamily = GujaratiFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = HrmsOfficialGreen
                                    )
                                }
                            }
                        }
                    }

                    // Category & Date chips row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = HrmsOfficialGreen.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = categoryLabel,
                                fontFamily = GujaratiFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = HrmsOfficialGreen,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (doc.date.isNotBlank()) {
                            Text(
                                text = DateTimeHelper.formatDisplayDate(doc.date),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Optional folder path chip when searching across folders
                    if (!folderPathHint.isNullOrBlank()) {
                        Surface(
                            color = HeroPillGoldBg.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = HrmsOfficialGreen,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = folderPathHint,
                                    fontFamily = GujaratiFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HrmsOfficialGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Beat & Doc Number
                    val metaParts = buildList {
                        if (doc.beat.isNotBlank()) add(DocumentVaultHelper.cleanPlainText(doc.beat))
                        if (doc.docNumber.isNotBlank()) add("નં. ${DocumentVaultHelper.cleanPlainText(doc.docNumber)}")
                    }
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString(" • "),
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Attachment Badges
                    val attachBadges = buildList {
                        if (hasPdf) {
                            val sz = if (doc.pdfSizeBytes > 0L) " (${DocumentVaultHelper.formatFileSize(doc.pdfSizeBytes)})" else ""
                            add("PDF$sz")
                        }
                        if (photoCount > 0) add("$photoCount ફોટા")
                        if (hasText) add("લખાણ")
                    }
                    if (attachBadges.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(top = 2.dp)
                        ) {
                            attachBadges.forEach { badgeText ->
                                Surface(
                                    color = HrmsOfficialGoldSoft,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HrmsOfficialGreen,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (doc.notes.isNotBlank()) {
                        Text(
                            text = DocumentVaultHelper.cleanPlainText(doc.notes),
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = HrmsOfficialGreen.copy(alpha = 0.1f))

            // 4 Uniform Action Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(HrmsOfficialGreen.copy(alpha = 0.03f)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VaultCardActionButton(
                    label = "ખોલો",
                    icon = Icons.Filled.Visibility,
                    tint = HrmsOfficialGreen,
                    onClick = onOpenPreview,
                    modifier = Modifier.weight(1f).testTag("vault_open_${doc.id}")
                )
                VaultCardActionButton(
                    label = "WhatsApp",
                    icon = Icons.Filled.Share,
                    tint = Color(0xFF1B5E20),
                    onClick = onShareWhatsApp,
                    modifier = Modifier.weight(1f).testTag("vault_share_${doc.id}")
                )
                VaultCardActionButton(
                    label = "ફેરફાર",
                    icon = Icons.Filled.Edit,
                    tint = HrmsOfficialGreen,
                    onClick = onEdit,
                    modifier = Modifier.weight(1f).testTag("vault_edit_${doc.id}")
                )
                VaultCardActionButton(
                    label = "કાઢો",
                    icon = Icons.Filled.DeleteOutline,
                    tint = SosEmergencyRed,
                    onClick = onDelete,
                    modifier = Modifier.weight(1f).testTag("vault_delete_${doc.id}")
                )
            }
        }
    }
}

@Composable
private fun VaultCardActionButton(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            fontFamily = GujaratiFontFamily,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
