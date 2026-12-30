package com.example.ui.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.MapFolderEntity
import com.example.data.local.MapLayerEntity
import com.example.ui.theme.*
import com.example.util.GeoFenceMultiLayerExtensions
import com.example.util.StoredKmlPillar

private val GisColorPalette = listOf(
    "#0B3624", // Deep Forest Green
    "#166534", // Beat Green
    "#D4AF37", // Royal Gold
    "#FACC15", // Google Earth Yellow
    "#1D4ED8", // Royal Blue
    "#0284C7", // Water Blue
    "#EA580C", // Girnar Saffron
    "#DC2626", // Alert Red
    "#7C3AED", // Violet
    "#0F766E"  // Teal
)

private val TabularEnglishStyle = TextStyle(
    fontFamily = HeaderEnglishSansFamily,
    fontFeatureSettings = "tnum"
)

internal fun parseColorSafe(hex: String, fallback: Color = HeaderDeepGreen): Color {
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
}

internal fun collectDescendantFolderIds(
    rootId: String,
    allFolders: List<MapFolderEntity>
): Set<String> {
    val result = mutableSetOf<String>()
    val queue = ArrayDeque<String>()
    queue.add(rootId)
    while (queue.isNotEmpty()) {
        val cur = queue.removeFirst()
        if (result.add(cur)) {
            allFolders.filter { it.parentId == cur }.forEach { queue.add(it.id) }
        }
    }
    return result
}

internal fun isFolderEffectivelyVisible(
    folder: MapFolderEntity,
    folderMap: Map<String, MapFolderEntity>
): Boolean {
    var cur: MapFolderEntity? = folder
    val visited = mutableSetOf<String>()
    while (cur != null) {
        if (!visited.add(cur.id)) break
        if (!cur.isVisible) return false
        cur = cur.parentId?.let { folderMap[it] }
    }
    return true
}

private sealed class GisTreeRow {
    data class FolderRow(
        val folder: MapFolderEntity,
        val level: Int,
        val hasChildren: Boolean,
        val childFolderCount: Int,
        val directLayerCount: Int,
        val legacyPointCount: Int,
        val legacyPillarCount: Int,
        val effectivelyVisible: Boolean
    ) : GisTreeRow()

    data class LayerRow(
        val layer: MapLayerEntity,
        val level: Int,
        val effectivelyVisible: Boolean
    ) : GisTreeRow()
}

@Composable
internal fun GisLayerFolderManagerCard(
    folders: List<MapFolderEntity>,
    layers: List<MapLayerEntity>,
    selectedFolder: MapFolderEntity?,
    beatBoundaries: List<BeatBoundaryEntity>,
    kmlPillars: List<StoredKmlPillar>,
    isCapturingGps: Boolean,
    canUploadAndDelete: Boolean,
    onSelectFolder: (MapFolderEntity) -> Unit,
    onToggleFolderExpanded: (MapFolderEntity) -> Unit,
    onToggleFolderVisible: (MapFolderEntity) -> Unit,
    onCreateFolder: (name: String, parentId: String?, colorHex: String) -> Unit,
    onUpdateFolder: (MapFolderEntity, newName: String, newColorHex: String) -> Unit,
    onDeleteFolder: (MapFolderEntity) -> Unit,
    onUploadFilesToFolder: (folderId: String) -> Unit,
    onToggleLayerVisible: (MapLayerEntity) -> Unit,
    onUpdateLayer: (MapLayerEntity, newName: String, newColorHex: String) -> Unit,
    onDeleteLayer: (MapLayerEntity) -> Unit,
    onZoomToFolder: (MapFolderEntity) -> Unit,
    onZoomToLayer: (MapLayerEntity) -> Unit,
    onOpenLayerOnMap: (MapLayerEntity) -> Unit = onZoomToLayer,
    onOpenFolderInGoogleEarth: (MapFolderEntity) -> Unit,
    onDownloadFolderKml: (MapFolderEntity) -> Unit,
    onOpenLayerInGoogleEarth: (MapLayerEntity) -> Unit,
    onDownloadLayerKml: (MapLayerEntity) -> Unit,
    onMarkBoundaryPoint: () -> Unit,
    onManualBoundaryPoint: ((name: String, lat: Double, lng: Double, elevationMeters: Double?) -> Unit)? = null,
    onUndoLastBoundaryPoint: () -> Unit,
    onToggleAllVisible: ((showAll: Boolean) -> Unit)? = null
) {
    var searchQuery by remember { mutableStateOf("") }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var createParentId by remember { mutableStateOf<String?>(null) }
    var createParentName by remember { mutableStateOf<String?>(null) }
    var editingFolder by remember { mutableStateOf<MapFolderEntity?>(null) }
    var deletingFolder by remember { mutableStateOf<MapFolderEntity?>(null) }
    var editingLayer by remember { mutableStateOf<MapLayerEntity?>(null) }
    var deletingLayer by remember { mutableStateOf<MapLayerEntity?>(null) }
    var showAddBorderPointDialog by remember { mutableStateOf(false) }

    val folderMap = remember(folders) { folders.associateBy { it.id } }
    val childrenByParent = remember(folders) { folders.groupBy { it.parentId } }
    val layersByFolder = remember(layers) { layers.groupBy { it.folderId } }

    val treeRows = remember(folders, layers, searchQuery, beatBoundaries, kmlPillars) {
        val q = searchQuery.trim().lowercase()
        val matchingFolderIds = mutableSetOf<String>()
        if (q.isNotEmpty()) {
            val matchedLayersFolderIds = layers
                .filter { it.name.lowercase().contains(q) || it.fileName.lowercase().contains(q) || it.sourceType.lowercase().contains(q) }
                .map { it.folderId }
                .toSet()
            folders.forEach { fld ->
                if (fld.name.lowercase().contains(q) || fld.id in matchedLayersFolderIds) {
                    var cur: MapFolderEntity? = fld
                    val seen = mutableSetOf<String>()
                    while (cur != null && seen.add(cur.id)) {
                        matchingFolderIds.add(cur.id)
                        cur = cur.parentId?.let { folderMap[it] }
                    }
                }
            }
        }

        val rows = mutableListOf<GisTreeRow>()
        val visited = mutableSetOf<String>()

        fun visit(parentId: String?, level: Int, parentVisible: Boolean) {
            val siblings = childrenByParent[parentId].orEmpty()
                .sortedWith(compareBy<MapFolderEntity> { it.sortOrder }.thenBy { it.name.lowercase() })
            for (fld in siblings) {
                if (!visited.add(fld.id)) continue
                if (q.isNotEmpty() && fld.id !in matchingFolderIds) continue

                val childFolders = childrenByParent[fld.id].orEmpty()
                val directLayers = layersByFolder[fld.id].orEmpty()
                val visibleLayers = if (q.isEmpty()) directLayers else {
                    if (fld.name.lowercase().contains(q)) directLayers
                    else directLayers.filter {
                        it.name.lowercase().contains(q) ||
                            it.fileName.lowercase().contains(q) ||
                            it.sourceType.lowercase().contains(q)
                    }
                }
                val effVisible = parentVisible && fld.isVisible
                val legacyPolyPts = beatBoundaries.firstOrNull { it.beatName == fld.name }?.let {
                    GeoFenceMultiLayerExtensions.getAllPolygonsForBoundary(it).sumOf { p -> p.size }
                } ?: 0
                val legacyPillars = kmlPillars.count { it.beatName == fld.name }

                rows.add(
                    GisTreeRow.FolderRow(
                        folder = fld,
                        level = level,
                        hasChildren = childFolders.isNotEmpty() || directLayers.isNotEmpty(),
                        childFolderCount = childFolders.size,
                        directLayerCount = directLayers.size,
                        legacyPointCount = legacyPolyPts,
                        legacyPillarCount = legacyPillars,
                        effectivelyVisible = effVisible
                    )
                )
                val shouldExpand = fld.isExpanded || q.isNotEmpty()
                if (shouldExpand) {
                    visibleLayers.forEach { lyr ->
                        rows.add(
                            GisTreeRow.LayerRow(
                                layer = lyr,
                                level = level + 1,
                                effectivelyVisible = effVisible && lyr.isVisible
                            )
                        )
                    }
                    visit(fld.id, level + 1, effVisible)
                }
            }
        }

        visit(null, 0, true)
        rows
    }

    val allVisible = remember(folders) { folders.any { it.isVisible } }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.50f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gis_layer_folder_manager_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Single Clean Title Line: Title + count on left, બધા છુપાવો / બતાવો toggle on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "GIS લેયર અને ફોલ્ડર મેનેજર",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = HeaderDeepGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${folders.size} ફોલ્ડર • ${layers.size} ફાઈલ",
                        style = TabularEnglishStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                        color = Color(0xFF475569),
                        maxLines = 1
                    )
                }
                if (onToggleAllVisible != null && folders.isNotEmpty()) {
                    Surface(
                        onClick = { onToggleAllVisible(!allVisible) },
                        shape = RoundedCornerShape(50),
                        color = Color(0xFFF5F1E1),
                        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .testTag("gis_toggle_all_visible_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (allVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = null,
                                tint = HeaderDeepGreen,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (allVisible) "બધા છુપાવો" else "બધા બતાવો",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = HeaderDeepGreen,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 2. Single Clean Top Action Row: [+ નવું ફોલ્ડર] [+ KML અપલોડ]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        createParentId = selectedFolder?.id
                        createParentName = selectedFolder?.name
                        showCreateFolderDialog = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xFFF5F1E1),
                        contentColor = HeaderDeepGreen
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("gis_new_folder_button")
                ) {
                    Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "+ નવું ફોલ્ડર",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        fontSize = 12.5.sp
                    )
                }

                Button(
                    onClick = {
                        val targetId = selectedFolder?.id ?: folders.firstOrNull()?.id
                        if (targetId != null) onUploadFilesToFolder(targetId)
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HeaderDeepGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("gis_upload_kml_button")
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp), tint = HeroPillGoldBg)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "+ KML અપલોડ",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        fontSize = 12.5.sp
                    )
                }
            }

            // 3. Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "ફોલ્ડર કે KML ફાઈલ શોધો...",
                        fontFamily = GujaratiFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF64748B)
                    )
                },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "શોધો", tint = HeaderDeepGreen) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "સાફ કરો", tint = HeaderDeepGreen)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFFF5F1E1),
                    unfocusedContainerColor = Color(0xFFF5F1E1),
                    focusedBorderColor = HeaderRoyalGold,
                    unfocusedBorderColor = HeaderRoyalGold.copy(alpha = 0.45f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gis_folder_search_input")
            )

            // 4. Recursive Infinite Folder & Layer Tree Container
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (treeRows.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = HeaderDeepGreen.copy(alpha = 0.45f), modifier = Modifier.size(34.dp))
                        Text(
                            text = if (searchQuery.isBlank()) "કોઈ ફોલ્ડર મળ્યું નથી" else "\"$searchQuery\" માટે કોઈ પરિણામ નથી",
                            fontFamily = GujaratiFontFamily,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF475569)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        treeRows.forEach { row ->
                            when (row) {
                                is GisTreeRow.FolderRow -> {
                                    FolderTreeRowItem(
                                        row = row,
                                        isSelected = selectedFolder?.id == row.folder.id,
                                        canUploadAndDelete = canUploadAndDelete,
                                        onSelect = { onSelectFolder(row.folder) },
                                        onToggleExpanded = { onToggleFolderExpanded(row.folder) },
                                        onToggleVisible = { onToggleFolderVisible(row.folder) },
                                        onZoomToBounds = { onZoomToFolder(row.folder) },
                                        onAddSubfolder = {
                                            createParentId = row.folder.id
                                            createParentName = row.folder.name
                                            showCreateFolderDialog = true
                                        },
                                        onUploadHere = { onUploadFilesToFolder(row.folder.id) },
                                        onRenameColor = { editingFolder = row.folder },
                                        onOpenInEarth = { onOpenFolderInGoogleEarth(row.folder) },
                                        onDownloadKml = { onDownloadFolderKml(row.folder) },
                                        onDelete = { deletingFolder = row.folder }
                                    )
                                }
                                is GisTreeRow.LayerRow -> {
                                    LayerTreeRowItem(
                                        row = row,
                                        canUploadAndDelete = canUploadAndDelete,
                                        onOpenOnMap = { onOpenLayerOnMap(row.layer) },
                                        onToggleVisible = { onToggleLayerVisible(row.layer) },
                                        onZoomToBounds = { onZoomToLayer(row.layer) },
                                        onRenameColor = { editingLayer = row.layer },
                                        onOpenInEarth = { onOpenLayerInGoogleEarth(row.layer) },
                                        onDownloadKml = { onDownloadLayerKml(row.layer) },
                                        onDelete = { deletingLayer = row.layer }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Selected Folder Action Footer (Dynamic name + Undo last)
            val activeLabel = selectedFolder?.name ?: "પસંદ કરેલ ફોલ્ડર"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        if (onManualBoundaryPoint != null) {
                            showAddBorderPointDialog = true
                        } else {
                            onMarkBoundaryPoint()
                        }
                    },
                    enabled = !isCapturingGps && selectedFolder != null,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HeaderDeepGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.7f)
                        .heightIn(min = 50.dp)
                        .testTag("mark_boundary_point_button")
                ) {
                    if (isCapturingGps) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = HeroPillGoldBg, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("GPS મેળવે છે...", fontFamily = GujaratiFontFamily, maxLines = 1)
                    } else {
                        Icon(Icons.Filled.AddLocationAlt, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "+ બોર્ડર પોઈન્ટ નોંધો ($activeLabel)",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.5.sp
                        )
                    }
                }

                OutlinedButton(
                    onClick = onUndoLastBoundaryPoint,
                    enabled = selectedFolder != null,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HeaderDeepGreen.copy(alpha = 0.35f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = HeaderDeepGreen),
                    modifier = Modifier
                        .weight(0.95f)
                        .heightIn(min = 50.dp)
                        .testTag("undo_boundary_point_button")
                ) {
                    Icon(Icons.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("છેલ્લો કાઢો", fontFamily = GujaratiFontFamily, maxLines = 1, fontSize = 12.sp)
                }
            }
        }
    }

    // Create Folder / Subfolder Dialog
    if (showCreateFolderDialog) {
        GisNameColorDialog(
            title = if (createParentName != null) "સબફોલ્ડર ઉમેરો" else "નવું ફોલ્ડર બનાવો",
            subtitle = createParentName?.let { "અંદર: $it" } ?: "મુખ્ય (Root) સ્તર પર",
            initialName = "",
            initialColorHex = HeaderDeepGreen.let { "#0B3624" },
            confirmLabel = "બનાવો",
            onDismiss = { showCreateFolderDialog = false },
            onConfirm = { name, colorHex ->
                onCreateFolder(name, createParentId, colorHex)
                showCreateFolderDialog = false
            }
        )
    }

    // Rename / Recolor Folder Dialog
    editingFolder?.let { fld ->
        GisNameColorDialog(
            title = "ફોલ્ડર નામ / કલર બદલો",
            subtitle = "હાલનું નામ: ${fld.name}",
            initialName = fld.name,
            initialColorHex = fld.colorHex,
            confirmLabel = "સાચવો",
            onDismiss = { editingFolder = null },
            onConfirm = { name, colorHex ->
                onUpdateFolder(fld, name, colorHex)
                editingFolder = null
            }
        )
    }

    // Delete Folder Confirmation Dialog
    deletingFolder?.let { fld ->
        val descIds = remember(fld.id, folders) { collectDescendantFolderIds(fld.id, folders) }
        val subCount = (descIds.size - 1).coerceAtLeast(0)
        val fileCount = remember(descIds, layers) { layers.count { it.folderId in descIds } }
        AlertDialog(
            onDismissRequest = { deletingFolder = null },
            shape = RoundedCornerShape(18.dp),
            containerColor = Color.White,
            title = { Text("ફોલ્ડર ડિલીટ કરો?", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = HeaderDeepGreen) },
            text = {
                Text(
                    text = "\"${fld.name}\" ડિલીટ કરવાથી અંદરના $subCount સબફોલ્ડર અને $fileCount GIS ફાઈલો પણ દૂર થશે.",
                    fontFamily = GujaratiFontFamily,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteFolder(fld)
                        deletingFolder = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SosEmergencyRed),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("ડિલીટ કરો", fontFamily = GujaratiFontFamily, color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { deletingFolder = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("રદ કરો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen)
                }
            }
        )
    }

    // Rename / Recolor Layer Dialog
    editingLayer?.let { lyr ->
        GisNameColorDialog(
            title = "ફાઈલનું નામ / કલર બદલો",
            subtitle = "ફોર્મેટ: ${lyr.sourceType}",
            initialName = lyr.name,
            initialColorHex = lyr.colorHex,
            confirmLabel = "સાચવો",
            onDismiss = { editingLayer = null },
            onConfirm = { name, colorHex ->
                onUpdateLayer(lyr, name, colorHex)
                editingLayer = null
            }
        )
    }

    // Delete Layer Confirmation Dialog
    deletingLayer?.let { lyr ->
        AlertDialog(
            onDismissRequest = { deletingLayer = null },
            shape = RoundedCornerShape(18.dp),
            containerColor = Color.White,
            title = { Text("GIS ફાઈલ ડિલીટ કરો?", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = HeaderDeepGreen) },
            text = {
                Text(
                    text = "\"${lyr.name}\" (${lyr.sourceType}) ને ફોલ્ડરમાંથી અને નકશા પરથી કાયમ માટે દૂર કરશો?",
                    fontFamily = GujaratiFontFamily,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteLayer(lyr)
                        deletingLayer = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SosEmergencyRed),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("ડિલીટ કરો", fontFamily = GujaratiFontFamily, color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { deletingLayer = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("રદ કરો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen)
                }
            }
        )
    }

    // Add Border Point Dialog (Live GPS + Manual Entry)
    if (showAddBorderPointDialog && onManualBoundaryPoint != null) {
        AddBorderPointModeDialog(
            folderName = selectedFolder?.name ?: "પસંદ કરેલ ફોલ્ડર",
            onDismiss = { showAddBorderPointDialog = false },
            onCaptureLiveGps = {
                showAddBorderPointDialog = false
                onMarkBoundaryPoint()
            },
            onSaveManualPoint = { ptName, lat, lng, elev ->
                showAddBorderPointDialog = false
                onManualBoundaryPoint(ptName, lat, lng, elev)
            }
        )
    }
}

@Composable
private fun FolderTreeRowItem(
    row: GisTreeRow.FolderRow,
    isSelected: Boolean,
    canUploadAndDelete: Boolean,
    onSelect: () -> Unit,
    onToggleExpanded: () -> Unit,
    onToggleVisible: () -> Unit,
    onZoomToBounds: () -> Unit,
    onAddSubfolder: () -> Unit,
    onUploadHere: () -> Unit,
    onRenameColor: () -> Unit,
    onOpenInEarth: () -> Unit,
    onDownloadKml: () -> Unit,
    onDelete: () -> Unit
) {
    val folder = row.folder
    val folderColor = parseColorSafe(folder.colorHex, HeaderDeepGreen)
    // Clean indentation ONLY (no vertical tree guide lines), capped at 48.dp
    val indentDp = (row.level * 12).coerceAtMost(48).dp
    var menuExpanded by remember { mutableStateOf(false) }

    val iconTintActive = HeaderDeepGreen
    val iconTintHidden = Color(0xFFCBD5E1) // slate-300

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) HeaderDeepGreen.copy(alpha = 0.10f) else Color(0xFFFAF8F2))
            .border(
                width = if (isSelected) 1.dp else 0.8.dp,
                color = if (isSelected) HeaderRoyalGold else HeaderRoyalGold.copy(alpha = 0.25f),
                shape = RoundedCornerShape(12.dp)
            )
            .drawBehind {
                if (isSelected) {
                    drawRect(
                        color = HeaderDeepGreen,
                        topLeft = Offset(0f, 0f),
                        size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height)
                    )
                }
            }
            .clickable(onClick = onSelect)
            .testTag("gis_folder_row_${folder.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(start = indentDp + 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: ▸/▾ chevron + Folder icon (single compact tap zone to expand/collapse)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggleExpanded)
                    .padding(vertical = 6.dp, horizontal = 2.dp)
                    .testTag("gis_folder_expand_${folder.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (folder.isExpanded) Icons.Filled.ArrowDropDown else Icons.Filled.ArrowRight,
                    contentDescription = if (folder.isExpanded) "બંધ કરો" else "ખોલો",
                    tint = if (row.hasChildren) iconTintActive else iconTintHidden,
                    modifier = Modifier.size(20.dp)
                )
                Icon(
                    imageVector = if (folder.isExpanded) Icons.Filled.FolderOpen else Icons.Filled.Folder,
                    contentDescription = null,
                    tint = if (row.effectivelyVisible) folderColor else iconTintHidden,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(6.dp))

            // Folder name + compact metadata
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = folder.name,
                        fontFamily = GujaratiFontFamily,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = if (row.effectivelyVisible) HeaderDeepGreen else Color(0xFF94A3B8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (row.level >= 5) {
                        Surface(
                            color = HeroPillGoldBg,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "L${row.level + 1}",
                                style = TabularEnglishStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                color = HeaderDeepGreen,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                val metaParts = buildList {
                    if (row.childFolderCount > 0) add("${row.childFolderCount} સબફોલ્ડર")
                    if (row.directLayerCount > 0) add("${row.directLayerCount} ફાઈલ")
                    if (row.legacyPointCount > 0) add("${row.legacyPointCount} પો.")
                    if (row.legacyPillarCount > 0) add("${row.legacyPillarCount} પિન")
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = TabularEnglishStyle.copy(fontSize = 10.sp),
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Right side: 3 uniform compact icon buttons (👁️ | 🎯 | ⋮)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleVisible)
                        .testTag("gis_folder_vis_${folder.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (folder.isVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        contentDescription = if (folder.isVisible) "છુપાવો" else "બતાવો",
                        tint = if (row.effectivelyVisible) iconTintActive else iconTintHidden,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onZoomToBounds)
                        .testTag("gis_folder_zoom_${folder.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CenterFocusStrong,
                        contentDescription = "ઝૂમ ટુ બાઉન્ડ્સ",
                        tint = if (row.effectivelyVisible) iconTintActive else iconTintHidden,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable { menuExpanded = true }
                            .testTag("gis_folder_menu_${folder.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "વધુ વિકલ્પો",
                            tint = if (row.effectivelyVisible) iconTintActive else iconTintHidden,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = Color.White
                    ) {
                        DropdownMenuItem(
                            text = { Text("સબફોલ્ડર ઉમેરો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen, fontWeight = FontWeight.SemiBold) },
                            leadingIcon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null, tint = HeaderDeepGreen) },
                            onClick = { menuExpanded = false; onAddSubfolder() }
                        )
                        DropdownMenuItem(
                            text = { Text("KML ફાઈલ અપલોડ કરો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen) },
                            leadingIcon = { Icon(Icons.Filled.UploadFile, contentDescription = null, tint = HeaderDeepGreen) },
                            onClick = { menuExpanded = false; onUploadHere() }
                        )
                        DropdownMenuItem(
                            text = { Text("નામ/કલર બદલો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen) },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null, tint = HeaderRoyalGold) },
                            onClick = { menuExpanded = false; onRenameColor() }
                        )
                        DropdownMenuItem(
                            text = { Text("Google Earth માં ખોલો (.kml)", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen) },
                            leadingIcon = { Icon(Icons.Filled.Public, contentDescription = null, tint = HeaderDeepGreen) },
                            onClick = { menuExpanded = false; onOpenInEarth() }
                        )
                        DropdownMenuItem(
                            text = { Text("KML ડાઉનલોડ", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen) },
                            leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null, tint = HeaderDeepGreen) },
                            onClick = { menuExpanded = false; onDownloadKml() }
                        )
                        if (canUploadAndDelete) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("ડિલીટ", fontFamily = GujaratiFontFamily, color = SosEmergencyRed, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = SosEmergencyRed) },
                                onClick = { menuExpanded = false; onDelete() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LayerTreeRowItem(
    row: GisTreeRow.LayerRow,
    canUploadAndDelete: Boolean,
    onOpenOnMap: () -> Unit,
    onToggleVisible: () -> Unit,
    onZoomToBounds: () -> Unit,
    onRenameColor: () -> Unit,
    onOpenInEarth: () -> Unit,
    onDownloadKml: () -> Unit,
    onDelete: () -> Unit
) {
    val layer = row.layer
    val indentDp = (row.level * 12).coerceAtMost(48).dp
    var menuExpanded by remember { mutableStateOf(false) }

    val iconTintActive = HeaderDeepGreen
    val iconTintHidden = Color(0xFFCBD5E1) // slate-300
    val isKmlLike = layer.sourceType.equals("KML", ignoreCase = true) || layer.sourceType.equals("KMZ", ignoreCase = true)
    val badgeBg = when {
        !row.effectivelyVisible -> Color(0xFFE2E8F0)
        isKmlLike -> HeroPillGoldBg
        else -> HeaderDeepGreen
    }
    val badgeTextColor = when {
        !row.effectivelyVisible -> Color(0xFF94A3B8)
        isKmlLike -> HeaderDeepGreen
        else -> Color.White
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFFAF8F2))
            .border(0.6.dp, HeaderRoyalGold.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
            .clickable(onClick = onOpenOnMap)
            .testTag("gis_layer_row_${layer.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .padding(start = indentDp + 10.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Unified official KML / GIS badge
            Surface(
                color = badgeBg,
                shape = RoundedCornerShape(6.dp),
                border = if (row.effectivelyVisible && isKmlLike) BorderStroke(0.5.dp, HeaderRoyalGold) else null
            ) {
                Text(
                    text = layer.sourceType.take(4).uppercase(),
                    style = TabularEnglishStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                    color = badgeTextColor,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp)
                )
            }
            Spacer(Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = layer.name,
                    fontFamily = GujaratiFontFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (row.effectivelyVisible) HeaderDeepGreen else Color(0xFF94A3B8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "📍${layer.placemarkCount}  ━${layer.lineCount}  ⬟${layer.polygonCount}",
                    style = TabularEnglishStyle.copy(fontSize = 10.sp),
                    color = Color(0xFF64748B),
                    maxLines = 1
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleVisible)
                        .testTag("gis_layer_vis_${layer.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (layer.isVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        contentDescription = if (layer.isVisible) "છુપાવો" else "બતાવો",
                        tint = if (row.effectivelyVisible) iconTintActive else iconTintHidden,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onZoomToBounds)
                        .testTag("gis_layer_zoom_${layer.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CenterFocusStrong,
                        contentDescription = "ઝૂમ કરો",
                        tint = if (row.effectivelyVisible) iconTintActive else iconTintHidden,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable { menuExpanded = true }
                            .testTag("gis_layer_menu_${layer.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "વધુ વિકલ્પો",
                            tint = if (row.effectivelyVisible) iconTintActive else iconTintHidden,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = Color.White
                    ) {
                        DropdownMenuItem(
                            text = { Text("નામ/કલર બદલો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen) },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null, tint = HeaderRoyalGold) },
                            onClick = { menuExpanded = false; onRenameColor() }
                        )
                        DropdownMenuItem(
                            text = { Text("Google Earth માં ખોલો (.kml)", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen) },
                            leadingIcon = { Icon(Icons.Filled.Public, contentDescription = null, tint = HeaderDeepGreen) },
                            onClick = { menuExpanded = false; onOpenInEarth() }
                        )
                        DropdownMenuItem(
                            text = { Text("KML ડાઉનલોડ", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen) },
                            leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null, tint = HeaderDeepGreen) },
                            onClick = { menuExpanded = false; onDownloadKml() }
                        )
                        if (canUploadAndDelete) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("ડિલીટ", fontFamily = GujaratiFontFamily, color = SosEmergencyRed) },
                                leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = SosEmergencyRed) },
                                onClick = { menuExpanded = false; onDelete() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GisNameColorDialog(
    title: String,
    subtitle: String,
    initialName: String,
    initialColorHex: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, colorHex: String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var selectedColor by remember { mutableStateOf(initialColorHex.ifBlank { "#0B3624" }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = Color.White,
        title = {
            Column {
                Text(title, fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("નામ લખો", fontFamily = GujaratiFontFamily) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("gis_name_input")
                )
                Text("રંગ પસંદ કરો:", fontFamily = GujaratiFontFamily, style = MaterialTheme.typography.labelMedium, color = HeaderDeepGreen)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GisColorPalette.forEach { hex ->
                        val c = parseColorSafe(hex)
                        val isPicked = selectedColor.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    width = if (isPicked) 3.dp else 1.dp,
                                    color = if (isPicked) HeaderRoyalGold else Color.White,
                                    shape = CircleShape
                                )
                                .clickable { selectedColor = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isPicked) {
                                Icon(Icons.Filled.Check, contentDescription = "પસંદ કરેલ", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) onConfirm(trimmed, selectedColor)
                },
                enabled = name.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                modifier = Modifier.heightIn(min = 48.dp).testTag("gis_dialog_confirm_button")
            ) {
                Text(confirmLabel, fontFamily = GujaratiFontFamily, color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("રદ કરો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen)
            }
        }
    )
}

@Composable
private fun AddBorderPointModeDialog(
    folderName: String,
    onDismiss: () -> Unit,
    onCaptureLiveGps: () -> Unit,
    onSaveManualPoint: (name: String, lat: Double, lng: Double, elevationMeters: Double?) -> Unit
) {
    var isManualMode by remember { mutableStateOf(false) }
    var pointName by remember { mutableStateOf("") }
    var latText by remember { mutableStateOf("") }
    var lngText by remember { mutableStateOf("") }
    var elevText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFF7F4E8),
        shape = RoundedCornerShape(18.dp),
        title = {
            Column {
                Text(
                    text = "બોર્ડર પોઈન્ટ નોંધો",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen,
                    fontSize = 16.5.sp
                )
                Text(
                    text = "બીટ / ફોલ્ડર: $folderName",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 11.5.sp,
                    color = Color(0xFF475569)
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Mode selector tabs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = { isManualMode = false; errorMsg = null },
                        color = if (!isManualMode) HeaderDeepGreen else Color.White,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (!isManualMode) HeaderRoyalGold else HeaderRoyalGold.copy(alpha = 0.45f)),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("border_point_live_tab")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                            Text(
                                text = "લાઈવ GPS",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (!isManualMode) Color.White else HeaderDeepGreen,
                                maxLines = 1
                            )
                        }
                    }
                    Surface(
                        onClick = { isManualMode = true; errorMsg = null },
                        color = if (isManualMode) HeaderDeepGreen else Color.White,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (isManualMode) HeaderRoyalGold else HeaderRoyalGold.copy(alpha = 0.45f)),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("border_point_manual_tab")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                            Text(
                                text = "મેન્યુઅલ પોઈન્ટ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isManualMode) Color.White else HeaderDeepGreen,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (!isManualMode) {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.MyLocation, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(22.dp))
                            Text(
                                text = "તમારા હાલના High-Accuracy GPS લોકેશન પરથી સીધો બોર્ડર પોઈન્ટ નોંધાશે (ઓફલાઈન પણ કામ કરશે).",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.sp,
                                color = HeaderDeepGreen
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = pointName,
                        onValueChange = { pointName = it },
                        label = { Text("પોઈન્ટ નંબર / નામ", fontFamily = GujaratiFontFamily) },
                        placeholder = { Text("દા.ત. BP-01 અથવા 278", fontFamily = GujaratiFontFamily, fontSize = 12.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HeaderDeepGreen,
                            focusedLabelColor = HeaderDeepGreen,
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("manual_bp_name_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = latText,
                            onValueChange = { latText = it; errorMsg = null },
                            label = { Text("Latitude", fontFamily = HeaderEnglishSansFamily, fontSize = 11.5.sp) },
                            placeholder = { Text("21.5222", fontSize = 11.5.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = HeaderDeepGreen,
                                focusedLabelColor = HeaderDeepGreen,
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White
                            ),
                            modifier = Modifier.weight(1f).testTag("manual_bp_lat_input")
                        )
                        OutlinedTextField(
                            value = lngText,
                            onValueChange = { lngText = it; errorMsg = null },
                            label = { Text("Longitude", fontFamily = HeaderEnglishSansFamily, fontSize = 11.5.sp) },
                            placeholder = { Text("70.5176", fontSize = 11.5.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = HeaderDeepGreen,
                                focusedLabelColor = HeaderDeepGreen,
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White
                            ),
                            modifier = Modifier.weight(1f).testTag("manual_bp_lng_input")
                        )
                    }
                    OutlinedTextField(
                        value = elevText,
                        onValueChange = { elevText = it },
                        label = { Text("ઊંચાઈ (મી. — વૈકલ્પિક)", fontFamily = GujaratiFontFamily) },
                        placeholder = { Text("દા.ત. 86.2", fontFamily = GujaratiFontFamily, fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = HeaderDeepGreen,
                            focusedLabelColor = HeaderDeepGreen,
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("manual_bp_elev_input")
                    )
                    errorMsg?.let { err ->
                        Text(
                            text = err,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SosEmergencyRed
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!isManualMode) {
                        onCaptureLiveGps()
                    } else {
                        val lat = latText.trim().toDoubleOrNull()
                        val lng = lngText.trim().toDoubleOrNull()
                        if (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
                            errorMsg = "સાચા Latitude અને Longitude દાખલ કરો."
                            return@Button
                        }
                        val elev = elevText.trim().toDoubleOrNull()
                        onSaveManualPoint(pointName.trim(), lat, lng, elev)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen, contentColor = Color.White),
                border = BorderStroke(1.dp, HeaderRoyalGold),
                modifier = Modifier.heightIn(min = 48.dp).testTag("border_point_confirm_button")
            ) {
                Icon(
                    imageVector = if (!isManualMode) Icons.Filled.MyLocation else Icons.Filled.Save,
                    contentDescription = null,
                    tint = HeroPillGoldBg,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (!isManualMode) "લાઈવ GPS નોંધો" else "પોઈન્ટ સેવ કરો",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("રદ કરો", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen)
            }
        }
    )
}
