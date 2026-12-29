package com.example.ui.tree

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ForestTreeNodeEntity
import com.example.ui.components.SafeModalDialogProperties
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HrmsExecBg
import com.example.ui.theme.HrmsExecBorder
import com.example.ui.theme.HrmsExecPrimary
import com.example.ui.theme.HrmsExecRoseText
import com.example.ui.theme.HrmsExecSlate
import com.example.ui.theme.HrmsExecSlateDark
import com.example.ui.theme.HrmsExecSurface
import com.example.util.ForestTreeLayoutAndExport
import com.example.viewmodel.ForestTreeViewModel
import com.example.viewmodel.ForestWing
import com.example.viewmodel.ResolvedTreeNode
import com.example.viewmodel.TreeLanguage
import kotlin.math.roundToInt

private val ConnectorOfficial = Color(0xFF0B3624).copy(alpha = 0.36f)
private const val MIN_ZOOM = 0.25f
private const val MAX_ZOOM = 2.2f

@Composable
fun StaffTreeScreen(
    viewModel: ForestTreeViewModel,
    onBack: () -> Unit = {},
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val density = LocalDensity.current
    val lang by viewModel.language.collectAsStateWithLifecycle()
    val isGu = lang == TreeLanguage.GU
    val fontFamily = if (isGu) GujaratiFontFamily else HeaderEnglishSansFamily
    val isAdmin = viewModel.isAdminOrForester

    val allNodes by viewModel.resolvedNodes.collectAsStateWithLifecycle()
    val layout by viewModel.layoutResult.collectAsStateWithLifecycle()
    val selectedWing by viewModel.selectedWing.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val highlightedId by viewModel.highlightedNodeId.collectAsStateWithLifecycle()
    val focusTargetId by viewModel.focusTargetId.collectAsStateWithLifecycle()
    val focusZoom by viewModel.focusZoom.collectAsStateWithLifecycle()
    val focusNonce by viewModel.focusRequestNonce.collectAsStateWithLifecycle()
    val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()

    var selectedProfile by remember { mutableStateOf<ResolvedTreeNode?>(null) }
    var editingNode by remember { mutableStateOf<ForestTreeNodeEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var pendingDeleteNode by remember { mutableStateOf<ResolvedTreeNode?>(null) }

    // Pan offsets are strictly relative to the viewport CENTER so TransformOrigin.Center zooms without drifting
    var scale by remember { mutableFloatStateOf(0.72f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var initialFitDone by remember { mutableStateOf(false) }

    LaunchedEffect(statusMsg) {
        statusMsg?.let {
            onShowMessage(it)
            viewModel.clearMessage()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HrmsExecBg)
    ) {
        // 1. Official Government Header
        Surface(color = HeaderDeepGreen, shadowElevation = 3.dp) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("staff_tree_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isGu) "પાછા જાઓ" else "Go back",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isGu) "સ્ટાફ ટ્રી (વિભાગ પદાનુક્રમ)" else "Staff Tree (Dept. Hierarchy)",
                            fontFamily = fontFamily,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isGu) "ગુજરાત રાજ્ય વન વિભાગ" else "Gujarat State Forest Department",
                            fontFamily = fontFamily,
                            fontSize = 10.5.sp,
                            color = Color(0xFFEBD17E),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // Language Switcher: ગુજરાતી | English
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(0.8.dp, HeaderRoyalGold.copy(alpha = 0.55f))
                    ) {
                        Row(modifier = Modifier.padding(2.dp)) {
                            TreeLanguage.entries.forEach { option ->
                                val selected = lang == option
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) Color.White else Color.Transparent,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { viewModel.setLanguage(option) }
                                        .testTag("tree_lang_${option.name.lowercase()}")
                                ) {
                                    Text(
                                        text = option.label,
                                        fontFamily = if (option == TreeLanguage.GU) GujaratiFontFamily else HeaderEnglishSansFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) HeaderDeepGreen else Color.White,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(HeaderRoyalGold)
                )
            }
        }

        // 2. Search Bar + Uniform Toolbar Buttons (PDF, Image, + ઉમેરો — identical height & border styling)
        Surface(color = HrmsExecSurface) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = viewModel::updateSearch,
                        placeholder = {
                            Text(
                                text = if (isGu) "નામ, હોદ્દો, વર્ગ કે બીટ શોધો..." else "Search name, post, class, beat...",
                                fontFamily = fontFamily,
                                fontSize = 11.5.sp,
                                color = HrmsExecSlate,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Search,
                                contentDescription = null,
                                tint = HeaderDeepGreen,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { viewModel.updateSearch("") }) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = if (isGu) "સાફ કરો" else "Clear",
                                        tint = HrmsExecSlate,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = HrmsExecBg,
                            unfocusedContainerColor = HrmsExecBg,
                            focusedBorderColor = HeaderDeepGreen,
                            unfocusedBorderColor = HrmsExecBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("tree_search_input")
                    )

                    ToolbarActionPill(
                        label = "PDF",
                        icon = Icons.Filled.PictureAsPdf,
                        containerColor = Color.White,
                        contentColor = HeaderDeepGreen,
                        borderColor = Color(0xFFCBD5E1),
                        fontFamily = HeaderEnglishSansFamily,
                        testTag = "tree_export_pdf_button"
                    ) {
                        ForestTreeLayoutAndExport.exportAndShareA3Pdf(context, layout, lang)
                            .onFailure { onShowMessage(if (isGu) "PDF નિષ્ફળ." else "PDF export failed.") }
                    }

                    ToolbarActionPill(
                        label = "Image",
                        icon = Icons.Filled.Image,
                        containerColor = Color.White,
                        contentColor = HeaderDeepGreen,
                        borderColor = Color(0xFFCBD5E1),
                        fontFamily = HeaderEnglishSansFamily,
                        testTag = "tree_export_png_button"
                    ) {
                        ForestTreeLayoutAndExport.exportAndSharePng(context, layout, lang)
                            .onFailure { onShowMessage(if (isGu) "Image નિષ્ફળ." else "Image export failed.") }
                    }

                    if (isAdmin) {
                        ToolbarActionPill(
                            label = if (isGu) "+ ઉમેરો" else "+ Add",
                            icon = Icons.Filled.Add,
                            containerColor = HeaderDeepGreen,
                            contentColor = Color.White,
                            borderColor = HeaderRoyalGold,
                            fontFamily = fontFamily,
                            testTag = "tree_add_button"
                        ) { showAddDialog = true }
                    }
                }

                // 3. Official 4-Wing Filter Tabs: તમામ (4 શાખા) | વાઇલ્ડલાઇફ | નોર્મલ | વિસ્તરણ | સંશોધન
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ForestWing.entries.forEach { wing ->
                        val selected = selectedWing == wing
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (selected) HeaderDeepGreen else HrmsExecBg,
                            border = BorderStroke(
                                width = if (selected) 1.2.dp else 1.dp,
                                color = if (selected) HeaderRoyalGold else Color(0xFFCBD5E1)
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { viewModel.selectWing(wing) }
                                .testTag("tree_wing_${wing.code.lowercase()}")
                        ) {
                            Text(
                                text = wing.labelFor(lang),
                                fontFamily = fontFamily,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else HrmsExecSlateDark,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(color = HrmsExecBorder, thickness = 1.dp)
            }
        }

        // 4. Center-Anchored Zoomable & Pannable Hierarchy Canvas (Zero Drifting)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .background(HrmsExecBg),
            contentAlignment = Alignment.Center
        ) {
            val viewportWPx = with(density) { maxWidth.toPx() }
            val viewportHPx = with(density) { maxHeight.toPx() }
            val totalWPx = with(density) { layout.totalWidthDp.dp.toPx() }
            val totalHPx = with(density) { layout.totalHeightDp.dp.toPx() }
            val latestViewportW by rememberUpdatedState(viewportWPx)
            val latestViewportH by rememberUpdatedState(viewportHPx)

            fun zoomAroundCenter(targetScale: Float) {
                val oldScale = scale.coerceAtLeast(0.01f)
                val nextScale = targetScale.coerceIn(MIN_ZOOM, MAX_ZOOM)
                val ratio = nextScale / oldScale
                offsetX *= ratio
                offsetY *= ratio
                scale = nextScale
            }

            fun centerOnNode(nodeId: String?, targetScale: Float) {
                val pn = nodeId?.let { id -> layout.nodes.firstOrNull { it.item.node.id == id } }
                    ?: layout.nodes.firstOrNull { it.item.node.id == "ft_l1_pccf" }
                    ?: layout.nodes.firstOrNull()
                    ?: return
                val clampedScale = targetScale.coerceIn(MIN_ZOOM, 1.8f)
                val nodeCX = with(density) { (pn.xDp + pn.widthDp / 2f).dp.toPx() }
                val nodeCY = with(density) { (pn.yDp + pn.heightDp / 2f).dp.toPx() }
                scale = clampedScale
                offsetX = -clampedScale * (nodeCX - totalWPx / 2f)
                offsetY = -viewportHPx * 0.04f - clampedScale * (nodeCY - totalHPx / 2f)
            }

            fun fitToScreen() {
                if (totalWPx <= 0f || totalHPx <= 0f) return
                val sx = (viewportWPx * 0.92f) / totalWPx
                val sy = (viewportHPx * 0.90f) / totalHPx
                scale = minOf(sx, sy).coerceIn(MIN_ZOOM, 1.05f)
                offsetX = 0f
                offsetY = 0f
            }

            // Smart initial focus: centered on Khodiyar Round (Forester) showing Beat Guards + Tracker/Shramyogi/Labour siblings
            LaunchedEffect(layout.nodes.isNotEmpty()) {
                if (!initialFitDone && layout.nodes.isNotEmpty()) {
                    val hasForester = layout.nodes.any { it.item.node.id == "ft_l5_forester" }
                    if (hasForester) {
                        centerOnNode("ft_l5_forester", targetScale = 0.68f)
                    } else {
                        fitToScreen()
                    }
                    initialFitDone = true
                }
            }

            // Smooth re-center on wing selection / search / reporting chain jump
            LaunchedEffect(focusNonce, layout.nodes.size) {
                if (focusNonce > 0 && layout.nodes.isNotEmpty()) {
                    centerOnNode(focusTargetId ?: highlightedId, focusZoom)
                }
            }

            // Gesture Surface covering full viewport with exact focal-point pinch zoom
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val oldScale = scale.coerceAtLeast(0.01f)
                            val nextScale = (oldScale * zoom).coerceIn(MIN_ZOOM, MAX_ZOOM)
                            val ratio = nextScale / oldScale
                            val c = Offset(
                                x = centroid.x - latestViewportW / 2f,
                                y = centroid.y - latestViewportH / 2f
                            )
                            offsetX = c.x + pan.x + (offsetX - c.x) * ratio
                            offsetY = c.y + pan.y + (offsetY - c.y) * ratio
                            scale = nextScale
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(layout.totalWidthDp.dp)
                        .height(layout.totalHeightDp.dp)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin.Center
                            translationX = offsetX
                            translationY = offsetY
                            scaleX = scale
                            scaleY = scale
                        }
                ) {
                    // Crisp Straight Orthogonal Connector Lines
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        layout.edges.forEach { e ->
                            val fx = e.fromCenterX.dp.toPx()
                            val fy = e.fromBottomY.dp.toPx()
                            val tx = e.toCenterX.dp.toPx()
                            val ty = e.toTopY.dp.toPx()
                            val midY = (fy + ty) / 2f
                            val path = Path().apply {
                                moveTo(fx, fy)
                                lineTo(fx, midY)
                                lineTo(tx, midY)
                                lineTo(tx, ty)
                            }
                            drawPath(
                                path = path,
                                color = if (e.highlightGold) HeaderRoyalGold else ConnectorOfficial,
                                style = Stroke(
                                    width = if (e.highlightGold) 2.6.dp.toPx() else 2.0.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }

                    // Uniform Node Cards (zero collision guaranteed by layout engine)
                    layout.nodes.forEach { pn ->
                        val xPx = with(density) { pn.xDp.dp.toPx() }.roundToInt()
                        val yPx = with(density) { pn.yDp.dp.toPx() }.roundToInt()
                        Box(modifier = Modifier.offset { IntOffset(xPx, yPx) }) {
                            TreeNodeCard(
                                positioned = pn,
                                lang = lang,
                                isHighlighted = pn.item.node.id == highlightedId,
                                onCardClick = { selectedProfile = pn.item },
                                onToggleCollapse = { viewModel.toggleCollapse(pn.item.node.id) }
                            )
                        }
                    }
                }
            }

            // Bottom-Right Center-Anchored Zoom & Fit-to-Screen Controls
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CanvasControlBtn(Icons.Filled.Add, if (isGu) "ઝૂમ ઇન" else "Zoom In", "tree_zoom_in") {
                    zoomAroundCenter(scale * 1.2f)
                }
                CanvasControlBtn(Icons.Filled.Remove, if (isGu) "ઝૂમ આઉટ" else "Zoom Out", "tree_zoom_out") {
                    zoomAroundCenter(scale / 1.2f)
                }
                CanvasControlBtn(Icons.Filled.FitScreen, if (isGu) "ફિટ ટુ સ્ક્રીન" else "Fit to Screen", "tree_fit_screen") {
                    viewModel.clearHighlight()
                    fitToScreen()
                }
            }

            // Bottom-Left Zoom % & Visible Node Count
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp),
                shape = RoundedCornerShape(10.dp),
                color = HrmsExecSurface.copy(alpha = 0.95f),
                border = BorderStroke(1.dp, HrmsExecBorder)
            ) {
                Text(
                    text = "${(scale * 100).roundToInt()}% • ${layout.nodes.size} " + (if (isGu) "સભ્યો" else "Nodes"),
                    fontFamily = fontFamily,
                    fontSize = 11.sp,
                    color = HeaderDeepGreen,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }

    selectedProfile?.let { item ->
        StaffTreeProfileModal(
            item = item,
            lang = lang,
            isAdmin = isAdmin,
            context = context,
            onJumpToNode = { viewModel.focusNode(it) },
            onEdit = {
                editingNode = item.node
                selectedProfile = null
            },
            onRequestDelete = {
                pendingDeleteNode = item
                selectedProfile = null
            },
            onDismiss = { selectedProfile = null }
        )
    }

    if (showAddDialog) {
        StaffTreeEditDialog(
            initial = null,
            defaultWing = if (selectedWing == ForestWing.ALL) "WILDLIFE" else selectedWing.code,
            allNodes = allNodes,
            lang = lang,
            onSave = viewModel::saveNode,
            onDismiss = { showAddDialog = false }
        )
    }

    editingNode?.let { node ->
        StaffTreeEditDialog(
            initial = node,
            defaultWing = node.wing,
            allNodes = allNodes,
            lang = lang,
            onSave = viewModel::saveNode,
            onDismiss = { editingNode = null }
        )
    }

    pendingDeleteNode?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteNode = null },
            properties = SafeModalDialogProperties,
            containerColor = HrmsExecSurface,
            title = {
                Text(
                    text = if (isGu) "ડિલીટ કરવાની ખાતરી" else "Confirm Delete",
                    fontFamily = fontFamily,
                    color = HrmsExecRoseText,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (isGu) "શું તમે ખરેખર '${target.nameFor(lang)}' ને સ્ટાફ ટ્રીમાંથી દૂર કરવા માંગો છો?"
                    else "Are you sure you want to remove '${target.nameFor(lang)}' from the Staff Tree?",
                    fontFamily = fontFamily
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteNode(target.node.id)
                        pendingDeleteNode = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HrmsExecRoseText)
                ) {
                    Text(if (isGu) "હા, ડિલીટ કરો" else "Delete", fontFamily = fontFamily)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteNode = null }) {
                    Text(if (isGu) "રદ કરો" else "Cancel", color = HrmsExecSlate, fontFamily = fontFamily)
                }
            }
        )
    }
}

@Composable
private fun ToolbarActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(16.dp))
            Spacer(Modifier.height(1.dp))
            Text(
                text = label,
                fontFamily = fontFamily,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CanvasControlBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    cd: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = HrmsExecSurface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, HrmsExecBorder),
        shadowElevation = 3.dp
    ) {
        IconButton(onClick = onClick, modifier = Modifier.testTag(tag)) {
            Icon(icon, contentDescription = cd, tint = HeaderDeepGreen)
        }
    }
}
